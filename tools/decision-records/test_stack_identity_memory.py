import copy
import gzip
import importlib.util
import json
from pathlib import Path
import unittest

HERE = Path(__file__).with_name('input-context-benchmark')
SPEC = importlib.util.spec_from_file_location('stack_identity_memory', HERE / 'validate-stack-identity-memory.py')
memory = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(memory)
FIXTURE = json.loads(gzip.decompress((HERE / 'fixtures/stack-identity-memory-cases.json.gz').read_bytes()))
ACTUAL = FIXTURE['document']


def row(document, exit='RESOLVE'):
    return next(r for r in document['rows'] if r['depth'] == 1 and r['exit'] == exit)


class StackIdentityMemoryTests(unittest.TestCase):
    def test_actual_populated_lifetimes_and_physical_joins_validate(self):
        memory.validate_document(ACTUAL)
        for exit, pair in FIXTURE['records'].items():
            memory.validate_records(row(ACTUAL, exit), pair['full'], pair['filtered'])

    def test_late_observer_sample_cannot_claim_the_completion_interval(self):
        document = copy.deepcopy(ACTUAL)
        row(document)['states']['REMOVAL_ENTRY'] = FIXTURE['rejectedLateSample']
        with self.assertRaisesRegex(ValueError, 'REMOVAL_ENTRY'):
            memory.validate_document(document)

    def test_exit_and_retirement_do_not_hide_stale_identity_entries(self):
        for exit in ('RESOLVE', 'CLEAR', 'CLOSE_INFLIGHT'):
            document = copy.deepcopy(ACTUAL)
            row(document, exit)['states']['RETIRED']['stackActions'] = 1
            with self.subTest(exit=exit), self.assertRaises(ValueError):
                memory.validate_document(document)

    def test_closing_observation_does_not_claim_to_clear_the_engine_stack(self):
        document = copy.deepcopy(ACTUAL)
        row(document, 'CLOSE_INFLIGHT')['engineStackAfterClose'] = 0
        with self.assertRaisesRegex(ValueError, 'engine stack'):
            memory.validate_document(document)

    def test_sampler_rng_use_and_root_retention_are_rejected(self):
        for field in ('samplerRngCalls', 'samplerRetainedSlots'):
            document = copy.deepcopy(ACTUAL); row(document)[field] = 1
            with self.subTest(field=field), self.assertRaisesRegex(ValueError, 'sampler retained roots or used RNG'):
                memory.validate_document(document)

    def test_incomplete_or_missing_designated_roots_cannot_be_healthy(self):
        for fault in ('incomplete', 'missing'):
            document = copy.deepcopy(ACTUAL)
            graph = next(g for g in row(document)['samples'] if g['boundary'] == 'STACKED')
            if fault == 'incomplete':
                graph['complete'] = False; graph['unionBytes'] = graph['sharedBytes'] = None
                graph['issues'] = [{'reason': 'UNSUPPORTED_TYPE'}]
            else:
                row(document)['samples'].remove(graph)
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                memory.validate_document(document)

    def test_filtered_shared_fields_and_linked_stack_presence_are_checked(self):
        for fault in ('changed', 'missing'):
            pair = copy.deepcopy(FIXTURE['records']['RESOLVE'])
            stack = next(r for r in pair['filtered'] if r['type'] == 'STACK_ADDED')
            if fault == 'changed':
                stack['actionId'] = 'wrong'
            else:
                pair['filtered'].remove(stack)
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                memory.validate_records(row(ACTUAL), pair['full'], pair['filtered'])

    def test_execution_and_resolution_ids_must_join_the_actual_selection(self):
        for kind in ('AI_ACTION_EXECUTION', 'STACK_RESOLVED'):
            pair = copy.deepcopy(FIXTURE['records']['RESOLVE'])
            record = next(r for r in pair['full'] if r['type'] == kind)
            index = record['eventIndex']
            for stream in ('full', 'filtered'):
                target = next(r for r in pair[stream] if r['eventIndex'] == index)
                (target['execution'] if kind == 'AI_ACTION_EXECUTION' else target)['actionId'] = 'wrong'
            with self.subTest(kind=kind), self.assertRaisesRegex(ValueError, 'join'):
                memory.validate_records(row(ACTUAL), pair['full'], pair['filtered'])

    def test_bulk_clear_links_cannot_be_inferred_from_the_record_count(self):
        pair = copy.deepcopy(FIXTURE['records']['CLEAR'])
        for stream in ('full', 'filtered'):
            next(r for r in pair[stream] if r['type'] == 'STACK_CLEARED')['clearedActions'][0]['actionId'] = 'wrong'
        with self.assertRaisesRegex(ValueError, 'clear linkage'):
            memory.validate_records(row(ACTUAL, 'CLEAR'), pair['full'], pair['filtered'])

    def test_scope_matrix_and_event_positions_cannot_be_upgraded_or_reordered(self):
        for fault in ('scope', 'duplicate', 'boolean'):
            document = copy.deepcopy(ACTUAL)
            if fault == 'scope': document['scope'] = 'EXACT_TRANSIENT_PEAK'
            elif fault == 'duplicate': document['rows'][-1] = copy.deepcopy(document['rows'][0])
            else: document['transformedClasses'] = True
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                memory.validate_document(document)
        pair = copy.deepcopy(FIXTURE['records']['RESOLVE']); pair['full'][0]['eventIndex'] = 2
        with self.assertRaisesRegex(ValueError, 'event order'):
            memory.validate_records(row(ACTUAL), pair['full'], pair['filtered'])
