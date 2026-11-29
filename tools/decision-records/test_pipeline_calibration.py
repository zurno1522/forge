import copy
import gzip
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest

HERE = Path(__file__).with_name('input-context-benchmark')
SPEC = importlib.util.spec_from_file_location('pipeline_calibration', HERE / 'summarize-pipeline-calibration.py')
calibration = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(calibration)
ACTUAL = json.loads(gzip.decompress((HERE / 'fixtures/pipeline-calibration.json.gz').read_bytes()))


class PipelineCalibrationTests(unittest.TestCase):
    def test_actual_balanced_controls_keep_preconditioning_and_all_nine_measured_sweeps(self):
        calibration.validate_metadata(ACTUAL['metadata'])
        result = calibration.comparison(ACTUAL['documents'], include_files=False)
        self.assertEqual(len(result['groups']), 9)
        self.assertFalse(result['trainingReady'])
        self.assertEqual(len(result['groups'][0]['costsPerOperation']['INSTALLED']['cpuNanos']['rounds']), 9)

    def test_position_changes_and_missing_or_repeated_rows_cannot_form_a_rotation(self):
        for fault in ('position', 'missing', 'duplicate'):
            document = copy.deepcopy(ACTUAL['documents']['INSTALLED'])
            if fault == 'position':
                document['rows'][0]['position'] = 7
            elif fault == 'missing':
                document['rows'].pop()
            else:
                document['rows'][-1] = copy.deepcopy(document['rows'][-2])
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                calibration.validate_document(document)

    def test_preconditioning_cannot_be_relabelled_as_measured_or_steady_state_work(self):
        document = copy.deepcopy(ACTUAL['documents']['INSTALLED'])
        document['rows'][0]['calibrationStage'] = 'MEASURED'
        with self.assertRaisesRegex(ValueError, 'preconditioning disguised'):
            calibration.validate_document(document)

    def test_counter_types_and_unsupported_compilation_are_distinct(self):
        document = copy.deepcopy(ACTUAL['documents']['INSTALLED'])
        document['rows'][0]['compilationMillisWholeTrial'] = None
        calibration.validate_document(document)
        for field, value in (('round', True), ('position', True), ('compilationMillisWholeTrial', -1),
                             ('transformedClasses', 1), ('iterations', 9)):
            document = copy.deepcopy(ACTUAL['documents']['INSTALLED'])
            document['rows'][0][field] = value
            with self.subTest(field=field), self.assertRaises(ValueError):
                calibration.validate_document(document)

    def test_internally_valid_changed_work_and_features_still_fail_the_matched_control(self):
        for fault in ('work', 'feature'):
            documents = copy.deepcopy(ACTUAL['documents'])
            row = documents['RECOMPILED']['rows'][0]
            if fault == 'work':
                row['workConsumed'] += 1
                row['remainingWork'] -= 1
            else:
                row['policySha256'] = '0' * 64
            with self.subTest(fault=fault), self.assertRaisesRegex(ValueError, 'changed callback/features/work/source'):
                calibration.comparison(documents, include_files=False)

    def test_reversed_repeats_cannot_be_mixed_into_one_control_comparison(self):
        documents = copy.deepcopy(ACTUAL['documents'])
        documents['RECOMPILED'] = copy.deepcopy(ACTUAL['reverseDocument'])
        with self.assertRaisesRegex(ValueError, 'mixed stratum order'):
            calibration.comparison(documents, include_files=False)

    def test_floor_work_checksum_and_pairing_are_verified_independently(self):
        for fault in ('work', 'checksum', 'missing'):
            document = copy.deepcopy(ACTUAL['documents']['INSTALLED'])
            if fault == 'work':
                document['floors'][0]['iterations'] -= 1
            elif fault == 'checksum':
                document['floors'][0]['checksum'] += 1
            else:
                document['floors'].pop()
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                calibration.validate_document(document)

    def test_missing_controls_unfinished_studies_and_changed_recompilations_are_rejected(self):
        for fault in ('label', 'unfinished', 'source', 'bytecode', 'classpath'):
            metadata = copy.deepcopy(ACTUAL['metadata'])
            if fault == 'label':
                metadata['implementations'].pop('PRE_REUSE')
            elif fault == 'unfinished':
                metadata['completedRuns'].pop()
            elif fault == 'source':
                metadata['implementations']['RECOMPILED']['sourceSha256'] = '0' * 64
            elif fault == 'bytecode':
                first = next(iter(metadata['executableDisassembly'].values()))
                first['RECOMPILED']['normalizedSha256'] = '0' * 64
            else:
                command = metadata['commands']['a-PRE_REUSE']
                at = command.index('-cp') + 1
                command[at] = command[at].replace('/PRE_REUSE/classes', '/RECOMPILED/classes')
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                calibration.validate_metadata(metadata)

    def test_unavailable_and_wrong_scope_cannot_be_healthy_calibration(self):
        for fault in ('unavailable', 'scope', 'readiness'):
            document = copy.deepcopy(ACTUAL['documents']['INSTALLED'])
            if fault == 'unavailable':
                document['rows'][0]['statuses'] = {'UNAVAILABLE': 8}
            elif fault == 'scope':
                document['scope'] = 'NATIVE_GAMES'
            else:
                document['trainingReady'] = True
            with self.subTest(fault=fault), self.assertRaises(ValueError):
                calibration.validate_document(document)

    def test_actual_archived_file_retains_exact_bytes_and_detects_corruption(self):
        fixture = ACTUAL['physical']
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'actual.jsonl'
            raw = fixture['data'].encode('utf-8')
            archive = Path(str(path) + '.gz')
            archive.write_bytes(gzip.compress(raw, mtime=0))
            row = dict(fixture['row'], file=str(path))
            reader = calibration.load('calibration_test_reader', HERE.parent / 'export.py')
            self.assertEqual(calibration.physical(row, reader._choices), raw)
            archive.write_bytes(gzip.compress(raw + b' ', mtime=0))
            with self.assertRaisesRegex(ValueError, 'Physical file bytes/hash differ'):
                calibration.physical(row, reader._choices)
