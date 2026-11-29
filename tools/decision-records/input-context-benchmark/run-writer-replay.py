"""Replay fixed actual/synthetic records with exact UTF-8 bytes against source-pinned/current writers."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess


def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()


def main():
    p=argparse.ArgumentParser(description=__doc__)
    for flag in ('corpus','classpath-file','java-home','output-dir'):p.add_argument('--'+flag,type=Path,required=True)
    p.add_argument('--reference',default='3339808b793');p.add_argument('--order',choices=('before-first','after-first'),default='before-first');args=p.parse_args()
    here=Path(__file__).resolve().parent;repo=here.parents[2];out=args.output_dir.resolve();out.mkdir(parents=True,exist_ok=False);probe=out/'probe';probe.mkdir();cp=args.classpath_file.read_text().strip()
    writer_name='forge-gui-desktop/src/main/java/forge/view/SimulationTraceWriter.java';reference=subprocess.check_output(['git','rev-parse',args.reference+'^{commit}'],cwd=repo,text=True).strip();writer_source=repo/writer_name
    metadata=dict(scope='EXACT_RECORD_REPLAY_REAL_UTF8_WRITER',reference=reference,revision=subprocess.check_output(['git','rev-parse','HEAD'],cwd=repo,text=True).strip(),dirty=bool(subprocess.check_output(['git','status','--porcelain'],cwd=repo)),sources={str(s.relative_to(repo)):sha(s) for s in (Path(__file__).resolve(),here/'TraceWriterReplayProbe.java',writer_source)},corpusManifest=json.loads((args.corpus/'manifest.json').read_text()),corpusManifestSha256=sha(args.corpus/'manifest.json'),writers={},commands={})
    for label in ('before','after'):
        directory=out/label;directory.mkdir();source=directory/'SimulationTraceWriter.java';source.write_bytes(subprocess.check_output(['git','show',reference+':'+writer_name],cwd=repo) if label=='before' else writer_source.read_bytes());classes=directory/'classes';classes.mkdir()
        subprocess.run([str(args.java_home/'bin/javac'),'--release','17','-cp',cp,'-d',str(classes),str(source)],check=True);metadata['writers'][label]=dict(sourceSha256=sha(source),classSha256=sha(classes/'forge/view/SimulationTraceWriter.class'))
    subprocess.run([str(args.java_home/'bin/javac'),'-cp',str(out/'after/classes')+os.pathsep+cp,'-d',str(probe),str(here/'TraceWriterReplayProbe.java')],check=True)
    metadata['javaVersion']=subprocess.check_output([str(args.java_home/'bin/java'),'-version'],stderr=subprocess.STDOUT,text=True)
    for label in (('before','after') if args.order=='before-first' else ('after','before')):
        command=[str(args.java_home/'bin/java'),'-Xms256m','-Xmx1g','-cp',os.pathsep.join((str(out/label/'classes'),str(probe),cp)),'forge.view.TraceWriterReplayProbe',str(args.corpus.resolve()),str(out/label/'results')]
        metadata['commands'][label]=command;(out/'metadata.json').write_text(json.dumps(metadata,indent=2)+'\n');print('Running exact replay',label,flush=True)
        with (out/(label+'.log')).open('w') as log:subprocess.run(command,cwd=repo/'forge-gui-desktop',stdout=log,stderr=subprocess.STDOUT,check=True,timeout=300)
    if any(sha(repo/n)!=h for n,h in metadata['sources'].items()):raise ValueError('Replay source changed')
    for label,receipt in metadata['writers'].items():
        if sha(out/label/'SimulationTraceWriter.java')!=receipt['sourceSha256'] or sha(out/label/'classes/forge/view/SimulationTraceWriter.class')!=receipt['classSha256']:raise ValueError('Replay writer changed')
    for case in metadata['corpusManifest']['cases']:
        if sha(args.corpus/(case['name']+'.jsonl'))!=case['sha256']:raise ValueError('Replay corpus changed')
    (out/'metadata.json').write_text(json.dumps(metadata,indent=2)+'\n');print('Completed exact physical-byte replay; these are records, not played games',flush=True)


if __name__=='__main__':main()
