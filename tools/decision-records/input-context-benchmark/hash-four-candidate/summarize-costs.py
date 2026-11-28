"""Validate complete private candidate cohorts; omitted input never becomes a healthy speedup."""
import argparse
import json
from pathlib import Path
import statistics
from functools import lru_cache


def require(ok,message):
    if not ok:raise ValueError('hash-four cost cohort: '+message)


def natural(v):return type(v) is int and 0<=v<1<<63


def selected(seed,player,ordinal):
    mask=(1<<64)-1
    def mix(z):
        z=((z^(z>>30))*0xbf58476d1ce4e5b9)&mask
        z=((z^(z>>27))*0x94d049bb133111eb)&mask
        return z^(z>>31)
    return mix(ordinal^mix((seed+player)&mask))&3==0


@lru_cache(maxsize=256)
def selected_count(player,start,stop):return sum(selected(7,player,i) for i in range(start,stop))


def validate_row(row,mode):
    require(isinstance(row,dict),'invalid row')
    for field in ('round','iterations','cpuNanos','allocatedBytes'):
        require(natural(row.get(field)) or field=='round' and type(row.get(field)) is int and row[field]==-1,'invalid '+field)
    require(row['round'] in (-1,0,1,2,3),'wrong round')
    kind=row.get('kind');require(kind in ('FLOOR','GATE','CAPTURE'),'wrong measurement kind')
    n=row['iterations'];require(n==(100000 if kind!='CAPTURE' else 1200 if row.get('sustained') else 32),'wrong window')
    if kind=='FLOOR':return (kind,row['round'])
    require(type(row.get('warmup')) is int and row['warmup']==(20000 if kind=='GATE' else 0 if row.get('sustained') else 8),'wrong warmup')
    if kind=='GATE':
        expected=selected_count(1,20001,120001) if mode=='HASH4' else n
        require(type(row.get('selected')) is int and row['selected']==expected,'gate differs from independent hash')
        return (kind,row['round'])
    workload=row.get('workload');family=row.get('family');sustained=row.get('sustained')
    require(workload in ('SMALL','MULTIPLAYER','CAPPED') and family in ('CAPTURE','NUMBER','ENTITY') and type(sustained) is bool,'wrong fixture/family')
    require(type(row.get('players')) is int and row['players']==(2 if workload=='SMALL' else 4),'wrong player share')
    require(natural(row.get('chooserId')),'invalid long chooser key')
    require(row.get('trainingReady') is False,'training claim')
    expected=selected_count(row['chooserId'],row['warmup']+1,row['warmup']+n+1) if mode=='HASH4' else n
    for field in ('admissions','statuses','omissions'):
        require(isinstance(row.get(field),dict) and all(isinstance(k,str) and natural(v) for k,v in row[field].items()),'invalid '+field)
    admissions=row['admissions'];require(set(admissions)<={'ADMITTED','SAMPLED_OUT'} and admissions.get('ADMITTED',0)==expected and admissions.get('SAMPLED_OUT',0)==n-expected,'wrong admission totals')
    statuses=row['statuses'];require(set(statuses)<={'CAPTURED','PARTIAL','UNAVAILABLE'} and sum(statuses.values())==n,'wrong availability totals')
    omissions=row['omissions'];require(omissions.get('CONTEXT:ADMISSION_SAMPLED',0)==n-expected,'sampled reason differs')
    exhausted=omissions.get('CONTEXT:BUDGET_EXHAUSTED',0)
    require(statuses.get('UNAVAILABLE',0)==n-expected+exhausted,'unavailable work incorrectly labeled')
    if not sustained:require(exhausted==0,'healthy selected capture was exhausted')
    for field in ('callbacks','events','workBefore','workConsumed','remainingWork','writerCharactersIncludingWarmup'):require(natural(row.get(field)),'invalid '+field)
    require(row['callbacks']==(0 if family=='CAPTURE' else n) and row['events']==(0 if family=='CAPTURE' else 2*n),'native lifecycle differs')
    require(row['workBefore']<=256000//row['players'] and row['remainingWork']==row['workBefore']-row['workConsumed'],'budget replenished or invalid debit')
    if row['lastSelectedPolicySha256'] is not None:require(isinstance(row['lastSelectedPolicySha256'],str) and len(row['lastSelectedPolicySha256'])==64 and all(c in '0123456789abcdef' for c in row['lastSelectedPolicySha256']),'invalid policy digest')
    if not sustained:require(row['lastSelectedPolicySha256'] is not None,'healthy selected view absent')
    return (kind,workload,family,sustained,row['round'])


def summarize(documents):
    require(set(documents)=={'BASE','PREFIX','HASH4'},'incomplete mode matrix')
    by_mode={};features={};work={};groups={}
    for mode,document in documents.items():
        require(document.get('scope')=='ISOLATED_V29_HASH4_COST_CANDIDATE' and document.get('mode')==mode and type(document.get('observationSeed')) is int and document['observationSeed']==7 and document.get('trainingReady') is False,'unknown scope/configuration')
        rows=document.get('rows');require(isinstance(rows,list) and len(rows)==100,'incomplete rounds')
        indexed={}
        for row in rows:
            key=validate_row(row,mode);require(key not in indexed,'duplicate round');indexed[key]=row
            if row['kind']=='CAPTURE' and not row['sustained']:
                fixture=(row['workload'],row['family']);digest=row['lastSelectedPolicySha256'];require(features.setdefault(fixture,digest)==digest,'represented features differ')
                admitted=row['admissions'].get('ADMITTED',0);require(admitted>0 and row['workConsumed']%admitted==0,'nonuniform selected work')
                debit=row['workConsumed']//admitted;require(work.setdefault(fixture,debit)==debit,'selected work differs')
            if row['round']>=0:
                group=(mode,row['kind'],row.get('workload'),row.get('family'),row.get('sustained'));groups.setdefault(group,[]).append(row)
        expected={(k,r) for k in ('FLOOR','GATE') for r in range(-1,4)}|{('CAPTURE',w,f,s,r) for w in ('SMALL','MULTIPLAYER','CAPPED') for f in ('CAPTURE','NUMBER','ENTITY') for s in (False,True) for r in range(-1,4)}
        require(set(indexed)==expected,'missing fixture/round');by_mode[mode]=indexed
    for key,row in by_mode['BASE'].items():
        if key[0]=='CAPTURE':
            other=by_mode['PREFIX'][key]
            for field in ('admissions','statuses','omissions','callbacks','events','workBefore','workConsumed','remainingWork','lastSelectedPolicySha256'):
                require(row[field]==other[field],'prefix overlay changed '+field)
            # Existing terminal elapsedNanos values are measured afresh, so their decimal widths can differ.
            bound=0 if row['family']=='CAPTURE' else 18*(row['iterations']+row['warmup'])
            require(abs(row['writerCharactersIncludingWarmup']-other['writerCharactersIncludingWarmup'])<=bound,'writer size exceeds elapsed-width allowance')
    output=[]
    for group,rows in groups.items():
        mode,kind,w,f,s=group;entry=dict(mode=mode,kind=kind,workload=w,family=f,sustained=s,rounds=len(rows))
        for field in ('cpuNanos','allocatedBytes'):
            values=[row[field]/row['iterations'] for row in rows];entry[field+'PerInvocation']=dict(median=statistics.median(values),minimum=min(values),maximum=max(values))
        if kind=='CAPTURE':entry['availability']=[dict(admissions=r['admissions'],statuses=r['statuses'],omissions=r['omissions'],remainingWork=r['remainingWork']) for r in rows]
        output.append(entry)
    return dict(scope='ISOLATED_V29_HASH4_COST_CANDIDATE',trainingReady=False,productionUnchanged=True,measuredRounds=240,discardedRounds=60,groups=output)


def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('directory',type=Path);parser.add_argument('--output',type=Path,required=True);args=parser.parse_args()
    result=summarize({m:json.loads((args.directory/(m+'.json')).read_text()) for m in ('BASE','PREFIX','HASH4')})
    args.output.write_text(json.dumps(result,indent=2)+'\n');print('Validated complete candidate cohort; omitted/exhausted work stays separate from healthy selected costs')


if __name__=='__main__':main()
