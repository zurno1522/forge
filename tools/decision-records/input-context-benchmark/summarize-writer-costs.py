"""Validate paired encoder replay/pipeline studies and report per-record/operation costs."""
import argparse
from collections import defaultdict
import hashlib
import importlib.util
import json
from pathlib import Path
from statistics import median

HERE = Path(__file__).resolve().parent


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def require(ok, message):
    if not ok:
        raise ValueError('writer comparison: ' + message)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def semantic(value):
    if isinstance(value, dict):
        return {k: semantic(v) for k, v in value.items() if k != 'elapsedNanos'}
    if isinstance(value, list):
        return [semantic(v) for v in value]
    return value


def distribution(values):
    return dict(median=median(values), minimum=min(values), maximum=max(values), rounds=values)


def replay(directory):
    meta = json.loads((directory / 'metadata.json').read_text())
    manifest = meta['corpusManifest']
    require(meta['scope'] == 'EXACT_RECORD_REPLAY_REAL_UTF8_WRITER', 'wrong replay scope')
    cases = {c['name']: c for c in manifest['cases']}
    require(len(cases) == len(manifest['cases']) and cases, 'duplicate/empty corpus cases')
    groups = defaultdict(list)
    for label in ('before', 'after'):
        data = json.loads((directory / label / 'results/measurements.json').read_text())
        require(data['scope'] == meta['scope'] and data['trainingReady'] is False
                and data['numericRepresentation'] == 'GSON_LEXICAL_NUMBER', 'wrong replay declarations')
        rows = data['rows']
        require(all(type(r['round']) is int for r in rows), 'invalid replay round type')
        keys = [(r['case'], r['round']) for r in rows]
        require(len(keys) == len(set(keys)) and set(keys) == {(c, i) for c in cases for i in range(-1, 6)}, 'incomplete replay rounds')
        for row in rows:
            case = row['case']
            raw = (directory / label / 'results' / (case + '.jsonl')).read_bytes()
            require(all(type(row[k]) is int and row[k] > 0 for k in
                        ('passes', 'warmupPasses', 'recordsPerPass', 'fileBytes')), 'invalid replay count type')
            require(row['passes'] == 3 and row['warmupPasses'] == 8 and row['recordsPerPass'] > 0, 'wrong replay work')
            require(len(raw) == row['fileBytes'] and sha(raw) == row['fileSha256'], 'replay output changed')
            size = len(raw) // row['passes']
            original = raw[:size]
            require(raw == original * row['passes'] and sha(original) == cases[case]['sha256'], 'replay differs from corpus bytes')
            require(len(original) == cases[case]['bytes'] and row['recordsPerPass'] == cases[case]['records'], 'corpus dimensions differ')
            require(len(original.splitlines()) == row['recordsPerPass'], 'replay record count differs')
            require(all(type(row[k]) is int and row[k] >= 0 for k in ('cpuNanos', 'allocatedBytes')), 'invalid replay metric')
            if row['round'] >= 0:
                groups[case, label].append(row)
    result = []
    for case in cases:
        costs = {}
        for label in ('before', 'after'):
            costs[label] = {metric: distribution([r[metric] / (r['recordsPerPass'] * r['passes'])
                                                  for r in groups[case, label]])
                            for metric in ('cpuNanos', 'allocatedBytes')}
        result.append(dict(case=case, exactBytesMatch=True, costsPerRecord=costs))
    return meta, result


def pipeline(before, after):
    validator = load('writer_pipeline_validator', HERE / 'summarize-pipeline-costs.py')
    reader = load('writer_pipeline_reader', HERE.parent / 'export.py')
    keys = {}
    groups = defaultdict(list)
    receipts = {}
    sequences = {}
    for variant, directory in (('before', before), ('after', after)):
        for label in ('control', 'profiled'):
            rows = json.loads((directory / label / 'measurements.json').read_text())
            keys[variant, label] = validator.validate_matrix(rows, label == 'profiled')
            for row in rows:
                validator.validate_file(row, reader._choices)
                key = (row['fixture'], row['mode'], row['round'])
                receipt = {k: row[k] for k in ('iterations', 'warmup', 'callbacks', 'choiceEvents', 'entryLocationRecords',
                                               'statuses', 'omissionReasons', 'sourceDelta', 'workConsumed', 'remainingWork',
                                               'sinkFailed', 'flushFailed', 'policySha256')}
                if key in receipts:
                    require(receipts[key] == receipt, 'callback/work/source/policy receipts differ')
                receipts[key] = receipt
                raw = Path(row['file']).read_bytes()[row['measuredFileOffset']:row['measuredEndOffset']]
                sequence = [semantic(json.loads(line)) for line in raw.splitlines()]
                if key in sequences:
                    require(sequences[key] == sequence, 'physical records/order differ beyond elapsedNanos')
                sequences[key] = sequence
                groups[row['fixture'], row['mode'], variant, label].append(row)
    require(all(v == next(iter(keys.values())) for v in keys.values()), 'pipeline matrices differ')
    result = []
    for fixture in sorted(validator.FIXTURES):
        for mode in sorted(validator.MODES):
            item = dict(fixture=fixture, mode=mode,
                        status='EXPECTED_FAILURE' if mode.endswith('FAILURE') else 'EXHAUSTED' if mode == 'EXHAUSTED' else 'HEALTHY',
                        costsPerOperation={})
            for variant in ('before', 'after'):
                costs = {}
                for label in ('control', 'profiled'):
                    rows = groups[fixture, mode, variant, label]
                    costs[label] = {metric: distribution([r[metric] / r['iterations'] for r in rows])
                                    for metric in ('cpuNanos', 'allocatedBytes', 'measuredFileBytes')}
                    if label == 'profiled':
                        costs[label]['inclusivePhases'] = {
                            phase: {metric: distribution([r['phases'][phase][metric] / r['iterations'] for r in rows])
                                    for metric in ('cpuNanos', 'allocatedBytes')}
                            for phase in validator.PHASES}
                item['costsPerOperation'][variant] = costs
            result.append(item)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path, help='Parent containing PREFIX-replay-{a,b} and PREFIX-pipeline-{before,after}-{a,b}')
    parser.add_argument('--prefix', default='opt004-final')
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    output = dict(scope='PAIRED_WRITER_REPLAY_AND_SYNTHETIC_PIPELINE', trainingReady=False, pairs=[])
    frozen = None
    replay_frozen = None
    for repeat in ('a', 'b'):
        meta, replay_costs = replay(args.root / (args.prefix + '-replay-' + repeat))
        replay_basis = (meta['reference'], meta['writers'], meta['corpusManifestSha256'], meta['sources'], meta['javaVersion'])
        if replay_frozen is not None:
            require(replay_frozen == replay_basis, 'replay writers/corpus/probe/JDK changed across pairs')
        replay_frozen = replay_basis
        directories = {label: args.root / (args.prefix + '-pipeline-' + label + '-' + repeat) for label in ('before', 'after')}
        for label, directory in directories.items():
            pipeline_meta = json.loads((directory / 'metadata.json').read_text())
            require(pipeline_meta['smoke'] is False, 'smoke cannot be a cost cohort')
            require(all(pipeline_meta['effectiveWriter'][k] == meta['writers'][label][k] for k in ('sourceSha256', 'classSha256')), 'effective replay/pipeline writer differs')
            common = (pipeline_meta['sources'], pipeline_meta['productionClassSha256'],
                      pipeline_meta.get('effectiveEvent'), pipeline_meta['javaVersion'])
            if frozen is not None:
                require(frozen == common, 'producer/probe/JDK changed across pairs')
            frozen = common
        output['pairs'].append(dict(repeat=repeat, replay=replay_costs,
                                    pipeline=pipeline(directories['before'], directories['after'])))
    args.output.write_text(json.dumps(output, indent=2) + '\n')
    print('Validated exact replay bytes, real pipeline files, full record order and unchanged callback/work/source receipts')


if __name__ == '__main__':
    main()
