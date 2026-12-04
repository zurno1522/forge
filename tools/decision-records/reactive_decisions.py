"""Strict REACTIVE_PRIORITY_DIAGNOSTICS_V1 parents; no model permission or rules inference."""
import collections
import importlib.util
from pathlib import Path

_spec = importlib.util.spec_from_file_location('forge_reactive_admission', Path(__file__).with_name('admission_receipts.py'))
_admission = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_admission)

CAPABILITY = 'REACTIVE_PRIORITY_DIAGNOSTICS_V1'
MAX_LONG = (1 << 63) - 1
REASONS = {'ADMISSION_SAMPLED', 'BUDGET_EXHAUSTED', 'QUESTION_LIMIT', 'PREFIX_LIMIT', 'UNBOUND_REFERENCE',
           'CAPTURE_FAILED', 'INTERRUPTED', 'CLOSED', 'COUNTER_OVERFLOW', 'UNSUPPORTED'}
PHASES = ('UNTAP', 'UPKEEP', 'DRAW', 'MAIN1', 'COMBAT_BEGIN', 'COMBAT_DECLARE_ATTACKERS', 'COMBAT_DECLARE_BLOCKERS',
          'COMBAT_FIRST_STRIKE_DAMAGE', 'COMBAT_DAMAGE', 'COMBAT_END', 'MAIN2', 'END_OF_TURN', 'CLEANUP')
COMBAT_PHASES = set(PHASES[4:10])
CAUSES = {'WAIT_FOR_MAIN', 'OWN_STACK_NO_RESPONSE', 'NO_APPROVED_CANDIDATES', 'SEARCH_HOLD', 'FALLBACK_NO_PLAY',
          'AI_TIMEOUT', 'UNKNOWN', 'OWN_STACK_VETO', 'EVALUATION_TIMEOUT', 'EVALUATION_INTERRUPTED', 'EVALUATION_ERROR'}
OPINIONS = set('WillPlay MandatoryPlay PlayToEmptyHand AddBoardPresence ImpactCombat ResponseToStackResolve Removal Tempo CardAdvantage '
               'WaitForCombat WaitForMain2 WaitForEndOfTurn StackNotEmpty AnotherTime CantPlaySa CantPlayAi CantAfford CantAffordX '
               'TargetingFailed StopRunawayActivations CostNotAcceptable DoesntImpactCombat DoesntImpactGame TimingRestrictions '
               'MissingPhaseRestrictions MissingLogic MissingNeededCards NeedsToPlayCriteriaNotMet ConditionsNotMet IncreasesLifeInDanger '
               'BadEtbEffects CurseEffects WouldBecomeZeroToughnessCreature WouldDestroyLegend WouldDestroyWorldEnchantment HybridSimRejected'.split())
FIELDS = ('decisionSchemaVersion decisionType decisionId playerId origin actionExecutionSchemaVersion targetChoiceProvenanceSchemaVersion '
          'status elapsedNanos admission entry nativeReturn passCause returnedActions selectedActions actionLinkCoverage candidateCoverage '
          'candidates stages workerProcedures')


def require(ok, message):
    if not ok: raise ValueError('reactive decision: ' + message)


def integer(value, bits=64, minimum=None):
    return isinstance(value, int) and not isinstance(value, bool) and (-(1 << (bits-1)) if minimum is None else minimum) <= value < 1 << (bits-1)


def fields(value, names):
    require(isinstance(value, dict) and set(value) == set(names.split()), 'unexpected or missing fields: ' + names)


def projection(value, check, *, limit=None):
    fields(value, 'coverage value reason')
    coverage = value['coverage']
    require(coverage in ('COMPLETE', 'PREFIX', 'UNAVAILABLE'), 'invalid projection coverage')
    if coverage == 'UNAVAILABLE':
        require(value['value'] is None and isinstance(value['reason'], str) and value['reason'] in REASONS, 'invalid unavailable projection')
        return
    require(value['value'] is not None, 'captured projection lacks value')
    require(value['reason'] is None if coverage == 'COMPLETE' else isinstance(value['reason'], str) and value['reason'] in REASONS, 'invalid projection reason')
    if limit is None:
        require(coverage == 'COMPLETE', 'scalar entry cannot be a prefix'); check(value['value'])
    else:
        items = value['value']
        require(isinstance(items, list) and len(items) <= limit, 'invalid sequence or prefix bound')
        require(coverage != 'COMPLETE' or len(items) < limit, 'cap reached without exhaustion witness')
        for index, item in enumerate(items, 1): check(item, index)


def action(value, index=None):
    fields(value, 'abilityId sourceId kind')
    require(integer(value['abilityId']) and integer(value['sourceId']) and value['kind'] in ('LAND', 'SPELL', 'ABILITY'), 'invalid action reference')


def window(entry, chooser):
    presence = entry['stackPresence']
    if presence == 'UNKNOWN': return 'UNKNOWN'
    if presence == 'NONEMPTY': return 'STACK_PRIORITY'
    own = entry['turnPlayerId'] == chooser; phase = entry['phase']
    require(not (own and phase in ('MAIN1', 'MAIN2')), 'legacy own-main empty-stack question acquired reactive parent')
    if own and phase in PHASES[:3]: return 'OWN_PREMAIN_EMPTY'
    if phase in COMBAT_PHASES: return 'OWN_COMBAT_EMPTY' if own else 'OTHER_COMBAT_EMPTY'
    if not own and phase == 'END_OF_TURN': return 'OTHER_END_EMPTY'
    return 'OTHER_EMPTY'


def candidate(value, index):
    fields(value, 'ordinal abilityId sourceId point opinion checks')
    require(integer(value['ordinal'], minimum=1) and value['ordinal'] == index, 'candidate ordinal mismatch')
    require(value['abilityId'] is None and value['sourceId'] is None
            or integer(value['abilityId']) and integer(value['sourceId']), 'partial or malformed assessment identity')
    require(value['point'] in ('PRE_FILTER', 'HEURISTIC', 'COUNTER_EXTRA', 'SEARCH_OFFERED', 'FINAL_RECHECK'), 'unknown candidate point')
    require(value['opinion'] is None or isinstance(value['opinion'], str) and value['opinion'] in OPINIONS, 'unknown native opinion')
    fields(value['checks'], 'canPlay canTarget canPay')
    require(all(v in ('PASS', 'FAIL', 'NOT_REACHED', 'UNKNOWN') for v in value['checks'].values()), 'unknown check state')


def stage(value, index):
    fields(value, 'point body'); point = value['point']; body = value['body']
    enums = {
        'POLICY_BRANCH': ('branch', {'WAIT', 'BEFORE_LAND', 'LAND_RETURN', 'OWN_COMBO', 'COUNTER_RETURN', 'ETB_COUNTER_RETURN', 'DIRECT_COMBO', 'HEURISTIC', 'REACTIVE_SEARCH'}),
        'SEARCH_MODE': ('mode', {'RESPOND', 'BLOCKED', 'END_STEP'}),
        'TARGET_APPLICATION': ('outcome', {'ACCEPTED', 'REFUSED'}),
        'FINAL_RECHECK': ('outcome', {'ACCEPTED', 'REFUSED'}),
        'FALLBACK': ('reason', {'NO_CONFIG', 'NO_BUDGET', 'SEARCH_ERROR', 'RECHECK_REFUSED', 'GUARD_REFUSED', 'HEURISTIC_ONLY'}),
    }
    require(isinstance(point, str), 'invalid stage point')
    if point in enums:
        key, allowed = enums[point]; fields(body, key)
        require(isinstance(body[key], str) and body[key] in allowed, 'unknown stage value')
    elif point == 'MUST_RESPOND':
        fields(body, 'value'); require(isinstance(body['value'], bool), 'invalid response hint')
    elif point == 'OWN_STACK_VETO':
        fields(body, 'applied'); require(body['applied'] is True, 'veto was not applied')
    elif point == 'SEARCH_RESULT':
        fields(body, 'hold decidedByRollouts reason')
        require(isinstance(body['hold'], bool) and isinstance(body['decidedByRollouts'], bool) and isinstance(body['reason'], str), 'invalid search result')
        try: units = len(body['reason'].encode('utf-16-le')) // 2
        except UnicodeEncodeError: units = 257
        require(units <= 256, 'search reason exceeds native UTF-16 bound or splits a surrogate')
    else: require(False, 'unknown stage point')


def worker(value, index):
    fields(value, 'ordinal getOutcome workerOutcome cancelRequested joinInterrupted aliveAtCheck stopAttempted stopUnsupported')
    require(integer(value['ordinal'], minimum=1) and value['ordinal'] == index, 'worker procedure ordinal mismatch')
    require(value['getOutcome'] in ('RETURNED', 'TIMED_OUT', 'INTERRUPTED', 'ERROR'), 'unknown native get outcome')
    require(value['workerOutcome'] in ('RETURNED', 'EXPIRED', 'THREW', 'UNKNOWN'), 'unknown worker outcome')
    require(isinstance(value['cancelRequested'], bool), 'invalid cancel request')
    require(all(value[k] is None or isinstance(value[k], bool) for k in ('joinInterrupted', 'aliveAtCheck', 'stopAttempted', 'stopUnsupported')), 'invalid unobserved worker scalar')


def validate(record, game):
    d = record['decision']; fields(d, FIELDS)
    require(integer(d['decisionSchemaVersion']) and d['decisionSchemaVersion'] == 2
            and d['decisionType'] == 'REACTIVE_PRIORITY_SELECTION' and d['origin'] == 'ENGINE_PRIORITY', 'unsupported reactive family/version/origin')
    chooser = d['playerId']
    require(game['start'] is not None and integer(chooser) and chooser in game['players'], 'unknown chooser or absent game start')
    require(isinstance(d['decisionId'], str) and d['decisionId'].startswith(str(chooser) + ':')
            and d['decisionId'][len(str(chooser))+1:], 'invalid parent identity/chooser')
    suffix = d['decisionId'][len(str(chooser))+1:]
    try: sequence = int(suffix)
    except ValueError: sequence = None
    require(integer(sequence) and str(sequence) == suffix, 'invalid native decision sequence')
    for key in ('actionExecutionSchemaVersion', 'targetChoiceProvenanceSchemaVersion'):
        require(integer(d[key]) and d[key] == 1, 'unsupported action/provenance version')
    require(d['status'] in ('COMPLETED', 'AI_TIMEOUT', 'ERROR') and integer(d['elapsedNanos'], minimum=0), 'invalid native status/duration')
    require(d['nativeReturn'] in ('NULL_LIST', 'NONNULL_LIST', 'NOT_RETURNED'), 'invalid native return')
    require((d['status'] == 'ERROR') == (d['nativeReturn'] == 'NOT_RETURNED'), 'native error/return mismatch')
    require(d['status'] != 'AI_TIMEOUT' or d['nativeReturn'] == 'NULL_LIST', 'outer timeout returned a list')
    if d['nativeReturn'] == 'NULL_LIST':
        require(isinstance(d['passCause'], str) and d['passCause'] in CAUSES, 'unknown null-return cause')
        require((d['status'] == 'AI_TIMEOUT') == (d['passCause'] == 'AI_TIMEOUT'), 'inner cause relabeled outer timeout')
    else: require(d['passCause'] is None, 'nonnull/error return claims a pass cause')
    _admission.validate(d['admission'], chooser)
    def entry(v):
        fields(v, 'turn phase turnPlayerId stackPresence window')
        require(integer(v['turn'], 32) and isinstance(v['phase'], str) and v['phase'] in PHASES
                and integer(v['turnPlayerId']) and v['turnPlayerId'] in game['players'], 'invalid independent entry clock')
        require(v['stackPresence'] in ('EMPTY', 'NONEMPTY', 'UNKNOWN'), 'invalid stack-presence scalar')
        require(v['window'] == window(v, chooser), 'entry window contradicts actual facts')
    projection(d['entry'], entry)
    if d['nativeReturn'] == 'NONNULL_LIST': projection(d['returnedActions'], action, limit=64)
    else: require(d['returnedActions'] is None, 'absent native list acquired a sequence')
    require(isinstance(d['selectedActions'], list) and len(d['selectedActions']) <= 64, 'invalid bounded selected aliases')
    require(d['actionLinkCoverage'] in ('COMPLETE', 'UNAVAILABLE'), 'invalid alias coverage')
    if d['actionLinkCoverage'] == 'UNAVAILABLE': require(not d['selectedActions'], 'partial alias registration')
    elif d['nativeReturn'] != 'NONNULL_LIST':
        require(d['nativeReturn'] == 'NULL_LIST' and not d['selectedActions'], 'unreturned actions acquired complete aliases')
    else:
        require(d['returnedActions']['coverage'] == 'COMPLETE', 'incomplete native sequence acquired aliases')
        require(len(d['selectedActions']) == len(d['returnedActions']['value']), 'alias cardinality mismatch')
        for index, (selected, returned) in enumerate(zip(d['selectedActions'], d['returnedActions']['value'])):
            fields(selected, 'actionId abilityId sourceId kind')
            action({k: selected[k] for k in ('abilityId', 'sourceId', 'kind')})
            require(selected['actionId'] == d['decisionId'] + ':' + str(index), 'alias index/parent mismatch')
            require({k: selected[k] for k in ('abilityId', 'sourceId', 'kind')} == returned, 'alias differs from captured return')
    require(d['candidateCoverage'] == 'OBSERVED_REACTIVE_POLICY_WORK_V1', 'unknown candidate scope')
    projection(d['candidates'], candidate, limit=64); projection(d['stages'], stage, limit=32); projection(d['workerProcedures'], worker, limit=8)
    if d['admission']['status'] != 'ADMITTED':
        for key in ('entry', 'candidates', 'stages', 'workerProcedures'):
            require(d[key]['coverage'] == 'UNAVAILABLE', 'unadmitted question captured optional data')
        if d['nativeReturn'] == 'NONNULL_LIST':
            require(d['returnedActions']['coverage'] == 'UNAVAILABLE' and d['actionLinkCoverage'] == 'UNAVAILABLE', 'unadmitted list traversed/registered')
    return d


class Audit:
    def __init__(self):
        self.parents = 0
        self.counters = {k: collections.Counter() for k in ('nativeReturns', 'passCauses', 'nativeStatuses', 'windows', 'aliasCoverage', 'inputAvailability', 'projectionCoverage', 'innerGetOutcomes', 'innerWorkerOutcomes', 'returnCardinalities', 'actionExecutionStatuses', 'linkedEngineEvents', 'registeredActionKinds', 'capturedReturnedActionKinds', 'targetOriginAvailability')}

    def observe(self, row):
        d = row['decision']; self.parents += 1
        for key, value in (('nativeReturns', d['nativeReturn']), ('nativeStatuses', d['status']), ('aliasCoverage', d['actionLinkCoverage'])):
            self.counters[key][value] += 1
        if d['passCause'] is not None: self.counters['passCauses'][d['passCause']] += 1
        self.counters['windows'][d['entry']['value']['window'] if d['entry']['coverage'] == 'COMPLETE' else 'UNAVAILABLE'] += 1
        self.counters['inputAvailability']['NOT_AUTHORIZED'] += 1
        for key in ('entry', 'returnedActions', 'candidates', 'stages', 'workerProcedures'):
            value = d[key]
            self.counters['projectionCoverage'][key + ':' + ('ABSENT_NATIVE_LIST' if value is None else value['coverage'])] += 1
        returned = d['returnedActions']
        self.counters['returnCardinalities']['ABSENT_NATIVE_LIST' if returned is None else 'UNKNOWN' if returned['coverage'] == 'UNAVAILABLE'
                else str(len(returned['value'])) if returned['coverage'] == 'COMPLETE' else 'PREFIX:' + str(len(returned['value']))] += 1
        for selected in d['selectedActions']: self.counters['registeredActionKinds'][selected['kind']] += 1
        if returned is not None and returned['coverage'] != 'UNAVAILABLE':
            for captured in returned['value']: self.counters['capturedReturnedActionKinds'][captured['kind']] += 1
        for executed in row['actionExecutions']:
            self.counters['actionExecutionStatuses'][executed['status']] += 1
            for event in executed['engineEvents']:
                self.counters['linkedEngineEvents'][event['type']] += 1
                if event['type'] == 'STACK_ADDED':
                    provenance = event.get('targetChoiceProvenance')
                    self.counters['targetOriginAvailability']['UNAVAILABLE_SNAPSHOT' if provenance is None else 'SNAPSHOT_OBSERVED'] += 1
                    if provenance is not None:
                        for group in provenance['abilities']:
                            for origin in group['targetChoices']:
                                self.counters['targetOriginAvailability']['UNKNOWN' if origin is None else 'EXPLICIT'] += 1
        if d['workerProcedures']['coverage'] != 'UNAVAILABLE':
            for receipt in d['workerProcedures']['value']:
                self.counters['innerGetOutcomes'][receipt['getOutcome']] += 1
                self.counters['innerWorkerOutcomes'][receipt['workerOutcome']] += 1

    def snapshot(self):
        return dict(capability=CAPABILITY, parents=self.parents, **{k: dict(v) for k,v in self.counters.items()},
                    trainingReady=False, exampleArtifact='EXCLUDED_LEGACY_EXAMPLES_ONLY', outcomeLabels='NOT_AUTHORIZED')
