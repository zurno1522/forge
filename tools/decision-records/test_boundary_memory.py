import copy
import gzip
import importlib.util
import json
from pathlib import Path
import unittest

HERE = Path(__file__).with_name('input-context-benchmark')
SPEC = importlib.util.spec_from_file_location('boundary_memory', HERE / 'validate-boundary-memory.py')
memory = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(memory)
ACTUAL = json.loads(gzip.decompress((HERE / 'fixtures/boundary-memory-cases.json.gz').read_bytes()))


def row(document, mode='NORMAL'):
    return next(r for r in document['rows'] if r['fixture'] == 'MULTIPLAYER' and r['mode'] == mode)


class BoundaryMemoryTests(unittest.TestCase):
    def test_actual_cases_keep_all_failure_disabled_copy_and_healthy_scopes(self):
        memory.validate_document(ACTUAL)
        self.assertEqual(len(ACTUAL['rows']), 21)
        self.assertEqual(row(ACTUAL)['activeIndexes']['unstartedActions'], 1)
        self.assertEqual(row(ACTUAL)['lifecycle']['active']['proofs'], 32)
        self.assertEqual(row(ACTUAL)['lifecycle']['retired']['proofs'], 0)

    def test_union_shared_and_multiplicity_are_independent_reconciled_totals(self):
        sample = next(g for g in row(ACTUAL)['samples'] if g['boundary'] == 'BEFORE_WRITE')
        for fault in ('unionBytes', 'sharedBytes'):
            graph = copy.deepcopy(sample)
            graph[fault] += 1
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                memory.validate_graph(graph)
        graph = copy.deepcopy(sample)
        first = next(iter(graph['bytesByRootMultiplicity']))
        graph['bytesByRootMultiplicity'][first] += 1
        with self.assertRaises(ValueError):
            memory.validate_graph(graph)

    def test_per_root_exclusive_and_reachable_bytes_cannot_hide_double_counting(self):
        sample = next(g for g in row(ACTUAL)['samples'] if g['boundary'] == 'BEFORE_WRITE')
        for fault in ('reachableBytes', 'exclusiveWithinDeclaredSetBytes'):
            graph = copy.deepcopy(sample)
            graph['roots']['record'][fault] += 1
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                memory.validate_graph(graph)

    def test_incomplete_graph_cannot_claim_exact_or_healthy_smaller_results(self):
        document = copy.deepcopy(ACTUAL)
        graph = row(document)['samples'][0]
        graph['complete'] = False
        with self.assertRaises(ValueError):
            memory.validate_graph(graph)
        graph['unionBytes'] = graph['sharedBytes'] = None
        graph['issues'] = [{'reason': 'INACCESSIBLE_FIELD'}]
        with self.assertRaisesRegex(ValueError, 'required fixture footprint incomplete'):
            memory.validate_document(document)

    def test_root_retirement_is_separate_from_buffer_capacity_and_content(self):
        for fault in ('index', 'tracker', 'facts', 'sampler'):
            document = copy.deepcopy(ACTUAL)
            item = row(document)
            if fault == 'index':
                item['retiredIndexes']['unstartedActions'] = 1
            elif fault == 'tracker':
                item['lifecycle']['retired']['attempts'] = 1
            elif fault == 'facts':
                item['lifecycle']['retired']['facts'] = 1
            else:
                item['samplerRetainedSlots'] = 1
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                memory.validate_document(document)

    def test_copy_or_disabled_sampling_must_not_create_a_state(self):
        for mode in ('COPY', 'DISABLED'):
            document = copy.deepcopy(ACTUAL)
            row(document, mode)['lifecycle']['before']['statePresent'] = True
            with self.subTest(mode=mode), self.assertRaises(ValueError):
                memory.validate_document(document)

    def test_callback_errors_are_not_observation_failures_or_missing_callbacks(self):
        for fault in ('callback', 'close', 'count'):
            document = copy.deepcopy(ACTUAL)
            item = row(document, 'CALLBACK_FAILED')
            if fault == 'callback':
                item['callbackThrew'] = False
            elif fault == 'close':
                item['closeFailed'] = True
            else:
                item['callbacks'] = 2
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                memory.validate_document(document)

    def test_buffer_occupancy_cannot_exceed_capacity_or_survive_close(self):
        document = copy.deepcopy(ACTUAL)
        graph = next(g for g in row(document)['samples'] if g['boundary'] == 'WRITERS_CLOSED')
        graph['bufferOccupancy']['full']['charCapacity'] = 8192
        with self.assertRaisesRegex(ValueError, 'closed writer retains selected buffers'):
            memory.validate_document(document)
        graph = next(g for g in row(document)['samples'] if 'bufferOccupancy' in g)
        graph['bufferOccupancy']['full']['charactersBuffered'] = graph['bufferOccupancy']['full']['charCapacity'] + 1
        with self.assertRaisesRegex(ValueError, 'occupancy exceeds capacity'):
            memory.validate_graph(graph)

    def test_bad_scope_duplicate_cases_and_metric_types_are_rejected(self):
        for fault in ('scope', 'duplicate', 'readiness', 'type'):
            document = copy.deepcopy(ACTUAL)
            if fault == 'scope':
                document['scope'] = 'EXACT_TRANSIENT_HEAP_PEAK'
            elif fault == 'duplicate':
                document['rows'][-1] = copy.deepcopy(document['rows'][0])
            elif fault == 'readiness':
                document['trainingReady'] = True
            else:
                row(document)['samples'][0]['unionBytes'] = True
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                memory.validate_document(document)
