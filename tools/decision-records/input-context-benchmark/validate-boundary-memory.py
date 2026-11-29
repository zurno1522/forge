"""Validate named boundary footprints, scope/retirement and unchanged real trace records."""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def require(ok, message):
    if not ok:
        raise ValueError('boundary memory: ' + message)


def natural(value):
    return type(value) is int and value >= 0


def validate_graph(graph):
    require(graph['scope'] == 'NAMED_BOUNDARY_REACHABILITY_NOT_TRANSIENT_PEAK' and type(graph['complete']) is bool, 'wrong graph scope')
    if not graph['complete']:
        require(graph['unionBytes'] is None and graph['sharedBytes'] is None and graph['issues'], 'incomplete graph claimed exact bytes')
        return
    require(not graph['issues'], 'complete graph retains issues')
    require(all(natural(graph[k]) for k in ('unionBytes', 'sharedBytes', 'partialVisitedUnionBytes')), 'invalid graph totals')
    require(graph['unionBytes'] == graph['partialVisitedUnionBytes'], 'visited/complete totals differ')
    bins = graph['bytesByRootMultiplicity']
    require(all(k.isdecimal() and int(k) > 0 and natural(v) for k, v in bins.items()), 'invalid root multiplicity')
    require(sum(bins.values()) == graph['unionBytes'] and sum(v for k, v in bins.items() if int(k) >= 2) == graph['sharedBytes'], 'root union/shared bytes differ')
    reachable = exclusive = 0
    for row in graph['roots'].values():
        require(row['family'] in ('JSON', 'INDEX', 'SHALLOW'), 'unknown traversal family')
        require(all(natural(row[k]) for k in ('visitedBytes', 'reachableBytes', 'exclusiveWithinDeclaredSetBytes', 'excludedEngineIdentities', 'excludedEngineEdges')), 'invalid per-root metric')
        require(row['visitedBytes'] == row['reachableBytes'] and row['exclusiveWithinDeclaredSetBytes'] <= row['reachableBytes'], 'root totals differ')
        require(row['excludedEngineEdges'] >= row['excludedEngineIdentities'] and (row['family'] == 'INDEX' or row['excludedEngineEdges'] == 0), 'engine fence violated')
        reachable += row['reachableBytes']; exclusive += row['exclusiveWithinDeclaredSetBytes']
    require(reachable == sum(int(k) * v for k, v in bins.items()) and exclusive == bins.get('1', 0), 'root membership accounting differs')
    for row in graph.get('bufferOccupancy', {}).values():
        require(all(natural(row[k]) for k in ('charCapacity', 'charactersBuffered', 'byteCapacity', 'bytesBuffered')), 'invalid buffer capacity')
        require(row['charactersBuffered'] <= row['charCapacity'] and row['bytesBuffered'] <= row['byteCapacity'] and type(row['closed']) is bool, 'occupancy exceeds capacity')


MODES = {'NORMAL', 'EXHAUSTED', 'CAPTURE_FAILED', 'WRITER_FAILED', 'CALLBACK_FAILED', 'DISABLED', 'COPY'}


def validate_document(document):
    require(document['scope'] == 'NAMED_BOUNDARY_MEMORY_NOT_PEAK_NOT_TIMING' and document['trainingReady'] is False
            and type(document['enabled']) is bool, 'wrong memory document scope')
    require(type(document['transformedClasses']) is int and document['transformedClasses'] == (4 if document['enabled'] else 0), 'wrong class transformation count')
    keys = [(r['fixture'], r['mode']) for r in document['rows']]
    require(len(keys) == len(set(keys)) and set(keys) == {(f, m) for f in ('SMALL', 'MULTIPLAYER', 'CAPPED') for m in MODES}, 'incomplete/duplicate memory matrix')
    for row in document['rows']:
        active = row['mode'] not in ('DISABLED', 'COPY')
        require(type(row['callbacks']) is int and row['callbacks'] == 1 and type(row['choiceEvents']) is int
                and row['choiceEvents'] == (2 if active else 0), 'changed callback/event count')
        require(row['callbackThrew'] is (row['mode'] == 'CALLBACK_FAILED') and row['closeFailed'] is (row['mode'] in ('CAPTURE_FAILED', 'WRITER_FAILED')), 'wrong original/observation failure')
        require(type(row['samplerRetainedSlots']) is int and row['samplerRetainedSlots'] == 0
                and type(row['rngCallsDuringObservation']) is int and row['rngCallsDuringObservation'] == 0, 'sampler leaked roots or advanced RNG')
        require(row['trainingReady'] is False and all(type(n) is int and n == 0 for n in row['retiredIndexes'].values()), 'retired indexes retained entries')
        require(row['activeIndexes']['unstartedActions'] == (1 if row['mode'] == 'NORMAL' else 0), 'pending-action fixture not exercised')
        require(row['lifecycle']['retired']['attempts'] == 0, 'tracker aliases survived retirement')
        retired = row['lifecycle']['retired']
        if retired['statePresent']:
            require(retired['facts'] == retired['proofs'] == 0, 'retired disclosure entries survived')
        if not active:
            require(not row['statuses'] and all(v['statePresent'] is False for v in row['lifecycle'].values()), 'disabled/copy synthesized state')
        else:
            require(sum(row['statuses'].values()) == 1 and all(natural(n) for n in row['statuses'].values()), 'wrong captured-context count')
            require(row['statuses'].get('UNAVAILABLE', 0) == (1 if row['mode'] in ('EXHAUSTED', 'CAPTURE_FAILED') else 0), 'unavailable context mislabeled')
        if active and row['fixture'] != 'SMALL':
            require(row['lifecycle']['before']['facts'] == row['lifecycle']['before']['proofs'] == 32, 'populated disclosure fixture missing')
            require(row['lifecycle']['promptClosed']['facts'] == row['lifecycle']['promptClosed']['proofs'] == 0, 'prompt retirement retained proof entries')
        require(bool(row['samples']) is document['enabled'], 'control sampling or missing instrumented samples')
        for graph in row['samples']:
            validate_graph(graph)
            require(graph['complete'], 'required fixture footprint incomplete')
        if document['enabled']:
            closed = next(g for g in row['samples'] if g['boundary'] == 'WRITERS_CLOSED')
            require(all(v['charCapacity'] == v['byteCapacity'] == 0 for v in closed['bufferOccupancy'].values()), 'closed writer retains selected buffers')


def validate_files(document):
    reader = load('memory_ordinary_reader', HERE.parent / 'export.py')
    semantic = load('memory_semantics', HERE / 'summarize-writer-costs.py').semantic
    fingerprints = {}
    for row in document['rows']:
        paths = [Path(row[k]) for k in ('fullFile', 'decisionFile')]
        bodies = [[json.loads(line) for line in p.read_bytes().decode('utf-8', errors='strict').splitlines()] for p in paths]
        require(bodies[0] == bodies[1], 'full/filtered records differ in AI-only fixture')
        choices = [r for r in bodies[0] if r['type'] == 'AI_SUBORDINATE_CHOICE']
        require(len(choices) == (0 if row['mode'] in ('COPY', 'DISABLED', 'WRITER_FAILED') else 2), 'physical choice delivery differs')
        if choices:
            start, terminal = (r['choice'] for r in choices)
            require(start['status'] == 'STARTED' and terminal['status'] == ('ERROR' if row['mode'] == 'CALLBACK_FAILED' else 'COMPLETED')
                    and start['choiceId'] == terminal['choiceId'], 'choice lifecycle changed')
            context = start['inputContext']; known = set(range(2 if row['fixture'] == 'SMALL' else 4))
            reader._choices.validate_input_context(context, start['chooserPlayerId'], known, parameters_allowed=reader._choices.parameter_boundary(start))
            reader._choices.input_boundary(context, start['boundary'], start['stage'], start)
            reader._choices.input_envelope(context, choices[0])
        for record in bodies[0]:
            if record['type'] == 'AI_DECISION':
                d = record['decision']
                if 'inputContext' in d:
                    reader._choices.validate_input_context(d['inputContext'], d['playerId'], set(range(2 if row['fixture'] == 'SMALL' else 4)))
                    reader._choices.input_boundary(d['inputContext'], d['decisionType'])
                    reader._choices.input_envelope(d['inputContext'], record)
        fingerprint = hashlib.sha256(json.dumps([semantic(r) for r in bodies[0]], sort_keys=True, separators=(',', ':')).encode()).hexdigest()
        fingerprints[row['fixture'], row['mode']] = fingerprint
    return fingerprints


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory', type=Path)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    metadata = json.loads((args.directory / 'metadata.json').read_text())
    require(metadata['scope'] == 'NAMED_BOUNDARY_MEMORY_NOT_PEAK_NOT_TIMING' and metadata['completed'] == ['CONTROL', 'PRE_REUSE', 'CURRENT'], 'unfinished or wrong study')
    require(set(metadata['artifacts']) == set(metadata['completed']), 'missing artifact receipts')
    outputs = {}; expected = None
    for label in metadata['completed']:
        directory = args.directory / label / 'results'
        require(hashlib.sha256((directory / 'measurements.json').read_bytes()).hexdigest() == metadata['artifacts'][label]['measurementsSha256'], 'changed measurement artifact')
        for name, receipt in metadata['artifacts'][label]['files'].items():
            data = (directory / name).read_bytes()
            require(len(data) == receipt['bytes'] and hashlib.sha256(data).hexdigest() == receipt['sha256'], 'changed physical artifact')
        document = json.loads((directory / 'measurements.json').read_text())
        require(document['enabled'] is (label != 'CONTROL'), 'incorrect instrumented control')
        validate_document(document); fingerprints = validate_files(document)
        if expected is not None:
            require(expected == fingerprints, 'memory instrumentation/event implementation changed full records')
        expected = fingerprints
        outputs[label] = dict(fixtures=len(document['rows']), samples=sum(len(r['samples']) for r in document['rows']), fullRecordFingerprints={f + ':' + m: v for (f, m), v in fingerprints.items()})
    result = dict(scope='VALIDATED_NAMED_BOUNDARY_MEMORY_NOT_PEAK_NOT_TIMING', trainingReady=False, implementations=outputs,
                  normalizedRecordsEqual=True, fullFilteredEqual=True, playedGames=0)
    args.output.write_text(json.dumps(result, indent=2) + '\n')
    print('Validated boundary memberships, cleanup, physical inputs, and unchanged full record sequences')


if __name__ == '__main__':
    main()
