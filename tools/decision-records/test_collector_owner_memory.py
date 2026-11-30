import copy
import gzip
import importlib.util
import json
from pathlib import Path
import unittest

HERE = Path(__file__).with_name('input-context-benchmark')
SPEC = importlib.util.spec_from_file_location('collector_owner_memory', HERE / 'validate-collector-owner-memory.py')
memory = importlib.util.module_from_spec(SPEC); SPEC.loader.exec_module(memory)
ACTUAL = json.loads(gzip.decompress((HERE / 'fixtures/collector-owner-memory-cases.json.gz').read_bytes()))


def row(document, mode='NORMAL'):
    return next(r for r in document['rows'] if r['players'] == 4 and r['mode'] == mode)


def graph(document, mode='NORMAL', boundary='OWNERS_ACTIVE'):
    return next(g for g in row(document, mode)['samples'] if g['boundary'] == boundary)


class CollectorOwnerMemoryTests(unittest.TestCase):
    def test_actual_existing_owner_fields_and_failure_scopes_validate(self):
        memory.validate_document(ACTUAL)
        self.assertEqual(row(ACTUAL)['states']['OWNERS_RETIRED']['closedSources'], 4)

    def test_incomplete_owner_graph_cannot_be_a_smaller_healthy_measurement(self):
        document = copy.deepcopy(ACTUAL); sample = graph(document)
        sample['complete'] = False; sample['unionBytes'] = sample['sharedBytes'] = None
        sample['issues'] = [{'reason': 'OWNER_SCHEMA_MISMATCH'}]
        with self.assertRaisesRegex(ValueError, 'required owner graph incomplete'): memory.validate_document(document)

    def test_missing_classified_field_is_rejected_even_when_byte_totals_reconcile(self):
        document = copy.deepcopy(ACTUAL)
        del graph(document)['roots']['collector']['ownerFieldPolicies'][memory.COLLECTOR]['closed']
        with self.assertRaisesRegex(ValueError, 'unclassified owner field'): memory.validate_document(document)

    def test_controller_aliases_cannot_be_reported_as_exclusive_counter_storage(self):
        document = copy.deepcopy(ACTUAL); sample = graph(document)
        # Preserve aggregate byte arithmetic by swapping equal exclusive counts.
        roots = sample['roots']; amount = roots['collector']['exclusiveWithinDeclaredSetBytes']
        roots['controllerLedger.0']['exclusiveWithinDeclaredSetBytes'] = amount
        roots['collector']['exclusiveWithinDeclaredSetBytes'] = 0
        with self.assertRaisesRegex(ValueError, 'counter sharing lost'): memory.validate_document(document)

    def test_borrowed_and_opaque_edges_must_be_explicit(self):
        for field, kind in [('writer', 'WRITER_FENCE'), ('observation', 'SUBSCRIPTION_FENCE'), ('participantIds', 'BORROWED_INDEX')]:
            document = copy.deepcopy(ACTUAL)
            del graph(document)['roots']['collector']['fieldEdges'][memory.COLLECTOR + '.' + field + ':' + kind]
            with self.subTest(field=field), self.assertRaisesRegex(ValueError, 'named fence/borrowed edge'): memory.validate_document(document)

    def test_failed_capture_has_a_diagnostic_fence_and_original_callback_runs(self):
        document = copy.deepcopy(ACTUAL)
        del graph(document, 'CAPTURE_FAILED')['roots']['collector']['fieldEdges'][memory.COLLECTOR + '.failure:DIAGNOSTIC_FENCE']
        with self.assertRaisesRegex(ValueError, 'diagnostic traversal'): memory.validate_document(document)
        document = copy.deepcopy(ACTUAL); row(document, 'CAPTURE_FAILED')['callbacks'] = 0
        with self.assertRaisesRegex(ValueError, 'callbacks changed'): memory.validate_document(document)

    def test_raw_closed_ledger_state_must_agree_with_closure_receipts(self):
        document = copy.deepcopy(ACTUAL)
        graph(document, boundary='OWNERS_RETIRED')['roots']['collector']['ownerPrimitiveStates'][memory.LEDGER][0]['closed'] = False
        with self.assertRaisesRegex(ValueError, 'raw owner closure'): memory.validate_document(document)

    def test_disabled_or_copied_sampling_cannot_create_input_state(self):
        for mode in ('DISABLED', 'COPY'):
            document = copy.deepcopy(ACTUAL); row(document, mode)['states']['OWNERS_ACTIVE']['inputStates'] = 1
            with self.subTest(mode=mode), self.assertRaisesRegex(ValueError, 'lazy state'): memory.validate_document(document)

    def test_callback_failure_is_distinct_from_observation_failure(self):
        document = copy.deepcopy(ACTUAL); row(document, 'CALLBACK_FAILED')['closeFailed'] = True
        with self.assertRaisesRegex(ValueError, 'failure classification'): memory.validate_document(document)

    def test_sampler_root_rng_and_scope_checks_cannot_be_silently_dropped(self):
        for fault in ('rng', 'roots', 'scope'):
            document = copy.deepcopy(ACTUAL)
            if fault == 'rng': row(document)['samplerRngCalls'] = 1
            elif fault == 'roots': row(document)['samplerRetainedSlots'] = 1
            else: document['scope'] = 'EXCLUSIVE_OBSERVATION_HEAP'
            with self.subTest(fault=fault), self.assertRaises(ValueError): memory.validate_document(document)
