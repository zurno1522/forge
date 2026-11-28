#!/usr/bin/env python3
"""Build a private V29 hash-four candidate and measure it against current prefix classes."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import time
import overlay


def sha(path):return hashlib.sha256(path.read_bytes()).hexdigest()


def vectors():
    # Independent unsigned Python arithmetic, including overflow of seed + player ID.
    mask=(1<<64)-1
    def mix(z):
        z=((z^(z>>30))*0xbf58476d1ce4e5b9)&mask
        z=((z^(z>>27))*0x94d049bb133111eb)&mask
        return z^(z>>31)
    return [dict(seed=s,playerId=p,ordinal=o,selected=(mix(o^mix((s+p)&mask))&3)==0)
            for s in (0,7,(1<<63)-1) for p in (0,1,7,(1<<31)-1,(1<<63)-1)
            for o in (1,2,3,4,127,1<<31,1<<53,(1<<63)-1)]


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    for name in ('classpath-file','java-home','user-home','output-dir'):parser.add_argument('--'+name,type=Path,required=True)
    parser.add_argument('--order',choices=('base-first','hash-first'),default='base-first')
    parser.add_argument('--checks-only',action='store_true')
    args=parser.parse_args();here=Path(__file__).resolve().parent;bench=here.parent;repo=here.parents[3];out=args.output_dir.resolve();out.mkdir(parents=True,exist_ok=False)
    candidate=out/'candidate';common=out/'common';candidate.mkdir();common.mkdir();cp=args.classpath_file.read_text().strip()
    production_sources=[repo/'forge-ai/src/main/java/forge/ai'/name for name in ('AiInputContext.java','AiInputAdmission.java','PlayerControllerAi.java')]
    tools=list(here.glob('*.java'))+list(here.glob('*.py'))+[bench/name for name in ('InputContextWorkloadProbe.java','InputContextPhaseMetrics.java','InputContextPhaseAgent.java','TraceWriterProbeSink.java')]
    originals=[repo/'forge-ai/target/classes/forge/ai'/name for name in ('AiInputContext.class','AiInputContext$State.class','AiInputContext$Capture.class','AiInputAdmission.class','PlayerControllerAi.class')]+[repo/'forge-game/target/classes/forge/game/Game.class',repo/'forge-gui-desktop/target/classes/forge/view/SimulationTraceWriter.class']
    metadata=dict(revision=subprocess.check_output(['git','rev-parse','HEAD'],cwd=repo,text=True).strip(),dirty=bool(subprocess.check_output(['git','status','--porcelain'],cwd=repo)),scope='ISOLATED_V29_HASH4_COST_CANDIDATE',trainingReady=False,sourceSha256={str(p.relative_to(repo)):sha(p) for p in production_sources+tools},productionClassSha256={str(p.relative_to(repo)):sha(p) for p in originals},commands={})
    sources=overlay.generate(repo,out/'source');sources+=[here/'AiInputCaptureConfig.java',here/'AiInputAdmission.java']
    subprocess.run([str(args.java_home/'bin/javac'),'--release','17','-cp',cp,'-d',str(candidate),*map(str,sources)],check=True)
    metadata['candidateClassSha256']={str(p.relative_to(candidate)):sha(p) for p in candidate.rglob('*.class')}
    exports=['--add-exports=java.base/'+name+'=ALL-UNNAMED' for name in ('jdk.internal.org.objectweb.asm','jdk.internal.org.objectweb.asm.commons')]
    probes=[here/'HashFourCostProbe.java',here/'HashFourCandidateTest.java',here/'AiInputCaptureConfig.java']+[bench/name for name in ('InputContextWorkloadProbe.java','InputContextPhaseMetrics.java','InputContextPhaseAgent.java','TraceWriterProbeSink.java')]
    subprocess.run([str(args.java_home/'bin/javac'),*exports,'-cp',str(candidate)+os.pathsep+cp,'-d',str(common),*map(str,probes)],check=True)
    (out/'vectors.json').write_text(json.dumps(vectors(),indent=2)+'\n')
    base=['xvfb-run','-a',str(args.java_home/'bin/java'),'-Xms256m','-Xmx1g','-Duser.home='+str(args.user_home.resolve())]
    metadata['javaVersion']=subprocess.check_output([str(args.java_home/'bin/java'),'-version'],stderr=subprocess.STDOUT,text=True)
    def run(label,command):
        metadata['commands'][label]=command;(out/'metadata.json').write_text(json.dumps(metadata,indent=2)+'\n');print('Running',label,flush=True);start=time.monotonic()
        with (out/(label+'.log')).open('w') as log:subprocess.run(command,cwd=repo/'forge-gui-desktop',stdout=log,stderr=subprocess.STDOUT,check=True,timeout=600)
        metadata[label+'WallSeconds']=time.monotonic()-start
    candidate_cp=os.pathsep.join((str(candidate),str(common),cp));base_cp=os.pathsep.join((str(common),cp))
    run('checks',base+['-Dforge.candidate.vectors='+str(out/'vectors.json'),'-cp',candidate_cp,'org.testng.TestNG','-testclass','forge.ai.HashFourCandidateTest,forge.ai.AiInputAdmissionTest','-d',str(out/'testng')])
    if not args.checks_only:
        for mode in (('BASE','PREFIX','HASH4') if args.order=='base-first' else ('HASH4','PREFIX','BASE')):
            run(mode,base+['-cp',base_cp if mode=='BASE' else candidate_cp,'forge.ai.HashFourCostProbe',mode,str(out/(mode+'.json'))])
    for group in ('sourceSha256','productionClassSha256'):
        if any(sha(repo/n)!=h for n,h in metadata[group].items()):raise ValueError('Source/production classes changed during candidate study')
    if any(sha(candidate/n)!=h for n,h in metadata['candidateClassSha256'].items()):raise ValueError('Candidate classes changed')
    (out/'metadata.json').write_text(json.dumps(metadata,indent=2)+'\n');print('Completed isolated candidate checks/study; production is unchanged',flush=True)


if __name__=='__main__':main()
