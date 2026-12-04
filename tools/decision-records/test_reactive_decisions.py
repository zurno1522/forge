import copy
import json
from pathlib import Path
import tempfile
import unittest

from test_export import module, fixture, linked_fixture, target_provenance_fixture
from test_choice_events import choices_fixture
from test_observation_accounting import with_accounting
from test_combat_choices import combat_fixture


def p(value=None, coverage='COMPLETE', reason=None):
    return dict(coverage=coverage, value=value, reason=reason)


def unavailable(reason='UNSUPPORTED'):
    return p(None, 'UNAVAILABLE', reason)


def reactive_rows(native='NULL_LIST', *, status='COMPLETED', game_status='NORMAL', linked=False):
    rows = linked_fixture('FAILED', game_status) if linked else fixture(game_status, draw=game_status != 'NORMAL')
    rows[0].update(choiceEventSchemaVersion=2, decisionEventSchemaVersion=2, reactivePrioritySchemaVersion=1,
                   priorityObservationAccountingSchemaVersion=1)
    selected = copy.deepcopy(rows[2]['decision']['selectedActions']) if linked else []
    returned = [{k: a[k] for k in ('abilityId','sourceId','kind')} for a in selected]
    rows[2].update(phase='END_OF_TURN')
    rows[2]['decision'] = dict(decisionSchemaVersion=2,decisionType='REACTIVE_PRIORITY_SELECTION',decisionId='0:1',playerId=0,
        origin='ENGINE_PRIORITY',actionExecutionSchemaVersion=1,targetChoiceProvenanceSchemaVersion=1,
        status=status,elapsedNanos=17,admission=dict(schemaVersion=1,policy='FIXED_SHARE_PREFIX_V1',denominator=1,
        observationSeed=None,ordinal=1,status='ADMITTED'),entry=p(dict(turn=1,phase='END_OF_TURN',turnPlayerId=1,
        stackPresence='EMPTY',window='OTHER_END_EMPTY')),nativeReturn=native,
        passCause=('AI_TIMEOUT' if status=='AI_TIMEOUT' else 'UNKNOWN') if native=='NULL_LIST' else None,
        returnedActions=p(returned) if native=='NONNULL_LIST' else None, selectedActions=selected,
        actionLinkCoverage='UNAVAILABLE' if status=='ERROR' else 'COMPLETE',
        candidateCoverage='OBSERVED_REACTIVE_POLICY_WORK_V1',candidates=unavailable(),stages=unavailable(),workerProcedures=unavailable())
    counts = {k:0 for k in module._priority.FIELDS}
    counts.update(entered=1,prepared=1,callbackStarted=1,callbackReturned=status!='ERROR',callbackThrew=status=='ERROR',finished=1,
                  publicationAttempts=1,publicationReturned=1,collectorReceived=1,overflowed=False,scopeComplete=True)
    # Source counters are ints, not JSON booleans.
    counts['callbackReturned']=int(counts['callbackReturned']);counts['callbackThrew']=int(counts['callbackThrew'])
    rows[-1]['priorityObservationAccounting']=dict(schemaVersion=1,scope=module._priority.SCOPE,cutoff='GAME_CAPTURE_CLOSED',gamesAccounted=1,counts=counts)
    return rows


class ReactiveDecisions(unittest.TestCase):
    def export(self, rows, root, name='run', output=None):
        path=root/(name+'.jsonl');path.write_text(''.join(json.dumps(r)+'\n' for r in rows))
        return module.export([path], output), path

    def test_null_empty_prefix_and_linked_returns_have_distinct_rows_and_audits(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            for native,linked in [('NULL_LIST',False),('NONNULL_LIST',False),('NONNULL_LIST',True),('NOT_RETURNED',False)]:
                with self.subTest(native=native,linked=linked):
                    rows=reactive_rows(native,linked=linked,status='ERROR' if native=='NOT_RETURNED' else 'COMPLETED')
                    out=root/(native+str(linked));summary,_=self.export(rows,root,native+str(linked),out)
                    row=json.loads((out/'dataset.jsonl').read_text())
                    self.assertEqual(row['datasetSchemaVersion'],2);self.assertEqual(row['capability'],module._reactive.CAPABILITY)
                    self.assertFalse(row['trainingReady']);self.assertFalse(row['outcomeEligible']);self.assertIsNone(row['outcomeLabel'])
                    self.assertEqual(summary['reactiveDecisionAudit']['nativeReturns'],{native:1})
                    self.assertEqual(summary['selections'],{});self.assertEqual(summary['groups'],[])
                    self.assertEqual((out/'examples.jsonl').read_text(),'')
                    manifest=json.loads((out/'manifest.json').read_text());self.assertEqual(manifest['datasetSchemaVersions'],[2])
                    self.assertNotIn('combatCapabilities',manifest)
                    self.assertEqual(row['actionExecutions'][0]['status'] if linked else None,'FAILED' if linked else None)
            rows=reactive_rows('NONNULL_LIST');d=rows[2]['decision']
            d.update(returnedActions=p([dict(abilityId=7,sourceId=8,kind='SPELL')],'PREFIX','QUESTION_LIMIT'),actionLinkCoverage='UNAVAILABLE')
            summary,_=self.export(rows,root,'prefix');self.assertEqual(summary['reactiveDecisionAudit']['returnCardinalities'],{'PREFIX:1':1})
            self.assertEqual(summary['reactiveDecisionAudit']['passCauses'],{})
            refused=reactive_rows('NONNULL_LIST');refused[2]['decision'].update(
                returnedActions=p([dict(abilityId=7,sourceId=8,kind='SPELL')]),actionLinkCoverage='UNAVAILABLE')
            summary,_=self.export(refused,root,'refused-aliases')
            self.assertEqual(summary['reactiveDecisionAudit']['returnCardinalities'],{'1':1})
            self.assertEqual(summary['reactiveDecisionAudit']['aliasCoverage'],{'UNAVAILABLE':1})
            self.assertEqual(summary['reactiveDecisionAudit']['passCauses'],{})

    def test_outer_timeout_and_inner_worker_failure_do_not_replace_each_other(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);rows=reactive_rows('NULL_LIST',game_status='TIMEOUT')
            rows[2]['decision']['passCause']='EVALUATION_ERROR'
            rows[2]['decision']['workerProcedures']=p([dict(ordinal=1,getOutcome='ERROR',workerOutcome='THREW',cancelRequested=True,
                joinInterrupted=False,aliveAtCheck=None,stopAttempted=None,stopUnsupported=None)])
            summary,_=self.export(rows,root)
            audit=summary['reactiveDecisionAudit'];self.assertEqual(audit['nativeStatuses'],{'COMPLETED':1})
            self.assertEqual(audit['innerGetOutcomes'],{'ERROR':1});self.assertEqual(audit['passCauses'],{'EVALUATION_ERROR':1})
            outer=reactive_rows('NULL_LIST',status='AI_TIMEOUT');summary,_=self.export(outer,root,'outer')
            self.assertEqual(summary['reactiveDecisionAudit']['nativeStatuses'],{'AI_TIMEOUT':1})

    def test_entry_windows_and_legacy_exclusion_follow_facts_not_search_configuration(self):
        cases=[('UPKEEP',0,'EMPTY','OWN_PREMAIN_EMPTY'),('COMBAT_DAMAGE',0,'EMPTY','OWN_COMBAT_EMPTY'),
               ('COMBAT_DECLARE_BLOCKERS',1,'EMPTY','OTHER_COMBAT_EMPTY'),('END_OF_TURN',1,'EMPTY','OTHER_END_EMPTY'),
               ('MAIN1',1,'EMPTY','OTHER_EMPTY'),('MAIN1',0,'NONEMPTY','STACK_PRIORITY'),('MAIN2',0,'UNKNOWN','UNKNOWN')]
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            for index,(phase,turn,presence,window) in enumerate(cases):
                rows=reactive_rows();rows[2]['decision']['entry']['value'].update(phase=phase,turnPlayerId=turn,stackPresence=presence,window=window)
                summary,_=self.export(rows,root,str(index));self.assertEqual(summary['reactiveDecisionAudit']['windows'],{window:1})
            rows=reactive_rows();rows[2]['decision']['entry']['value'].update(phase='MAIN1',turnPlayerId=0,window='OTHER_EMPTY')
            with self.assertRaisesRegex(module.InvalidData,'legacy own-main'):self.export(rows,root,'legacy')

    def test_full_and_filtered_streams_retain_identical_parent_action_data_and_receipts(self):
        full=reactive_rows('NONNULL_LIST',linked=True)
        full.insert(1,dict(type='SHUFFLE',player=dict(id=0)))
        for index,row in enumerate(full[1:-1],1):row.update(game=1,eventIndex=index)
        filtered=[copy.deepcopy(r) for r in full if r['type']!='SHUFFLE']
        filtered[0].update(streamKind='AI_DECISIONS',eventIndexMode='SHARED_WITH_GAME_TRACE')
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);a=root/'full';b=root/'filtered'
            first,_=self.export(full,root,'full',a);second,_=self.export(filtered,root,'filtered',b)
            for name in ('dataset.jsonl','examples.jsonl','validation.json'):
                self.assertEqual((a/name).read_bytes(),(b/name).read_bytes())
            self.assertEqual(first['reactiveDecisionAudit'],second['reactiveDecisionAudit'])
            self.assertEqual(first['priorityObservationAccounting'],second['priorityObservationAccounting'])

    def test_native_candidate_stage_and_worker_algebras_preserve_unknowns(self):
        rows=reactive_rows();d=rows[2]['decision']
        d['candidates']=p([dict(ordinal=1,abilityId=None,sourceId=None,point='PRE_FILTER',opinion=None,
                                checks=dict(canPlay='NOT_REACHED',canTarget='UNKNOWN',canPay='UNKNOWN'))])
        d['stages']=p([dict(point='SEARCH_MODE',body=dict(mode='END_STEP')),
                       dict(point='SEARCH_RESULT',body=dict(hold=True,decidedByRollouts=False,reason='hold'))])
        d['passCause']='SEARCH_HOLD'
        with tempfile.TemporaryDirectory() as directory:
            summary,_=self.export(rows,Path(directory));self.assertEqual(summary['reactiveDecisionAudit']['passCauses'],{'SEARCH_HOLD':1})
        for field,mutate in [('checks',lambda d:d['candidates']['value'][0]['checks'].update(canPay='LEGAL')),
                            ('opinion',lambda d:d['candidates']['value'][0].update(opinion='UNKNOWN_AI_ENUM')),
                            ('binding',lambda d:d['candidates']['value'][0].update(abilityId=7)),
                            ('stage',lambda d:d['stages']['value'][0]['body'].update(extra=True)),
                            ('utf16',lambda d:d['stages']['value'][1]['body'].update(reason='\U0001f600'*129)),
                            ('surrogate',lambda d:d['stages']['value'][1]['body'].update(reason='\ud800'))]:
            with self.subTest(field=field),tempfile.TemporaryDirectory() as directory:
                invalid=copy.deepcopy(rows);mutate(invalid[2]['decision'])
                with self.assertRaises(module.InvalidData):self.export(invalid,Path(directory))

    def test_status_alias_membership_boolean_and_scope_contradictions_refuse_before_outputs(self):
        changes=[lambda d:d.update(status='AI_TIMEOUT'),lambda d:d.update(nativeReturn='NOT_RETURNED'),
                 lambda d:d.update(passCause='AI_TIMEOUT'),lambda d:d.update(decisionSchemaVersion=True),
                 lambda d:d.update(inputContext={}),lambda d:d.update(decisionId='1:1'),lambda d:d.update(decisionId='0:1:extra'),
                 lambda d:d.update(actionLinkCoverage='UNAVAILABLE'),
                 lambda d:d['selectedActions'][0].update(sourceId=9),lambda d:d['selectedActions'][0].update(abilityId=True),
                 lambda d:d['selectedActions'][0].update(actionId='0:1:9'),
                 lambda d:d['returnedActions'].update(coverage='PREFIX',reason='PREFIX_LIMIT'),
                 lambda d:d['returnedActions'].update(value=[dict(abilityId=7,sourceId=8,kind='SPELL')]*64)]
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            for index,change in enumerate(changes):
                with self.subTest(change=index):
                    rows=reactive_rows('NONNULL_LIST',linked=True);change(rows[2]['decision']);out=root/('out'+str(index))
                    with self.assertRaises(module.InvalidData):self.export(rows,root,str(index),out)
                    self.assertFalse(out.exists())
            rows=reactive_rows('NONNULL_LIST',linked=True);d=rows[2]['decision']
            d['returnedActions']['value'][0]['abilityId']=1;d['selectedActions'][0]['abilityId']=True
            with self.assertRaisesRegex(ValueError,'invalid action reference'):
                module._reactive.validate(rows[2],dict(start={},players={0:1,1:2}))

    def test_sampled_or_unissued_tickets_never_claim_optional_capture_or_aliases(self):
        rows=reactive_rows('NONNULL_LIST');d=rows[2]['decision']
        d['admission']=dict(schemaVersion=1,policy=None,denominator=None,observationSeed=None,ordinal=None,status='UNESTABLISHED')
        d.update(entry=unavailable('INTERRUPTED'),returnedActions=unavailable('INTERRUPTED'),actionLinkCoverage='UNAVAILABLE')
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);self.export(rows,root)
            for field in ('entry','candidates','stages','workerProcedures'):
                invalid=copy.deepcopy(rows);invalid[2]['decision'][field]=p([])
                with self.assertRaises(module.InvalidData):self.export(invalid,root,field)

    def test_real_action_and_execution_choice_links_do_not_require_main_phase_assessments(self):
        rows=reactive_rows('NONNULL_LIST',linked=True)
        children=[copy.deepcopy(r) for r in choices_fixture(action=True) if r['type']=='AI_SUBORDINATE_CHOICE']
        rows[4:4]=children
        with_accounting(rows);rows[0]['choiceEventSchemaVersion']=2
        for index,row in enumerate(rows[1:-1],1):row.update(eventIndex=index)
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);summary,_=self.export(rows,root)
            self.assertEqual(summary['reactiveDecisionAudit']['actionExecutionStatuses'],{'FAILED':1})
            self.assertEqual(summary['standaloneChoiceRecords'],1)
            self.assertEqual(summary['observationAccounting']['counts']['entered'],1)
            self.assertEqual(summary['priorityObservationAccounting']['counts']['entered'],1)
            invalid=copy.deepcopy(rows);invalid[3]['execution']['decisionId']='missing'
            with self.assertRaises(module.InvalidData):self.export(invalid,root,'wrong')
            planning=copy.deepcopy(rows)
            start=next(r['choice'] for r in planning if r['type']=='AI_SUBORDINATE_CHOICE' and r['choice']['status']=='STARTED')
            start['actionId']=None
            with self.assertRaisesRegex(module.InvalidData,'reactive planning-child'):
                self.export(planning,root,'unsupported-planning')

    def test_reactive_stack_links_preserve_unknown_origins_and_refuse_borrowed_legacy_choices(self):
        rows=target_provenance_fixture();new=reactive_rows('NONNULL_LIST',linked=True)
        rows[0].update({k:new[0][k] for k in ('choiceEventSchemaVersion','decisionEventSchemaVersion','reactivePrioritySchemaVersion','priorityObservationAccountingSchemaVersion')})
        rows[2]['decision']=new[2]['decision']
        rows[2]['decision']['entry']['value'].update(phase='MAIN1',stackPresence='NONEMPTY',window='STACK_PRIORITY')
        rows[-1]['priorityObservationAccounting']=new[-1]['priorityObservationAccounting']
        original=copy.deepcopy(rows[4]['targetChoiceProvenance']['abilities'][0]['targetChoices'][0])
        rows[4]['targetChoiceProvenance']['abilities'][0]['targetChoices']=[None]
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);out=root/'out';summary,_=self.export(rows,root,output=out)
            row=json.loads((out/'dataset.jsonl').read_text())
            self.assertEqual(row['actionExecutions'][0]['engineEvents'][0]['targetChoiceProvenance']['abilities'][0]['targetChoices'],[None])
            self.assertEqual(summary['reactiveDecisionAudit']['targetOriginAvailability'],{'SNAPSHOT_OBSERVED':1,'UNKNOWN':1})
            rows[4]['targetChoiceProvenance']['abilities'][0]['targetChoices']=[original]
            with self.assertRaisesRegex(module.InvalidData,'no exact selected-candidate choice'):self.export(rows,root,'borrowed')

    def test_mixed_rows_keep_legacy_shape_examples_and_container_versions(self):
        rows=reactive_rows();legacy=fixture()[2];rows[2]['decision']['decisionId']='0:2';rows.insert(2,legacy)
        for index,row in enumerate(rows[1:-1],1):row.update(eventIndex=index)
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);out=root/'export';summary,_=self.export(rows,root,output=out)
            data=[json.loads(l) for l in (out/'dataset.jsonl').read_text().splitlines()]
            self.assertEqual([r['datasetSchemaVersion'] for r in data],[1,2]);self.assertNotIn('capability',data[0])
            self.assertEqual([json.loads(l)['datasetSchemaVersion'] for l in (out/'examples.jsonl').read_text().splitlines()],[1])
            self.assertEqual(summary['legacyDecisionRecords'],1);self.assertEqual(summary['reactiveDecisionAudit']['parents'],1)
            self.assertEqual(json.loads((out/'manifest.json').read_text())['datasetSchemaVersions'],[1,2])

    def test_required_declared_capability_and_root_ledger_are_not_borrowed_from_combat(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            for index,key in enumerate(('reactivePrioritySchemaVersion','priorityObservationAccountingSchemaVersion','decisionEventSchemaVersion')):
                rows=reactive_rows();rows[0].pop(key)
                with self.assertRaises(module.InvalidData):self.export(rows,root,str(index))
            rows=reactive_rows();rows[0]['reactivePrioritySchemaVersion']=True
            with self.assertRaises(module.InvalidData):self.export(rows,root,'boolean')
            rows=reactive_rows();rows[-1].pop('priorityObservationAccounting')
            with self.assertRaises(module.InvalidData):self.export(rows,root,'missing-ledger')

    def test_reactive_and_combat_capabilities_keep_distinct_parents_evidence_and_ledgers(self):
        rows=combat_fixture();reactive=reactive_rows()
        rows[0].update({k:reactive[0][k] for k in ('decisionEventSchemaVersion','reactivePrioritySchemaVersion','priorityObservationAccountingSchemaVersion')})
        decision=next(r for r in rows if r['type']=='AI_DECISION');decision.update(reactive[2])
        rows[-1]['priorityObservationAccounting']=reactive[-1]['priorityObservationAccounting']
        for index,row in enumerate(rows[1:-1],1):row.update(eventIndex=index)
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);out=root/'out';summary,_=self.export(rows,root,output=out)
            self.assertEqual(summary['reactiveDecisionAudit']['parents'],1)
            self.assertEqual(summary['combatChoiceAudit']['records'],1)
            self.assertEqual(summary['observationAccounting']['choiceEvidence']['counts']['collectorReceived'],2)
            self.assertEqual(summary['priorityObservationAccounting']['counts']['collectorReceived'],1)
            manifest=json.loads((out/'manifest.json').read_text())
            self.assertEqual(manifest['reactiveCapabilities'],[module._reactive.CAPABILITY])
            self.assertEqual(manifest['combatCapabilities'],[module._combat.CAPABILITY])

    def test_root_ledger_is_fixed_bounded_and_reconciles_actual_receipts(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            for index,change in enumerate([dict(collectorReceived=0),dict(finished=0),dict(callbackReturned=2),dict(entered=True),
                                            dict(publicationReturned=2),dict(extra=0),dict(entered=2),dict(overflowed=1)]):
                rows=reactive_rows();rows[-1]['priorityObservationAccounting']['counts'].update(change)
                with self.subTest(change=change),self.assertRaises(module.InvalidData):self.export(rows,root,str(index))
            rows=reactive_rows();counts=rows[-1]['priorityObservationAccounting']['counts']
            counts.update(entered=2,callbackStarted=2,scopeComplete=False)
            summary,_=self.export(rows,root,'in-flight');audit=summary['priorityObservationAccounting']
            self.assertEqual(audit['invocationsInFlightAtCutoffs'],1);self.assertIsNone(audit['preparedParentsMissingAtCutoffs'])
            counts.update(entered=(1<<63)-1,callbackStarted=(1<<63)-1,finished=(1<<63)-1,prepared=(1<<63)-1,publicationAttempts=(1<<63)-1,
                          callbackReturned=(1<<63)-1,overflowed=True,scopeComplete=True)
            summary,_=self.export(rows,root,'saturated');self.assertTrue(summary['priorityObservationAccounting']['overflowed'])
            self.assertIsNone(summary['priorityObservationAccounting']['invocationsInFlightAtCutoffs'])

    def test_no_start_cutoff_and_publication_failure_do_not_invent_passes_or_lost_receipts(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);rows=reactive_rows(game_status='TIMEOUT')
            rows=[r for r in rows if r['type'] not in ('GAME_STARTED','AI_DECISION')]
            counts=rows[-1]['priorityObservationAccounting']['counts']
            for key in module._priority.FIELDS:counts[key]=0
            for index,row in enumerate(rows[1:-1],1):row.update(eventIndex=index)
            out=root/'cutoff';summary,_=self.export(rows,root,'cutoff',out)
            self.assertEqual(summary['reactiveDecisionAudit']['parents'],0)
            self.assertEqual(summary['reactiveDecisionAudit']['passCauses'],{})
            self.assertEqual((out/'dataset.jsonl').read_text(),'')
            self.assertEqual(json.loads((out/'manifest.json').read_text())['datasetSchemaVersions'],[])
            rows=reactive_rows(game_status='EXCEPTION');counts=rows[-1]['priorityObservationAccounting']['counts']
            counts.update(publicationReturned=0,observationFailures=1)
            summary,_=self.export(rows,root,'publication')
            self.assertEqual(summary['priorityObservationAccounting']['counts']['collectorReceived'],1)
            self.assertEqual(summary['priorityObservationAccounting']['counts']['publicationReturned'],0)
            self.assertEqual(summary['priorityObservationAccounting']['preparedParentsMissingAtCutoffs'],0)

    def test_invalid_late_ledger_in_mixed_inputs_preserves_existing_artifacts(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);old=root/'old.jsonl';old.write_text(''.join(json.dumps(r)+'\n' for r in fixture()))
            rows=reactive_rows();rows[-1]['priorityObservationAccounting']['counts']['collectorReceived']=0
            new=root/'bad.jsonl';new.write_text(''.join(json.dumps(r)+'\n' for r in rows));out=root/'out';out.mkdir()
            saved={name:('existing '+name).encode() for name in ('dataset.jsonl','manifest.json','coverage.md')}
            for name,data in saved.items():(out/name).write_bytes(data)
            with self.assertRaises(module.InvalidData):module.export([old,new],out)
            self.assertEqual({p.name:p.read_bytes() for p in out.iterdir()},saved)


if __name__=='__main__':unittest.main()
