import copy
import gzip
import importlib.util
import json
from pathlib import Path
import unittest

HERE=Path(__file__).with_name('input-context-benchmark')
SPEC=importlib.util.spec_from_file_location('hash_costs',HERE/'hash-four-candidate/summarize-costs.py')
costs=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(costs)
ACTUAL=json.loads(gzip.decompress((HERE/'fixtures/hash-four-cost-cohort.json.gz').read_bytes()))


class HashFourCostTests(unittest.TestCase):
    def documents(self):return copy.deepcopy(ACTUAL)
    def row(self,docs,mode='HASH4',sustained=False):
        return next(r for r in docs[mode]['rows'] if r['kind']=='CAPTURE' and r['sustained']==sustained and r['round']==0)

    def test_actual_complete_cohort_preserves_features_and_separates_availability(self):
        result=costs.summarize(ACTUAL)
        self.assertEqual((result['measuredRounds'],result['discardedRounds']),(240,60))
        self.assertFalse(result['trainingReady'])
        self.assertTrue(any(g['mode']=='HASH4' and g.get('availability') for g in result['groups']))

    def test_missing_modes_rounds_and_duplicate_rounds_cannot_be_published(self):
        docs=self.documents();del docs['BASE']
        with self.assertRaisesRegex(ValueError,'incomplete mode'):costs.summarize(docs)
        docs=self.documents();docs['PREFIX']['rows'].pop()
        with self.assertRaisesRegex(ValueError,'incomplete rounds'):costs.summarize(docs)
        docs=self.documents();docs['BASE']['rows'][-1]=copy.deepcopy(docs['BASE']['rows'][0])
        with self.assertRaisesRegex(ValueError,'duplicate'):costs.summarize(docs)

    def test_bool_negative_and_overflowed_measurements_are_rejected(self):
        for value in (True,-1,1<<63,1.5):
            docs=self.documents();self.row(docs)['cpuNanos']=value
            with self.subTest(value=value),self.assertRaisesRegex(ValueError,'invalid cpu'):costs.summarize(docs)
        docs=self.documents();docs['BASE']['observationSeed']=True
        with self.assertRaisesRegex(ValueError,'configuration'):costs.summarize(docs)

    def test_sampled_views_cannot_be_reclassified_as_healthy_costs(self):
        docs=self.documents();r=self.row(docs);r['statuses']={'PARTIAL':r['iterations']}
        with self.assertRaisesRegex(ValueError,'unavailable work'):costs.summarize(docs)
        docs=self.documents();self.row(docs)['omissions'].pop('CONTEXT:ADMISSION_SAMPLED')
        with self.assertRaisesRegex(ValueError,'sampled reason'):costs.summarize(docs)

    def test_player_key_and_gate_counts_are_verified_with_independent_hash_arithmetic(self):
        docs=self.documents();r=self.row(docs);start=r['warmup']+1;stop=start+r['iterations'];old=costs.selected_count(r['chooserId'],start,stop)
        r['chooserId']=next(p for p in range(100) if costs.selected_count(p,start,stop)!=old)
        with self.assertRaisesRegex(ValueError,'admission totals'):costs.summarize(docs)
        docs=self.documents();r=next(r for r in docs['HASH4']['rows'] if r['kind']=='GATE');r['selected']+=1
        with self.assertRaisesRegex(ValueError,'independent hash'):costs.summarize(docs)

    def test_callback_loss_and_budget_replenishment_are_rejected(self):
        for field in ('callbacks','events','remainingWork'):
            docs=self.documents();self.row(docs)[field]+=1
            with self.subTest(field=field),self.assertRaises(ValueError):costs.summarize(docs)

    def test_changed_features_or_selected_work_do_not_pass_as_same_input(self):
        docs=self.documents();self.row(docs)['lastSelectedPolicySha256']='0'*64
        with self.assertRaisesRegex(ValueError,'features differ'):costs.summarize(docs)
        docs=self.documents();r=self.row(docs);r['workConsumed']+=1;r['remainingWork']-=1
        with self.assertRaisesRegex(ValueError,'selected work'):costs.summarize(docs)

    def test_elapsed_width_variation_does_not_allow_arbitrary_writer_size_changes(self):
        docs=self.documents();r=self.row(docs,mode='PREFIX');r['writerCharactersIncludingWarmup']+=1000000
        with self.assertRaisesRegex(ValueError,'writer size'):costs.summarize(docs)
