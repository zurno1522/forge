"""Validate populated parent/attempt/provenance lifetimes and original engine joins."""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path); module = importlib.util.module_from_spec(spec); spec.loader.exec_module(module); return module


base = load('parent_memory_graph_checks', HERE / 'validate-boundary-memory.py')
require, natural = base.require, base.natural
semantic = load('parent_memory_semantics', HERE / 'summarize-writer-costs.py').semantic
SCOPE = 'PARENT_PROVENANCE_LIFETIMES_NOT_EXCLUSIVE_NOT_PEAK_NOT_TIMING'
MODES = {'TARGET_RESOLVE', 'TARGET_COUNTER', 'SEARCH_ERROR', 'CLOSE_IN_SEARCH', 'OVERLAPPING_PARENTS', 'DIRECT_MANA', 'DISABLED', 'COPY'}
PARENT = 'forge.ai.AiDecisionRecorder'
TRACKER = 'forge.ai.AiActionTracker'
ATTEMPT = TRACKER + '$Attempt'
PLAN = PARENT + '$SearchPlan'
ORIGIN = 'forge.ai.AiTargetProvenance$Origin'


def validate_document(document):
    require(document['scope'] == SCOPE and document['trainingReady'] is False and type(document['enabled']) is bool, 'wrong parent scope')
    require(document['inputContextProfile'] == 'PERMITTED_CHOICE_VIEW_V29' and document['layout']['dataModel'] == '64', 'wrong producer/layout')
    require(type(document['transformedClasses']) is int and document['transformedClasses'] == (4 if document['enabled'] else 0), 'wrong instrumentation')
    require(len(document['rows']) == 8 and {r['mode'] for r in document['rows']} == MODES, 'wrong parent case matrix')
    for row in document['rows']:
        mode = row['mode']; active = mode not in ('DISABLED', 'COPY'); targeted = active and mode != 'DIRECT_MANA'
        require(row['trainingReady'] is False and row['retainedInputReadable'] is True, 'retained input changed')
        require(type(row['targetCallbacks']) is int and row['targetCallbacks'] == (0 if mode == 'DIRECT_MANA' else 2 if mode == 'OVERLAPPING_PARENTS' else 1)
                and type(row['searchCallbacks']) is int and row['searchCallbacks'] == int(targeted), 'actual callbacks changed')
        require(row['originalCallbackThrew'] is (mode == 'SEARCH_ERROR') and type(row['counterSamples']) is int and row['counterSamples'] == int(mode == 'TARGET_COUNTER')
                and type(row['directSamples']) is int and (row['directSamples'] >= 1 if mode == 'DIRECT_MANA' else row['directSamples'] == 0), 'error/counter/direct workload missing')
        require(type(row['samplerRngCalls']) is int and row['samplerRngCalls'] == 0 and type(row['samplerRetainedSlots']) is int
                and row['samplerRetainedSlots'] == 0 and natural(row['operationRngCalls']), 'sampler used RNG or retained roots')
        expected = {'BEFORE', 'AFTER_OPERATION', 'RETIRED'}
        if targeted:
            expected |= {'TARGET_CALLBACK', 'SEARCH_CALLBACK', 'SEARCH_RETURNED'}
            if mode != 'CLOSE_IN_SEARCH': expected.add('PREPARED')
        if mode in ('TARGET_RESOLVE', 'TARGET_COUNTER', 'OVERLAPPING_PARENTS'): expected |= {'ACTIVE_ATTEMPT', 'STACKED'}
        if mode == 'TARGET_COUNTER': expected.add('COUNTER_PENDING')
        if mode == 'CLOSE_IN_SEARCH': expected.add('CLOSED_INSIDE_SEARCH')
        if mode == 'OVERLAPPING_PARENTS': expected.add('OVERLAPPING_TARGET_CALLBACK')
        if mode == 'DIRECT_MANA': expected |= {'PREPARED', 'DIRECT_ATTEMPT'}
        require(set(row['states']) == expected, 'missing/unexpected parent lifetime boundary')
        for boundary, state in row['states'].items():
            require(isinstance(state['attempts'], list) and len(state['attempts']) == 2 and all(natural(n) for n in state['attempts'])
                    and all(natural(state[k]) for k in ('liveBeforePlans', 'targetChoices', 'searchApplications', 'inputStates')), 'invalid lifetime count types')
            pending_attempt = boundary == 'PREPARED' and mode != 'SEARCH_ERROR'
            require(state['attempts'] == ([1, 0] if boundary in ('ACTIVE_ATTEMPT', 'DIRECT_ATTEMPT') or pending_attempt else [0, 0]), 'pending/active/retired attempt lifetime changed')
            require(state['liveBeforePlans'] == int(boundary in ('SEARCH_CALLBACK', 'CLOSED_INSIDE_SEARCH')), 'search before-plan lifetime changed')
            require(state['targetChoices'] == int(targeted and boundary != 'BEFORE'), 'parent target holder missing')
            require(state['searchApplications'] == int(targeted and boundary not in ('BEFORE', 'TARGET_CALLBACK', 'OVERLAPPING_TARGET_CALLBACK')), 'search holder missing')
            require(state['inputStates'] == (0 if not active else 2 if mode == 'OVERLAPPING_PARENTS' and boundary not in ('BEFORE', 'TARGET_CALLBACK') else 1), 'unexpected lazy input state')
            closed = boundary in ('PREPARED', 'ACTIVE_ATTEMPT', 'DIRECT_ATTEMPT', 'STACKED', 'COUNTER_PENDING', 'AFTER_OPERATION', 'RETIRED', 'CLOSED_INSIDE_SEARCH')
            if mode == 'CLOSE_IN_SEARCH' and boundary == 'SEARCH_RETURNED': closed = True
            require(state['recorderClosed'] is (closed if active else None), 'parent closure changed')
            if boundary == 'OVERLAPPING_TARGET_CALLBACK': require(state['otherClosed'] is False, 'overlapping parent not live')
            require(state['collector']['closed'] is (boundary == 'RETIRED' or mode == 'CLOSE_IN_SEARCH' and boundary in ('CLOSED_INSIDE_SEARCH', 'SEARCH_RETURNED', 'AFTER_OPERATION')),
                    'collector closure changed')
            indexes = state['indexes']; require(all(natural(n) for n in indexes.values()), 'invalid index count')
            require(indexes == dict(unstartedActions=int(boundary == 'PREPARED' and mode != 'SEARCH_ERROR'),
                                    stackActions=int(boundary in ('STACKED', 'COUNTER_PENDING')), abilityToStack=int(boundary == 'STACKED'),
                                    completedStacks=0, mulligansByPlayer=0), 'counter/stack/pending lifetime changed')
        require(bool(row['samples']) is document['enabled'], 'control sampled or missing graphs')
        for graph in row['samples']:
            base.validate_graph(graph); require(graph['complete'], 'required parent graph incomplete')
        if not document['enabled']: continue
        for boundary in expected:
            matches = [g for g in row['samples'] if g['boundary'] == boundary]; require(len(matches) == 1, 'missing typed parent graph')
            roots = matches[0]['roots']; parent = roots['recorder']
            if active:
                require(parent['ownerInstanceCounts'][PARENT] == 1 and parent['excludedEngineIdentities'] >= 1, 'typed parent/engine fence missing')
                require(parent['ownerInstanceCounts'].get(PLAN, 0) == row['states'][boundary]['liveBeforePlans'], 'raw before-plan graph differs')
                if targeted and boundary not in ('BEFORE', 'TARGET_CALLBACK', 'OVERLAPPING_TARGET_CALLBACK'):
                    require(parent['ownerInstanceCounts'].get(ORIGIN, 0) > 0 and parent['borrowedIdentityKeyMarkers'] > 0, 'provenance origins/borrowed identities missing')
                    require('this$0' in parent['ownerFieldPolicies'][PARENT + '$TargetChoice'], 'outer-parent cycle unclassified')
                require(roots['retainedInput']['exclusiveWithinDeclaredSetBytes'] == 0, 'retained input sharing lost')
            if boundary in ('ACTIVE_ATTEMPT', 'DIRECT_ATTEMPT') or boundary == 'PREPARED' and mode != 'SEARCH_ERROR':
                tracker = roots['tracker.0']; require(tracker['ownerInstanceCounts'][ATTEMPT] == 1
                        and tracker['ownerPrimitiveStates'][ATTEMPT][0]['started'] is (boundary != 'PREPARED'), 'raw pending/active attempt missing')
                if boundary == 'ACTIVE_ATTEMPT': require(tracker['ownerInstanceCounts'].get(ORIGIN, 0) > 0, 'active provenance missing')
            if boundary == 'OVERLAPPING_TARGET_CALLBACK':
                require(roots['otherRecorder']['ownerPrimitiveStates'][PARENT][0]['closed'] is False, 'second raw parent not live')
            if boundary == 'RETIRED':
                for i in (0, 1):
                    tracker = roots['tracker.' + str(i)]
                    require(tracker['ownerInstanceCounts'].get(ATTEMPT, 0) == 0, 'attempt retained after retirement')
                    if TRACKER in tracker['ownerPrimitiveStates']: require(tracker['ownerPrimitiveStates'][TRACKER][0]['retired'] is True, 'tracker not retired')
                require(row['states'][boundary]['collector']['closedSources'] == 2, 'all-player sources not closed')


def validate_records(row, full, filtered):
    require(full and full[-1]['type'] == 'GAME_EXECUTION_FINISHED' and full[-1]['status'] == ('TIMEOUT' if row['mode'] == 'CLOSE_IN_SEARCH' else 'NORMAL'), 'wrong finalization/censoring')
    require([r['eventIndex'] for r in full] == list(range(1, len(full) + 1)), 'full event order changed')
    require([r['eventIndex'] for r in filtered] == sorted({r['eventIndex'] for r in filtered}), 'filtered order changed')
    originals = {r['eventIndex']: r for r in full}; projected = {r['eventIndex']: r for r in filtered}
    for record in filtered:
        original = originals.get(record['eventIndex']); require(original is not None and all(k in original and original[k] == v for k, v in record.items()), 'filtered shared fields differ')
    selected, starts, successes, stacks = {}, set(), {}, {}
    linked = {'STACK_RESOLVED': set(), 'STACK_REMOVED': set(), 'STACK_COUNTERED': set()}
    for r in full:
        kind = r['type']
        if kind.startswith('AI_') or kind == 'GAME_EXECUTION_FINISHED': require(projected.get(r['eventIndex']) == r, 'filtered AI record missing/changed')
        if kind == 'AI_DECISION':
            d = r['decision']
            if row['mode'] == 'SEARCH_ERROR': require(d['status'] == 'ERROR' and d['searchTargetApplications'][0]['status'] == 'ERROR', 'original search error hidden')
            for action in d['selectedActions']:
                require(action['actionId'] not in selected, 'duplicate action'); selected[action['actionId']] = d['decisionId']
        elif kind == 'AI_ACTION_EXECUTION':
            e = r['execution']; require(selected.get(e['actionId']) == e['decisionId'], 'execution does not join selection')
            if e['status'] == 'STARTED': require(e['actionId'] not in starts, 'duplicate start'); starts.add(e['actionId'])
            else:
                require(e['status'] == 'SUCCEEDED' and e['actionId'] in starts and e['actionId'] not in successes, 'wrong execution result')
                successes[e['actionId']] = e['reason']
        elif kind == 'STACK_ADDED' and r.get('actionId') is not None:
            require(r['actionId'] in starts and selected.get(r['actionId']) == r['decisionId'] and r['stackId'] not in stacks, 'stack does not join selection')
            stacks[r['stackId']] = r['actionId']
            origins = r['targetChoiceProvenance']['abilities'][0]['targetChoices']; require(origins and origins[0]['stage'] == 'SEARCH_TARGET_APPLICATION', 'search provenance missing at actual execution')
        elif kind in linked and r.get('actionId') is not None:
            require(stacks.get(r['stackId']) == r['actionId'] and selected.get(r['actionId']) == r['decisionId'], 'resolution/counter does not join stack')
            require(r['stackId'] not in linked[kind] and r['eventIndex'] in projected, 'duplicate/missing projected stack transition'); linked[kind].add(r['stackId'])
    mode = row['mode']; plays = mode in ('TARGET_RESOLVE', 'TARGET_COUNTER', 'OVERLAPPING_PARENTS', 'DIRECT_MANA')
    require(len(selected) == len(starts) == len(successes) == int(plays), 'missing/unexpected actual executions')
    require(len(stacks) == int(plays and mode != 'DIRECT_MANA'), 'direct execution invented stack or missing target stack')
    require(set(successes.values()) == ({'RESOLVED_WITHOUT_STACK'} if mode == 'DIRECT_MANA' else {'STACKED'} if plays else set()), 'wrong immediate/stack execution reason')
    require(len(linked['STACK_COUNTERED']) == int(mode == 'TARGET_COUNTER') and len(linked['STACK_RESOLVED']) == int(mode in ('TARGET_RESOLVE', 'OVERLAPPING_PARENTS')),
            'counter/resolution workload changed')
    if mode in ('DISABLED', 'COPY', 'CLOSE_IN_SEARCH'): require(not any(r['type'].startswith('AI_') for r in full), 'off/closed path published AI records')
    return hashlib.sha256(json.dumps([semantic(r) for r in full], sort_keys=True, separators=(',', ':')).encode()).hexdigest()


def validate_files(document):
    reader = load('parent_memory_ordinary_reader', HERE.parent / 'export.py'); results = {}
    for row in document['rows']:
        full, filtered = ([json.loads(s) for s in Path(row[k]).read_text(encoding='utf-8', errors='strict').splitlines()] for k in ('fullFile', 'decisionFile'))
        fingerprint = validate_records(row, full, filtered)
        for r in full:
            if r['type'] != 'AI_DECISION': continue
            d = r['decision']; reader._choices.validate_input_context(d['inputContext'], d['playerId'], {0, 1})
            reader._choices.input_boundary(d['inputContext'], d['decisionType']); reader._choices.input_envelope(d['inputContext'], r)
            for c in d.get('subordinateChoices', []) + d.get('searchTargetApplications', []):
                reader._choices.validate_input_context(c['inputContext'], c['chooserPlayerId'], {0, 1},
                        parameters_allowed=reader._choices.parameter_boundary(c) if 'boundary' in c else False)
        results[row['mode']] = dict(recordsSha256=fingerprint, operationRngCalls=row['operationRngCalls'])
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__); parser.add_argument('directory', type=Path); parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args(); meta = json.loads((args.directory / 'metadata.json').read_text())
    require(meta['scope'] == SCOPE and meta['completed'] == ['CONTROL', 'CURRENT'] and set(meta['artifacts']) == {'CONTROL', 'CURRENT'}, 'wrong/unfinished parent study')
    results, expected = {}, None
    for label in meta['completed']:
        directory = args.directory / label / 'results'; receipt = meta['artifacts'][label]
        require(hashlib.sha256((directory / 'measurements.json').read_bytes()).hexdigest() == receipt['measurementsSha256'], 'changed measurements')
        for name, item in receipt['files'].items():
            data = (directory / name).read_bytes(); require(len(data) == item['bytes'] and hashlib.sha256(data).hexdigest() == item['sha256'], 'changed physical file')
        document = json.loads((directory / 'measurements.json').read_text()); validate_document(document); require(document['enabled'] is (label == 'CURRENT'), 'wrong control')
        fingerprints = validate_files(document); require(expected is None or expected == fingerprints, 'instrumentation changed records/order/RNG'); expected = fingerprints
        results[label] = dict(cases=len(document['rows']), samples=sum(len(r['samples']) for r in document['rows']), fingerprints=fingerprints)
    args.output.write_text(json.dumps(dict(scope='VALIDATED_' + SCOPE, trainingReady=False, normalizedRecordsEqual=True,
            fullFilteredSharedFieldsEqual=True, implementations=results, completedSimulationGames=0), indent=2) + '\n')
    print('Validated real target/search/attempt/provenance lifetimes, errors, counters, direct execution and records/RNG')


if __name__ == '__main__': main()
