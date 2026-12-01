import copy
import json
import tempfile
import unittest
from pathlib import Path
from unittest import mock

from test_export import fixture, module
from test_choice_events import choices_fixture
from test_observation_accounting import FIELDS


def p(value): return dict(coverage='COMPLETE', value=value, reason=None)
def unavailable(reason='BUDGET_EXHAUSTED'): return dict(coverage='UNAVAILABLE', value=None, reason=reason)
def card(i): return dict(type='CARD', id=i)
def player(i): return dict(type='PLAYER', id=i)


def restamp(rows):
    for index, row in enumerate(rows[1:-1], 1): row.update(game=1, eventIndex=index)
    return rows


def account(rows, partial=False):
    starts = [r['choice'] for r in rows if r['type'] == 'AI_SUBORDINATE_CHOICE' and r['choice']['status'] == 'STARTED']
    terminals = {r['choice']['choiceId']:r['choice'] for r in rows if r['type'] == 'AI_SUBORDINATE_CHOICE' and r['choice']['status'] in ('COMPLETED', 'ERROR', 'DECLINED')}
    cells = {}
    for start in starts:
        row = cells.setdefault(start['boundary'], dict.fromkeys(FIELDS, 0))
        for name in ('entered', 'prepared', 'callbackStarted', 'startAttempts', 'startReturned'): row[name] += 1
        terminal = terminals.get(start['choiceId'])
        if terminal is not None:
            for name in ('terminalAttempts', 'terminalReturned', 'finished'): row[name] += 1
            row['callbackThrew' if terminal['status'] == 'ERROR' else 'callbackReturned'] += 1
    evidence = sum(r['type'] == 'AI_SUBORDINATE_CHOICE' and r['choice']['status'] == 'EVIDENCE' for r in rows)
    rows[-1]['observationAccounting'] = dict(schemaVersion=2, scope='ORIGINAL_AI_STANDALONE_CALLBACKS', cutoff='GAME_CAPTURE_CLOSED', gamesAccounted=1,
        counts=dict(closed=True, overflowed=False, scopeComplete=not partial, boundaries=cells,
            collectorStarts=len(starts), collectorTerminals=len(terminals),
            choiceEvidence=dict(attempts=evidence, returned=evidence, collectorReceived=evidence, overflowed=False, scopeComplete=not partial)))
    return rows


def combat_fixture(family='ATTACK_DECLARATION'):
    rows = fixture(); rows[0].update(choiceEventSchemaVersion=2, combatChoiceSchemaVersion=1, observationAccountingSchemaVersion=2)
    boundary, origins, subject_kind = module._combat.FAMILIES[family]
    origin = sorted(origins)[0]
    turn_player = 0 if family in ('BLOCK_DECLARATION', 'ATTACKER_ORDER') else 1
    phase = 'COMBAT_DECLARE_ATTACKERS' if family == 'ATTACK_DECLARATION' else 'COMBAT_DAMAGE' if family == 'DAMAGE_ALLOCATION' else 'COMBAT_DECLARE_BLOCKERS'
    start = dict(choiceSchemaVersion=2, choiceId='choice:100', status='STARTED', choiceType=family, boundary=boundary,
        chooserPlayerId=1, chooserKind='AI', subject=player(1) if subject_kind == 'PLAYER' else card(10),
        origin=origin, parentChoiceId=None, entry=p(dict(turn=1, phase=phase, turnPlayerId=turn_player)),
        admission=dict(schemaVersion=1, policy='FIXED_SHARE_PREFIX_V1', denominator=1, observationSeed=None, ordinal=1, status='ADMITTED'))
    if family in module._combat.DECLARATIONS:
        start['request'] = p(dict(assignment=p([])))
        edges = [dict(attacker=card(10), defender=player(0))] if family == 'ATTACK_DECLARATION' else [dict(blocker=card(20), attacker=card(10))]
        result = p(dict(kind='ASSIGNMENT', assignment=p(edges)))
        observed = dict(tag='ENGINE_COMMIT', body=dict(eventType='ATTACKERS_DECLARED' if family == 'ATTACK_DECLARATION' else 'BLOCKERS_DECLARED', assignment=p(edges)))
        close_outcome = 'COMMITTED'
    elif family in ('BLOCKER_ORDER', 'ATTACKER_ORDER'):
        start['request'] = p(dict(offered=p([card(20), card(21)])))
        result = p(dict(kind='SEQUENCE', items=p([card(21), card(20)])))
        observed = dict(tag='ENGINE_APPLICATION', body=dict(outcome='ORDER_APPLIED')); close_outcome = 'APPLIED'
    elif family == 'BLOCKER_INSERTION':
        start['request'] = p(dict(newBlocker=card(22), priorOrder=p([card(20), card(21)])))
        result = p(dict(kind='SEQUENCE', items=p([card(20), card(22), card(21)])))
        observed = dict(tag='ENGINE_APPLICATION', body=dict(outcome='ORDER_APPLIED')); close_outcome = 'APPLIED'
    else:
        start['request'] = p(dict(opposition=p([card(20)]), remaining=p([card(10)]), damage=3,
            defender=player(0), overrideOrder=False, step='NORMAL', side='ATTACKER'))
        result = p(dict(kind='MAP', entries=p([dict(recipient=dict(kind='CARD', card=card(20)), amount=1),
            dict(recipient=dict(kind='DEFENDER'), amount=2)])))
        observed = dict(tag='ENGINE_APPLICATION', body=dict(outcome='DAMAGE_MAP_APPLIED')); close_outcome = 'APPLIED'
    end = dict(choiceSchemaVersion=2, choiceId=start['choiceId'], status='COMPLETED', result=result, elapsedNanos=12)
    evidence = [dict(choiceSchemaVersion=2, choiceId=start['choiceId'], status='EVIDENCE', ordinal=1, **observed),
        dict(choiceSchemaVersion=2, choiceId=start['choiceId'], status='EVIDENCE', ordinal=2, tag='ENGINE_CLOSE', body=dict(outcome=close_outcome, omittedEvidence=0))]
    rows[2:2] = [dict(type='AI_SUBORDINATE_CHOICE', turn=1, phase=phase, choice=c) for c in [start, end, *evidence]]
    return account(restamp(rows))


def packets(rows): return [r for r in rows if r['type'] == 'AI_SUBORDINATE_CHOICE']


class CombatChoiceTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(); self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name); self.number = 0

    def write(self, rows):
        self.number += 1; source = self.root / f'input-{self.number}.jsonl'
        source.write_text(''.join(json.dumps(row)+'\n' for row in rows)); return source

    def export(self, rows):
        source = self.write(rows); out = self.root / f'out-{self.number}'
        summary = module.export([source], out)
        return summary, [json.loads(line) for line in (out/'choices.jsonl').read_text().splitlines()], out

    def rejected(self, rows):
        source = self.write(rows); out = self.root / f'rejected-{self.number}'
        with self.assertRaises(module.InvalidData): module.export([source], out)
        self.assertFalse(out.exists() and any(out.iterdir()), 'Malformed source published partial artifacts')

    def test_all_six_families_export_native_lifecycle_without_policy_or_spell_fields(self):
        for family in module._combat.FAMILIES:
            with self.subTest(family=family):
                summary, rows, out = self.export(combat_fixture(family))
                row = rows[0]
                self.assertEqual(row['choiceDatasetSchemaVersion'], 2); self.assertFalse(row['trainingReady'])
                self.assertFalse(row['censored']); self.assertEqual(len(row['evidence']), 2)
                self.assertEqual(summary['observationAccounting']['collector'], dict(collectorStarts=1, collectorTerminals=1))
                self.assertEqual(summary['observationAccounting']['choiceEvidence']['counts']['collectorReceived'], 2)
                self.assertEqual(summary['combatChoiceAudit']['policyProjection'], 'UNSUPPORTED')
                for field in ('abilityId', 'sourceId', 'inputContext', 'options', 'stage', 'decisionId', 'actionId'):
                    self.assertNotIn(field, row['start']['choice'])
                manifest = json.loads((out/'manifest.json').read_text())
                self.assertEqual(manifest['choiceDatasetSchemaVersion'], 2)
                self.assertEqual(manifest['choiceDatasetSchemaVersions'], [2])

    def test_permutation_insertion_and_invalid_native_returns_are_diagnostics(self):
        for family in ('BLOCKER_ORDER', 'ATTACKER_ORDER', 'BLOCKER_INSERTION'):
            rows = combat_fixture(family)
            self.assertIn(self.export(rows)[1][0]['diagnosticValidation']['orderCheck'], ('VALID_PERMUTATION', 'VALID_INSERTION'))
            end = packets(rows)[1]['choice']; end['result']['value']['items']['value'] = [card(20), card(20)]
            row = self.export(rows)[1][0]
            self.assertEqual(row['diagnosticValidation']['orderCheck'], 'INVALID_NATIVE_RETURN')
            self.assertEqual(row['terminal']['choice']['result'], end['result'])
        rows = combat_fixture('BLOCKER_ORDER'); packets(rows)[1]['choice']['result'] = p(dict(kind='NULL'))
        self.assertEqual(self.export(rows)[1][0]['diagnosticValidation']['orderCheck'], 'INVALID_NATIVE_RETURN')
        rows = combat_fixture('BLOCKER_ORDER')
        packets(rows)[0]['choice']['request']['value']['offered']['value'] = [card(20), card(20)]
        self.assertEqual(self.export(rows)[1][0]['diagnosticValidation']['orderCheck'], 'UNPROVEN')

    def test_null_defer_empty_map_and_unavailable_result_remain_distinct(self):
        for result, expected, application, close in [(p(dict(kind='DEFER')), 'DEFERRED', 'DAMAGE_DEFERRED', 'DEFERRED'),
                (p(dict(kind='MAP', entries=p([]))), 'OBSERVED_MAP', 'DAMAGE_MAP_APPLIED', 'APPLIED'),
                (unavailable(), 'UNPROVEN', 'DAMAGE_DEFERRED', 'DEFERRED')]:
            rows = combat_fixture('DAMAGE_ALLOCATION'); records = packets(rows)
            records[1]['choice']['result'] = result; records[2]['choice']['body']['outcome'] = application
            records[3]['choice']['body']['outcome'] = close
            row = self.export(rows)[1][0]
            self.assertEqual(row['diagnosticValidation']['allocationCheck'], expected)
            self.assertEqual(row['terminal']['choice']['result'], result)
        rows = combat_fixture('DAMAGE_ALLOCATION'); packets(rows)[1]['choice']['result'] = p(dict(kind='DEFER'))
        self.rejected(rows)

    def test_defender_null_key_and_negative_amount_are_not_repaired_or_stream_corruption(self):
        rows = combat_fixture('DAMAGE_ALLOCATION'); records = packets(rows)
        records[0]['choice']['request']['value']['defender'] = None
        records[1]['choice']['result']['value']['entries']['value'][1]['amount'] = -1
        row = self.export(rows)[1][0]
        self.assertEqual(row['diagnosticValidation']['issues'], ['UNBOUND_DEFENDER', 'NEGATIVE_AMOUNT'])
        self.assertEqual(row['terminal']['choice']['result']['value']['entries']['value'][1]['amount'], -1)

    def test_close_outcome_cannot_turn_a_deferred_native_return_into_an_applied_map(self):
        for kind, application, bad_close in [('DEFER', 'DAMAGE_DEFERRED', 'APPLIED'),
                                             ('MAP', 'DAMAGE_MAP_APPLIED', 'DEFERRED')]:
            rows = combat_fixture('DAMAGE_ALLOCATION'); records = packets(rows)
            if kind == 'DEFER': records[1]['choice']['result'] = p(dict(kind='DEFER'))
            records[2]['choice']['body']['outcome'] = application
            records[-1]['choice']['body']['outcome'] = bad_close
            self.rejected(rows)
            # A missing return projection still cannot contradict observed consumption.
            records[1]['choice']['result'] = unavailable()
            self.rejected(rows)

    def test_partial_request_result_and_exact_prefix_cap_cannot_become_complete(self):
        rows = combat_fixture('BLOCKER_ORDER'); records = packets(rows)
        values = [card(i) for i in range(128)]
        prefix = dict(coverage='PREFIX', value=values, reason='PREFIX_LIMIT')
        records[0]['choice']['request'] = dict(coverage='PREFIX', value=dict(offered=prefix), reason='PREFIX_LIMIT')
        records[1]['choice']['result'] = dict(coverage='PREFIX', value=dict(kind='SEQUENCE', items=copy.deepcopy(prefix)), reason='PREFIX_LIMIT')
        row = self.export(rows)[1][0]
        self.assertEqual(row['diagnosticValidation']['orderCheck'], 'UNPROVEN')
        self.assertIn('INCOMPLETE_REQUEST', row['diagnosticValidation']['issues'])
        bad = copy.deepcopy(rows); packets(bad)[0]['choice']['request'] = p(dict(offered=p(values)))
        self.rejected(bad)
        bad = copy.deepcopy(rows); packets(bad)[1]['choice']['result']['value']['items']['value'].append(card(999))
        self.rejected(bad)
        bad = copy.deepcopy(rows); packets(bad)[0]['choice']['request']['coverage'] = 'COMPLETE'; packets(bad)[0]['choice']['request']['reason'] = None
        self.rejected(bad)

    def test_sampler_and_counter_overflow_refuse_graphs_but_preserve_native_completion(self):
        for status in ('SAMPLED_OUT', 'COUNTER_OVERFLOW'):
            rows = combat_fixture(); records = packets(rows); start = records[0]['choice']
            a = start['admission']; a['status'] = status
            reason = 'COUNTER_OVERFLOW' if status == 'COUNTER_OVERFLOW' else 'ADMISSION_SAMPLED'
            if status == 'COUNTER_OVERFLOW': a['ordinal'] = None
            else:
                a.update(policy='HASH_THINNED_V1', denominator=4, observationSeed=17)
                a['ordinal'] = next(i for i in range(1, 100) if not module._combat._admissions.hash_selected(17, 1, i))
            start['entry'] = unavailable(reason); start['request'] = unavailable(reason)
            records[1]['choice']['result'] = unavailable(reason)
            records[2]['choice']['body']['assignment'] = unavailable(reason)
            row = self.export(rows)[1][0]
            self.assertEqual(row['status'], 'COMPLETED'); self.assertFalse(row['trainingReady'])
            bad = copy.deepcopy(rows); packets(bad)[0]['choice']['request'] = p(dict(assignment=p([])))
            self.rejected(bad)
        rows = combat_fixture(); packets(rows)[0]['choice']['admission'].update(policy='HASH_THINNED_V1', denominator=4, observationSeed=17)
        a = packets(rows)[0]['choice']['admission']; a['ordinal'] = next(i for i in range(1, 100) if not module._combat._admissions.hash_selected(17, 1, i))
        self.rejected(rows)

    def test_worker_expiry_and_overlapping_cancellation_are_evidence_not_native_timeout(self):
        rows = combat_fixture(); records = packets(rows)
        body = dict(coverage='PREFIX', totalTasks=3, enrolled=2,
            states=dict(NOT_STARTED=0, RUNNING=0, RETURNED=1, EXPIRED=1, THREW=0), futureCancelled=1, waitInterrupted=False, reason='PREFIX_LIMIT')
        worker = dict(type='AI_SUBORDINATE_CHOICE', choice=dict(choiceSchemaVersion=2, choiceId='choice:100', status='EVIDENCE', ordinal=1, tag='WORKERS', body=body))
        rows.insert(rows.index(records[1]), worker)
        for ordinal, record in enumerate([r for r in packets(rows) if r['choice']['status'] == 'EVIDENCE'], 1): record['choice']['ordinal'] = ordinal
        account(restamp(rows)); summary, exported, _ = self.export(rows)
        self.assertEqual(exported[0]['status'], 'COMPLETED')
        self.assertEqual(summary['observationAccounting']['counts']['callbackReturned'], 1)
        self.assertEqual(summary['observationAccounting']['choiceEvidence']['counts']['collectorReceived'], 3)
        for mutation in ('partition', 'false-complete', 'interrupted-results', 'too-many'):
            bad = copy.deepcopy(rows); value = next(r['choice']['body'] for r in packets(bad) if r['choice'].get('tag') == 'WORKERS')
            if mutation == 'partition': value['states']['RETURNED'] += 1
            if mutation == 'false-complete': value.update(coverage='COMPLETE', reason=None)
            if mutation == 'interrupted-results': value.update(waitInterrupted=True, reason='INTERRUPTED')
            if mutation == 'too-many': value['enrolled'] = 65
            self.rejected(bad)

    def test_native_error_missing_close_and_cutoff_are_not_success_or_repaired_parents(self):
        rows = combat_fixture(); records = packets(rows)
        records[1]['choice'].update(status='ERROR', result=None)
        rows.remove(records[2]); records[3]['choice'].update(ordinal=1); records[3]['choice']['body']['outcome'] = 'ERROR'
        account(restamp(rows))
        row = self.export(rows)[1][0]
        self.assertTrue(row['censored']); self.assertIn('NATIVE_ERROR', row['diagnosticValidation']['issues'])
        rows = combat_fixture(); rows.remove(packets(rows)[-1]); account(restamp(rows))
        self.assertIn('MISSING_CLOSE', self.export(rows)[1][0]['diagnosticValidation']['issues'])
        rows = combat_fixture(); keep = packets(rows)[0]
        rows[:] = [r for r in rows if r['type'] != 'AI_SUBORDINATE_CHOICE' or r is keep]
        account(restamp(rows), partial=True)
        row = self.export(rows)[1][0]
        self.assertEqual(row['status'], 'INCOMPLETE'); self.assertTrue(row['censored'])
        self.assertIsNone(row['terminal'])

    def test_duplicate_cross_version_and_after_close_links_fail_before_artifacts(self):
        for mutation in ('duplicate-start', 'duplicate-end', 'ordinal', 'after-close', 'cross-version', 'no-start', 'before-end'):
            rows = combat_fixture(); records = packets(rows)
            if mutation == 'duplicate-start': rows.insert(2, copy.deepcopy(records[0]))
            if mutation == 'duplicate-end': rows.insert(rows.index(records[1])+1, copy.deepcopy(records[1]))
            if mutation == 'ordinal': records[2]['choice']['ordinal'] = 2
            if mutation == 'after-close': rows.insert(rows.index(records[-1])+1, copy.deepcopy(records[2]))
            if mutation == 'cross-version': records[1]['choice'] = dict(choiceSchemaVersion=1, choiceId='choice:100', status='COMPLETED', selection=None, elapsedNanos=1)
            if mutation == 'no-start': records[1]['choice']['choiceId'] = 'other choice'
            if mutation == 'before-end': rows.remove(records[2]); rows.insert(rows.index(records[1]), records[2])
            account(restamp(rows)); self.rejected(rows)

    def test_unknown_caps_fake_sources_roles_and_malformed_native_values_fail_closed(self):
        for mutation in ('container', 'capability', 'undeclared', 'mulligan', 'reactive', 'fake-source', 'parent', 'delegate', 'chooser', 'player', 'amount-bool', 'duration-bool', 'outcome-key'):
            rows = combat_fixture('DAMAGE_ALLOCATION' if mutation == 'amount-bool' else 'ATTACK_DECLARATION'); records = packets(rows); start = records[0]['choice']
            if mutation == 'container': rows[0]['choiceEventSchemaVersion'] = True
            if mutation == 'capability': rows[0]['combatChoiceSchemaVersion'] = True
            if mutation == 'undeclared': rows[0]['choiceEventSchemaVersion'] = 1
            if mutation == 'mulligan': rows[0]['mulliganChoiceSchemaVersion'] = 1
            if mutation == 'reactive': rows[0]['reactivePrioritySchemaVersion'] = 1
            if mutation == 'fake-source': start['abilityId'] = 99
            if mutation == 'parent': start['parentChoiceId'] = 'nearby'
            if mutation == 'delegate': start['subject']['id'] = 0
            if mutation == 'chooser': start['chooserKind'] = 'OTHER'
            if mutation == 'player': start['chooserPlayerId'] = 9
            if mutation == 'amount-bool': records[1]['choice']['result']['value']['entries']['value'][0]['amount'] = True
            if mutation == 'duration-bool': records[1]['choice']['elapsedNanos'] = False
            if mutation == 'outcome-key': records[-1]['choice']['body']['success'] = True
            self.rejected(rows)

    def test_evidence_receipts_reconcile_separately_and_publication_return_is_not_delivery(self):
        rows = combat_fixture(); ledger = rows[-1]['observationAccounting']['counts']
        ledger['choiceEvidence'].update(attempts=3, returned=3)
        summary = self.export(rows)[0]
        self.assertEqual(summary['observationAccounting']['choiceEvidence']['publicationsMissingAtCutoffs'], 1)
        for mutation in ('receipt', 'terminal', 'bool', 'over-return', 'missing-ledger', 'unknown-boundary'):
            bad = copy.deepcopy(rows); c = bad[-1]['observationAccounting']['counts']
            if mutation == 'receipt': c['choiceEvidence']['collectorReceived'] = 1
            if mutation == 'terminal': c['collectorTerminals'] = 3
            if mutation == 'bool': c['choiceEvidence']['attempts'] = True
            if mutation == 'over-return': c['choiceEvidence']['returned'] = 4
            if mutation == 'missing-ledger': del c['choiceEvidence']
            if mutation == 'unknown-boundary': c['boundaries']['UNRECOGNIZED'] = c['boundaries'].pop('COMBAT_ATTACK_DECLARATION')
            self.rejected(bad)

    def test_full_and_filtered_outputs_share_exact_choice_data_without_engine_index_inference(self):
        rows = combat_fixture(); commit = packets(rows)[2]
        rows.insert(rows.index(commit), dict(type='ATTACKERS_DECLARED', player=player(1), attackers=[]))
        account(restamp(rows)); rows[0]['streamKind'] = 'FULL_GAME_TRACE'
        _, _, full = self.export(rows)
        filtered = copy.deepcopy(rows); filtered[:] = [r for r in filtered if r['type'] != 'ATTACKERS_DECLARED']
        filtered[0].update(streamKind='AI_DECISIONS', eventIndexMode='SHARED_WITH_GAME_TRACE')
        _, _, projected = self.export(filtered)
        self.assertEqual((full/'choices.jsonl').read_bytes(), (projected/'choices.jsonl').read_bytes())

    def test_mixed_versions_preserve_legacy_rows_and_do_not_upgrade_draw_family(self):
        legacy = choices_fixture(); legacy[0]['runId'] = 'legacy'
        _, expected, old = self.export(legacy)
        # Same V1 events in a declared V2 source retain the exact original row shape/bytes.
        upgraded = copy.deepcopy(legacy); upgraded[0].update(choiceEventSchemaVersion=2, combatChoiceSchemaVersion=1, observationAccountingSchemaVersion=2)
        account(upgraded); _, actual, new = self.export(upgraded)
        self.assertEqual(expected, actual); self.assertEqual((old/'choices.jsonl').read_bytes(), (new/'choices.jsonl').read_bytes())
        out = self.root/'mixed'
        module.export([self.write(legacy), self.write(combat_fixture())], out, family='draw-count-request-v1')
        data = [json.loads(line) for line in (out/'choices.jsonl').read_text().splitlines()]
        self.assertEqual([r for r in data if r['runId'] == 'legacy'], expected)
        self.assertEqual(json.loads((out/'manifest.json').read_text())['choiceDatasetSchemaVersions'], [1, 2])
        self.assertEqual((out/'draw-count-requests.jsonl').read_text(), '')

    def test_post_outcome_evidence_remains_censored_and_keeps_its_real_position(self):
        rows = combat_fixture(); close = packets(rows)[-1]; rows.remove(close)
        outcome = next(r for r in rows if r['type'] == 'GAME_OUTCOME'); rows.insert(rows.index(outcome)+1, close)
        account(restamp(rows)); row = self.export(rows)[1][0]
        self.assertTrue(row['postOutcome']); self.assertTrue(row['censored'])
        self.assertGreater(row['evidence'][-1]['eventIndex'], outcome['eventIndex'])

    def test_validate_only_and_input_collision_keep_transaction_guards(self):
        rows = combat_fixture(); source = self.write(rows)
        self.assertEqual(module.export([source])['combatChoiceAudit']['records'], 1)
        out = self.root/'protected'; out.mkdir(); input_path = out/'choices.jsonl'
        input_path.write_text(source.read_text()); before = input_path.read_bytes()
        with self.assertRaises(module.InvalidData): module.export([input_path], out)
        self.assertEqual(input_path.read_bytes(), before)

    def test_race_on_v2_choice_output_preserves_external_file_and_rolls_back_our_outputs(self):
        source = self.write(combat_fixture()); out = self.root/'racing'; original = module.os.link
        def race(src, dest):
            if Path(dest).name == 'choices.jsonl': Path(dest).write_text('external choice file')
            return original(src, dest)
        with mock.patch.object(module.os, 'link', race):
            with self.assertRaises(FileExistsError): module.export([source], out)
        self.assertEqual(list(out.iterdir()), [out/'choices.jsonl'])
        self.assertEqual((out/'choices.jsonl').read_text(), 'external choice file')
        self.assertFalse(list(self.root.glob('.forge-export-*')))
