import copy
import gzip
import importlib.util
import json
from pathlib import Path
import unittest

HERE = Path(__file__).with_name('input-context-benchmark')
SPEC = importlib.util.spec_from_file_location('parent_lifetime_memory', HERE / 'validate-parent-lifetime-memory.py')
memory = importlib.util.module_from_spec(SPEC); SPEC.loader.exec_module(memory)
FIXTURE = json.loads(gzip.decompress((HERE / 'fixtures/parent-lifetime-memory-cases.json.gz').read_bytes()))
ACTUAL = FIXTURE['document']


def row(document, mode='TARGET_RESOLVE'):
    return next(r for r in document['rows'] if r['mode'] == mode)


def graph(document, boundary, mode='TARGET_RESOLVE'):
    return next(g for g in row(document, mode)['samples'] if g['boundary'] == boundary)


class ParentLifetimeMemoryTests(unittest.TestCase):
    def test_actual_populated_parent_and_physical_join_cases_validate(self):
        memory.validate_document(ACTUAL)
        for mode, pair in FIXTURE['records'].items(): memory.validate_records(row(ACTUAL, mode), pair['full'], pair['filtered'])

    def test_temporary_before_plan_must_be_released_on_return_error_and_close(self):
        for mode in ('TARGET_RESOLVE', 'SEARCH_ERROR', 'CLOSE_IN_SEARCH'):
            document = copy.deepcopy(ACTUAL); row(document, mode)['states']['SEARCH_RETURNED']['liveBeforePlans'] = 1
            with self.subTest(mode=mode), self.assertRaisesRegex(ValueError, 'before-plan lifetime'): memory.validate_document(document)

    def test_raw_graph_cannot_hide_a_retained_before_plan(self):
        document = copy.deepcopy(ACTUAL)
        graph(document, 'SEARCH_RETURNED')['roots']['recorder']['ownerInstanceCounts'][memory.PLAN] = 1
        with self.assertRaisesRegex(ValueError, 'raw before-plan'): memory.validate_document(document)

    def test_compiler_outer_parent_reference_must_be_classified(self):
        document = copy.deepcopy(ACTUAL)
        del graph(document, 'SEARCH_CALLBACK')['roots']['recorder']['ownerFieldPolicies'][memory.PARENT + '$TargetChoice']['this$0']
        with self.assertRaisesRegex(ValueError, 'outer-parent cycle'): memory.validate_document(document)

    def test_borrowed_state_identity_permission_requires_actual_provenance(self):
        document = copy.deepcopy(ACTUAL); graph(document, 'SEARCH_CALLBACK')['roots']['recorder']['borrowedIdentityKeyMarkers'] = 0
        with self.assertRaisesRegex(ValueError, 'provenance origins/borrowed identities'): memory.validate_document(document)

    def test_registered_pending_attempt_is_not_already_started_execution(self):
        document = copy.deepcopy(ACTUAL)
        graph(document, 'PREPARED')['roots']['tracker.0']['ownerPrimitiveStates'][memory.ATTEMPT][0]['started'] = True
        with self.assertRaisesRegex(ValueError, 'raw pending/active attempt'): memory.validate_document(document)

    def test_real_active_attempt_must_retain_selected_provenance(self):
        document = copy.deepcopy(ACTUAL)
        graph(document, 'ACTIVE_ATTEMPT')['roots']['tracker.0']['ownerInstanceCounts'][memory.ORIGIN] = 0
        with self.assertRaisesRegex(ValueError, 'active provenance'): memory.validate_document(document)

    def test_overlapping_parents_require_two_live_raw_owners(self):
        document = copy.deepcopy(ACTUAL)
        graph(document, 'OVERLAPPING_TARGET_CALLBACK', 'OVERLAPPING_PARENTS')['roots']['otherRecorder']['ownerPrimitiveStates'][memory.PARENT][0]['closed'] = True
        with self.assertRaisesRegex(ValueError, 'second raw parent'): memory.validate_document(document)

    def test_counter_pending_identity_cannot_be_dropped_at_stack_removal(self):
        document = copy.deepcopy(ACTUAL); row(document, 'TARGET_COUNTER')['states']['COUNTER_PENDING']['indexes']['stackActions'] = 0
        with self.assertRaisesRegex(ValueError, 'counter/stack/pending'): memory.validate_document(document)

    def test_counter_output_ids_must_join_the_previously_selected_stack_entry(self):
        pair = copy.deepcopy(FIXTURE['records']['TARGET_COUNTER'])
        for stream in ('full', 'filtered'): next(r for r in pair[stream] if r['type'] == 'STACK_COUNTERED')['actionId'] = 'wrong'
        with self.assertRaisesRegex(ValueError, 'does not join stack'): memory.validate_records(row(ACTUAL, 'TARGET_COUNTER'), pair['full'], pair['filtered'])

    def test_direct_mana_success_cannot_be_relabeled_as_stacked(self):
        pair = copy.deepcopy(FIXTURE['records']['DIRECT_MANA'])
        for stream in ('full', 'filtered'):
            next(r for r in pair[stream] if r['type'] == 'AI_ACTION_EXECUTION' and r['execution']['status'] == 'SUCCEEDED')['execution']['reason'] = 'STACKED'
        with self.assertRaisesRegex(ValueError, 'immediate/stack execution reason'): memory.validate_records(row(ACTUAL, 'DIRECT_MANA'), pair['full'], pair['filtered'])

    def test_callback_close_remains_censored_in_both_streams(self):
        pair = copy.deepcopy(FIXTURE['records']['CLOSE_IN_SEARCH'])
        for stream in ('full', 'filtered'): pair[stream][-1]['status'] = 'NORMAL'
        with self.assertRaisesRegex(ValueError, 'finalization/censoring'): memory.validate_records(row(ACTUAL, 'CLOSE_IN_SEARCH'), pair['full'], pair['filtered'])

    def test_original_search_exception_cannot_be_exported_as_success(self):
        pair = copy.deepcopy(FIXTURE['records']['SEARCH_ERROR'])
        for stream in ('full', 'filtered'): next(r for r in pair[stream] if r['type'] == 'AI_DECISION')['decision']['status'] = 'COMPLETED'
        with self.assertRaisesRegex(ValueError, 'search error hidden'): memory.validate_records(row(ACTUAL, 'SEARCH_ERROR'), pair['full'], pair['filtered'])

    def test_off_paths_and_sampler_cleanup_cannot_gain_state_or_use_rng(self):
        for mode in ('DISABLED', 'COPY'):
            document = copy.deepcopy(ACTUAL); row(document, mode)['states']['RETIRED']['inputStates'] = 1
            with self.subTest(mode=mode), self.assertRaisesRegex(ValueError, 'lazy input state'): memory.validate_document(document)
        for field in ('samplerRngCalls', 'samplerRetainedSlots'):
            document = copy.deepcopy(ACTUAL); row(document)[field] = 1
            with self.subTest(field=field), self.assertRaisesRegex(ValueError, 'sampler used RNG or retained roots'): memory.validate_document(document)
        document = copy.deepcopy(ACTUAL); row(document)['states']['ACTIVE_ATTEMPT']['attempts'][0] = True
        with self.assertRaisesRegex(ValueError, 'lifetime count types'): memory.validate_document(document)
