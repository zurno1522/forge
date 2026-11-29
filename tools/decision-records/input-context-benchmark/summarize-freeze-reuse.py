"""Validate source-pinned first/repeated freeze costs and real pipeline compatibility."""
import argparse
from collections import defaultdict
import importlib.util
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location('freeze_pipeline_comparison', HERE / 'summarize-writer-costs.py')
shared = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(shared)
require = shared.require


def detached(documents):
    groups = defaultdict(list)
    fingerprints = {}
    expected = {(n, unknown, kind, i) for n in (8, 64, 256) for unknown in (False, True)
                for kind in ('FIRST', 'REPEATED') for i in range(-1, 5)}
    require(set(documents) == {'before', 'after'}, 'incomplete freeze implementations')
    for label, document in documents.items():
        require(document['scope'] == 'SYNTHETIC_DETACHED_FREEZE_NOT_GAMES' and document['trainingReady'] is False, 'unknown freeze scope')
        keys = []
        for row in document['rows']:
            require(type(row['cards']) is int and type(row['round']) is int and type(row['unknownNumbers']) is bool, 'invalid freeze stratum types')
            key = (row['cards'], row['unknownNumbers'], row['kind'], row['round'])
            keys.append(key)
            require(key in expected, 'unknown freeze stratum')
            for field in ('iterations', 'warmup', 'cpuNanos', 'allocatedBytes'):
                require(type(row[field]) is int and row[field] >= 0, 'invalid freeze metric/count')
            require(row['iterations'] == 300 and row['warmup'] == 100, 'freeze work differs')
            stratum = key[:3]
            fingerprint = row['valueSha256']
            require(isinstance(fingerprint, str) and len(fingerprint) == 64
                    and all(c in '0123456789abcdef' for c in fingerprint), 'invalid value hash')
            if stratum in fingerprints:
                require(fingerprints[stratum] == fingerprint, 'published freeze values differ')
            fingerprints[stratum] = fingerprint
            if row['round'] >= 0:
                groups[stratum, label].append(row)
        require(len(keys) == len(set(keys)) and set(keys) == expected, 'incomplete/duplicate freeze matrix')
    output = []
    for cards in (8, 64, 256):
        for unknown in (False, True):
            for kind in ('FIRST', 'REPEATED'):
                costs = {label: {metric: shared.distribution([r[metric] / r['iterations']
                                                            for r in groups[(cards, unknown, kind), label]])
                                 for metric in ('cpuNanos', 'allocatedBytes')}
                         for label in ('before', 'after')}
                output.append(dict(cards=cards, unknownNumbers=unknown, kind=kind, costsPerFreeze=costs))
    return output


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    result = dict(scope='PAIRED_DETACHED_FREEZE_AND_REAL_PIPELINE', trainingReady=False, pairs=[])
    frozen = None
    pipeline_basis = None
    for pair in 'ab':
        root = args.root / ('opt002-freeze-' + pair)
        meta = json.loads((root / 'metadata.json').read_text())
        basis = (meta['sources'], meta['implementations'], meta['javaVersion'], meta['reference'])
        if frozen is not None:
            require(frozen == basis, 'freeze source/classes/JDK changed between orders')
        frozen = basis
        documents = {label: json.loads((root / label / 'measurements.json').read_text()) for label in ('before', 'after')}
        directories = {label: args.root / ('opt002-pipeline-' + label + '-' + pair) for label in ('before', 'after')}
        for label, directory in directories.items():
            receipt = json.loads((directory / 'metadata.json').read_text())
            require(not receipt['smoke'], 'smoke cannot establish freeze costs')
            require(all(receipt['effectiveEvent'][k] == meta['implementations'][label][k]
                        for k in ('sourceSha256', 'classes')), 'effective event differs between detached/pipeline runs')
            common = (receipt['sources'], receipt['productionClassSha256'], receipt['effectiveWriter'], receipt['javaVersion'])
            if pipeline_basis is not None:
                require(pipeline_basis == common, 'pipeline writer/producers/probes/JDK changed')
            pipeline_basis = common
        result['pairs'].append(dict(repeat=pair, detached=detached(documents),
                                    pipeline=shared.pipeline(directories['before'], directories['after'])))
    args.output.write_text(json.dumps(result, indent=2) + '\n')
    print('Validated detached freeze values and complete real-pipeline inputs/order/work/source receipts')


if __name__ == '__main__':
    main()
