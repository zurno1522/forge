"""Validate the separate installed/recompiled/candidate prefix diagnostic, without pooling hash costs."""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path
import statistics

HERE=Path(__file__).resolve().parent
SPEC=importlib.util.spec_from_file_location('prefix_gate_costs',HERE/'hash-four-candidate/summarize-costs.py')
costs=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(costs)


def summarize(documents):
    costs.require(set(documents)=={'INSTALLED','RECOMPILED','CANDIDATE'},'incomplete prefix control matrix')
    indexed={};groups=[]
    expected={(k,r) for k in ('FLOOR','GATE') for r in range(-1,4)}|{('CAPTURE',w,f,s,r) for w in ('SMALL','MULTIPLAYER','CAPPED') for f in ('CAPTURE','NUMBER','ENTITY') for s in (False,True) for r in range(-1,4)}
    for label,doc in documents.items():
        mode='PREFIX' if label=='CANDIDATE' else 'BASE'
        costs.require(doc.get('scope')=='ISOLATED_V29_HASH4_COST_CANDIDATE' and doc.get('mode')==mode and doc.get('trainingReady') is False and type(doc.get('observationSeed')) is int and doc['observationSeed']==7,'invalid diagnostic producer scope')
        costs.require(isinstance(doc.get('rows'),list) and len(doc['rows'])==100,'incomplete diagnostic rounds')
        rows={};per_group={}
        for row in doc['rows']:
            key=costs.validate_row(row,mode);costs.require(key not in rows,'duplicate diagnostic round');rows[key]=row
            if row['round']>=0:
                group=(row['kind'],row.get('workload'),row.get('family'),row.get('sustained'));per_group.setdefault(group,[]).append(row)
        costs.require(set(rows)==expected,'missing diagnostic fixture');indexed[label]=rows
        for key,rs in per_group.items():
            kind,w,f,s=key;entry=dict(label=label,kind=kind,workload=w,family=f,sustained=s,rounds=len(rs))
            for field in ('cpuNanos','allocatedBytes'):
                values=[r[field]/r['iterations'] for r in rs];entry[field+'PerInvocation']=dict(median=statistics.median(values),minimum=min(values),maximum=max(values))
            groups.append(entry)
    for key,row in indexed['INSTALLED'].items():
        if key[0]!='CAPTURE':continue
        for label in ('RECOMPILED','CANDIDATE'):
            other=indexed[label][key]
            for field in ('admissions','statuses','omissions','callbacks','events','workBefore','workConsumed','remainingWork','lastSelectedPolicySha256'):
                costs.require(row[field]==other[field],'prefix diagnostic semantics differ: '+field)
            bound=0 if row['family']=='CAPTURE' else 18*(row['iterations']+row['warmup'])
            costs.require(abs(row['writerCharactersIncludingWarmup']-other['writerCharactersIncludingWarmup'])<=bound,'diagnostic writer size differs')
    return dict(scope='V29_PREFIX_RECOMPILATION_DIAGNOSTIC',trainingReady=False,groups=groups,measuredRounds=240,discardedRounds=60,prefixSemanticsMatch=True)


def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('directory',type=Path);p.add_argument('--output',type=Path,required=True);args=p.parse_args()
    meta=json.loads((args.directory/'metadata.json').read_text());costs.require(meta['scope']=='V29_PREFIX_RECOMPILATION_DIAGNOSTIC' and meta['trainingReady'] is False,'invalid diagnostic metadata')
    costs.require(set(meta['bytecode'])=={'INSTALLED','RECOMPILED','CANDIDATE'} and meta['captureExecutableDisassemblyIdentical'] is True,'builder bytecode differs')
    for label,h in meta['bytecode'].items():costs.require(hashlib.sha256((args.directory/(label+'-capture-bytecode.txt')).read_bytes()).hexdigest()==h,'builder disassembly receipt differs')
    costs.require(len(set(meta['bytecode'].values()))==1,'builder disassembly hashes differ')
    result=summarize({label:json.loads((args.directory/(label+'.json')).read_text()) for label in meta['bytecode']});args.output.write_text(json.dumps(result,indent=2)+'\n');print('Validated separate prefix diagnostic; no overhead-equivalence percentage inferred')


if __name__=='__main__':main()
