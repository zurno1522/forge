import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

from test_export import module, fixture
from test_draw_count_family import native_rows


class DrawCountExportTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(); self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def source(self, rows=None, name='input.jsonl'):
        p = self.root / name
        p.write_text(''.join(json.dumps(r)+'\n' for r in (native_rows() if rows is None else rows)))
        return p

    def test_opt_in_adds_exact_artifacts_and_leaves_every_general_artifact_identical(self):
        source = self.source(); normal = self.root/'normal'; scoped = self.root/'scoped'
        baseline = module.export([source],normal); result = module.export([source],scoped,family='draw-count-request-v1')
        self.assertEqual(baseline,{k:v for k,v in result.items() if k!='drawCountFamily'})
        for p in normal.iterdir(): self.assertEqual(p.read_bytes(),(scoped/p.name).read_bytes(),p.name)
        self.assertEqual({p.name for p in scoped.iterdir()}-{p.name for p in normal.iterdir()},
                         {'draw-count-requests.jsonl','draw-count-manifest.json'})
        ledger = [json.loads(line) for line in (scoped/'draw-count-requests.jsonl').read_text().splitlines()]
        self.assertEqual(len(ledger),1);self.assertTrue(ledger[0]['inputActionEligible'])
        manifest = json.loads((scoped/'draw-count-manifest.json').read_text())
        self.assertEqual(manifest,result['drawCountFamily'])
        self.assertEqual(manifest['retained'],manifest['accepted']+manifest['refused'])
        self.assertFalse(result['trainingReady'])

    def test_refused_returns_stay_in_choices_and_never_enter_family_input_or_action(self):
        rows = native_rows();rows[3]['choice']['selection'].update(value=4,domainMatch='OUTSIDE_OBSERVED_DOMAIN')
        out = self.root/'out';result=module.export([self.source(rows)],out,family='draw-count-request-v1')
        row=json.loads((out/'draw-count-requests.jsonl').read_text());choice=json.loads((out/'choices.jsonl').read_text())
        self.assertEqual(choice['terminal']['choice']['selection']['value'],4)
        self.assertEqual(row['eligibilityReasons'],['INVALID_RETURN']);self.assertIsNone(row['input']);self.assertIsNone(row['action'])
        self.assertEqual(result['drawCountFamily']['accepted'],0)

    def test_legacy_empty_ledger_is_valid_and_validate_only_writes_nothing(self):
        source=self.source(fixture());result=module.export([source],family='draw-count-request-v1',compact_summary=True)
        self.assertEqual(result['drawCountFamily']['retained'],0);self.assertEqual(result['drawCountFamily']['reasonCounts'],{})
        run=subprocess.run([sys.executable,str(Path(module.__file__)),'--validate-only','--family','draw-count-request-v1',str(source)],capture_output=True,text=True)
        self.assertEqual(run.returncode,0,run.stderr);self.assertEqual(json.loads(run.stdout)['drawCountFamily']['retained'],0)
        self.assertEqual(list(self.root.iterdir()),[source])

    def test_unknown_family_duplicate_run_and_late_invalid_input_cannot_publish_any_artifacts(self):
        source=self.source();out=self.root/'out'
        with self.assertRaisesRegex(module.InvalidData,'unsupported scoped family'):module.export([source],out,family='future')
        other=self.source(name='same-run.jsonl')
        with self.assertRaisesRegex(module.InvalidData,'duplicate runId'):module.export([source,other],out,family='draw-count-request-v1')
        broken=self.source([dict(type='RUN_STARTED')],name='broken.jsonl')
        with self.assertRaises(module.InvalidData):module.export([source,broken],out,family='draw-count-request-v1')
        self.assertFalse(out.exists())

    def test_optional_filename_preflight_preserves_existing_files_and_inputs(self):
        source=self.source();out=self.root/'out';out.mkdir()
        for name in ('draw-count-requests.jsonl','draw-count-manifest.json'):
            target=out/name;target.write_text('existing')
            with self.assertRaises(module.InvalidData):module.export([source],out,family='draw-count-request-v1')
            self.assertEqual(target.read_text(),'existing');self.assertEqual(list(out.iterdir()),[target]);target.unlink()
        collision=self.source(name='draw-count-requests.jsonl');original=collision.read_bytes()
        with self.assertRaises(module.InvalidData):module.export([collision],self.root,family='draw-count-request-v1')
        self.assertEqual(collision.read_bytes(),original)

    def test_failure_after_optional_staging_publishes_nothing(self):
        source=self.source();out=self.root/'out';original=module.write_export
        def fail(stage,*args,**kwargs):
            original(stage,*args,**kwargs)
            self.assertTrue((stage/'draw-count-manifest.json').exists())
            raise OSError('optional output failure')
        with mock.patch.object(module,'write_export',fail):
            with self.assertRaisesRegex(OSError,'optional output failure'):module.export([source],out,family='draw-count-request-v1')
        self.assertFalse(out.exists());self.assertFalse(list(self.root.glob('.forge-export-*')))

    def test_race_on_last_optional_file_rolls_back_all_our_files_and_preserves_racing_file(self):
        source=self.source();out=self.root/'out';original=module.os.link
        def race(src,dest):
            if Path(dest).name=='draw-count-manifest.json':Path(dest).write_text('external')
            return original(src,dest)
        with mock.patch.object(module.os,'link',race):
            with self.assertRaises(FileExistsError):module.export([source],out,family='draw-count-request-v1')
        self.assertEqual([p.name for p in out.iterdir()],['draw-count-manifest.json'])
        self.assertEqual((out/'draw-count-manifest.json').read_text(),'external')
        self.assertFalse(list(self.root.glob('.forge-export-*')))

    def test_derived_rows_use_validated_spool_after_the_source_is_modified(self):
        source=self.source();digest=hashlib.sha256(source.read_bytes()).hexdigest();out=self.root/'out'
        original=module._family.summarize
        def changed(*args):
            result=original(*args);source.write_text('no longer a valid stream');return result
        with mock.patch.object(module._family,'summarize',changed):result=module.export([source],out,family='draw-count-request-v1')
        self.assertEqual(result['drawCountFamily']['sources'][0]['sourceSha256'],digest)
        self.assertEqual(json.loads((out/'draw-count-requests.jsonl').read_text())['action'],{'value':0})
