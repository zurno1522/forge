import json
from pathlib import Path
import tempfile
import unittest

from test_export import module
from test_received_parameters import parameter_fixture, receipt
from test_input_admission import receipt as admission
from test_card_payment_request import unavailable


def draw_count_rows():
    rows = parameter_fixture('DRAW_COUNT_REQUEST', dict(drawer=dict(type='PLAYER', id=1), minimum=0, maximum=3))
    choice = rows[2]['choice']; context = choice['inputContext']
    choice.update(stage='RESOLUTION', resolvingAbilityId=7)
    choice['entryLocation'].update(turn=context['policy']['turn'], phase=context['policy']['phase'])
    context.update(schemaVersion=30, profile='PERMITTED_CHOICE_VIEW_V30', admission=admission())
    context['policy']['stack'] = dict(entries=[dict(entityRef='s0', kind='ABILITY', controller='p0', source='c0',
        rootX=None, targets=[], targetsCoverage='ROOT_TARGETS_ONLY')], truncated=False,
        isResolving=True, resolving='s0', resolvingCoverage='CAPTURED')
    context['diagnostics']['stackBindings'] = [dict(entityRef='s0', id=40, abilityId=7)]
    return rows


def refuse(rows, *, planning=False, stage='CONTROLLER_CALLBACK'):
    c = rows[2]['choice']; ctx = c['inputContext']; p = ctx['policy']; stack = p['stack']
    ctx.update(status='PARTIAL', omissions=[dict(component='PARAMETERS', reason='UNSUPPORTED')])
    ctx['coverage']['receivedParameters'] = 'UNAVAILABLE'; p['receivedParameters'] = None
    c['stage'] = stage
    if planning:
        c['entryLocation']['stateBasis'] = ctx['stateBasis'] = 'PLANNING_WORKING_STATE'
        p['prompt'] = None; ctx['coverage']['prompt'] = 'UNAVAILABLE'
        ctx['omissions'].append(dict(component='PROMPT', reason='UNSUPPORTED'))
        stack['entries'][0].update(targets=None, targetsCoverage='UNAVAILABLE')
        ctx['omissions'].append(dict(component='STACK', reason='UNSUPPORTED'))
    elif stage == 'CONTROLLER_CALLBACK':
        stack.update(isResolving=False, resolving=None)
    return rows


class DrawCountRequestTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(); self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name); self.index = 0

    def export(self, rows):
        self.index += 1; path = self.root / f'{self.index}.jsonl'
        path.write_text(''.join(json.dumps(r) + '\n' for r in rows))
        out = self.root / f'out-{self.index}'
        result = module.export([path], out)
        self.assertEqual(result, module.export([path]))
        return result, json.loads((out / 'choices.jsonl').read_text())

    def test_declared_native_value_and_actual_chooser_survive_without_learning_promotion(self):
        rows = draw_count_rows(); rows[2]['choice']['abilityId'] = 1001  # Executing subability differs from root.
        result, row = self.export(rows)
        self.assertEqual(row['start']['choice'], rows[2]['choice'])
        self.assertFalse(row['trainingReady']); self.assertFalse(result['trainingReady'])
        self.assertEqual(result['inputCoverageAudit']['drawCountRequestAudit'], dict(schemaVersion=1,
            scope='OBSERVED_COMPLETE_DRAW_RECEIPTS_ONLY', completeReceivedRequests=1,
            withPermittedParameters=1, withoutPermittedParameters=0, unobservedRequestCount=None, trainingReady=False))
        self.assertTrue(any('V30 records native conditional draw-count' in text for text in result['limitations']))
        self.assertEqual(result['inputCoverageAudit']['admissionAudit']['scope'], 'OBSERVED_V29_PLUS_CONTEXT_REFERENCES_ONLY')
        for value in (0, 4):
            rows = draw_count_rows()
            rows[3]['choice']['selection'].update(value=value,
                domainMatch='WITHIN_OBSERVED_DOMAIN' if value == 0 else 'OUTSIDE_OBSERVED_DOMAIN')
            _, exported = self.export(rows)
            self.assertEqual(exported['terminal']['choice']['selection']['value'], value)
            self.assertFalse(exported['trainingReady'])

    def test_planning_and_nonresolution_receipts_are_diagnostic_and_remain_refused(self):
        for rows in (refuse(draw_count_rows()), refuse(draw_count_rows(), stage='EXECUTION'),
                     refuse(draw_count_rows(), planning=True, stage='RESOLUTION')):
            result, row = self.export(rows)
            self.assertEqual(row['start']['choice']['options']['callbackParameters']['kind'], 'DRAW_COUNT_REQUEST')
            self.assertIsNone(row['start']['choice']['inputContext']['policy']['receivedParameters'])
            self.assertEqual(result['inputCoverageAudit']['drawCountRequestAudit']['withoutPermittedParameters'], 1)

    def test_budget_unavailable_inputs_preserve_raw_requests_but_cannot_supply_features(self):
        rows = draw_count_rows(); unavailable(rows[2]['choice']['inputContext'])
        result, row = self.export(rows)
        self.assertIsNone(row['start']['choice']['inputContext']['policy'])
        self.assertEqual(result['inputCoverageAudit']['drawCountRequestAudit']['completeReceivedRequests'], 1)
        self.assertEqual(result['inputCoverageAudit']['drawCountRequestAudit']['withPermittedParameters'], 0)
        self.assertFalse(row['trainingReady'])

    def test_wrong_versions_bounds_actors_roles_entries_and_permission_claims_are_rejected(self):
        def minimum(c, v):
            c['options']['minimum'] = c['options']['callbackParameters']['values']['minimum'] = v
            c['inputContext']['policy']['prompt']['minimum'] = c['inputContext']['policy']['receivedParameters']['minimum'] = v
        def missing_prompt(c):
            c['inputContext']['policy']['prompt'] = None
            c['inputContext']['coverage']['prompt'] = 'UNSUPPORTED'
        mutations = {
            'old-version': lambda c: c['inputContext'].update(schemaVersion=29, profile='PERMITTED_CHOICE_VIEW_V29'),
            'future-version': lambda c: c['inputContext'].update(schemaVersion=32, profile='PERMITTED_CHOICE_VIEW_V32'),
            'profile': lambda c: c['inputContext'].update(profile='PERMITTED_CHOICE_VIEW_V29'),
            'raw-actor': lambda c: c['options']['callbackParameters']['values']['drawer'].update(id=0),
            'projected-actor': lambda c: c['inputContext']['policy']['receivedParameters'].update(drawer='p0'),
            'role-type': lambda c: c['options']['callbackParameters']['values']['drawer'].update(type='CARD'),
            'raw-bound': lambda c: c['options']['callbackParameters']['values'].update(maximum=4),
            'feature-bound': lambda c: c['inputContext']['policy']['receivedParameters'].update(maximum=4),
            'zero-maximum': lambda c: c['options']['callbackParameters']['values'].update(maximum=0),
            'overflow': lambda c: c['options']['callbackParameters']['values'].update(maximum=1 << 31),
            'boolean-minimum': lambda c: minimum(c, False),
            'nonzero-minimum': lambda c: minimum(c, 1),
            'entry': lambda c: c.pop('entryLocation'),
            'stage': lambda c: c.update(stage='EXECUTION'),
            'basis': lambda c: c['inputContext'].update(stateBasis='PLANNING_WORKING_STATE'),
            'resolution': lambda c: c['inputContext']['policy']['stack'].update(isResolving=False, resolving=None),
            'extra-input': lambda c: c['inputContext']['policy']['receivedParameters'].update(noReplacements=True),
            'missing-prompt': missing_prompt,
            'prefix-receipt': lambda c: c['options']['callbackParameters'].update(coverage='UNAVAILABLE', values=None, reason='OUTSIDE_CAPTURED_PREFIX'),
        }
        for name, mutate in mutations.items():
            with self.subTest(name=name):
                rows = draw_count_rows(); mutate(rows[2]['choice'])
                with self.assertRaises(module.InvalidData): self.export(rows)
        rows = draw_count_rows(); ctx = rows[2]['choice']['inputContext']
        ctx.update(status='PARTIAL', omissions=[dict(component='PARAMETERS', reason='UNSUPPORTED')])
        ctx['coverage']['receivedParameters'] = 'UNAVAILABLE'; ctx['policy']['receivedParameters'] = None
        with self.assertRaises(module.InvalidData): self.export(rows)  # All permission conditions still hold.

    def test_generic_numbers_do_not_acquire_a_draw_caller_from_card_identity(self):
        rows = draw_count_rows(); c = rows[2]['choice']
        c['options']['callbackParameters'] = receipt('NONE', {})
        c['inputContext']['policy']['receivedParameters'] = dict(kind='NONE')
        c['inputContext']['policy']['cards'][0]['name'] = 'Indentured Djinn'
        result, _ = self.export(rows)
        self.assertEqual(result['inputCoverageAudit']['drawCountRequestAudit']['completeReceivedRequests'], 0)
