"""Compare installed V29, unchanged source recompilation and the frozen candidate prefix path."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import time


def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()


def main():
    p=argparse.ArgumentParser(description=__doc__)
    for name in ('candidate-study','classpath-file','java-home','user-home','output-dir'):p.add_argument('--'+name,type=Path,required=True)
    p.add_argument('--order',choices=('installed-first','candidate-first'),default='installed-first')
    args=p.parse_args();here=Path(__file__).resolve().parent;repo=here.parents[2];out=args.output_dir.resolve();out.mkdir(parents=True,exist_ok=False);compiled=out/'recompiled';compiled.mkdir()
    study=args.candidate_study.resolve();original=json.loads((study/'metadata.json').read_text());cp=args.classpath_file.read_text().strip()
    for group in ('sourceSha256','productionClassSha256'):
        for name,h in original[group].items():
            if sha(repo/name)!=h:raise ValueError('Frozen candidate study differs: '+name)
    for name,h in original['candidateClassSha256'].items():
        if sha(study/'candidate'/name)!=h:raise ValueError('Candidate class changed')
    sources=[repo/'forge-ai/src/main/java/forge/ai'/n for n in ('AiInputContext.java','AiInputAdmission.java','PlayerControllerAi.java')]
    subprocess.run([str(args.java_home/'bin/javac'),'--release','17','-cp',cp,'-d',str(compiled),*map(str,sources)],check=True)
    metadata=dict(scope='V29_PREFIX_RECOMPILATION_DIAGNOSTIC',trainingReady=False,revision=subprocess.check_output(['git','rev-parse','HEAD'],cwd=repo,text=True).strip(),candidateStudy=str(study),candidateMetadataSha256=sha(study/'metadata.json'),sources={str(s.relative_to(repo)):sha(s) for s in sources+[Path(__file__).resolve()]},productionClassSha256=original['productionClassSha256'],commonClassSha256={str(f.relative_to(study/'common')):sha(f) for f in (study/'common').rglob('*.class')},recompiledClassSha256={str(f.relative_to(compiled)):sha(f) for f in compiled.rglob('*.class')},commands={},bytecode={})
    # Compare executable disassembly separately from line/debug attributes and source paths.
    for label,directory in (('INSTALLED',repo/'forge-ai/target/classes'),('RECOMPILED',compiled),('CANDIDATE',study/'candidate')):
        path=out/(label+'-capture-bytecode.txt');path.write_bytes(subprocess.check_output([str(args.java_home/'bin/javap'),'-c','-p',str(directory/'forge/ai/AiInputContext$Capture.class')]))
        metadata['bytecode'][label]=sha(path)
    metadata['captureExecutableDisassemblyIdentical']=len(set(metadata['bytecode'].values()))==1
    bases=dict(INSTALLED=[str(study/'common'),cp],RECOMPILED=[str(compiled),str(study/'common'),cp],CANDIDATE=[str(study/'candidate'),str(study/'common'),cp])
    for label in (('INSTALLED','RECOMPILED','CANDIDATE') if args.order=='installed-first' else ('CANDIDATE','RECOMPILED','INSTALLED')):
        command=['xvfb-run','-a',str(args.java_home/'bin/java'),'-Xms256m','-Xmx1g','-Duser.home='+str(args.user_home.resolve()),'-cp',os.pathsep.join(bases[label]),'forge.ai.HashFourCostProbe','PREFIX' if label=='CANDIDATE' else 'BASE',str(out/(label+'.json'))]
        metadata['commands'][label]=command;(out/'metadata.json').write_text(json.dumps(metadata,indent=2)+'\n');print('Running prefix diagnostic',label,flush=True);started=time.monotonic()
        with (out/(label+'.log')).open('w') as log:subprocess.run(command,cwd=repo/'forge-gui-desktop',stdout=log,stderr=subprocess.STDOUT,timeout=600,check=True)
        metadata[label+'WallSeconds']=time.monotonic()-started
    for group in ('sources','productionClassSha256'):
        if any(sha(repo/n)!=h for n,h in metadata[group].items()):raise ValueError('Diagnostic source/class changed')
    for directory,group in ((compiled,'recompiledClassSha256'),(study/'common','commonClassSha256')):
        if any(sha(directory/n)!=h for n,h in metadata[group].items()):raise ValueError('Diagnostic class changed')
    if any(sha(study/'candidate'/n)!=h for n,h in original['candidateClassSha256'].items()):raise ValueError('Candidate class changed')
    (out/'metadata.json').write_text(json.dumps(metadata,indent=2)+'\n');print('Completed prefix diagnostic; compare declared source and JVM scopes before attribution',flush=True)


if __name__=='__main__':main()
