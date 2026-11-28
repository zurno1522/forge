import copy
import gzip
import importlib.util
import json
from pathlib import Path
import unittest

HERE=Path(__file__).with_name('input-context-benchmark')
SPEC=importlib.util.spec_from_file_location('native_order',HERE/'validate-hash-native.py')
order=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(order)
ACTUAL=json.loads(gzip.decompress((HERE/'fixtures/native-policy-order.json.gz').read_bytes()))['records']


class NativePolicyProjectionTests(unittest.TestCase):
    def test_interleaving_changes_are_detected_even_when_engine_and_ai_subsequences_match(self):
        altered=[ACTUAL[0],ACTUAL[3],ACTUAL[1],ACTUAL[2]]
        for ai in (False,True):
            before=[order.native.semantic(r,inputs=False) for r in ACTUAL if r['type'].startswith('AI_') is ai]
            after=[order.native.semantic(r,inputs=False) for r in altered if r['type'].startswith('AI_') is ai]
            self.assertEqual(before,after)
        self.assertNotEqual(order.sequence_fingerprint(ACTUAL,inputs=False),order.sequence_fingerprint(altered,inputs=False))

    def test_allowed_input_differences_never_hide_changed_native_returns(self):
        altered=copy.deepcopy(ACTUAL);altered[1]['choice']['inputContext']['status']='UNAVAILABLE'
        self.assertEqual(order.sequence_fingerprint(ACTUAL,inputs=False),order.sequence_fingerprint(altered,inputs=False))
        self.assertNotEqual(order.sequence_fingerprint(ACTUAL,inputs=True),order.sequence_fingerprint(altered,inputs=True))
        altered[2]['choice']['selection']=dict(value=999)
        self.assertNotEqual(order.sequence_fingerprint(ACTUAL,inputs=False),order.sequence_fingerprint(altered,inputs=False))
