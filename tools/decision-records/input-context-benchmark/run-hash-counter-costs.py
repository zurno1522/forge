"""Measure the existing isolated candidate counters with a size-only agent and exact class binding."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess


def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()


def main():
    p=argparse.ArgumentParser(description=__doc__)
    for name in ('candidate-study','classpath-file','java-home','output-dir'):p.add_argument('--'+name,type=Path,required=True)
    args=p.parse_args();here=Path(__file__).resolve().parent;repo=here.parents[2];out=args.output_dir.resolve();out.mkdir(parents=True,exist_ok=False);classes=out/'classes';classes.mkdir()
    study=args.candidate_study.resolve();original=json.loads((study/'metadata.json').read_text());cp=args.classpath_file.read_text().strip()
    for n,h in original['candidateClassSha256'].items():
        if sha(study/'candidate'/n)!=h:raise ValueError('Candidate class changed')
    for n,h in original['productionClassSha256'].items():
        if sha(repo/n)!=h:raise ValueError('Production class changed')
    candidate_cp=os.pathsep.join((str(study/'candidate'),str(study/'common'),cp));base_cp=os.pathsep.join((str(study/'common'),cp))
    sources=[here/'HashFourCounterCostProbe.java',here/'InputContextSizeAgent.java']
    subprocess.run([str(args.java_home/'bin/javac'),'-cp',candidate_cp,'-d',str(classes),*map(str,sources)],check=True)
    manifest=out/'agent.mf';manifest.write_text('Premain-Class: forge.ai.InputContextSizeAgent\n\n');jar=out/'size-agent.jar'
    subprocess.run([str(args.java_home/'bin/jar'),'cfm',str(jar),str(manifest),'-C',str(classes),'forge/ai/InputContextSizeAgent.class'],check=True)
    metadata=dict(scope='ISOLATED_HASH4_COUNTER_CONSTRUCTION_AND_REACHABILITY',candidateStudy=str(study),candidateMetadataSha256=sha(study/'metadata.json'),sources={str(s.relative_to(repo)):sha(s) for s in sources+[Path(__file__).resolve(),here/'InputContextPhaseMetrics.java',here/'InputContextPhaseAgent.java']},commands={})
    for mode in ('BASE','PREFIX','HASH4'):
        command=[str(args.java_home/'bin/java'),'-Xms256m','-Xmx1g','-javaagent:'+str(jar),*['--add-opens=java.base/'+n+'=ALL-UNNAMED' for n in ('java.util','java.lang')],'-cp',str(classes)+os.pathsep+(base_cp if mode=='BASE' else candidate_cp),'forge.ai.HashFourCounterCostProbe',mode,str(out/(mode+'.json'))]
        metadata['commands'][mode]=command
        with (out/(mode+'.log')).open('w') as log:subprocess.run(command,cwd=repo/'forge-gui-desktop',stdout=log,stderr=subprocess.STDOUT,check=True,timeout=60)
    for n,h in metadata['sources'].items():
        if sha(repo/n)!=h:raise ValueError('Counter probe source changed')
    (out/'metadata.json').write_text(json.dumps(metadata,indent=2)+'\n');print('Completed separate constructor/graph cohort; shared objects are not exclusive retention')


if __name__=='__main__':main()
