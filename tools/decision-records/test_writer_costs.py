import copy
import gzip
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest

HERE = Path(__file__).with_name('input-context-benchmark')
SPEC = importlib.util.spec_from_file_location('writer_costs', HERE / 'summarize-writer-costs.py')
writer = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(writer)
ACTUAL = json.loads(gzip.decompress((HERE / 'fixtures/writer-replay-case.json.gz').read_bytes()))


class WriterCostTests(unittest.TestCase):
    def prepare(self, root):
        (root / 'metadata.json').write_text(json.dumps(ACTUAL['metadata']))
        for label in ('before', 'after'):
            result = root / label / 'results'
            result.mkdir(parents=True)
            (result / 'measurements.json').write_text(json.dumps(ACTUAL['measurements'][label]))
            (result / 'DAMAGE.jsonl').write_bytes(ACTUAL['data'].encode() * 3)

    def test_actual_replay_receipts_keep_six_measured_rounds_and_exact_corpus_bytes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.prepare(root)
            _, result = writer.replay(root)
            self.assertEqual(result[0]['case'], 'DAMAGE')
            self.assertTrue(result[0]['exactBytesMatch'])
            self.assertEqual(len(result[0]['costsPerRecord']['before']['cpuNanos']['rounds']), 6)

    def test_changed_physical_bytes_cannot_keep_the_original_receipt(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.prepare(root)
            file = root / 'after/results/DAMAGE.jsonl'
            raw = file.read_bytes()
            file.write_bytes(raw[:-2] + b' \n')
            with self.assertRaisesRegex(ValueError, 'output changed'):
                writer.replay(root)

    def test_duplicate_rounds_cannot_replace_missing_measurements(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.prepare(root)
            file = root / 'after/results/measurements.json'
            data = json.loads(file.read_text())
            data['rows'][-1] = copy.deepcopy(data['rows'][0])
            file.write_text(json.dumps(data))
            with self.assertRaisesRegex(ValueError, 'incomplete replay rounds'):
                writer.replay(root)

    def test_corpus_dimensions_are_independent_of_matching_output_hashes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.prepare(root)
            file = root / 'metadata.json'
            data = json.loads(file.read_text())
            data['corpusManifest']['cases'][0]['records'] -= 1
            file.write_text(json.dumps(data))
            with self.assertRaisesRegex(ValueError, 'corpus dimensions differ'):
                writer.replay(root)

    def test_duplicate_case_declarations_cannot_be_silently_collapsed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.prepare(root)
            file = root / 'metadata.json'
            data = json.loads(file.read_text())
            data['corpusManifest']['cases'].append(copy.deepcopy(data['corpusManifest']['cases'][0]))
            file.write_text(json.dumps(data))
            with self.assertRaisesRegex(ValueError, 'duplicate/empty corpus'):
                writer.replay(root)

    def test_boolean_or_fractional_counts_are_not_integer_measurement_receipts(self):
        for field, value in (('round', True), ('passes', 3.0), ('allocatedBytes', True)):
            with self.subTest(field=field), tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                self.prepare(root)
                file = root / 'after/results/measurements.json'
                data = json.loads(file.read_text())
                data['rows'][2][field] = value
                file.write_text(json.dumps(data))
                with self.assertRaisesRegex(ValueError, 'invalid replay'):
                    writer.replay(root)
