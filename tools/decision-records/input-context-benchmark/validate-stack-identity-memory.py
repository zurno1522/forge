"""Validate real populated identity lifetimes, joins, projections and measurement scope."""
import argparse
import hashlib
import json
from pathlib import Path
import importlib.util

HERE = Path(__file__).resolve().parent


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


base = load('stack_memory_graph_checks', HERE / 'validate-boundary-memory.py')
require, natural = base.require, base.natural
semantic = load('stack_memory_semantics', HERE / 'summarize-writer-costs.py').semantic
SCOPE = 'STACK_IDENTITY_LIFETIMES_NOT_PEAK_NOT_TIMING'
INDEXES = {'unstartedActions', 'stackActions', 'completedStacks', 'abilityToStack', 'mulligansByPlayer'}


def validate_document(document):
    require(document['scope'] == SCOPE and document['trainingReady'] is False and type(document['enabled']) is bool,
            'wrong stack study scope')
    require(type(document['transformedClasses']) is int and document['transformedClasses'] == (4 if document['enabled'] else 0), 'wrong transformed classes')
    require(document['inputContextProfile'] == 'PERMITTED_CHOICE_VIEW_V29' and document['layout']['dataModel'] == '64'
            and document['layout']['architecture'] and all(document['layout'].get(k) is not None for k in
                ('UseCompressedOops', 'UseCompressedClassPointers', 'ObjectAlignmentInBytes')), 'missing producer/layout declaration')
    require(len(document['rows']) == 9 and {(r['depth'], r['exit']) for r in document['rows']} ==
            {(depth, exit) for depth in (1, 8, 32) for exit in ('RESOLVE', 'CLEAR', 'CLOSE_INFLIGHT')}, 'wrong stack case matrix')
    for row in document['rows']:
        depth, exit = row['depth'], row['exit']
        require(type(depth) is int and row['players'] == (2 if depth == 1 else 4)
                and type(row['decisions']) is int and row['decisions'] == depth, 'stack workload not exercised')
        require(row['trainingReady'] is False and row['retainedPayloadUnchanged'] is True, 'retained payload changed')
        require(type(row['samplerRetainedSlots']) is int and row['samplerRetainedSlots'] == 0
                and type(row['samplerRngCalls']) is int and row['samplerRngCalls'] == 0
                and natural(row['operationRngCalls']), 'sampler retained roots or used RNG')
        require(type(row['individualRemovals']) is int and row['individualRemovals'] == (depth if exit == 'RESOLVE' else 0),
                'wrong individual removal count')
        states = row['states']
        expected = {'BEFORE': (0, 0, 0), 'PENDING': (1, 0, 0), 'STACKED': (0, depth, 0),
                    'POST_EXIT': (0, depth if exit == 'CLOSE_INFLIGHT' else 0, 0), 'RETIRED': (0, 0, 0)}
        if exit == 'RESOLVE':
            expected['REMOVAL_ENTRY'] = (0, depth, 1)
        require(set(states) == set(expected), 'missing/unexpected lifetime boundary')
        for boundary, (pending, stack, completed) in expected.items():
            counts = states[boundary]
            require(set(counts) == INDEXES and all(natural(n) for n in counts.values()), 'invalid index counts')
            require(counts == dict(unstartedActions=pending, stackActions=stack, completedStacks=completed,
                                   abilityToStack=stack, mulligansByPlayer=0), 'missing populated transition or stale index: ' + boundary)
        require(type(row['engineStackAfterClose']) is int and row['engineStackAfterClose'] ==
                (depth if exit == 'CLOSE_INFLIGHT' else 0), 'observation closure changed engine stack')
        require(bool(row['samples']) is document['enabled'], 'control sampled or missing graphs')
        for graph in row['samples']:
            base.validate_graph(graph)
            require(graph['complete'], 'required stack graph incomplete')
        if document['enabled']:
            for boundary in expected:
                graphs = [g for g in row['samples'] if g['boundary'] == boundary]
                require(len(graphs) == 1 and INDEXES <= set(graphs[0]['roots']), 'missing designated root set')
                require((boundary == 'BEFORE') == ('retainedSelectedAction' not in graphs[0]['roots']),
                        'consumer-retained root missing or synthesized')
            closed = [g for g in row['samples'] if g['boundary'] == 'WRITERS_CLOSED']
            require(len(closed) == 1 and all(v['closed'] and v['charCapacity'] == v['byteCapacity'] == 0
                    for v in closed[0]['bufferOccupancy'].values()), 'writer storage survived closure')


def validate_records(row, full, filtered):
    require(full and full[-1]['type'] == 'GAME_EXECUTION_FINISHED', 'missing finalization')
    require([r['eventIndex'] for r in full] == list(range(1, len(full) + 1)), 'full event order changed')
    require([r['eventIndex'] for r in filtered] == sorted({r['eventIndex'] for r in filtered}), 'filtered event order changed')
    by_index = {r['eventIndex']: r for r in full}
    for record in filtered:
        original = by_index.get(record['eventIndex'])
        require(original is not None and all(k in original and v == original[k] for k, v in record.items()),
                'filtered shared values differ')
    whole_types = {'AI_DECISION', 'AI_ACTION_EXECUTION', 'AI_SUBORDINATE_CHOICE', 'GAME_EXECUTION_FINISHED'}
    projected = {r['eventIndex']: r for r in filtered}
    require(all(projected.get(r['eventIndex']) == r for r in full if r['type'] in whole_types), 'filtered AI record missing/changed')
    selected = {}
    for record in full:
        if record['type'] == 'AI_DECISION':
            decision = record['decision']; require(len(decision['selectedActions']) == 1, 'wrong selected action count')
            action = decision['selectedActions'][0]; action_id = action['actionId']
            require(action_id not in selected, 'duplicate selected action ID')
            selected[action_id] = decision['decisionId']
    require(len(selected) == row['depth'], 'missing decision')
    stacks, starts, successes, resolved, removed = {}, set(), set(), set(), set()
    cleared = []
    for record in full:
        kind = record['type']
        if kind == 'AI_ACTION_EXECUTION':
            event = record['execution']; action_id = event['actionId']
            require(selected.get(action_id) == event['decisionId'], 'execution ID does not join selection')
            bucket = starts if event['status'] == 'STARTED' else successes
            require(event['status'] in ('STARTED', 'SUCCEEDED') and action_id not in bucket, 'wrong/duplicate execution')
            bucket.add(action_id)
            if event['status'] == 'SUCCEEDED':
                require(event['reason'] == 'STACKED' and stacks.get(event['stackId']) == action_id, 'success did not join actual stack')
        elif kind == 'STACK_ADDED':
            require(record['actionId'] in starts and selected.get(record['actionId']) == record['decisionId'] and record['stackId'] not in stacks,
                    'stack ID does not join selection')
            stacks[record['stackId']] = record['actionId']
        elif kind in ('STACK_RESOLVED', 'STACK_REMOVED'):
            require(record['actionId'] in successes and stacks.get(record['stackId']) == record['actionId'] and selected.get(record['actionId']) == record['decisionId'],
                    'resolution ID does not join actual stack')
            bucket = resolved if kind == 'STACK_RESOLVED' else removed
            require(kind != 'STACK_REMOVED' or record['stackId'] in resolved, 'removal preceded actual resolution')
            require(record['stackId'] not in bucket, 'duplicate resolution/removal'); bucket.add(record['stackId'])
        elif kind == 'STACK_CLEARED':
            cleared.extend(record['clearedActions'])
        if kind.startswith('STACK_') and (record.get('actionId') is not None or kind == 'STACK_CLEARED'):
            require(record['eventIndex'] in projected, 'filtered stack linkage missing')
    require(starts == successes == set(selected) and len(stacks) == row['depth'], 'incomplete real executions')
    if row['exit'] == 'RESOLVE':
        require(resolved == removed == set(stacks) and not cleared, 'resolution/removal workload changed')
    elif row['exit'] == 'CLEAR':
        require(not resolved and not removed and len(cleared) == row['depth']
                and {r['stackId']: r['actionId'] for r in cleared} == stacks
                and all(selected.get(r['actionId']) == r['decisionId'] for r in cleared), 'clear linkage changed')
    else:
        require(not resolved and not removed and not cleared, 'close fabricated resolution')
    return hashlib.sha256(json.dumps([semantic(r) for r in full], sort_keys=True, separators=(',', ':')).encode()).hexdigest()


def validate_files(document):
    reader = load('stack_memory_ordinary_reader', HERE.parent / 'export.py')
    fingerprints = {}
    for row in document['rows']:
        full, filtered = ([json.loads(line) for line in Path(row[key]).read_text(encoding='utf-8', errors='strict').splitlines()]
                          for key in ('fullFile', 'decisionFile'))
        fingerprint = validate_records(row, full, filtered)
        for record in full:
            if record['type'] == 'AI_DECISION':
                d = record['decision']; context = d['inputContext']
                reader._choices.validate_input_context(context, d['playerId'], set(range(row['players'])))
                reader._choices.input_boundary(context, d['decisionType'])
                reader._choices.input_envelope(context, record)
        fingerprints[str(row['depth']) + ':' + row['exit']] = dict(recordsSha256=fingerprint, operationRngCalls=row['operationRngCalls'])
    return fingerprints


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory', type=Path); parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args(); meta = json.loads((args.directory / 'metadata.json').read_text())
    require(meta['scope'] == SCOPE and meta['completed'] == ['CONTROL', 'CURRENT'] and set(meta['artifacts']) == {'CONTROL', 'CURRENT'},
            'wrong/unfinished stack study')
    outputs, expected = {}, None
    for label in meta['completed']:
        directory = args.directory / label / 'results'; data = (directory / 'measurements.json').read_bytes()
        require(hashlib.sha256(data).hexdigest() == meta['artifacts'][label]['measurementsSha256'], 'changed measurement file')
        for name, receipt in meta['artifacts'][label]['files'].items():
            data = (directory / name).read_bytes()
            require(len(data) == receipt['bytes'] and hashlib.sha256(data).hexdigest() == receipt['sha256'], 'changed physical file')
        document = json.loads((directory / 'measurements.json').read_text()); validate_document(document)
        require(document['enabled'] is (label == 'CURRENT'), 'wrong control')
        fingerprints = validate_files(document)
        require(expected is None or expected == fingerprints, 'instrumentation changed real record order/values/RNG')
        expected = fingerprints
        outputs[label] = dict(cases=len(document['rows']), samples=sum(len(r['samples']) for r in document['rows']), fingerprints=fingerprints)
    result = dict(scope='VALIDATED_' + SCOPE, trainingReady=False, completedSimulationGames=0,
                  normalizedRecordsEqual=True, fullFilteredSharedFieldsEqual=True, implementations=outputs)
    args.output.write_text(json.dumps(result, indent=2) + '\n'); print('Validated populated identities, joins, retirement and unchanged records/RNG')


if __name__ == '__main__':
    main()
