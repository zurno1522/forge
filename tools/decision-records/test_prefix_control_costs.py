import copy
import gzip
import importlib.util
import json
from pathlib import Path
import unittest

HERE=Path(__file__).with_name('input-context-benchmark')
SPEC=importlib.util.spec_from_file_location('prefix_controls',HERE/'summarize-prefix-control.py')
controls=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(controls)
ACTUAL=json.loads(gzip.decompress((HERE/'fixtures/prefix-control-cohort.json.gz').read_bytes()))


class PrefixControlCostsTests(unittest.TestCase):
    def row(self,docs,label):return next(r for r in docs[label]['rows'] if r['kind']=='CAPTURE' and not r['sustained'] and r['round']==0)

    def test_actual_recompilation_diagnostic_keeps_its_own_scope(self):
        result=controls.summarize(ACTUAL)
        self.assertEqual(result['scope'],'V29_PREFIX_RECOMPILATION_DIAGNOSTIC')
        self.assertTrue(result['prefixSemanticsMatch']);self.assertFalse(result['trainingReady'])
        self.assertEqual(result['measuredRounds'],240)

    def test_an_internally_valid_changed_feature_is_still_a_failed_source_control(self):
        docs=copy.deepcopy(ACTUAL);self.row(docs,'RECOMPILED')['lastSelectedPolicySha256']='0'*64
        with self.assertRaisesRegex(ValueError,'semantics differ'):controls.summarize(docs)

    def test_an_internally_valid_changed_work_charge_is_not_host_variation(self):
        docs=copy.deepcopy(ACTUAL);r=self.row(docs,'CANDIDATE');r['workConsumed']+=1;r['remainingWork']-=1
        with self.assertRaisesRegex(ValueError,'semantics differ'):controls.summarize(docs)

    def test_hash_data_cannot_be_substituted_for_the_prefix_diagnostic(self):
        docs=copy.deepcopy(ACTUAL);docs['CANDIDATE']['mode']='HASH4'
        with self.assertRaisesRegex(ValueError,'producer scope'):controls.summarize(docs)

    def test_missing_controls_and_duplicate_rows_cannot_be_published(self):
        docs=copy.deepcopy(ACTUAL);docs.pop('RECOMPILED')
        with self.assertRaisesRegex(ValueError,'incomplete prefix'):controls.summarize(docs)
        docs=copy.deepcopy(ACTUAL);docs['INSTALLED']['rows'][-1]=copy.deepcopy(docs['INSTALLED']['rows'][0])
        with self.assertRaisesRegex(ValueError,'duplicate diagnostic'):controls.summarize(docs)
