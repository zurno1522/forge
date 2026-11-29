import copy
import gzip
import importlib.util
import json
from pathlib import Path
import unittest

HERE = Path(__file__).with_name('input-context-benchmark')
SPEC = importlib.util.spec_from_file_location('freeze_reuse', HERE / 'summarize-freeze-reuse.py')
freeze = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(freeze)
ACTUAL = json.loads(gzip.decompress((HERE / 'fixtures/freeze-reuse-cohort.json.gz').read_bytes()))


class FreezeReuseCostTests(unittest.TestCase):
    def test_actual_first_repeated_and_unknown_number_strata_stay_separate(self):
        groups = freeze.detached(ACTUAL)
        self.assertEqual(len(groups), 12)
        self.assertEqual({g['kind'] for g in groups}, {'FIRST', 'REPEATED'})
        self.assertEqual(sum(g['unknownNumbers'] for g in groups), 6)
        self.assertTrue(all(len(g['costsPerFreeze']['before']['allocatedBytes']['rounds']) == 5 for g in groups))

    def test_consistently_changed_published_values_still_fail_the_control(self):
        docs = copy.deepcopy(ACTUAL)
        for row in docs['after']['rows']:
            row['valueSha256'] = '0' * 64
        with self.assertRaisesRegex(ValueError, 'published freeze values differ'):
            freeze.detached(docs)

    def test_a_duplicate_round_cannot_replace_the_missing_one(self):
        docs = copy.deepcopy(ACTUAL)
        docs['after']['rows'][-1] = copy.deepcopy(docs['after']['rows'][0])
        with self.assertRaisesRegex(ValueError, 'incomplete/duplicate freeze matrix'):
            freeze.detached(docs)

    def test_counter_and_stratum_types_are_strict(self):
        for field, value in (('round', True), ('cards', True), ('unknownNumbers', 0), ('cpuNanos', True), ('allocatedBytes', -1)):
            docs = copy.deepcopy(ACTUAL)
            docs['after']['rows'][0][field] = value
            with self.subTest(field=field), self.assertRaisesRegex(ValueError, 'invalid freeze'):
                freeze.detached(docs)

    def test_changed_operation_counts_cannot_be_compared_as_the_same_work(self):
        docs = copy.deepcopy(ACTUAL)
        docs['after']['rows'][0]['iterations'] = 600
        with self.assertRaisesRegex(ValueError, 'freeze work differs'):
            freeze.detached(docs)

    def test_missing_baseline_and_misleading_scope_are_rejected(self):
        docs = copy.deepcopy(ACTUAL)
        docs.pop('before')
        with self.assertRaisesRegex(ValueError, 'incomplete freeze implementations'):
            freeze.detached(docs)
        docs = copy.deepcopy(ACTUAL)
        docs['after']['scope'] = 'NATIVE_GAMES'
        with self.assertRaisesRegex(ValueError, 'unknown freeze scope'):
            freeze.detached(docs)
