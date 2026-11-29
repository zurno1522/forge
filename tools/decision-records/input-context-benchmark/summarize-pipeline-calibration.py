"""Validate balanced matched pipeline CPU diagnostics; never emit learning examples."""
import argparse
from collections import defaultdict
from functools import lru_cache
import gzip
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import tempfile

HERE = Path(__file__).resolve().parent


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


pipeline = load('calibration_pipeline_validator', HERE / 'summarize-pipeline-costs.py')
writer = load('calibration_record_comparison', HERE / 'summarize-writer-costs.py')
STRATA = [(f, m) for f in ('SMALL', 'MULTIPLAYER', 'CAPPED') for m in ('NUMBER', 'MAX_X', 'DAMAGE')]
LABELS = {'PRE_REUSE', 'RECOMPILED', 'INSTALLED'}
RUN_ORDER = ['a-PRE_REUSE', 'a-RECOMPILED', 'a-INSTALLED', 'b-INSTALLED', 'b-RECOMPILED', 'b-PRE_REUSE']


def require(ok, reason):
    if not ok:
        raise ValueError('pipeline calibration: ' + reason)


def natural(value):
    return type(value) is int and value >= 0


def validate_metadata(metadata, *, smoke=False, complete=True):
    require(metadata['scope'] == 'MATCHED_WITHIN_HOST_PIPELINE_CPU_DIAGNOSTIC'
            and metadata['trainingReady'] is False and metadata['smoke'] is smoke, 'incorrect study declaration')
    order = ['smoke-RECOMPILED'] if smoke else RUN_ORDER
    require(metadata['runOrder'] == order, 'incorrect JVM implementation order')
    require(list(metadata['commands']) == order[:len(metadata['commands'])], 'missing/misordered JVM commands')
    done = metadata['completedRuns']
    require(done == order[:len(done)] and len(done) <= len(metadata['commands'])
            and set(metadata['artifacts']) == set(done), 'incomplete/repeated completion receipts')
    if complete:
        require(done == order and len(metadata['commands']) == len(order), 'unfinished study')
    implementations = metadata['implementations']
    require(set(implementations) == LABELS, 'missing implementation provenance')
    current = implementations['INSTALLED']
    rebuilt = implementations['RECOMPILED']
    require(current['sourceSha256'] == rebuilt['sourceSha256']
            == metadata['sources']['forge-ai/src/main/java/forge/ai/AiDecisionEvent.java'], 'unchanged control source differs')
    require(set(current['classes']) == set(rebuilt['classes']) == set(metadata['executableDisassembly']), 'control class family differs')
    for hashes in metadata['executableDisassembly'].values():
        require(hashes['INSTALLED']['normalizedSha256'] == hashes['RECOMPILED']['normalizedSha256'], 'unchanged executable disassembly differs')
    require(metadata['effectiveWriter']['sourceSha256']
            == metadata['sources']['forge-gui-desktop/src/main/java/forge/view/SimulationTraceWriter.java'], 'writer source differs')
    for key, command in metadata['commands'].items():
        require('forge.ai.PipelineCalibrationProbe' in command and '-Dforge.context.profile=false' in command, 'incorrect probe/profile command')
        pair, label = key.split('-', 1)
        require(command[-2:] == [str(pair == 'b').lower(), str(smoke).lower()], 'command order/smoke differs')
        entries = command[command.index('-cp') + 1].split(os.pathsep)
        suffix = '/writer-classes' if label == 'INSTALLED' else '/' + label + '/classes'
        require(entries[0].endswith(suffix), 'incorrect effective implementation classpath')


@lru_cache(maxsize=32)
def floor_checksum(seed):
    value = seed
    for i in range(100000):
        value = ((value ^ i) * 0x9e3779b97f4a7c15) & ((1 << 64) - 1)
    return value - (1 << 64) if value >= 1 << 63 else value


def validate_document(document, smoke=False):
    require(document['scope'] == 'V29_MATCHED_PIPELINE_CPU_CALIBRATION' and document['trainingReady'] is False, 'unknown scope/readiness')
    require(document['smoke'] is smoke and type(document['reverseStrata']) is bool, 'incorrect smoke/order declaration')
    pre, measured = (1, 1) if smoke else (3, 9)
    require(type(document['preconditioningSweeps']) is int and document['preconditioningSweeps'] == pre
            and type(document['measuredSweeps']) is int and document['measuredSweeps'] == measured, 'incomplete sweep declaration')
    strata = list(reversed(STRATA)) if document['reverseStrata'] else STRATA
    expected = [(s, position, *strata[(s + position) % 9]) for s in range(-pre, measured) for position in range(9)]
    actual = []
    previous_uptime = 0
    for row in document['rows']:
        require(type(row['round']) is int and natural(row['position']), 'invalid sweep/position type')
        actual.append((row['round'], row['position'], row['fixture'], row['mode']))
        require(row['calibrationStage'] == ('PRECONDITIONING' if row['round'] < 0 else 'MEASURED'), 'preconditioning disguised as measured work')
        require(row['iterations'] == 8 and row['warmup'] == 4, 'changed callback work')
        require(type(row['transformedClasses']) is int and row['transformedClasses'] == 0, 'unexpected transformed classes')
        before, after = row['jvmUptimeMillisBeforeTrial'], row['jvmUptimeMillisAfterTrial']
        require(natural(before) and natural(after) and previous_uptime <= before <= after, 'invalid JVM uptime ordering')
        previous_uptime = after
        require(row['compilationMillisWholeTrial'] is None or natural(row['compilationMillisWholeTrial']), 'invalid compilation indicator')
        checked = dict(row, round=0) if row['round'] < 0 else row
        pipeline.validate_row(checked, False)
        require(row['statuses'].get('UNAVAILABLE', 0) == 0 and row['mode'] in ('NUMBER', 'MAX_X', 'DAMAGE'), 'unhealthy calibration window')
    require(actual == expected, 'incomplete/repeated/misordered rotation matrix')
    expected_floors = [(s, p) for s in range(-pre, measured) for p in ('BEFORE', 'AFTER')]
    require([(f['sweep'], f['position']) for f in document['floors']] == expected_floors, 'incomplete floor matrix')
    for floor in document['floors']:
        require(type(floor['sweep']) is int and type(floor['iterations']) is int and floor['iterations'] == 100000, 'invalid floor work')
        seed = 0x1234 + floor['sweep'] * 2 + (floor['position'] == 'AFTER')
        require(type(floor['seed']) is int and floor['seed'] == seed and type(floor['checksum']) is int
                and floor['checksum'] == floor_checksum(seed), 'changed arithmetic floor result')
        require(all(natural(floor[k]) for k in ('cpuNanos', 'wallNanos', 'allocatedBytes')), 'invalid floor metric')


def validate_files(document):
    reader = load('calibration_ordinary_reader', HERE.parent / 'export.py')
    for row in document['rows']:
        physical(row, reader._choices)


def physical(row, choices):
    path = Path(row['file'])
    if path.exists():
        data = path.read_bytes()
        pipeline.validate_file(row, choices)
    else:
        data = gzip.decompress(Path(str(path) + '.gz').read_bytes())
        with tempfile.TemporaryDirectory(prefix='calibration-file-') as directory:
            temporary = Path(directory) / path.name
            temporary.write_bytes(data)
            pipeline.validate_file(dict(row, file=str(temporary)), choices)
    return data


def comparison(documents, include_files=True):
    require(set(documents) == LABELS, 'missing/unknown implementation control')
    receipts, sequences, groups = {}, {}, defaultdict(list)
    reader = load('calibration_comparison_reader', HERE.parent / 'export.py') if include_files else None
    reverse = None
    for label, document in documents.items():
        validate_document(document)
        if reverse is not None:
            require(reverse is document['reverseStrata'], 'mixed stratum order within repeat')
        reverse = document['reverseStrata']
        for row in document['rows']:
            key = (row['round'], row['fixture'], row['mode'])
            receipt = {k: row[k] for k in ('callbacks', 'choiceEvents', 'entryLocationRecords', 'statuses', 'omissionReasons',
                                          'sourceDelta', 'workConsumed', 'remainingWork', 'policySha256', 'sinkFailed', 'flushFailed')}
            if key in receipts:
                require(receipts[key] == receipt, 'changed callback/features/work/source receipt')
            receipts[key] = receipt
            if include_files:
                data = physical(row, reader._choices)
                raw = data[row['measuredFileOffset']:row['measuredEndOffset']]
                sequence = [writer.semantic(json.loads(line)) for line in raw.splitlines()]
                fingerprint = hashlib.sha256(json.dumps(sequence, sort_keys=True, separators=(',', ':')).encode()).hexdigest()
                if key in sequences:
                    require(sequences[key] == fingerprint, 'changed full input/record sequence')
                sequences[key] = fingerprint
            if row['round'] >= 0:
                groups[label, row['fixture'], row['mode']].append(row)
    summary = []
    for fixture, mode in STRATA:
        costs = {}
        for label in sorted(LABELS):
            rows = groups[label, fixture, mode]
            costs[label] = {k: writer.distribution([r[k] / r['iterations'] for r in rows])
                            for k in ('cpuNanos', 'wallNanos', 'allocatedBytes', 'measuredFileBytes')}
            costs[label]['compilationMillisWholeTrial'] = [r['compilationMillisWholeTrial'] for r in rows]
            costs[label]['gcCollectionsAfterWarmupThroughCleanup'] = [r['gcCollectionsAfterWarmupThroughCleanup'] for r in rows]
        summary.append(dict(fixture=fixture, mode=mode, costsPerOperation=costs))
    return dict(scope='MATCHED_WITHIN_HOST_PIPELINE_CPU_DIAGNOSTIC', trainingReady=False, reverseStrata=reverse, groups=summary,
                floors={label: document['floors'] for label, document in documents.items()})


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory', type=Path)
    parser.add_argument('--label', choices=sorted(LABELS))
    parser.add_argument('--smoke', action='store_true')
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    metadata = json.loads((args.directory.parent / 'metadata.json').read_text())
    validate_metadata(metadata, smoke=args.smoke, complete=not bool(args.label))
    if args.label:
        document = json.loads((args.directory / args.label / 'calibration.json').read_text())
        validate_document(document, args.smoke)
        validate_files(document)
        result = dict(scope='SINGLE_CALIBRATION_RUN_VALIDATION', label=args.label, smoke=args.smoke, rows=len(document['rows']), trainingReady=False)
    else:
        require(not args.smoke, 'smoke cannot establish a matched cohort')
        documents = {label: json.loads((args.directory / label / 'calibration.json').read_text()) for label in LABELS}
        for label in LABELS:
            key = args.directory.name + '-' + label
            digest = hashlib.sha256((args.directory / label / 'calibration.json').read_bytes()).hexdigest()
            require(digest == metadata['artifacts'][key]['calibrationSha256'], 'changed completed measurement artifact')
        result = comparison(documents)
    args.output.write_text(json.dumps(result, indent=2) + '\n')
    print('Validated declared calibration scope, order, work and physical files')


if __name__ == '__main__':
    main()
