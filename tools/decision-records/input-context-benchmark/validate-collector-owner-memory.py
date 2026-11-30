"""Check typed, fenced owner fields, shared counters and real callback/retirement receipts."""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec); spec.loader.exec_module(module); return module


base = load('owner_memory_graph_checks', HERE / 'validate-boundary-memory.py')
require, natural = base.require, base.natural
semantic = load('owner_memory_semantics', HERE / 'summarize-writer-costs.py').semantic
SCOPE = 'TYPED_COLLECTOR_OWNER_FIELDS_NOT_EXCLUSIVE_NOT_PEAK_NOT_TIMING'
COLLECTOR = 'forge.view.SimulationTraceCollector'
LEDGER = 'forge.ai.AiObservationAccounting'
COLLECTOR_FIELDS = set('accountingSources accountingPlayers accountingReceipt game writer decisionWriter inputCaptureConfig gameNumber participantIds matchId gameInMatch tournamentRound abilityToStack stackActions completedStacks mulligansByPlayer unstartedActions eventIndex failure observation closed'.split())
LEDGER_FIELDS = set('cells closed overflowed scopeComplete collectorStarts collectorTerminals'.split())
MODES = {'NORMAL', 'EXHAUSTED', 'CAPTURE_FAILED', 'WRITER_FAILED', 'CALLBACK_FAILED', 'DISABLED', 'COPY'}


def validate_document(document):
    require(document['scope'] == SCOPE and document['trainingReady'] is False and type(document['enabled']) is bool,
            'wrong owner study scope')
    require(document['inputContextProfile'] == 'PERMITTED_CHOICE_VIEW_V29' and document['layout']['dataModel'] == '64', 'wrong producer/layout')
    require(type(document['transformedClasses']) is int and document['transformedClasses'] == (4 if document['enabled'] else 0), 'wrong instrumentation')
    require(len(document['rows']) == 14 and {(r['players'], r['mode']) for r in document['rows']} ==
            {(p, m) for p in (2, 4) for m in MODES}, 'wrong owner case matrix')
    for row in document['rows']:
        p, mode = row['players'], row['mode']; active = mode not in ('DISABLED', 'COPY'); failed = mode in ('CAPTURE_FAILED', 'WRITER_FAILED')
        require(type(p) is int and type(row['callbacks']) is int and row['callbacks'] == p, 'callbacks changed')
        require(row['callbackThrew'] is (mode == 'CALLBACK_FAILED') and row['closeFailed'] is failed, 'failure classification changed')
        require(row['trainingReady'] is False and row['retainedPublicationReadable'] is True, 'publication changed')
        require(type(row['samplerRetainedSlots']) is int and row['samplerRetainedSlots'] == 0
                and type(row['samplerRngCalls']) is int and row['samplerRngCalls'] == 0 and natural(row['operationRngCalls']), 'sampler retained roots or used RNG')
        require(set(row['states']) == {'OWNERS_BEFORE', 'OWNERS_ACTIVE', 'OWNERS_RETIRED'}, 'missing owner boundary')
        for boundary, state in row['states'].items():
            retired = boundary == 'OWNERS_RETIRED'; before = boundary == 'OWNERS_BEFORE'
            require(type(state['sources']) is int and state['sources'] == p and type(state['closedSources']) is int
                    and state['closedSources'] == (p if retired else 0) and state['closed'] is retired
                    and state['receiptClosed'] is retired, 'source/collector closure changed')
            require(state['failurePresent'] is (failed and not before), 'diagnostic failure fence missing')
            require(type(state['inputStates']) is int and state['inputStates'] == (int(mode == 'EXHAUSTED') if before else p if active else 0),
                    'lazy state synthesized or missing')
            counts = state['indexes']; require(all(natural(n) for n in counts.values()), 'invalid index count')
            require(counts['unstartedActions'] == (1 if mode == 'NORMAL' and boundary == 'OWNERS_ACTIVE' else 0)
                    and all(n == 0 for k, n in counts.items() if k != 'unstartedActions'), 'stale/missing pending identity')
        require(bool(row['samples']) is document['enabled'], 'control sampled or missing graphs')
        for graph in row['samples']:
            base.validate_graph(graph); require(graph['complete'], 'required owner graph incomplete')
        if not document['enabled']: continue
        for boundary in row['states']:
            matches = [g for g in row['samples'] if g['boundary'] == boundary]; require(len(matches) == 1, 'missing typed boundary')
            graph = matches[0]; roots = graph['roots']; collector = roots['collector']
            require(set(collector['ownerFieldPolicies'][COLLECTOR]) == COLLECTOR_FIELDS
                    and set(collector['ownerFieldPolicies'][LEDGER]) == LEDGER_FIELDS, 'unclassified owner field')
            require(collector['ownerInstanceCounts'][COLLECTOR] == 1 and collector['ownerInstanceCounts'][LEDGER] == p + 1,
                    'existing source ledger roots missing')
            require(collector['excludedEngineIdentities'] >= p * 2 + 1 and collector['excludedOpaqueIdentities'] >= 3,
                    'engine/subscription/writer fences missing')
            require(all(natural(collector[k]) for k in ('excludedOpaqueIdentities', 'excludedOpaqueEdges'))
                    and collector['excludedOpaqueEdges'] >= collector['excludedOpaqueIdentities'], 'bad opaque fence counts')
            edges = collector['fieldEdges']
            for field, kind in [('writer', 'WRITER_FENCE'), ('decisionWriter', 'WRITER_FENCE'), ('observation', 'SUBSCRIPTION_FENCE'),
                                ('participantIds', 'BORROWED_INDEX'), ('game', 'ENGINE')]:
                require(edges.get(COLLECTOR + '.' + field + ':' + kind) == 1, 'named fence/borrowed edge missing')
            require(edges.get(COLLECTOR + '.failure:DIAGNOSTIC_FENCE', 0) == int(row['states'][boundary]['failurePresent']), 'diagnostic traversal not explicit')
            retired = boundary == 'OWNERS_RETIRED'
            require(collector['ownerPrimitiveStates'][COLLECTOR][0]['closed'] is retired
                    and len(collector['ownerPrimitiveStates'][LEDGER]) == p + 1
                    and all(s['closed'] is retired for s in collector['ownerPrimitiveStates'][LEDGER]), 'raw owner closure differs')
            for i in range(p):
                ledger = roots['controllerLedger.' + str(i)]
                require(ledger['ownerInstanceCounts'][LEDGER] == 1 and ledger['exclusiveWithinDeclaredSetBytes'] == 0,
                        'collector/controller counter sharing lost')
            require(roots['callerParticipants']['exclusiveWithinDeclaredSetBytes'] == 0
                    and roots['configuration']['exclusiveWithinDeclaredSetBytes'] == 0 and graph['sharedBytes'] > 0, 'borrowed root sharing lost')
        closed = [g for g in row['samples'] if g['boundary'] == 'WRITERS_CLOSED']
        require(len(closed) == 1 and all(v['closed'] and v['charCapacity'] == v['byteCapacity'] == 0
                for v in closed[0]['bufferOccupancy'].values()), 'closed writer retains selected buffers')


def validate_files(document):
    reader = load('owner_memory_ordinary_reader', HERE.parent / 'export.py'); fingerprints = {}
    for row in document['rows']:
        full, filtered = ([json.loads(line) for line in Path(row[k]).read_text(encoding='utf-8', errors='strict').splitlines()]
                          for k in ('fullFile', 'decisionFile'))
        require(full == filtered, 'owner AI-only fixture full/filtered differs')
        require([r['eventIndex'] for r in full] == list(range(1, len(full) + 1)), 'fixture event order changed')
        choices = [r for r in full if r['type'] == 'AI_SUBORDINATE_CHOICE']
        require(len(choices) == (0 if row['mode'] in ('DISABLED', 'COPY', 'WRITER_FAILED') else row['players'] * 2), 'choice lifecycle missing')
        if not row['closeFailed']: require(full[-1]['type'] == 'GAME_EXECUTION_FINISHED', 'missing finalization')
        for i in range(0, len(choices), 2):
            start, terminal = (r['choice'] for r in choices[i:i + 2]); require(start['choiceId'] == terminal['choiceId'] and start['status'] == 'STARTED', 'choice join changed')
            require(terminal['status'] == ('ERROR' if row['mode'] == 'CALLBACK_FAILED' and i == 0 else 'COMPLETED'), 'callback failure/result changed')
            context = start['inputContext']; known = set(range(row['players']))
            reader._choices.validate_input_context(context, start['chooserPlayerId'], known, parameters_allowed=reader._choices.parameter_boundary(start))
            reader._choices.input_boundary(context, start['boundary'], start['stage'], start); reader._choices.input_envelope(context, choices[i])
            if i == 0 and row['mode'] in ('CAPTURE_FAILED', 'EXHAUSTED'): require(context['status'] == 'UNAVAILABLE', 'expected unavailable input missing')
        for record in full:
            if record['type'] == 'AI_DECISION':
                d = record['decision']; c = d['inputContext']; reader._choices.validate_input_context(c, d['playerId'], set(range(row['players'])))
                reader._choices.input_boundary(c, d['decisionType']); reader._choices.input_envelope(c, record)
        fingerprints[str(row['players']) + ':' + row['mode']] = dict(recordsSha256=hashlib.sha256(json.dumps([semantic(r) for r in full], sort_keys=True, separators=(',', ':')).encode()).hexdigest(), operationRngCalls=row['operationRngCalls'])
    return fingerprints


def main():
    parser = argparse.ArgumentParser(description=__doc__); parser.add_argument('directory', type=Path); parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args(); meta = json.loads((args.directory / 'metadata.json').read_text())
    require(meta['scope'] == SCOPE and meta['completed'] == ['CONTROL', 'CURRENT'] and set(meta['artifacts']) == {'CONTROL', 'CURRENT'}, 'wrong/unfinished owner study')
    results, expected = {}, None
    for label in meta['completed']:
        directory = args.directory / label / 'results'; receipt = meta['artifacts'][label]
        require(hashlib.sha256((directory / 'measurements.json').read_bytes()).hexdigest() == receipt['measurementsSha256'], 'changed measurements')
        for name, item in receipt['files'].items():
            data = (directory / name).read_bytes(); require(len(data) == item['bytes'] and hashlib.sha256(data).hexdigest() == item['sha256'], 'changed physical output')
        document = json.loads((directory / 'measurements.json').read_text()); validate_document(document)
        require(document['enabled'] is (label == 'CURRENT'), 'wrong control'); fingerprints = validate_files(document)
        require(expected is None or expected == fingerprints, 'instrumentation changed records/order/RNG'); expected = fingerprints
        results[label] = dict(cases=len(document['rows']), samples=sum(len(r['samples']) for r in document['rows']), fingerprints=fingerprints)
    args.output.write_text(json.dumps(dict(scope='VALIDATED_' + SCOPE, trainingReady=False, implementations=results,
            normalizedRecordsEqual=True, fullFilteredEqual=True, completedSimulationGames=0), indent=2) + '\n')
    print('Validated typed owner fields, fences, shared counters, callbacks, retirement and physical records')


if __name__ == '__main__': main()
