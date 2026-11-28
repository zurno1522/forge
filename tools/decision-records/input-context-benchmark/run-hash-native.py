"""Validate ordinary optional-policy native games against a source-pinned prefix producer."""
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import subprocess
import time

REFERENCE_SOURCES=tuple('forge-ai/src/main/java/forge/ai/'+n for n in ('AiInputAdmission.java','AiInputContext.java','PlayerControllerAi.java'))+tuple('forge-gui-desktop/src/main/java/forge/view/'+n for n in ('SimulationTraceCollector.java','SimulationTraceRun.java','SimulateMatch.java'))
IGNORED={'runId','engineRevision','engineDirty','elapsedNanos','eventIndex','sourcePath','sourceSha256'}


def require(ok,message):
    if not ok:raise ValueError('native hash policy: '+message)


def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()


def digest(value):return hashlib.sha256(json.dumps(value,sort_keys=True,separators=(',',':')).encode()).hexdigest()


def semantic(value,*,inputs=True,path=()):
    if isinstance(value,dict):
        return {k:semantic(v,inputs=inputs,path=path+(k,)) for k,v in value.items() if k not in IGNORED
                and (inputs or k!='inputContext') and not(not inputs and k=='inputUnavailable' and path[-2:] in (('targetCaptureAccounting','counts'),('searchCaptureAccounting','counts')))}
    if isinstance(value,list):return [semantic(v,inputs=inputs,path=path) for v in value]
    return value


def load(name,path):
    spec=importlib.util.spec_from_file_location(name,path);m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);return m


def validate(out,label,command,reader,mode,mc):
    paths=[out/'games'/(label+'-'+kind+'.jsonl') for kind in ('full','decisions')];reports=[reader.export([p]) for p in paths]
    for r in reports:r.pop('sourceRecords')
    require(reports[0]==reports[1],'full/filtered coverage differs: '+label)
    report=reports[0];accounting=report['observationAccounting'];require(accounting['scopeComplete'] and not accounting['overflowed'] and accounting['counts'].get('observationFailures',0)==0,'unhealthy source scope')
    records=[json.loads(line) for line in paths[0].read_text().splitlines()];require(records[-1]['type']=='RUN_FINISHED' and records[-1]['status'] in ('NORMAL','TIMEOUT'),'failed/missing run finish')
    status=records[-1]['status'];start=next((i for i,r in enumerate(records) if r['type']=='GAME_STARTED'),None)
    shuffles=sum(r['type']=='SHUFFLE' for r in records[:start]);
    if start is not None:require(shuffles==len(records[0]['participants']),'initial shuffle order/cardinality differs')
    else:require(status=='TIMEOUT','normal run never started')
    if status=='TIMEOUT':require(report['outcomeEligibleDecisions']==0,'timeout gained outcome eligibility')
    a=report['inputCoverageAudit'].get('admissionAudit')
    if status=='NORMAL':
        require(a is not None,'normal run has no admission receipts')
        if mode=='HASH4':require(a['policies'].get('HASH_THINNED_V1',0)>0 and a['statuses'].get('SAMPLED_OUT',0)>0,'requested hash policy not exercised')
        else:require(set(a['policies'])=={'FIXED_SHARE_PREFIX_V1'},'prefix control used another policy')
    searches=[r['decision']['search'] for r in records if r['type']=='AI_DECISION' and 'search' in r['decision']];rollouts=sum(s['rollouts'] for s in searches)
    if mc:require(rollouts>0 and records[0]['pilotMode']=='FLAT_MONTE_CARLO','Monte Carlo flag did not exercise rollouts')
    else:require(records[0]['pilotMode']=='HEURISTIC','heuristic control used a different pilot')
    rng_path=out/'games'/(label+'-rng.json');rng=json.loads(rng_path.read_text());require(rng['schemaVersion']==1 and rng['scope']=='ENGINE_RNG_AT_JVM_SHUTDOWN' and rng['trainingReady'] is False,'unsupported RNG receipt')
    require(rng['commandArguments']==command[command.index('forge.view.NativePolicyRngLauncher')+1:],'RNG receipt command differs')
    if status=='NORMAL':require(rng['rngCalls']==rng['rngCallsAfterSnapshot'],'normal RNG snapshot raced worker activity')
    body=[r for r in records if r['type'] not in ('RUN_STARTED','RUN_FINISHED')]
    return dict(status=status,gameStartedObserved=start is not None,initialShuffles=shuffles,engineSha256=digest([semantic(r) for r in body if not r['type'].startswith('AI_')]),
                aiAndInputsSha256=digest([semantic(r) for r in body if r['type'].startswith('AI_')]),nativeAiSha256=digest([semantic(r,inputs=False) for r in body if r['type'].startswith('AI_')]),
                rng=rng,searchRecords=len(searches),rollouts=rollouts,coverage=json.loads(json.dumps(report)),trainingReady=False,
                files={p.name:dict(bytes=p.stat().st_size,sha256=sha(p)) for p in paths+[rng_path]})


def main():
    p=argparse.ArgumentParser(description=__doc__)
    for flag in ('classpath-file','java-home','user-home','output-dir'):p.add_argument('--'+flag,type=Path,required=True)
    p.add_argument('--reference',default='4b36448d61d');args=p.parse_args();here=Path(__file__).resolve().parent;repo=here.parents[2];out=args.output_dir.resolve();out.mkdir(parents=True,exist_ok=False)
    for child in ('reference-source','reference-classes','wrapper','games'):(out/child).mkdir()
    reference=subprocess.check_output(['git','rev-parse',args.reference+'^{commit}'],cwd=repo,text=True).strip();cp=args.classpath_file.read_text().strip()
    metadata=dict(scope='ORDINARY_V29_OPTIONAL_HASH_NATIVE_VALIDATION',reference=reference,revision=subprocess.check_output(['git','rev-parse','HEAD'],cwd=repo,text=True).strip(),dirty=bool(subprocess.check_output(['git','status','--porcelain'],cwd=repo)),referenceSources={},sources={},commands={})
    originals=[]
    for name in REFERENCE_SOURCES:
        original=out/'reference-source'/Path(name).name;original.write_bytes(subprocess.check_output(['git','show',reference+':'+name],cwd=repo));originals.append(original);metadata['referenceSources'][name]=sha(original)
    require('PERMITTED_CHOICE_VIEW_V29' in (out/'reference-source/AiInputContext.java').read_text() and 'HASH_THINNED_V1' not in (out/'reference-source/AiInputAdmission.java').read_text(),'reference must be prefix-only V29')
    action='forge-game/src/main/java/forge/game/GameAction.java';require(subprocess.check_output(['git','show',reference+':'+action],cwd=repo)==(repo/action).read_bytes(),'GameAction differs from reference')
    sources=[repo/n for n in REFERENCE_SOURCES]+[repo/action,repo/'forge-ai/src/main/java/forge/ai/AiInputCaptureConfig.java',here/'NativePolicyRngLauncher.java',Path(__file__).resolve(),here.parent/'export.py',here.parent/'input_context.py',here.parent/'coverage_audit.py']
    metadata['sources']={str(s.relative_to(repo)):sha(s) for s in sources};metadata['javaVersion']=subprocess.check_output([str(args.java_home/'bin/java'),'-version'],stderr=subprocess.STDOUT,text=True)
    subprocess.run([str(args.java_home/'bin/javac'),'--release','17','-cp',cp,'-d',str(out/'reference-classes'),*map(str,originals)],check=True)
    subprocess.run([str(args.java_home/'bin/javac'),'--release','17','-cp',cp,'-d',str(out/'wrapper'),str(here/'NativePolicyRngLauncher.java')],check=True)
    metadata['referenceClassSha256']={str(f.relative_to(out/'reference-classes')):sha(f) for f in (out/'reference-classes').rglob('*.class')}
    selected=[repo/'forge-ai/target/classes/forge/ai'/n for n in ('AiInputContext.class','AiInputContext$State.class','AiInputContext$Capture.class','AiInputAdmission.class','AiInputCaptureConfig.class','PlayerControllerAi.class','AiChoiceRecorder.class','AiDecisionEvent.class')]+[repo/'forge-gui-desktop/target/classes/forge/view'/n for n in ('SimulationTraceCollector.class','SimulationTraceRun.class','SimulateMatch.class','SimulationTraceWriter.class')]+[repo/'forge-game/target/classes/forge/game/Game.class',repo/'forge-game/target/classes/forge/game/GameAction.class',repo/'forge-core/target/classes/forge/util/MyRandom.class']
    metadata['productionClassSha256']={str(f.relative_to(repo)):sha(f) for f in selected}
    templates=json.loads((repo/'docs/Development/assessments/COV-008-native-admission/primary-metadata.json').read_text())['commands'];reader=load('hash_native_ordinary_reader',here.parent/'export.py');results={}
    for case,modes in (('damage',('BASE','PREFIX','HASH4')),('repeated',('HASH4','PREFIX','BASE')),('commander-a',('PREFIX','BASE','HASH4')),('timeout',('HASH4','PREFIX')),('mc-damage',('HASH4',))):
        for mode in modes:
            label=case+'-'+mode;mc=case=='mc-damage';template_case='damage' if mc else case;command=[v for v in templates[template_case+'-production-0']['command'] if not v.startswith('-Dforge.admission.')]
            command[2]=str(args.java_home/'bin/java');command[command.index('-cp')+1]=((str(out/'reference-classes')+os.pathsep) if mode=='BASE' else '')+str(out/'wrapper')+os.pathsep+cp
            command[command.index('forge.ai.GameAdmissionExperiment')]='forge.view.NativePolicyRngLauncher';command.insert(command.index('forge.view.NativePolicyRngLauncher'),'-Dforge.trace.rngSidecar='+str(out/'games'/(label+'-rng.json')))
            command[command.index('-D')+1]=str(repo/('tools/trace-test-decks' if template_case in ('damage','repeated') else 'tools/decision-records/hardening/decks'))
            command[command.index('-mc')+1]='on' if mc else 'off';command[command.index('-c')+1]='1' if case=='timeout' else '45' if mc else '90'
            for flag,suffix in (('-log-game','-full.jsonl'),('-log-decisions','-decisions.jsonl')):command[command.index(flag)+1]=str(out/'games'/(label+suffix))
            command=[('-Duser.home='+str(args.user_home.resolve())) if v.startswith('-Duser.home=') else '-Dforge.simulation.revision='+(reference if mode=='BASE' else metadata['revision']) if v.startswith('-Dforge.simulation.revision=') else '-Dforge.simulation.dirty='+str(mode!='BASE' and metadata['dirty']).lower() if v.startswith('-Dforge.simulation.dirty=') else v for v in command]
            if mode=='HASH4':command+=['-input-policy','hash4','-observation-seed','7']
            metadata['commands'][label]=command;(out/'metadata.json').write_text(json.dumps(metadata,indent=2)+'\n');print('Running native policy',label,flush=True);started=time.monotonic()
            with (out/'games'/(label+'.log')).open('w') as log:subprocess.run(command,cwd=repo/'forge-gui-desktop',stdout=log,stderr=subprocess.STDOUT,timeout=360,check=True)
            elapsed=time.monotonic()-started;results[label]=validate(out,label,command,reader,mode,mc);results[label]['processWallSeconds']=elapsed
            if case not in ('timeout','mc-damage'):require(results[label]['status']=='NORMAL','normal control was censored')
            (out/'results.json').write_text(json.dumps(results,indent=2)+'\n');print('Validated',label,results[label]['status'],flush=True)
        if len(modes)==3:
            base=results[case+'-BASE'];prefix=results[case+'-PREFIX'];hashed=results[case+'-HASH4']
            for field in ('engineSha256','aiAndInputsSha256'):require(base[field]==prefix[field],'default prefix behavior/input changed: '+case+' '+field)
            for field in ('engineSha256','nativeAiSha256'):require(base[field]==hashed[field],'hash changed native behavior: '+case+' '+field)
            for value in (prefix,hashed):
                for field in ('rngCalls','rngStateSha256'):require(base['rng'][field]==value['rng'][field],'native RNG changed: '+case+' '+field)
    require(len(results)==12,'incomplete native policy matrix')
    for group in ('sources','productionClassSha256'):require(all(sha(repo/n)==h for n,h in metadata[group].items()),'sources/classes changed during native games')
    require(all(sha(out/'reference-classes'/n)==h for n,h in metadata['referenceClassSha256'].items()),'reference classes changed')
    (out/'results.json').write_text(json.dumps(results,indent=2)+'\n');print('Validated 12 ordinary native-policy runs; Monte Carlo outcomes remain deadline-sensitive',flush=True)


if __name__=='__main__':main()
