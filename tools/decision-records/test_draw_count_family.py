import copy
import json
from pathlib import Path
import tempfile
import unittest

import draw_count_family as family
from test_export import module
from test_chooser_hand_limit import hand_limit_rows
from test_draw_count_request import draw_count_rows, refuse
from test_card_payment_request import unavailable
from test_received_parameters import receipt
from test_input_admission import receipt as admission


def native_rows():
    rows = hand_limit_rows()
    provenance = json.loads(Path(__file__).with_name('fixtures').joinpath('native-v31-provenance.json').read_text())
    rows[0].update(engineRevision=provenance['engineRevision'], engineDirty=provenance['engineDirty'])
    return rows


class DrawCountFamilyTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(); self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name); self.index = 0

    def load(self, rows):
        self.index += 1; path = self.root / f'{self.index}.jsonl'
        path.write_text(''.join(json.dumps(r)+'\n' for r in rows))
        return module.load_run(path)

    def result(self, rows):
        run = self.load(rows); return list(family.rows([run], module._choices.rows))[0]

    def test_supported_parentless_native_request_projects_only_the_declared_inputs(self):
        rows = native_rows(); original = copy.deepcopy(rows)
        rows[2]['choice']['abilityId'] = 1001  # Executing subability is not the public root.
        result = self.result(rows)
        self.assertTrue(result['inputActionEligible']); self.assertEqual(result['eligibilityReasons'], [])
        self.assertEqual(set(result['input']), set(family.INPUT_KEYS)); self.assertNotIn('diagnostics', result['input'])
        self.assertNotIn('disclosedFacts', result['input']); self.assertEqual(result['action'], {'value':0})
        self.assertIsNone(rows[2]['choice']['decisionId']); self.assertIsNone(rows[2]['choice']['actionId'])
        self.assertEqual(rows[2]['choice']['inputContext'], original[2]['choice']['inputContext'])
        for value in (0,3):
            rows = native_rows(); rows[3]['choice']['selection']['value'] = value
            self.assertEqual(self.result(rows)['action'], dict(value=value))

    def test_outside_return_is_refused_without_clamping_or_rewriting_diagnostics(self):
        rows = native_rows(); rows[3]['choice']['selection'].update(value=4, domainMatch='OUTSIDE_OBSERVED_DOMAIN')
        result = self.result(rows)
        self.assertFalse(result['inputActionEligible']); self.assertIn('INVALID_RETURN', result['eligibilityReasons'])
        self.assertIsNone(result['input']); self.assertIsNone(result['action'])
        self.assertEqual(rows[3]['choice']['selection']['value'], 4)

    def test_legacy_and_unproved_provenance_remain_refused_by_the_real_validator(self):
        rows = draw_count_rows(); result = self.result(rows)
        self.assertIn('UNSUPPORTED_CAPABILITY', result['eligibilityReasons'])
        self.assertIn('UNPROVED_PROVENANCE', result['eligibilityReasons'])
        self.assertIn('INPUT_UNAVAILABLE', result['eligibilityReasons'])
        for revision, dirty in [('UNKNOWN','false'),('0'*40,'false'),('abc','false'),(family.PRODUCER_FOUNDATION,True),
                                (family.PRODUCER_FOUNDATION,'UNKNOWN'),(family.PRODUCER_FOUNDATION,False)]:
            rows = native_rows(); rows[0].update(engineRevision=revision,engineDirty=dirty)
            self.assertEqual(self.result(rows)['eligibilityReasons'], ['UNPROVED_PROVENANCE'])

    def test_partial_bindings_and_own_operation_mismatch_cannot_borrow_a_valid_view(self):
        rows = native_rows(); ctx = rows[2]['choice']['inputContext'];ctx.update(status='PARTIAL',omissions=[dict(component='STACK',reason='UNRESOLVED_BINDING')])
        ctx['policy']['stack']['entries'][0].update(source=None,rootX=None,targets=None,targetsCoverage='UNAVAILABLE')
        result = self.result(rows)
        self.assertEqual(result['eligibilityReasons'], ['INPUT_UNAVAILABLE','INPUT_BINDING_UNPROVED'])
        rows = native_rows(); rows[2]['choice']['resolvingAbilityId'] = 999
        self.assertEqual(self.result(rows)['eligibilityReasons'], ['UNRESOLVED_OPERATION'])

    def test_timeout_and_aborted_lifetimes_are_refused_even_for_an_early_completed_choice(self):
        rows = native_rows()
        execution = next(r for r in rows if r['type']=='GAME_EXECUTION_FINISHED'); execution['status']='TIMEOUT'
        rows[-1].update(status='TIMEOUT', gamesNormal=0, gamesTimedOut=1)
        self.assertIn('CENSORED_LIFETIME',self.result(rows)['eligibilityReasons'])
        rows = native_rows(); rows[-1]['status']='ABORTED'
        self.assertIn('CENSORED_LIFETIME',self.result(rows)['eligibilityReasons'])

    def test_consistent_diagnostic_identity_renaming_does_not_change_support_or_features(self):
        rows = native_rows(); original = self.result(rows)
        # Raw ability and stack IDs are joins, never numeric strategy features.
        rows[2]['choice']['resolvingAbilityId'] = 9007
        rows[2]['choice']['inputContext']['diagnostics']['stackBindings'][0].update(id=9040,abilityId=9007)
        renamed = self.result(rows)
        self.assertEqual(renamed['inputActionEligible'], original['inputActionEligible'])
        self.assertEqual(renamed['input'], original['input'])

    def test_non_ai_chooser_cannot_borrow_an_ai_input_profile(self):
        rows = native_rows(); rows[2]['choice']['chooserKind'] = 'OTHER'
        result = self.result(rows)
        self.assertFalse(result['inputActionEligible'])
        self.assertEqual(result['eligibilityReasons'], ['UNSUPPORTED_ENTRY'])
        self.assertIsNone(result['input']); self.assertIsNone(result['action'])

    def test_generic_and_nonresolution_callbacks_cannot_inherit_native_support(self):
        rows = native_rows(); c = rows[2]['choice']; ctx = c['inputContext']
        c['options']['callbackParameters'] = receipt('NONE', {})
        ctx['policy'].update(receivedParameters=dict(kind='NONE'),chooserHandLimit=None)
        ctx['coverage']['chooserHandLimit'] = 'UNSUPPORTED'
        self.assertIn('SEMANTICS_UNPROVED',self.result(rows)['eligibilityReasons'])
        rows = refuse(native_rows()); ctx = rows[2]['choice']['inputContext']
        ctx['policy']['chooserHandLimit'] = None; ctx['coverage']['chooserHandLimit'] = 'UNSUPPORTED'
        result = self.result(rows)
        self.assertIn('UNSUPPORTED_ENTRY',result['eligibilityReasons'])
        self.assertIn('UNRESOLVED_OPERATION',result['eligibilityReasons'])
        self.assertIsNone(result['input'])

    def test_required_capture_failure_and_error_terminal_remain_refused_diagnostic_rows(self):
        rows = native_rows(); ctx = rows[2]['choice']['inputContext']; unavailable(ctx)
        ctx['coverage']['chooserHandLimit'] = 'UNAVAILABLE'
        ctx['omissions'] = [dict(component='CONTEXT',reason='CAPTURE_FAILED')]
        ctx['admission'] = admission('UNESTABLISHED')
        self.assertIn('REQUIRED_EVIDENCE_FAILED',self.result(rows)['eligibilityReasons'])
        rows = native_rows(); rows[3]['choice'].update(status='ERROR',selection=None)
        result = self.result(rows)
        self.assertIn('INCOMPLETE_CHOICE',result['eligibilityReasons'])
        self.assertIn('CENSORED_LIFETIME',result['eligibilityReasons'])
        self.assertIsNone(result['action'])

    def test_manifest_accounts_for_every_retained_lifecycle_and_preserves_source_provenance(self):
        accepted = self.load(native_rows()); rejected_rows = native_rows(); rejected_rows[0]['runId']='other'
        rejected_rows[0]['engineDirty']=True; refused = self.load(rejected_rows)
        manifest = family.summarize([accepted, refused], module._choices.rows)
        self.assertEqual((manifest['retained'],manifest['accepted'],manifest['refused']),(2,1,1))
        self.assertEqual(manifest['reasonCounts'], {'UNPROVED_PROVENANCE':1})
        self.assertIsNone(manifest['unobservedRequestCount'])
        self.assertEqual(manifest['sources'][0]['sourceSha256'],accepted['metadata']['sourceSha256'])
        self.assertEqual(manifest['sources'][0]['engineRevision'],family.PRODUCER_FOUNDATION)
