import copy
import json
import tempfile
import unittest
from pathlib import Path
from unittest import mock

from test_export import module, fixture
from test_choice_events import choices_fixture
from test_combat_choices import account, card, combat_fixture, p, packets, restamp, unavailable
from test_reactive_decisions import reactive_rows


def mulligan_fixture(family='KEEP_HAND', rule='London'):
    rows = fixture()
    rows[0].update(choiceEventSchemaVersion=2, mulliganChoiceSchemaVersion=1,
                   mulliganProcedureSchemaVersion=1, observationAccountingSchemaVersion=2)
    bottom = family == 'BOTTOM_BATCH'
    count = 1 if bottom else 0
    start = dict(choiceSchemaVersion=2, choiceId='choice:9223372036854775807', status='STARTED',
        choiceType=family, boundary=module._mulligan.FAMILIES[family], origin='LONDON_REDRAW_BOTTOM' if bottom and rule == 'London' else 'HOUSTON_KEEP_BOTTOM' if bottom else 'SERVICE_KEEP',
        chooserPlayerId=1, chooserKind='AI', subjectPlayerId=1, parentChoiceId=None,
        procedure=dict(rule=rule, firstMulliganFree=False, timesMulliganed=1 if bottom else 0, firstPlayerId=0),
        entry=p(dict(gameStage='Mulligan')),
        admission=dict(schemaVersion=1, policy='FIXED_SHARE_PREFIX_V1', denominator=1, observationSeed=None, ordinal=1, status='ADMITTED'),
        request=dict(cardsToReturn=count, countMeaning='REQUESTED_BOTTOM_BATCH' if bottom else 'RULE_TUCK_TOTAL' if rule == 'London' else 'UNUSED_RULE_COUNT', hand=p([card(10), card(11)])))
    end = dict(choiceSchemaVersion=2, choiceId=start['choiceId'], status='COMPLETED',
               result=dict(kind='BATCH', items=p([card(11)])) if bottom else dict(kind='KEEP_RESULT', keep=True),
               policyPath='STANDARD', elapsedNanos=9)
    stage = dict(choiceSchemaVersion=2, choiceId=start['choiceId'], status='EVIDENCE', ordinal=1,
                 tag='POLICY_STAGE', body=dict(path='STANDARD'))
    close = dict(choiceSchemaVersion=2, choiceId=start['choiceId'], status='EVIDENCE', ordinal=2,
                 tag='ENGINE_CLOSE', body=dict(outcome='BATCH_ITERATED' if bottom else 'KEEP_APPLIED', omittedEvidence=0))
    rows[2:2] = [dict(type='AI_SUBORDINATE_CHOICE', choice=value) for value in (start, stage, end, close)]
    return account(restamp(rows))


def fact(kind='FINAL_HAND_FACT', **values):
    value = dict(schemaVersion=1, kind=kind, playerId=1)
    if kind == 'FINAL_HAND_FACT': value.update(handSize=7)
    else: value.update(rule='Houston', firstMulliganFree=False, timesMulliganed=0, firstPlayerId=0)
    value.update(values)
    return dict(type='AI_MULLIGAN_PROCEDURE', procedure=value)


class MulliganChoiceTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(); self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name); self.number = 0

    def write(self, rows):
        self.number += 1; path = self.root/f'input-{self.number}.jsonl'
        path.write_text(''.join(json.dumps(r)+'\n' for r in rows)); return path

    def export(self, rows, **options):
        source = self.write(rows); out = self.root/f'out-{self.number}'
        summary = module.export([source], out, **options)
        return summary, [json.loads(line) for line in (out/'choices.jsonl').read_text().splitlines()], out

    def rejected(self, rows):
        source = self.write(rows); out = self.root/f'rejected-{self.number}'
        with self.assertRaises(module.InvalidData): module.export([source], out)
        self.assertFalse(out.exists() and any(out.iterdir()), 'Malformed source published partial artifacts')

    def test_declared_native_rules_roles_and_batch_families_export_without_model_or_spell_fields(self):
        for rule in ('Original', 'Paris', 'Vancouver', 'London'):
            summary, rows, out = self.export(mulligan_fixture(rule=rule))
            row = rows[0]
            self.assertEqual(row['capability'], 'MULLIGAN_DIAGNOSTICS_V1')
            self.assertFalse(row['censored']); self.assertFalse(row['trainingReady'])
            self.assertEqual(row['diagnosticValidation']['batchCheck'], 'NOT_APPLICABLE')
            for key in ('sourceId', 'abilityId', 'decisionId', 'actionId', 'inputContext', 'options', 'stage'):
                self.assertNotIn(key, row['start']['choice'])
            self.assertEqual(summary['mulliganChoiceAudit']['policyPaths'], dict(STANDARD=1))
            self.assertEqual((out/'mulligan-procedure-facts.jsonl').read_text(), '')
        for rule in ('London', 'Houston'):
            summary, rows, out = self.export(mulligan_fixture('BOTTOM_BATCH', rule))
            self.assertEqual(rows[0]['diagnosticValidation']['batchCheck'], 'VALID_RECEIVED_BATCH')
            manifest = json.loads((out/'manifest.json').read_text())
            self.assertEqual(manifest['mulliganCapabilities'], ['MULLIGAN_DIAGNOSTICS_V1'])
            self.assertEqual(manifest['choiceDatasetSchemaVersions'], [2])
            self.assertEqual(manifest['mulliganProcedureDatasetSchemaVersion'], 1)
            self.assertNotIn('combatCapabilities', manifest)
            self.assertEqual(summary['observationAccounting']['choiceEvidence']['counts']['collectorReceived'], 2)

    def test_london_keep_total_larger_than_post_bottom_hand_is_not_an_additional_removal_request(self):
        rows = mulligan_fixture(); start = packets(rows)[0]['choice']
        start['procedure']['timesMulliganed'] = 5; start['request']['cardsToReturn'] = 5
        result = self.export(rows)[1][0]
        self.assertNotIn('REQUEST_EXCEEDS_HAND', result['diagnosticValidation']['issues'])
        self.assertEqual(result['start']['choice']['request']['cardsToReturn'], 5)

    def test_empty_null_and_invalid_native_batches_are_preserved_diagnostics(self):
        for selected, count, issues, check in [([], 0, [], 'VALID_RECEIVED_BATCH'),
                ([card(10), card(10)], 2, ['DUPLICATE_NATIVE_CARD'], 'INVALID_NATIVE_RETURN'),
                ([card(12)], 1, ['OUTSIDE_RECEIVED_HAND'], 'INVALID_NATIVE_RETURN'),
                ([], 1, ['WRONG_NATIVE_COUNT'], 'INVALID_NATIVE_RETURN'),
                ([card(10)], -1, ['NEGATIVE_REQUEST_COUNT'], 'UNPROVEN'),
                ([card(10)], 3, ['REQUEST_EXCEEDS_HAND'], 'UNPROVEN')]:
            with self.subTest(count=count, issues=issues):
                rows = mulligan_fixture('BOTTOM_BATCH'); records = packets(rows)
                records[0]['choice']['request']['cardsToReturn'] = count
                records[2]['choice']['result']['items'] = p(selected)
                row = self.export(rows)[1][0]
                self.assertEqual(row['diagnosticValidation'], dict(batchCheck=check, issues=issues))
                self.assertEqual(row['terminal']['choice']['result']['items']['value'], selected)
        rows = mulligan_fixture('BOTTOM_BATCH'); records = packets(rows)
        records[2]['choice']['result'] = dict(kind='NULL_BATCH'); records[-1]['choice']['body']['outcome'] = 'ERROR'
        row = self.export(rows)[1][0]
        self.assertEqual(row['diagnosticValidation']['issues'], ['NULL_NATIVE_BATCH'])
        self.assertEqual(row['diagnosticValidation']['batchCheck'], 'INVALID_NATIVE_RETURN')
        self.assertTrue(row['censored'])

    def test_partial_and_ambiguous_received_sequences_do_not_certify_membership_or_counts(self):
        for which in ('HAND_PREFIX', 'HAND_UNAVAILABLE', 'DUPLICATE_HAND', 'RESULT_PREFIX'):
            rows = mulligan_fixture('BOTTOM_BATCH'); records = packets(rows)
            hand = records[0]['choice']['request']['hand']; result = records[2]['choice']['result']['items']
            if which == 'HAND_PREFIX': hand.update(coverage='PREFIX', reason='BUDGET_EXHAUSTED')
            if which == 'HAND_UNAVAILABLE': records[0]['choice']['request']['hand'] = unavailable()
            if which == 'DUPLICATE_HAND': hand['value'] = [card(10), card(10)]
            if which == 'RESULT_PREFIX': result.update(coverage='PREFIX', reason='UNBOUND_REFERENCE')
            result['value'] = [card(999)]
            row = self.export(rows)[1][0]
            self.assertEqual(row['diagnosticValidation']['batchCheck'], 'UNPROVEN')
            self.assertNotIn('OUTSIDE_RECEIVED_HAND', row['diagnosticValidation']['issues'])
            self.assertNotIn('WRONG_NATIVE_COUNT', row['diagnosticValidation']['issues'])

    def test_exact_item_cap_requires_prefix_and_never_an_extra_exhaustion_claim(self):
        rows = mulligan_fixture('BOTTOM_BATCH'); records = packets(rows)
        for value in (records[0]['choice']['request']['hand'], records[2]['choice']['result']['items']):
            value.update(coverage='PREFIX', reason='PREFIX_LIMIT', value=[card(i) for i in range(64)])
        self.assertEqual(self.export(rows)[1][0]['diagnosticValidation']['batchCheck'], 'UNPROVEN')
        for which in ('entry', 'return', 'too-long'):
            bad = copy.deepcopy(rows); r = packets(bad)
            value = r[0]['choice']['request']['hand'] if which == 'entry' else r[2]['choice']['result']['items']
            if which == 'too-long': value['value'].append(card(999))
            else: value.update(coverage='COMPLETE', reason=None)
            self.rejected(bad)

    def test_unissued_admission_keeps_fixed_native_tags_without_hand_or_result_traversal(self):
        rows = mulligan_fixture('BOTTOM_BATCH'); records = packets(rows); start = records[0]['choice']
        start['admission'] = dict(schemaVersion=1, policy=None, denominator=None, observationSeed=None, ordinal=None, status='BYPASSED')
        start['request']['hand'] = unavailable('CLOSED'); records[2]['choice']['result']['items'] = unavailable('CLOSED')
        self.assertEqual(self.export(rows)[1][0]['diagnosticValidation']['batchCheck'], 'UNPROVEN')
        for which in ('entry', 'result'):
            bad = copy.deepcopy(rows); r = packets(bad)
            if which == 'entry': r[0]['choice']['request']['hand'] = p([])
            else: r[2]['choice']['result']['items'] = p([])
            self.rejected(bad)

    def test_actual_smart_fallback_stages_and_move_return_values_remain_separate_from_destination(self):
        rows = mulligan_fixture('BOTTOM_BATCH'); records = packets(rows)
        records[1]['choice']['body']['path'] = 'SMART'
        fallback = copy.deepcopy(records[1]); fallback['choice'].update(ordinal=2, body=dict(path='SMART_FALLBACK'))
        rows.insert(rows.index(records[2]), fallback); records[2]['choice']['policyPath'] = 'SMART_FALLBACK'
        move = dict(type='AI_SUBORDINATE_CHOICE', choice=dict(choiceSchemaVersion=2, choiceId=records[0]['choice']['choiceId'],
            status='EVIDENCE', ordinal=3, tag='MOVE_ROUTINE_RETURNED', body=dict(requested=p(dict(kind='CARD', card=card(11))), returned=p(dict(kind='NULL_CARD')))))
        rows.insert(rows.index(records[-1]), move); records[-1]['choice']['ordinal'] = 4
        row = self.export(account(restamp(rows)))[1][0]
        self.assertEqual(row['terminal']['choice']['policyPath'], 'SMART_FALLBACK')
        self.assertEqual(row['evidence'][2]['choice']['body']['returned']['value'], dict(kind='NULL_CARD'))
        self.assertNotIn('destination', row['evidence'][2]['choice']['body'])
        bad = copy.deepcopy(rows); packets(bad)[-2]['choice']['body']['destination'] = 'Library'; self.rejected(bad)

    def test_native_error_incomplete_and_missing_engine_close_are_censored_without_fabrication(self):
        for which in ('ERROR', 'NO_TERMINAL', 'NO_CLOSE', 'CANCELLED'):
            rows = mulligan_fixture(); records = packets(rows)
            if which == 'ERROR':
                records[2]['choice'].update(status='ERROR', result=None); records[-1]['choice']['body']['outcome'] = 'ERROR'
            elif which == 'NO_TERMINAL': rows.remove(records[2]); rows.remove(records[-1])
            elif which == 'NO_CLOSE': rows.remove(records[-1])
            else: records[-1]['choice']['body']['outcome'] = 'CANCELLED'
            row = self.export(account(restamp(rows), partial=which == 'NO_TERMINAL'))[1][0]
            self.assertTrue(row['censored'])
            self.assertFalse(row['trainingReady'])
            if which == 'NO_TERMINAL': self.assertIsNone(row['terminal'])
            if which == 'ERROR': self.assertIn('NATIVE_ERROR', row['diagnosticValidation']['issues'])

    def test_sixteen_optional_facts_reserve_one_actual_close_and_omitted_tail_stays_explicit(self):
        rows = mulligan_fixture('BOTTOM_BATCH'); records = packets(rows)
        records[0]['choice']['request'].update(cardsToReturn=20, hand=p([card(i) for i in range(20)]))
        records[2]['choice']['result']['items'] = p([card(i) for i in range(20)])
        rows.remove(records[1]); close = records[-1]['choice']; close.update(ordinal=17)
        close['body']['omittedEvidence'] = 4
        moves = [dict(type='AI_SUBORDINATE_CHOICE', choice=dict(choiceSchemaVersion=2, choiceId=close['choiceId'],
                 status='EVIDENCE', ordinal=i+1, tag='MOVE_ROUTINE_RETURNED',
                 body=dict(requested=unavailable('BUDGET_EXHAUSTED'), returned=p(dict(kind='NULL_CARD'))))) for i in range(16)]
        rows[rows.index(records[-1]):rows.index(records[-1])] = moves
        row = self.export(account(restamp(rows)))[1][0]
        self.assertEqual(len(row['evidence']), 17)
        self.assertIn('STAGE_EVIDENCE_PREFIX', row['diagnosticValidation']['issues'])
        bad = copy.deepcopy(rows); extra = copy.deepcopy(moves[0]); extra['choice']['ordinal'] = 17
        bad.insert(bad.index(packets(bad)[-1]), extra); packets(bad)[-1]['choice']['ordinal'] = 18
        self.rejected(account(restamp(bad)))
        for value in (-1, True, 1<<63):
            bad = copy.deepcopy(rows); packets(bad)[-1]['choice']['body']['omittedEvidence'] = value; self.rejected(bad)

    def test_same_source_routes_combat_and_mulligan_lifecycles_by_owned_start_before_family_fields(self):
        rows = mulligan_fixture(); rows[0]['combatChoiceSchemaVersion'] = 1
        combat = packets(combat_fixture())
        index = rows.index(next(r for r in rows if r['type'] == 'AI_DECISION'))
        rows[index:index] = combat
        summary, result, _ = self.export(account(restamp(rows)))
        self.assertEqual([row['capability'] for row in result], ['MULLIGAN_DIAGNOSTICS_V1', 'COMBAT_DIAGNOSTICS_V1'])
        self.assertEqual(summary['mulliganChoiceAudit']['records'], 1)
        self.assertEqual(summary['combatChoiceAudit']['records'], 1)
        bad = copy.deepcopy(rows); records = packets(bad)
        # A terminal cannot use another family's prior choice identity to borrow its schema.
        foreign_terminal = copy.deepcopy(records[2]); foreign_terminal['choice']['choiceId'] = combat[0]['choice']['choiceId']
        combat_start = next(r for r in records if r['choice'].get('choiceType') == 'ATTACK_DECLARATION')
        bad.insert(bad.index(combat_start)+1, foreign_terminal)
        self.rejected(account(restamp(bad)))

    def test_wrong_native_order_duplicate_terminals_or_close_and_contradictory_path_or_outcome_refuse(self):
        for which in ('early-close', 'late-stage', 'duplicate-stage', 'duplicate-terminal', 'after-close', 'wrong-close', 'wrong-path', 'wrong-result', 'move-on-keep'):
            rows = mulligan_fixture(); records = packets(rows)
            if which == 'early-close': rows.remove(records[-1]); rows.insert(rows.index(records[2]), records[-1])
            elif which == 'late-stage': rows.remove(records[1]); rows.insert(rows.index(records[-1]), records[1])
            elif which == 'duplicate-stage': rows.insert(rows.index(records[2]), copy.deepcopy(records[1]))
            elif which == 'duplicate-terminal': rows.insert(rows.index(records[-1]), copy.deepcopy(records[2]))
            elif which == 'after-close': rows.insert(rows.index(records[-1])+1, copy.deepcopy(records[-1]))
            elif which == 'wrong-close': records[-1]['choice']['body']['outcome'] = 'MULLIGAN_SELECTED'
            elif which == 'wrong-path': records[2]['choice']['policyPath'] = 'SMART'
            elif which == 'wrong-result': records[2]['choice']['result'] = dict(kind='BATCH', items=p([]))
            else: records[-1]['choice'].update(tag='MOVE_ROUTINE_RETURNED', body=dict(requested=p(dict(kind='NULL_CARD')), returned=p(dict(kind='NULL_CARD'))))
            self.rejected(account(restamp(rows)))

    def test_strict_family_rule_identity_width_and_projection_fields_reject_malformed_wire(self):
        mutations = [lambda s: s.update(subjectPlayerId=0), lambda s: s.update(chooserPlayerId=True),
            lambda s: s.update(parentChoiceId='other'), lambda s: s.update(abilityId=3),
            lambda s: s['procedure'].update(firstPlayerId=99), lambda s: s['procedure'].update(rule='Houston'),
            lambda s: s['procedure'].update(firstMulliganFree=1), lambda s: s['procedure'].update(timesMulliganed=1<<31),
            lambda s: s['request'].update(cardsToReturn=True), lambda s: s['request'].update(cardsToReturn=1<<31),
            lambda s: s['request'].update(countMeaning='REQUESTED_BOTTOM_BATCH'),
            lambda s: s['entry']['value'].update(phase='MAIN1'), lambda s: s['entry']['value'].update(gameStage='Play'),
            lambda s: s['request']['hand']['value'][0].update(id=True), lambda s: s['request']['hand']['value'][0].update(name='private'),
            lambda s: s['request']['hand'].update(reason='BOGUS'), lambda s: s.update(choiceSchemaVersion=True)]
        for change in mutations:
            rows = mulligan_fixture(); change(packets(rows)[0]['choice']); self.rejected(rows)
        for field, value in (('elapsedNanos', 1<<63), ('elapsedNanos', True), ('policyPath', 'EXPLAINED'), ('result', dict(kind='KEEP_RESULT', keep=1))):
            rows = mulligan_fixture(); packets(rows)[2]['choice'][field] = value; self.rejected(rows)
        for clock in (dict(phase='MAIN1'), dict(turn=True), dict(turn=1, phase={'hand': [card(1)]})):
            rows = mulligan_fixture(); packets(rows)[0].update(clock); self.rejected(rows)

    def test_capabilities_are_paired_strict_and_dispatch_does_not_borrow_combat(self):
        for which in ('missing-choice', 'missing-procedure', 'bool-choice', 'bad-procedure', 'v1-container', 'v1-accounting', 'combat-only'):
            rows = mulligan_fixture()
            if which == 'missing-choice': del rows[0]['mulliganChoiceSchemaVersion']
            elif which == 'missing-procedure': del rows[0]['mulliganProcedureSchemaVersion']
            elif which == 'bool-choice': rows[0]['mulliganChoiceSchemaVersion'] = True
            elif which == 'bad-procedure': rows[0]['mulliganProcedureSchemaVersion'] = 2
            elif which == 'v1-container': rows[0]['choiceEventSchemaVersion'] = 1
            elif which == 'v1-accounting': rows[0]['observationAccountingSchemaVersion'] = 1
            else:
                del rows[0]['mulliganChoiceSchemaVersion']; del rows[0]['mulliganProcedureSchemaVersion']; rows[0]['combatChoiceSchemaVersion'] = 1
            self.rejected(rows)

    def test_source_and_writer_receipts_stay_exact_and_forced_facts_do_not_increment_callbacks(self):
        rows = mulligan_fixture(); rows.insert(2, fact('FORCED_KEEP_SELECTED')); account(restamp(rows))
        summary, _, _ = self.export(rows)
        self.assertEqual(summary['observationAccounting']['collector']['collectorStarts'], 1)
        self.assertEqual(summary['mulliganProcedureAudit']['records'], 1)
        for which in ('start', 'terminal', 'evidence', 'boundary'):
            bad = copy.deepcopy(rows); counts = bad[-1]['observationAccounting']['counts']
            if which == 'start': counts['collectorStarts'] += 1
            elif which == 'terminal': counts['collectorTerminals'] += 1
            elif which == 'evidence': counts['choiceEvidence']['collectorReceived'] -= 1
            else: counts['boundaries']['MULLIGAN_KEEP_HAND_TYPO'] = counts['boundaries'].pop('MULLIGAN_KEEP_HAND')
            self.rejected(bad)

    def test_forced_only_and_final_facts_have_no_choice_or_source_opportunity_count(self):
        rows = mulligan_fixture(); rows[:] = [r for r in rows if r['type'] != 'AI_SUBORDINATE_CHOICE']
        rows[2:2] = [fact('FORCED_KEEP_SELECTED'), fact()]; account(restamp(rows))
        summary, choices, out = self.export(rows)
        facts = [json.loads(line) for line in (out/'mulligan-procedure-facts.jsonl').read_text().splitlines()]
        self.assertEqual(choices, []); self.assertEqual(summary['standaloneChoiceRecords'], 0)
        self.assertEqual(summary['mulliganProcedureAudit']['byKind'], dict(FORCED_KEEP_SELECTED=1, FINAL_HAND_FACT=1))
        self.assertIsNone(summary['mulliganProcedureAudit']['unobservedForcedCount'])
        self.assertEqual(summary['observationAccounting']['collector']['collectorStarts'], 0)
        for row in facts:
            self.assertNotIn('choiceId', row); self.assertNotIn('result', row); self.assertFalse(row['censored'])

    def test_unknown_players_missing_start_and_extra_private_procedure_fields_refuse(self):
        for which in ('no-start', 'unknown', 'bool-schema', 'private-hand', 'choice-id', 'negative-hand', 'unknown-first', 'unknown-rule'):
            rows = mulligan_fixture(); value = fact('FORCED_KEEP_SELECTED' if which in ('unknown-first', 'unknown-rule') else 'FINAL_HAND_FACT')
            rows.insert(2, value)
            if which == 'no-start': rows.remove(next(r for r in rows if r['type'] == 'GAME_STARTED'))
            elif which == 'unknown': value['procedure']['playerId'] = 99
            elif which == 'bool-schema': value['procedure']['schemaVersion'] = True
            elif which == 'private-hand': value['procedure']['hand'] = [card(3)]
            elif which == 'choice-id': value['procedure']['choiceId'] = 'invented'
            elif which == 'negative-hand': value['procedure']['handSize'] = -1
            elif which == 'unknown-first': value['procedure']['firstPlayerId'] = 99
            else: value['procedure']['rule'] = 'Custom'
            self.rejected(account(restamp(rows)))

    def test_post_outcome_native_close_and_scalar_final_fact_remain_at_real_positions_and_censored(self):
        rows = mulligan_fixture(); close = packets(rows)[-1]; rows.remove(close)
        outcome = next(r for r in rows if r['type'] == 'GAME_OUTCOME'); rows[rows.index(outcome)+1:rows.index(outcome)+1] = [close, fact()]
        summary, choices, out = self.export(account(restamp(rows)))
        value = json.loads((out/'mulligan-procedure-facts.jsonl').read_text())
        self.assertTrue(choices[0]['postOutcome']); self.assertTrue(choices[0]['censored'])
        self.assertTrue(value['postOutcome']); self.assertTrue(value['censored'])
        self.assertGreater(value['sourceEventIndex'], outcome['eventIndex'])

    def test_timeout_error_and_aborted_runs_censor_choices_and_facts_without_draw_or_winner_labels(self):
        for status in ('TIMEOUT', 'EXCEPTION', 'ABORTED'):
            rows = mulligan_fixture(); rows.insert(2, fact()); restamp(rows)
            rows[-1]['status'] = status
            if status != 'ABORTED':
                next(r for r in rows if r['type'] == 'GAME_EXECUTION_FINISHED')['status'] = status
                rows[-1].update(gamesNormal=0, gamesTimedOut=int(status == 'TIMEOUT'), gamesFailed=int(status == 'EXCEPTION'))
            _, choices, out = self.export(rows)
            value = json.loads((out/'mulligan-procedure-facts.jsonl').read_text())
            self.assertTrue(choices[0]['censored']); self.assertTrue(value['censored'])
            for row in (choices[0], value):
                self.assertNotIn('outcomeLabel', row)
                self.assertNotIn('winner', row)

    def test_timeout_before_game_started_reports_absence_without_inventing_mulligan_identity(self):
        rows = fixture('TIMEOUT', draw=True)
        rows[0].update(choiceEventSchemaVersion=2, mulliganChoiceSchemaVersion=1, mulliganProcedureSchemaVersion=1, observationAccountingSchemaVersion=2)
        rows[:] = [r for r in rows if r['type'] not in ('GAME_STARTED', 'AI_DECISION')]
        summary, choices, out = self.export(account(restamp(rows)))
        self.assertEqual(choices, [])
        self.assertEqual(summary['executionStatuses'], dict(TIMEOUT=1))
        self.assertEqual(summary['mulliganChoiceAudit']['records'], 0)
        self.assertIsNone(summary['mulliganChoiceAudit']['unobservedInvocationCount'])
        self.assertEqual((out/'mulligan-procedure-facts.jsonl').read_text(), '')
        self.assertEqual((out/'examples.jsonl').read_text(), '')
        self.assertIsNone(json.loads((out/'manifest.json').read_text())['games'][0]['gameStarted'])

    def test_full_filtered_shared_indices_preserve_choice_and_procedure_payloads_and_prestart_shuffle(self):
        rows = mulligan_fixture(); rows.insert(1, dict(type='SHUFFLED', player=dict(id=0)))
        rows.insert(3, fact()); account(restamp(rows)); rows[0]['streamKind'] = 'FULL_GAME_TRACE'
        _, _, full = self.export(rows)
        filtered = copy.deepcopy(rows); filtered[:] = [r for r in filtered if r['type'] != 'SHUFFLED']
        filtered[0].update(streamKind='AI_DECISIONS', eventIndexMode='SHARED_WITH_GAME_TRACE')
        _, _, decisions = self.export(filtered)
        for name in ('dataset.jsonl', 'choices.jsonl', 'mulligan-procedure-facts.jsonl', 'examples.jsonl', 'validation.json'):
            self.assertEqual((full/name).read_bytes(), (decisions/name).read_bytes(), name)

    def test_mixed_legacy_combat_reactive_and_mulligan_keep_actual_versions_and_exclude_learning_family(self):
        sources = [choices_fixture(), combat_fixture(), reactive_rows(), mulligan_fixture('BOTTOM_BATCH')]
        for i, rows in enumerate(sources): rows[0]['runId'] = 'run-'+str(i)
        _, _, legacy = self.export(sources[0])
        out = self.root/'mixed'
        summary = module.export([self.write(r) for r in sources], out, family='draw-count-request-v1')
        actual = [json.loads(line) for line in (out/'choices.jsonl').read_text().splitlines()]
        self.assertEqual([r for r in actual if r['runId'] == 'run-0'], [json.loads(line) for line in (legacy/'choices.jsonl').read_text().splitlines()])
        manifest = json.loads((out/'manifest.json').read_text())
        self.assertEqual(manifest['choiceDatasetSchemaVersions'], [1, 2])
        self.assertEqual(manifest['datasetSchemaVersions'], [1, 2])
        self.assertEqual(summary['combatChoiceAudit']['records'], 1)
        self.assertEqual(summary['mulliganChoiceAudit']['records'], 1)
        self.assertEqual((out/'draw-count-requests.jsonl').read_text(), '')
        self.assertTrue(all(json.loads(line)['datasetSchemaVersion'] == 1 for line in (out/'examples.jsonl').read_text().splitlines()))

    def test_validate_only_protected_inputs_existing_outputs_and_last_new_file_race_remain_transactional(self):
        source = self.write(mulligan_fixture())
        self.assertEqual(module.export([source])['mulliganChoiceAudit']['records'], 1)
        self.assertFalse(list(self.root.glob('out-*')))
        out = self.root/'protected'; out.mkdir(); protected = out/'mulligan-procedure-facts.jsonl'
        protected.write_bytes(source.read_bytes()); before = protected.read_bytes()
        with self.assertRaises(module.InvalidData): module.export([protected], out)
        with self.assertRaises(module.InvalidData): module.export([source], out)
        self.assertEqual(protected.read_bytes(), before)
        raced = self.root/'raced'; original = module.os.link
        def race(src, dest):
            if dest.name == 'mulligan-procedure-facts.jsonl': dest.write_text('external procedure file')
            return original(src, dest)
        with mock.patch.object(module.os, 'link', race):
            with self.assertRaises(FileExistsError): module.export([source], raced)
        self.assertEqual(list(raced.iterdir()), [raced/'mulligan-procedure-facts.jsonl'])
        self.assertEqual((raced/'mulligan-procedure-facts.jsonl').read_text(), 'external procedure file')
        self.assertFalse(list(self.root.glob('.forge-export-*')))

    def test_disk_and_in_memory_validation_retain_identical_facts_without_storing_them_in_game_scalar_blob(self):
        rows = mulligan_fixture(); rows[2:2] = [fact('FORCED_KEEP_SELECTED'), fact()]; account(restamp(rows))
        source = self.write(rows); memory = module.load_run(source)
        with module._spool.Spool() as spool:
            disk = module.load_run(source, games=spool.games(0)); spool.add_run(disk)
            self.assertEqual(list(module._mulligan.procedure_rows([memory])), list(module._mulligan.procedure_rows(spool.runs)))
            self.assertEqual(list(module._choices.rows([memory])), list(module._choices.rows(spool.runs)))
            scalar = module._spool.DiskMap(spool, 'games:0')[1]
            self.assertNotIn('mulliganFacts', scalar)
            self.assertEqual(len(spool.games(0)[1]['mulliganFacts']), 2)
