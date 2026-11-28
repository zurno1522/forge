import copy
import json
from pathlib import Path
import tempfile
import unittest

from test_export import module
from test_input_admission import rows29
from test_card_payment_request import unavailable

CONTEXTS=module._choices._contexts
VECTORS=json.loads((Path(__file__).resolve().parents[2]/'forge-gui-desktop/src/test/resources/forge/ai/hash-four-admission-vectors.json').read_text())


def hash_rows(sampled=False,seed=7):
    rows=rows29();ctx=rows[2]['choice']['inputContext'];player=ctx['perspective']['chooserPlayerId']
    vector=next(v for v in VECTORS if v['seed']==seed and v['playerId']==player and v['selected'] is not sampled)
    ctx['admission']=dict(schemaVersion=1,policy='HASH_THINNED_V1',denominator=4,observationSeed=seed,ordinal=vector['ordinal'],status='SAMPLED_OUT' if sampled else 'ADMITTED')
    if sampled:
        unavailable(ctx);ctx['omissions']=[dict(component='CONTEXT',reason='ADMISSION_SAMPLED')]
    return rows


class HashInputAdmissionTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup);self.root=Path(self.tmp.name);self.index=0
    def export(self,rows,output=False):
        self.index+=1;p=self.root/(str(self.index)+'.jsonl');p.write_text(''.join(json.dumps(r)+'\n' for r in rows));out=self.root/('out-'+str(self.index))
        result=module.export([p],out if output else None)
        if output:self.assertEqual(result,module.export([p]))
        return result,out

    def test_fixed_unsigned_vectors_match_consumer_math_at_all_long_boundaries(self):
        for v in VECTORS:
            with self.subTest(v=v):self.assertEqual(CONTEXTS.admission_hash_selected(v['seed'],v['playerId'],v['ordinal']),v['selected'])

    def test_selected_hash_metadata_is_outside_unchanged_policy_and_spooled_exports_agree(self):
        rows=hash_rows();original=rows29()[2]['choice']['inputContext']['policy'];result,out=self.export(rows,True)
        ctx=json.loads((out/'choices.jsonl').read_text())['start']['choice']['inputContext']
        self.assertEqual(ctx['policy'],original);self.assertEqual(ctx['admission'],rows[2]['choice']['inputContext']['admission']);self.assertNotIn('admission',ctx['policy'])
        a=result['inputCoverageAudit']['admissionAudit'];self.assertEqual(a['statuses'],{'ADMITTED':1});self.assertEqual(a['byConfiguration'][0]['observationSeed'],7);self.assertFalse(result['trainingReady'])
        self.assertIn('not an unbiased probability',(out/'coverage.md').read_text())

    def test_sampled_input_remains_a_completed_native_choice_with_explicit_unavailability(self):
        rows=hash_rows(True);result,out=self.export(rows,True);row=json.loads((out/'choices.jsonl').read_text())
        self.assertEqual(row['status'],'COMPLETED');self.assertEqual(row['terminal']['choice']['selection'],rows[3]['choice']['selection'])
        self.assertIsNone(row['start']['choice']['inputContext']['policy']);self.assertEqual(result['inputCoverageAudit']['admissionAudit']['statuses'],{'SAMPLED_OUT':1})

    def test_configuration_groups_count_repeated_views_without_claiming_unique_attempts(self):
        rows=hash_rows();pairs=[]
        for i,sampled in enumerate((False,True,False)):
            start,end=copy.deepcopy(hash_rows(sampled)[2:4]);start['choice']['choiceId']=end['choice']['choiceId']='hash-repeat-'+str(i);pairs.extend((start,end))
        rows[2:4]=pairs
        for index,row in enumerate(rows[1:],1):row['eventIndex']=index
        result,_=self.export(rows,True);audit=result['inputCoverageAudit']['admissionAudit']
        self.assertEqual(audit['records'],3);self.assertEqual(audit['byConfiguration'],[dict(policy='HASH_THINNED_V1',denominator=4,observationSeed=7,records=3,statuses={'ADMITTED':2,'SAMPLED_OUT':1})])

    def test_configuration_seed_denominator_and_ordinal_types_are_strict(self):
        for key,value in (('observationSeed',None),('observationSeed',True),('observationSeed',-1),('observationSeed',1<<63),('observationSeed',1.0),('denominator',True),('denominator',8),('ordinal',0),('ordinal',True),('ordinal',1<<63),('policy','HASH_THINNED_V2')):
            rows=hash_rows();rows[2]['choice']['inputContext']['admission'][key]=value
            with self.subTest(key=key,value=value),self.assertRaises(module.InvalidData):self.export(rows)

    def test_hash_status_cannot_lie_about_the_declared_seed_player_and_ordinal(self):
        for sampled in (False,True):
            rows=hash_rows(sampled);ctx=rows[2]['choice']['inputContext'];ctx['admission']['status']='ADMITTED' if sampled else 'SAMPLED_OUT'
            if not sampled:unavailable(ctx);ctx['omissions']=[dict(component='CONTEXT',reason='ADMISSION_SAMPLED')]
            with self.subTest(sampled=sampled),self.assertRaises(module.InvalidData):self.export(rows)

    def test_sampled_receipt_requires_exact_reason_and_empty_unavailable_projection(self):
        for change in ('reason','extra','policy','bindings'):
            rows=hash_rows(True);ctx=rows[2]['choice']['inputContext']
            if change=='reason':ctx['omissions'][0]['reason']='BUDGET_EXHAUSTED'
            elif change=='extra':ctx['omissions'].append(dict(component='CONTEXT',reason='INTERRUPTED'))
            elif change=='policy':ctx['policy']=rows29()[2]['choice']['inputContext']['policy']
            else:ctx['diagnostics']['cardBindings']=[{}]
            with self.subTest(change=change),self.assertRaises(module.InvalidData):self.export(rows)

    def test_selected_exhaustion_and_overflow_keep_known_hash_configuration(self):
        rows=hash_rows(seed=(1<<63)-1);ctx=rows[2]['choice']['inputContext'];unavailable(ctx);result,_=self.export(rows)
        self.assertEqual(result['inputCoverageAudit']['admissionAudit']['statuses'],{'ADMITTED':1})
        ctx['admission'].update(status='COUNTER_OVERFLOW',ordinal=None);ctx['omissions']=[dict(component='CONTEXT',reason='COUNTER_OVERFLOW')];result,_=self.export(rows)
        self.assertEqual(result['inputCoverageAudit']['admissionAudit']['byConfiguration'][0]['observationSeed'],(1<<63)-1)

    def test_legacy_profiles_and_experimental_reasons_do_not_gain_permission(self):
        for version in (28,29):
            for reason in ('EXPERIMENT_SAMPLED','EXPERIMENT_RESERVED'):
                rows=hash_rows(True);ctx=rows[2]['choice']['inputContext'];ctx['omissions'][0]['reason']=reason
                if version==28:ctx.update(schemaVersion=28,profile='PERMITTED_CHOICE_VIEW_V28');ctx.pop('admission')
                with self.subTest(version=version,reason=reason),self.assertRaises(module.InvalidData):self.export(rows)
        rows=hash_rows(True);ctx=rows[2]['choice']['inputContext'];ctx.update(schemaVersion=28,profile='PERMITTED_CHOICE_VIEW_V28');ctx.pop('admission')
        with self.assertRaises(module.InvalidData):self.export(rows)
