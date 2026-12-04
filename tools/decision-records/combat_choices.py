"""Strict COMBAT_DIAGNOSTICS_V1 lifecycles. No rules queries, model inputs or inferred joins."""
import collections
import importlib.util
from pathlib import Path

_spec = importlib.util.spec_from_file_location('forge_combat_admission_receipts', Path(__file__).with_name('admission_receipts.py'))
_admissions = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_admissions)

CAPABILITY = 'COMBAT_DIAGNOSTICS_V1'
FAMILIES = {
    'ATTACK_DECLARATION': ('COMBAT_ATTACK_DECLARATION', {'PHASE_ATTACK_DECLARATION'}, 'PLAYER'),
    'BLOCK_DECLARATION': ('COMBAT_BLOCK_DECLARATION', {'PHASE_BLOCK_DECLARATION'}, 'PLAYER'),
    'BLOCKER_ORDER': ('COMBAT_BLOCKER_ORDER', {'PHASE_BLOCKER_ORDER'}, 'CARD'),
    'ATTACKER_ORDER': ('COMBAT_ATTACKER_ORDER', {'PHASE_ATTACKER_ORDER'}, 'CARD'),
    'BLOCKER_INSERTION': ('COMBAT_BLOCKER_INSERTION', {'PHASE_BLOCKER_INSERTION'}, 'CARD'),
    'DAMAGE_ALLOCATION': ('COMBAT_DAMAGE_ALLOCATION', {'PHASE_ATTACKER_DAMAGE', 'PHASE_BLOCKER_DAMAGE'}, 'CARD'),
}
BOUNDARIES = {value[0] for value in FAMILIES.values()}
DECLARATIONS = {'ATTACK_DECLARATION', 'BLOCK_DECLARATION'}
ORDERS = {'BLOCKER_ORDER', 'ATTACKER_ORDER', 'BLOCKER_INSERTION'}
PHASES = {'UNTAP', 'UPKEEP', 'DRAW', 'MAIN1', 'COMBAT_BEGIN', 'COMBAT_DECLARE_ATTACKERS',
          'COMBAT_DECLARE_BLOCKERS', 'COMBAT_FIRST_STRIKE_DAMAGE', 'COMBAT_DAMAGE', 'COMBAT_END',
          'MAIN2', 'END_OF_TURN', 'CLEANUP'}
REASONS = {'ADMISSION_SAMPLED', 'BUDGET_EXHAUSTED', 'QUESTION_LIMIT', 'PREFIX_LIMIT', 'UNBOUND_REFERENCE',
           'CAPTURE_FAILED', 'INTERRUPTED', 'CLOSED', 'UNSUPPORTED', 'COUNTER_OVERFLOW'}
ISSUES = ('UNBOUND_DEFENDER', 'NEGATIVE_AMOUNT', 'INVALID_ORDER_RETURN', 'INCOMPLETE_REQUEST',
          'INCOMPLETE_RESULT', 'NATIVE_ERROR', 'MISSING_TERMINAL', 'MISSING_CLOSE',
          'WORKER_EVIDENCE_UNOBSERVED', 'STAGE_EVIDENCE_PREFIX', 'ENGINE_OUTCOME_UNOBSERVED')
NATIVE_POINTS = {
    'ATTACK_DECLARATION': {'HEURISTIC_RETURNED', 'BANDING_RETURNED', 'SEARCH_REPLACED', 'SEARCH_NOT_REPLACED',
                           'OUTER_EXPIRED', 'FEASIBILITY_FILTERED', 'NATIVE_LEGALITY_REPAIRED'},
    'BLOCK_DECLARATION': {'HEURISTIC_RETURNED', 'OUTER_EXPIRED', 'REQUIRED_BLOCKS_COMPLETED', 'TEAM_BLOCKS_ROLLED_BACK'},
}
MAX_ITEMS = 128
MAX_LONG = (1 << 63) - 1


def require(ok, message):
    if not ok: raise ValueError('combat choice: ' + message)


def integer(value, bits=64, minimum=None):
    return isinstance(value, int) and not isinstance(value, bool) and (-(1 << (bits-1)) if minimum is None else minimum) <= value < 1 << (bits-1)


def fields(value, names):
    require(isinstance(value, dict) and set(value) == set(names.split()), 'unexpected or missing fields: ' + names)


def capabilities(metadata):
    version = metadata.get('choiceEventSchemaVersion')
    require(version is None or integer(version) and version in (1, 2), 'unsupported standalone container')
    declared = metadata.get('combatChoiceSchemaVersion')
    reactive = metadata.get('reactivePrioritySchemaVersion')
    decision_version = metadata.get('decisionEventSchemaVersion')
    if reactive is not None:
        require(integer(reactive) and reactive == 1 and integer(decision_version) and decision_version == 2
                and version == 2, 'unsupported reactive capability/container')
        require(integer(metadata.get('priorityObservationAccountingSchemaVersion'))
                and metadata['priorityObservationAccountingSchemaVersion'] == 1, 'reactive capability requires root accounting')
    else:
        require(decision_version is None or integer(decision_version) and decision_version == 1, 'unsupported decision capability')
        require(metadata.get('priorityObservationAccountingSchemaVersion') is None, 'root accounting without reactive capability')
    if version == 2:
        require(integer(declared) and declared == 1 or reactive == 1, 'V2 requires supported combat capability')
    else: require(declared is None, 'combat capability without choice container V2')
    if declared is not None:
        require(integer(declared) and declared == 1 and version == 2, 'unsupported combat capability/container')
        require(metadata.get('observationAccountingSchemaVersion') == 2
                and integer(metadata['observationAccountingSchemaVersion']), 'V2 requires accounting V2')
    for key in ('mulliganChoiceSchemaVersion', 'mulliganProcedureSchemaVersion'):
        require(metadata.get(key) is None, 'unsupported declared family: ' + key)


def reference(value, players, kind=None):
    fields(value, 'type id')
    require(value['type'] in ('CARD', 'PLAYER') and integer(value['id']), 'invalid native entity identity')
    require(kind is None or value['type'] == kind, 'invalid entity role')
    if value['type'] == 'PLAYER': require(value['id'] in players, 'unknown referenced player')


def projection(value, mapper, scalar=False):
    fields(value, 'coverage value reason')
    coverage = value['coverage']
    require(coverage in ('COMPLETE', 'PREFIX', 'UNAVAILABLE'), 'invalid projection coverage')
    if coverage == 'UNAVAILABLE':
        require(value['value'] is None and isinstance(value['reason'], str) and value['reason'] in REASONS, 'invalid unavailable projection')
        return coverage
    require(value['value'] is not None, 'captured projection has no value')
    require(value['reason'] is None if coverage == 'COMPLETE' else isinstance(value['reason'], str) and value['reason'] in REASONS, 'invalid projection reason')
    require(not scalar or coverage == 'COMPLETE', 'scalar projection cannot be a prefix')
    nested = mapper(value['value'])
    if nested is not None:
        require((coverage == 'COMPLETE') == all(v == 'COMPLETE' for v in nested), 'outer/nested completeness mismatch')
    return coverage


def sequence(value, mapper):
    def check(items):
        require(isinstance(items, list) and len(items) <= MAX_ITEMS, 'invalid captured sequence/prefix')
        require(value['coverage'] != 'COMPLETE' or len(items) < MAX_ITEMS, 'cap reached without exhaustion witness')
        for item in items: mapper(item)
    return projection(value, check)


def cards(value, players):
    return sequence(value, lambda item: reference(item, players, 'CARD'))


def assignment(value, start, players):
    attack = start['choiceType'] == 'ATTACK_DECLARATION'
    def edge(item):
        fields(item, 'attacker defender' if attack else 'blocker attacker')
        reference(item['attacker'], players, 'CARD')
        reference(item['defender'] if attack else item['blocker'], players, None if attack else 'CARD')
    return sequence(value, edge)


def request(value, start, players):
    family = start['choiceType']
    def check(v):
        if family in DECLARATIONS:
            fields(v, 'assignment')
            return [assignment(v['assignment'], start, players)]
        if family in ('BLOCKER_ORDER', 'ATTACKER_ORDER'):
            fields(v, 'offered')
            return [cards(v['offered'], players)]
        if family == 'BLOCKER_INSERTION':
            fields(v, 'newBlocker priorOrder'); reference(v['newBlocker'], players, 'CARD')
            return [cards(v['priorOrder'], players)]
        fields(v, 'opposition remaining damage defender overrideOrder step side')
        require(integer(v['damage'], 32) and isinstance(v['overrideOrder'], bool), 'invalid received damage/override')
        require(v['step'] in ('FIRST_STRIKE', 'NORMAL'), 'invalid native damage step')
        require(v['side'] == ('ATTACKER' if start['origin'] == 'PHASE_ATTACKER_DAMAGE' else 'BLOCKER'), 'damage origin/side mismatch')
        if v['defender'] is not None: reference(v['defender'], players)
        nested = [cards(v['opposition'], players)]
        if v['remaining'] is not None: nested.append(cards(v['remaining'], players))
        return nested
    return projection(value, check)


def result(value, start, players):
    family = start['choiceType']
    def check(v):
        require(isinstance(v, dict), 'invalid result value')
        kind = v.get('kind')
        if family in DECLARATIONS:
            fields(v, 'kind assignment'); require(kind == 'ASSIGNMENT', 'invalid assignment return')
            return [assignment(v['assignment'], start, players)]
        if family in ORDERS:
            if kind == 'NULL': fields(v, 'kind'); return []
            fields(v, 'kind items'); require(kind == 'SEQUENCE', 'invalid ordering return')
            return [cards(v['items'], players)]
        if kind == 'DEFER': fields(v, 'kind'); return []
        fields(v, 'kind entries'); require(kind == 'MAP', 'invalid allocation return tag')
        def allocation(item):
            fields(item, 'recipient amount'); require(integer(item['amount'], 32), 'invalid allocation amount')
            recipient = item['recipient']; require(isinstance(recipient, dict), 'invalid allocation recipient')
            if recipient.get('kind') == 'DEFENDER': fields(recipient, 'kind')
            else:
                fields(recipient, 'kind card'); require(recipient['kind'] == 'CARD', 'unknown allocation recipient')
                reference(recipient['card'], players, 'CARD')
        return [sequence(v['entries'], allocation)]
    return projection(value, check)


def _no_captured_collections(value):
    if isinstance(value, list): return False
    if not isinstance(value, dict): return True
    return all(_no_captured_collections(v) for v in value.values())


def start(value, game):
    fields(value, 'choiceSchemaVersion choiceId status choiceType boundary chooserPlayerId chooserKind subject origin parentChoiceId entry admission request')
    family = value['choiceType']
    require(isinstance(family, str) and family in FAMILIES, 'unsupported V2 family')
    boundary, origins, subject_kind = FAMILIES[family]
    require(value['boundary'] == boundary and value['origin'] in origins, 'family/boundary/origin mismatch')
    players = game['players']; chooser = value['chooserPlayerId']
    require(game['start'] is not None and integer(chooser) and chooser in players and value['chooserKind'] == 'AI', 'invalid original chooser/start mapping')
    reference(value['subject'], players, subject_kind)
    if family in DECLARATIONS: require(value['subject']['id'] == chooser, 'unsupported delegated declaration')
    require(value['parentChoiceId'] is None, 'unsupported source-free parent')
    _admissions.validate(value['admission'], chooser)
    def entry(v):
        fields(v, 'turn phase turnPlayerId')
        require(integer(v['turn'], 32) and v['phase'] in PHASES and integer(v['turnPlayerId']) and v['turnPlayerId'] in players, 'invalid independent entry clock')
        if family in DECLARATIONS:
            require(v['phase'] == ('COMBAT_DECLARE_ATTACKERS' if family == 'ATTACK_DECLARATION' else 'COMBAT_DECLARE_BLOCKERS'), 'declaration entry/origin mismatch')
        if family == 'ATTACK_DECLARATION': require(v['turnPlayerId'] == chooser, 'attack outside subject turn')
    projection(value['entry'], entry, scalar=True)
    request(value['request'], value, players)
    if value['admission']['status'] != 'ADMITTED':
        require(value['entry']['coverage'] == 'UNAVAILABLE', 'unadmitted entry claims a clock capture')
        require(_no_captured_collections(value['request']), 'unadmitted request traversed collections')


def workers(value):
    fields(value, 'coverage totalTasks enrolled states futureCancelled waitInterrupted reason')
    require(value['coverage'] in ('COMPLETE', 'PREFIX') and integer(value['totalTasks'], 32, 0)
            and integer(value['enrolled'], 32, 1) and value['enrolled'] <= min(64, value['totalTasks']), 'invalid worker prefix')
    states = value['states']; fields(states, 'NOT_STARTED RUNNING RETURNED EXPIRED THREW')
    require(all(integer(n, 32, 0) for n in states.values()) and sum(states.values()) == value['enrolled'], 'worker states do not partition enrolled slots')
    cancelled = value['futureCancelled']
    require(cancelled is None or integer(cancelled, 32, 0) and cancelled <= value['enrolled'], 'invalid cancellation count')
    require(isinstance(value['waitInterrupted'], bool), 'invalid interrupted-wait flag')
    if value['coverage'] == 'COMPLETE':
        require(value['reason'] is None and not value['waitInterrupted'] and value['enrolled'] == value['totalTasks']
                and cancelled is not None and states['NOT_STARTED'] == states['RUNNING'] == 0, 'worker receipt falsely claims complete evidence')
    else:
        require(value['reason'] in ('PREFIX_LIMIT', 'BUDGET_EXHAUSTED', 'INTERRUPTED', 'WORKERS_IN_FLIGHT'), 'invalid worker missingness')
    if value['waitInterrupted']:
        require(cancelled is None and value['coverage'] == 'PREFIX' and value['reason'] == 'INTERRUPTED', 'interrupted wait claims cancellation results')


def evidence(value, state, game):
    fields(value, 'choiceSchemaVersion choiceId status ordinal tag body')
    prior = state['evidence']; start_value = state['start']['choice']; terminal = state['terminal']
    family = start_value['choiceType']; tag = value['tag']; body = value['body']; players = game['players']
    require(integer(value['ordinal'], 32, 1) and value['ordinal'] == len(prior) + 1 and len(prior) < 17, 'invalid evidence ordinal/prefix')
    require(not any(p['choice']['tag'] == 'ENGINE_CLOSE' for p in prior), 'evidence after close')
    native = tag in ('NATIVE_STAGE', 'WORKERS')
    require(terminal is None if native else terminal is not None, 'evidence on wrong side of native terminal')
    if terminal is not None and terminal['choice']['status'] == 'ERROR':
        require(tag == 'ENGINE_CLOSE' and isinstance(body, dict) and body.get('outcome') == 'ERROR', 'native error acquired applied/committed evidence')
    if tag == 'ENGINE_CLOSE':
        fields(body, 'outcome omittedEvidence')
        allowed = {'COMMITTED', 'RETRY', 'CANCELLED', 'ERROR'} if family in DECLARATIONS else {'APPLIED', 'RETRY', 'CANCELLED', 'ERROR'} | ({'DEFERRED'} if family == 'DAMAGE_ALLOCATION' else set())
        require(body['outcome'] in allowed and integer(body['omittedEvidence'], minimum=0), 'invalid attempt close')
        if family == 'DAMAGE_ALLOCATION' and body['outcome'] in ('APPLIED', 'DEFERRED'):
            captured = terminal['choice']['result']
            kind = None if captured is None or captured['coverage'] == 'UNAVAILABLE' else captured['value']['kind']
            if kind == 'DEFER': require(body['outcome'] == 'DEFERRED', 'deferred return cannot close as applied')
            if kind == 'MAP': require(body['outcome'] == 'APPLIED', 'map return cannot close as deferred')
            for earlier in prior:
                fact = earlier['choice']
                if fact['tag'] == 'ENGINE_APPLICATION':
                    expected = 'DEFERRED' if fact['body']['outcome'] == 'DAMAGE_DEFERRED' else 'APPLIED'
                    require(body['outcome'] == expected, 'close contradicts observed consumption')
    else:
        require(len(prior) < 16, 'nonclosing evidence beyond prefix cap')
        if tag == 'NATIVE_STAGE':
            require(family in DECLARATIONS, 'stage on nondeclaration')
            fields(body, 'point assignment'); require(body['point'] in NATIVE_POINTS[family], 'invalid native stage')
            assignment(body['assignment'], start_value, players)
        elif tag == 'WORKERS':
            require(family == 'ATTACK_DECLARATION' and start_value['admission']['status'] == 'ADMITTED', 'unsupported worker evidence')
            workers(body)
        elif tag == 'ENGINE_COST':
            require(family in DECLARATIONS, 'cost on nondeclaration')
            fields(body, 'entity outcome'); reference(body['entity'], players, 'CARD')
            require(body['outcome'] in ('ACCEPTED', 'DECLINED'), 'invalid native cost outcome')
        elif tag == 'ENGINE_REPAIR':
            require(family in DECLARATIONS, 'repair on nondeclaration')
            fields(body, 'assignment'); assignment(body['assignment'], start_value, players)
        elif tag == 'ENGINE_COMMIT':
            require(family in DECLARATIONS, 'commit on nondeclaration')
            fields(body, 'eventType assignment')
            require(body['eventType'] == ('ATTACKERS_DECLARED' if family == 'ATTACK_DECLARATION' else 'BLOCKERS_DECLARED'), 'commit/family mismatch')
            assignment(body['assignment'], start_value, players)
        elif tag == 'ENGINE_APPLICATION':
            fields(body, 'outcome')
            allowed = {'ORDER_APPLIED'} if family in ORDERS else {'DAMAGE_MAP_APPLIED', 'DAMAGE_DEFERRED'} if family == 'DAMAGE_ALLOCATION' else set()
            require(body['outcome'] in allowed, 'invalid application/family')
            native_result = terminal['choice']['result']
            if native_result['coverage'] != 'UNAVAILABLE':
                kind = native_result['value']['kind']
                if kind == 'DEFER': require(body['outcome'] == 'DAMAGE_DEFERRED', 'DEFER was applied as a map')
                elif kind == 'MAP': require(body['outcome'] == 'DAMAGE_MAP_APPLIED', 'map was relabeled defer')
        else: require(False, 'unknown evidence tag')
    if start_value['admission']['status'] != 'ADMITTED': require(_no_captured_collections(body), 'unadmitted evidence traversed collections')


def accept(record, game):
    require(set(record) <= {'type', 'game', 'eventIndex', 'turn', 'phase', 'choice'}, 'unexpected outer diagnostics')
    value = record.get('choice'); require(isinstance(value, dict), 'missing choice')
    require(integer(value.get('choiceSchemaVersion')) and value['choiceSchemaVersion'] == 2, 'unsupported schema')
    cid = value.get('choiceId'); require(isinstance(cid, str) and cid, 'invalid choice identity')
    status = value.get('status'); states = game['choices']
    if status == 'STARTED':
        require(cid not in states, 'duplicate choice identity')
        start(value, game)
        states[cid] = dict(start=record, terminal=None, evidence=[], postOutcome=game['outcome'] is not None)
        return
    require(cid in states, 'record lacks prior start')
    state = states[cid]
    require(state['start']['choice']['choiceSchemaVersion'] == 2, 'cross-version choice association')
    if status == 'EVIDENCE':
        evidence(value, state, game); state['evidence'].append(record)
    else:
        fields(value, 'choiceSchemaVersion choiceId status result elapsedNanos')
        require(status in ('COMPLETED', 'ERROR') and state['terminal'] is None, 'invalid/duplicate native terminal')
        require(integer(value['elapsedNanos'], minimum=0), 'invalid duration')
        if status == 'ERROR': require(value['result'] is None, 'native error claims a result')
        else:
            result(value['result'], state['start']['choice'], game['players'])
            if state['start']['choice']['admission']['status'] != 'ADMITTED':
                require(_no_captured_collections(value['result']), 'unadmitted terminal traversed collections')
        state['terminal'] = record
    state['postOutcome'] |= game['outcome'] is not None
    states[cid] = state


def diagnostic_validation(state):
    start_value = state['start']['choice']; terminal = state['terminal']; family = start_value['choiceType']; issues = set()
    req = start_value['request']; observed = None if terminal is None else terminal['choice']['result']
    if req['coverage'] != 'COMPLETE': issues.add('INCOMPLETE_REQUEST')
    if terminal is None: issues.update(('MISSING_TERMINAL', 'INCOMPLETE_RESULT'))
    elif terminal['choice']['status'] == 'ERROR': issues.add('NATIVE_ERROR')
    elif observed['coverage'] != 'COMPLETE': issues.add('INCOMPLETE_RESULT')
    close = next((r['choice']['body'] for r in state['evidence'] if r['choice']['tag'] == 'ENGINE_CLOSE'), None)
    if close is None: issues.update(('MISSING_CLOSE', 'ENGINE_OUTCOME_UNOBSERVED'))
    if family == 'ATTACK_DECLARATION' and not any(r['choice']['tag'] == 'WORKERS' for r in state['evidence']): issues.add('WORKER_EVIDENCE_UNOBSERVED')
    if close is not None and close['omittedEvidence']: issues.add('STAGE_EVIDENCE_PREFIX')
    def incomplete(value):
        if isinstance(value, dict):
            return ('coverage' in value and value['coverage'] != 'COMPLETE') or any(incomplete(v) for v in value.values())
        return isinstance(value, list) and any(incomplete(v) for v in value)
    if any(incomplete(r['choice']['body']) for r in state['evidence']): issues.add('STAGE_EVIDENCE_PREFIX')
    order_check = 'UNPROVEN' if family in ORDERS else 'NOT_APPLICABLE'
    allocation_check = 'UNPROVEN' if family == 'DAMAGE_ALLOCATION' else 'NOT_APPLICABLE'
    complete = observed is not None and observed['coverage'] == 'COMPLETE' and req['coverage'] == 'COMPLETE'
    if complete and family in ORDERS:
        given = req['value']; returned = observed['value']
        offered = given['priorOrder' if family == 'BLOCKER_INSERTION' else 'offered']['value']
        identifiers = [r['id'] for r in offered]
        if len(set(identifiers)) == len(identifiers):
            selected = None if returned['kind'] == 'NULL' else [r['id'] for r in returned['items']['value']]
            if family == 'BLOCKER_INSERTION':
                new_id = given['newBlocker']['id']
                valid = selected is not None and new_id not in identifiers and selected.count(new_id) == 1 and [v for v in selected if v != new_id] == identifiers
            else: valid = selected is not None and collections.Counter(selected) == collections.Counter(identifiers)
            order_check = ('VALID_INSERTION' if family == 'BLOCKER_INSERTION' else 'VALID_PERMUTATION') if valid else 'INVALID_NATIVE_RETURN'
            if not valid: issues.add('INVALID_ORDER_RETURN')
    if complete and family == 'DAMAGE_ALLOCATION':
        returned = observed['value']; allocation_check = 'DEFERRED' if returned['kind'] == 'DEFER' else 'OBSERVED_MAP'
        if returned['kind'] == 'MAP':
            entries = returned['entries']['value']
            if any(v['amount'] < 0 for v in entries): issues.add('NEGATIVE_AMOUNT')
            if req['value']['defender'] is None and any(v['recipient']['kind'] == 'DEFENDER' for v in entries): issues.add('UNBOUND_DEFENDER')
    return dict(orderCheck=order_check, allocationCheck=allocation_check, issues=[v for v in ISSUES if v in issues])


def row(state, run, number, game):
    terminal = state['terminal']; diagnostics = diagnostic_validation(state)
    return dict(choiceDatasetSchemaVersion=2, runId=run['metadata']['runId'], game=number,
                choiceId=state['start']['choice']['choiceId'], start=state['start'], terminal=terminal,
                status=terminal['choice']['status'] if terminal else 'INCOMPLETE',
                gameExecutionStatus=game['execution']['status'], postOutcome=state['postOutcome'],
                censored=run['finished']['status'] == 'ABORTED' or game['execution']['status'] != 'NORMAL'
                         or state['postOutcome'] or terminal is None or terminal['choice']['status'] == 'ERROR'
                         or 'MISSING_CLOSE' in diagnostics['issues'], trainingReady=False,
                capability=CAPABILITY, evidence=state['evidence'], diagnosticValidation=diagnostics)
