"""Revalidate complete native policy runs, including the full AI/engine event interleaving."""
import argparse
import importlib.util
import json
from pathlib import Path

HERE=Path(__file__).resolve().parent
SPEC=importlib.util.spec_from_file_location('native_policy_runner',HERE/'run-hash-native.py')
native=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(native)


def sequence_fingerprint(records,*,inputs):
    return native.digest([native.semantic(r,inputs=inputs) for r in records if r['type'] not in ('RUN_STARTED','RUN_FINISHED')])


def validate(directory):
    directory=Path(directory);repo=HERE.parents[2];meta=json.loads((directory/'metadata.json').read_text());original=json.loads((directory/'results.json').read_text())
    expected={case+'-'+mode for case in ('damage','repeated','commander-a') for mode in ('BASE','PREFIX','HASH4')}|{'timeout-PREFIX','timeout-HASH4','mc-damage-HASH4'}
    native.require(set(meta['commands'])==set(original)==expected,'incomplete native matrix')
    for group in ('sources','productionClassSha256'):
        native.require(all(native.sha(repo/n)==h for n,h in meta[group].items()),'native source/class freeze differs')
    native.require(all(native.sha(directory/'reference-classes'/n)==h for n,h in meta['referenceClassSha256'].items()),'reference class freeze differs')
    reader=native.load('native_policy_revalidation_reader',HERE.parent/'export.py');results={}
    for label,command in meta['commands'].items():
        mode=label.rsplit('-',1)[1];mc=label.startswith('mc-damage-');value=native.validate(directory,label,command,reader,mode,mc)
        expected_value={k:v for k,v in original[label].items() if k!='processWallSeconds'}
        native.require(value==expected_value,'native revalidation differs: '+label)
        records=[json.loads(line) for line in (directory/'games'/(label+'-full.jsonl')).read_text().splitlines()]
        value['fullSequenceWithInputsSha256']=sequence_fingerprint(records,inputs=True)
        value['fullNativeSequenceSha256']=sequence_fingerprint(records,inputs=False);results[label]=value
    for case in ('damage','repeated','commander-a'):
        base=results[case+'-BASE'];prefix=results[case+'-PREFIX'];hashed=results[case+'-HASH4']
        native.require(base['status']==prefix['status']==hashed['status']=='NORMAL','censored compatibility control')
        native.require(base['fullSequenceWithInputsSha256']==prefix['fullSequenceWithInputsSha256'],'default prefix changed full event interleaving: '+case)
        native.require(base['fullNativeSequenceSha256']==hashed['fullNativeSequenceSha256'],'hash changed full native event interleaving: '+case)
    return dict(scope='ORDINARY_V29_OPTIONAL_HASH_NATIVE_REVALIDATION',runs=12,normal=sum(r['status']=='NORMAL' for r in results.values()),censoredTimeouts=sum(r['status']=='TIMEOUT' for r in results.values()),fullFilteredReports=24,defaultPrefixFullSequenceMatches=3,hashNativeFullSequenceMatches=3,sourceAndClassFreezeMatches=True,validatorSha256=native.sha(Path(__file__).resolve()),trainingReady=False,results=results)


def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('directory',type=Path);p.add_argument('--output',type=Path,required=True);args=p.parse_args();result=validate(args.directory);args.output.write_text(json.dumps(result,indent=2)+'\n');print('Revalidated 12 native runs and all 6 full-interleaving comparisons')


if __name__=='__main__':main()
