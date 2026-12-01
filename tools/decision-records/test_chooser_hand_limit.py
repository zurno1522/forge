import json
from pathlib import Path
import tempfile
import unittest

from test_export import module
from test_draw_count_request import draw_count_rows
from test_card_payment_request import unavailable
from test_received_parameters import receipt


def hand_limit_rows(kind='LIMITED', maximum=7):
    rows = draw_count_rows(); ctx = rows[2]['choice']['inputContext']
    ctx.update(schemaVersion=31, profile='PERMITTED_CHOICE_VIEW_V31')
    ctx['coverage']['chooserHandLimit'] = 'CURRENT_CHOOSER_HAND_LIMIT_V1'
    ctx['policy']['chooserHandLimit'] = dict(kind=kind, maximum=maximum)
    return rows


class ChooserHandLimitTests(unittest.TestCase):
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

    def test_exact_signed_and_unlimited_values_survive_the_real_export_without_range_changes(self):
        for kind, maximum in [('LIMITED',7),('LIMITED',-2),('LIMITED',-(1 << 31)),('LIMITED',(1 << 31)-1),('UNLIMITED',None)]:
            with self.subTest(kind=kind, maximum=maximum):
                rows = hand_limit_rows(kind, maximum); result, row = self.export(rows)
                self.assertEqual(row['start']['choice'], rows[2]['choice'])
                policy = row['start']['choice']['inputContext']['policy']
                self.assertEqual(policy['chooserHandLimit'], dict(kind=kind, maximum=maximum))
                self.assertEqual(policy['receivedParameters']['maximum'], 3)
                self.assertEqual(result['inputCoverageAudit']['chooserHandLimitAudit'], dict(schemaVersion=1,
                    scope='OBSERVED_V31_CONTEXT_REFERENCES_ONLY', records=1,
                    coverage={'CURRENT_CHOOSER_HAND_LIMIT_V1':1}, kinds={kind:1},
                    unobservedRequestCount=None, trainingReady=False))
                self.assertFalse(result['trainingReady']); self.assertFalse(row['trainingReady'])

    def test_valid_missingness_keeps_raw_requests_and_reports_the_observed_scope(self):
        rows = hand_limit_rows(); ctx = rows[2]['choice']['inputContext']
        ctx.update(status='PARTIAL', omissions=[dict(component='HAND_LIMIT', reason='UNSUPPORTED')])
        ctx['coverage']['chooserHandLimit'] = 'UNAVAILABLE'; ctx['policy']['chooserHandLimit'] = None
        result, row = self.export(rows)
        self.assertEqual(row['start']['choice']['options']['callbackParameters']['kind'], 'DRAW_COUNT_REQUEST')
        self.assertEqual(result['inputCoverageAudit']['chooserHandLimitAudit']['coverage'], {'UNAVAILABLE':1})
        rows = hand_limit_rows(); ctx = rows[2]['choice']['inputContext']; unavailable(ctx)
        ctx['coverage']['chooserHandLimit'] = 'UNAVAILABLE'
        _, row = self.export(rows); self.assertIsNone(row['start']['choice']['inputContext']['policy'])
        rows = hand_limit_rows(); c = rows[2]['choice']; ctx = c['inputContext']
        c['options']['callbackParameters'] = receipt('NONE', {})
        ctx['policy'].update(receivedParameters=dict(kind='NONE'), chooserHandLimit=None)
        ctx['coverage']['chooserHandLimit'] = 'UNSUPPORTED'
        result, _ = self.export(rows)
        self.assertEqual(result['inputCoverageAudit']['chooserHandLimitAudit']['coverage'], {'UNSUPPORTED':1})

    def test_shape_permission_version_and_missingness_contradictions_fail_validation(self):
        def missing(c):
            ctx = c['inputContext']; ctx['policy']['chooserHandLimit'] = None
            ctx['coverage']['chooserHandLimit'] = 'UNAVAILABLE'
        def unrelated(c): c['options']['callbackParameters'] = receipt('NONE', {}); c['inputContext']['policy']['receivedParameters'] = dict(kind='NONE')
        mutations = {
            'finite-null': lambda c: c['inputContext']['policy']['chooserHandLimit'].update(maximum=None),
            'finite-bool': lambda c: c['inputContext']['policy']['chooserHandLimit'].update(maximum=True),
            'finite-float': lambda c: c['inputContext']['policy']['chooserHandLimit'].update(maximum=7.0),
            'overflow': lambda c: c['inputContext']['policy']['chooserHandLimit'].update(maximum=1 << 31),
            'underflow': lambda c: c['inputContext']['policy']['chooserHandLimit'].update(maximum=-(1 << 31)-1),
            'inactive-number': lambda c: c['inputContext']['policy']['chooserHandLimit'].update(kind='UNLIMITED'),
            'kind': lambda c: c['inputContext']['policy']['chooserHandLimit'].update(kind='DEFAULT_SEVEN'),
            'extra-field': lambda c: c['inputContext']['policy']['chooserHandLimit'].update(player='p1'),
            'missing-field': lambda c: c['inputContext']['policy']['chooserHandLimit'].pop('maximum'),
            'missing-component': lambda c: c['inputContext']['policy'].pop('chooserHandLimit'),
            'missing-coverage': lambda c: c['inputContext']['coverage'].pop('chooserHandLimit'),
            'coverage': lambda c: c['inputContext']['coverage'].update(chooserHandLimit='UNSUPPORTED'),
            'unexplained-refusal': missing,
            'nonnative': unrelated,
            'stage': lambda c: c.update(stage='EXECUTION'),
            'old-profile': lambda c: c['inputContext'].update(schemaVersion=30, profile='PERMITTED_CHOICE_VIEW_V30'),
            'unknown-profile': lambda c: c['inputContext'].update(schemaVersion=32, profile='PERMITTED_CHOICE_VIEW_V32'),
        }
        for name, mutate in mutations.items():
            with self.subTest(name=name):
                rows = hand_limit_rows(); mutate(rows[2]['choice'])
                with self.assertRaises(module.InvalidData): self.export(rows)
        rows = hand_limit_rows(); ctx = rows[2]['choice']['inputContext']
        unavailable(ctx); ctx['coverage']['chooserHandLimit'] = 'UNSUPPORTED'
        with self.assertRaises(module.InvalidData): self.export(rows)
        rows = hand_limit_rows(); ctx = rows[2]['choice']['inputContext']; missing(rows[2]['choice'])
        ctx.update(status='PARTIAL', omissions=[dict(component='HAND_LIMIT', reason='INTERRUPTED')])
        with self.assertRaises(module.InvalidData): self.export(rows)  # Closure requires whole-context refusal.

    def test_v30_inputs_remain_valid_without_inventing_a_hand_limit(self):
        result, row = self.export(draw_count_rows())
        self.assertNotIn('chooserHandLimit', row['start']['choice']['inputContext']['policy'])
        self.assertNotIn('chooserHandLimitAudit', result['inputCoverageAudit'])
