"""Strict MULLIGAN_DIAGNOSTICS_V1; native diagnostics never imply legality or learning permission."""
import importlib.util
from pathlib import Path

_spec = importlib.util.spec_from_file_location('forge_mulligan_admissions', Path(__file__).with_name('admission_receipts.py'))
_admissions = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_admissions)

CAPABILITY = 'MULLIGAN_DIAGNOSTICS_V1'
FAMILIES = {'KEEP_HAND': 'MULLIGAN_KEEP_HAND', 'BOTTOM_BATCH': 'MULLIGAN_BOTTOM_BATCH'}
BOUNDARIES = set(FAMILIES.values())
RULES = {'Original', 'Paris', 'Vancouver', 'London', 'Houston'}
PATHS = {'SMART', 'STANDARD', 'SMART_FALLBACK', 'UNKNOWN'}
REASONS = {'ADMISSION_SAMPLED', 'BUDGET_EXHAUSTED', 'QUESTION_LIMIT', 'PREFIX_LIMIT', 'UNBOUND_REFERENCE',
           'CAPTURE_FAILED', 'INTERRUPTED', 'CLOSED', 'COUNTER_OVERFLOW', 'UNSUPPORTED'}
ISSUES = ('NEGATIVE_REQUEST_COUNT', 'REQUEST_EXCEEDS_HAND', 'NULL_NATIVE_BATCH', 'DUPLICATE_NATIVE_CARD',
          'OUTSIDE_RECEIVED_HAND', 'WRONG_NATIVE_COUNT', 'INCOMPLETE_ENTRY', 'INCOMPLETE_RESULT',
          'NATIVE_ERROR', 'MISSING_TERMINAL', 'MISSING_CLOSE', 'STAGE_EVIDENCE_PREFIX', 'ENGINE_OUTCOME_UNOBSERVED')
MAX_ITEMS = 64
OUTER_FIELDS = {'type', 'game', 'eventIndex', 'turn', 'phase', 'choice'}
PHASES = {'UNTAP', 'UPKEEP', 'DRAW', 'MAIN1', 'COMBAT_BEGIN', 'COMBAT_DECLARE_ATTACKERS',
          'COMBAT_DECLARE_BLOCKERS', 'COMBAT_FIRST_STRIKE_DAMAGE', 'COMBAT_DAMAGE', 'COMBAT_END',
          'MAIN2', 'END_OF_TURN', 'CLEANUP'}


def require(ok, message):
    if not ok: raise ValueError('mulligan choice: ' + message)


def integer(value, bits=64, minimum=None):
    return isinstance(value, int) and not isinstance(value, bool) and (-(1 << (bits-1)) if minimum is None else minimum) <= value < 1 << (bits-1)


def fields(value, names):
    require(isinstance(value, dict) and set(value) == set(names.split()), 'unexpected or missing fields: ' + names)


def outer(record, allowed, kind):
    require(set(record) <= allowed and record.get('type') == kind, 'unexpected outer diagnostics/type')
    if 'turn' in record: require(integer(record['turn'], 32, 1), 'invalid optional emission turn')
    if 'phase' in record:
        require('turn' in record and isinstance(record['phase'], str) and record['phase'] in PHASES, 'invalid optional emission phase')


def capabilities(metadata):
    choice, procedure = (metadata.get(k) for k in ('mulliganChoiceSchemaVersion', 'mulliganProcedureSchemaVersion'))
    if choice is None and procedure is None: return
    require(integer(choice) and choice == 1 and integer(procedure) and procedure == 1, 'unsupported or unpaired capabilities')
    require(integer(metadata.get('choiceEventSchemaVersion')) and metadata['choiceEventSchemaVersion'] == 2
            and integer(metadata.get('observationAccountingSchemaVersion')) and metadata['observationAccountingSchemaVersion'] == 2,
            'mulligan requires choice container/accounting V2')


def projection(value, mapper, scalar=False):
    fields(value, 'coverage value reason')
    coverage = value['coverage']
    require(isinstance(coverage, str) and coverage in ('COMPLETE', 'PREFIX', 'UNAVAILABLE'), 'invalid projection coverage')
    if coverage == 'UNAVAILABLE':
        require(value['value'] is None and isinstance(value['reason'], str) and value['reason'] in REASONS, 'invalid unavailable projection')
    else:
        require(value['value'] is not None, 'captured projection lacks a value')
        require(value['reason'] is None if coverage == 'COMPLETE' else isinstance(value['reason'], str) and value['reason'] in REASONS, 'invalid projection reason')
        require(not scalar or coverage == 'COMPLETE', 'scalar cannot be a prefix')
        mapper(value['value'])
    return coverage


def card(value):
    fields(value, 'type id')
    require(value['type'] == 'CARD' and integer(value['id']), 'invalid native card reference')


def cards(value):
    def check(items):
        require(isinstance(items, list) and len(items) <= MAX_ITEMS, 'invalid card prefix')
        require(value['coverage'] != 'COMPLETE' or len(items) < MAX_ITEMS, 'exact-cap sequence lacks an exhaustion witness')
        for item in items: card(item)
    return projection(value, check)


def procedure(value, players):
    fields(value, 'rule firstMulliganFree timesMulliganed firstPlayerId')
    require(isinstance(value['rule'], str) and value['rule'] in RULES, 'unsupported built-in rule')
    require(isinstance(value['firstMulliganFree'], bool) and integer(value['timesMulliganed'], 32), 'invalid native procedure scalars')
    require(integer(value['firstPlayerId']) and value['firstPlayerId'] in players, 'unknown procedure first player')


def start(value, game):
    fields(value, 'choiceSchemaVersion choiceId status choiceType boundary origin chooserPlayerId chooserKind subjectPlayerId parentChoiceId procedure entry admission request')
    family = value['choiceType']
    require(isinstance(family, str) and family in FAMILIES and value['boundary'] == FAMILIES[family], 'family/boundary mismatch')
    chooser = value['chooserPlayerId']
    require(game['start'] is not None and integer(chooser) and chooser in game['players'] and value['chooserKind'] == 'AI', 'invalid original chooser/start mapping')
    require(integer(value['subjectPlayerId']) and value['subjectPlayerId'] == chooser and value['parentChoiceId'] is None, 'unsupported delegated/parented request')
    procedure(value['procedure'], game['players'])
    rule = value['procedure']['rule']
    origin = 'SERVICE_KEEP' if family == 'KEEP_HAND' else 'LONDON_REDRAW_BOTTOM' if rule == 'London' else 'HOUSTON_KEEP_BOTTOM' if rule == 'Houston' else None
    require(origin is not None and value['origin'] == origin and not (family == 'KEEP_HAND' and rule == 'Houston'), 'rule/origin/family mismatch')
    _admissions.validate(value['admission'], chooser)
    def entry(v):
        fields(v, 'gameStage')
        require(v['gameStage'] == 'Mulligan', 'unsupported source-free entry stage')
    projection(value['entry'], entry, scalar=True)
    request = value['request']
    fields(request, 'cardsToReturn countMeaning hand')
    require(integer(request['cardsToReturn'], 32), 'invalid native request count')
    meaning = 'REQUESTED_BOTTOM_BATCH' if family == 'BOTTOM_BATCH' else 'RULE_TUCK_TOTAL' if rule == 'London' else 'UNUSED_RULE_COUNT'
    require(request['countMeaning'] == meaning, 'rule/count meaning mismatch')
    cards(request['hand'])
    if value['admission']['status'] != 'ADMITTED':
        require(request['hand']['coverage'] == 'UNAVAILABLE', 'unadmitted entry traversed hand')


def result(value, start_value):
    require(isinstance(value, dict), 'missing native result')
    if start_value['choiceType'] == 'KEEP_HAND':
        fields(value, 'kind keep')
        require(value['kind'] == 'KEEP_RESULT' and isinstance(value['keep'], bool), 'invalid native keep result')
    elif value.get('kind') == 'NULL_BATCH':
        fields(value, 'kind')
    else:
        fields(value, 'kind items')
        require(value['kind'] == 'BATCH', 'invalid native bottom result')
        cards(value['items'])
        if start_value['admission']['status'] != 'ADMITTED':
            require(value['items']['coverage'] == 'UNAVAILABLE', 'unadmitted result traversed batch')


def evidence(value, state):
    fields(value, 'choiceSchemaVersion choiceId status ordinal tag body')
    prior, terminal, start_value = state['evidence'], state['terminal'], state['start']['choice']
    require(integer(value['ordinal'], minimum=1) and value['ordinal'] == len(prior) + 1 and len(prior) < 17, 'invalid evidence ordinal/prefix')
    require(not any(p['choice']['tag'] == 'ENGINE_CLOSE' for p in prior), 'evidence after engine close')
    tag, body = value['tag'], value['body']
    require(isinstance(tag, str) and tag in ('POLICY_STAGE', 'MOVE_ROUTINE_RETURNED', 'ENGINE_CLOSE'), 'unsupported evidence tag')
    require(terminal is None if tag == 'POLICY_STAGE' else terminal is not None, 'evidence on wrong side of native terminal')
    if tag == 'POLICY_STAGE':
        require(len(prior) < 16, 'stage beyond prefix cap')
        fields(body, 'path')
        require(isinstance(body['path'], str) and body['path'] in PATHS - {'UNKNOWN'}, 'invalid native policy stage')
        previous = [p['choice']['body']['path'] for p in prior]
        require(not previous or previous == ['SMART'] and body['path'] == 'SMART_FALLBACK', 'contradictory native policy stages')
        return
    native = terminal['choice']
    if native['status'] == 'ERROR':
        require(tag == 'ENGINE_CLOSE' and isinstance(body, dict) and body.get('outcome') == 'ERROR', 'native error acquired successful continuation')
    if tag == 'ENGINE_CLOSE':
        fields(body, 'outcome omittedEvidence')
        allowed = {'KEEP_APPLIED', 'MULLIGAN_SELECTED'} if start_value['choiceType'] == 'KEEP_HAND' else {'BATCH_ITERATED'}
        require(isinstance(body['outcome'], str) and body['outcome'] in allowed | {'CANCELLED', 'ERROR'}
                and integer(body['omittedEvidence'], minimum=0), 'invalid engine close')
        if native['status'] == 'COMPLETED':
            result_value = native['result']
            if body['outcome'] in ('KEEP_APPLIED', 'MULLIGAN_SELECTED'):
                require(result_value['keep'] == (body['outcome'] == 'KEEP_APPLIED'), 'engine close contradicts keep return')
            if body['outcome'] == 'BATCH_ITERATED': require(result_value['kind'] == 'BATCH', 'null batch cannot be iterated')
        return
    require(len(prior) < 16 and start_value['choiceType'] == 'BOTTOM_BATCH' and native['result']['kind'] == 'BATCH', 'move evidence on unsupported native result/family')
    fields(body, 'requested returned')
    def card_value(v):
        require(isinstance(v, dict), 'invalid routine card value')
        if v.get('kind') == 'NULL_CARD': fields(v, 'kind')
        else:
            fields(v, 'kind card')
            require(v['kind'] == 'CARD', 'invalid routine card kind')
            card(v['card'])
            require(start_value['admission']['status'] == 'ADMITTED', 'unadmitted move read card identity')
    for key in ('requested', 'returned'): projection(body[key], card_value, scalar=True)


def accept(record, game):
    outer(record, OUTER_FIELDS, 'AI_SUBORDINATE_CHOICE')
    value = record.get('choice')
    require(isinstance(value, dict) and integer(value.get('choiceSchemaVersion')) and value['choiceSchemaVersion'] == 2, 'unsupported choice schema')
    cid = value.get('choiceId')
    require(isinstance(cid, str) and cid, 'invalid choice identity')
    states = game['choices']
    if value.get('status') == 'STARTED':
        require(cid not in states, 'duplicate choice identity')
        start(value, game)
        states[cid] = dict(start=record, terminal=None, evidence=[], postOutcome=game['outcome'] is not None)
        return
    require(cid in states, 'record lacks prior start')
    state = states[cid]
    require(state['start']['choice']['choiceSchemaVersion'] == 2 and state['start']['choice']['choiceType'] in FAMILIES, 'cross-family choice association')
    if value.get('status') == 'EVIDENCE':
        evidence(value, state)
        state['evidence'].append(record)
    else:
        fields(value, 'choiceSchemaVersion choiceId status result policyPath elapsedNanos')
        require(value['status'] in ('COMPLETED', 'ERROR') and state['terminal'] is None, 'invalid/duplicate native terminal')
        require(integer(value['elapsedNanos'], minimum=0) and isinstance(value['policyPath'], str) and value['policyPath'] in PATHS, 'invalid native duration/path')
        if value['status'] == 'ERROR': require(value['result'] is None, 'native error claims a result')
        else: result(value['result'], state['start']['choice'])
        paths = [p['choice']['body']['path'] for p in state['evidence']]
        if paths and value['policyPath'] != 'UNKNOWN':
            require(value['policyPath'] == paths[-1] or paths[-1] == 'SMART' and value['policyPath'] == 'SMART_FALLBACK', 'terminal contradicts observed policy path')
        state['terminal'] = record
    state['postOutcome'] |= game['outcome'] is not None
    states[cid] = state


def diagnostic_validation(state):
    start_value, terminal = state['start']['choice'], state['terminal']
    request = start_value['request']; hand = request['hand']; count = request['cardsToReturn']
    issues = set(); batch_check = 'NOT_APPLICABLE' if start_value['choiceType'] == 'KEEP_HAND' else 'UNPROVEN'
    if count < 0: issues.add('NEGATIVE_REQUEST_COUNT')
    # KEEP's London total is historical procedure metadata after bottoming, not another batch request.
    if start_value['choiceType'] == 'BOTTOM_BATCH' and hand['coverage'] == 'COMPLETE' and count > len(hand['value']):
        issues.add('REQUEST_EXCEEDS_HAND')
    if start_value['entry']['coverage'] != 'COMPLETE' or hand['coverage'] != 'COMPLETE': issues.add('INCOMPLETE_ENTRY')
    if terminal is None: issues.update(('MISSING_TERMINAL', 'INCOMPLETE_RESULT'))
    elif terminal['choice']['status'] == 'ERROR': issues.add('NATIVE_ERROR')
    elif start_value['choiceType'] == 'BOTTOM_BATCH':
        observed = terminal['choice']['result']
        if observed['kind'] == 'NULL_BATCH':
            batch_check = 'INVALID_NATIVE_RETURN'; issues.add('NULL_NATIVE_BATCH')
        else:
            selected = observed['items']
            if selected['coverage'] != 'COMPLETE': issues.add('INCOMPLETE_RESULT')
            if hand['coverage'] == selected['coverage'] == 'COMPLETE':
                given = [c['id'] for c in hand['value']]; returned = [c['id'] for c in selected['value']]
                if len(given) == len(set(given)) and 0 <= count <= len(given):
                    if len(returned) != len(set(returned)): issues.add('DUPLICATE_NATIVE_CARD')
                    if not set(returned) <= set(given): issues.add('OUTSIDE_RECEIVED_HAND')
                    if len(returned) != count: issues.add('WRONG_NATIVE_COUNT')
                    batch_check = 'INVALID_NATIVE_RETURN' if issues & {'DUPLICATE_NATIVE_CARD', 'OUTSIDE_RECEIVED_HAND', 'WRONG_NATIVE_COUNT'} else 'VALID_RECEIVED_BATCH'
    close = next((p['choice']['body'] for p in state['evidence'] if p['choice']['tag'] == 'ENGINE_CLOSE'), None)
    if close is None: issues.update(('MISSING_CLOSE', 'ENGINE_OUTCOME_UNOBSERVED'))
    if close is not None and close['omittedEvidence']: issues.add('STAGE_EVIDENCE_PREFIX')
    if any(p['choice']['tag'] == 'MOVE_ROUTINE_RETURNED' and any(v['coverage'] != 'COMPLETE' for v in p['choice']['body'].values()) for p in state['evidence']):
        issues.add('STAGE_EVIDENCE_PREFIX')
    return dict(batchCheck=batch_check, issues=[v for v in ISSUES if v in issues])


def row(state, run, number, game):
    terminal = state['terminal']; diagnostics = diagnostic_validation(state)
    close = next((r['choice']['body']['outcome'] for r in state['evidence'] if r['choice']['tag'] == 'ENGINE_CLOSE'), None)
    return dict(choiceDatasetSchemaVersion=2, runId=run['metadata']['runId'], game=number,
                choiceId=state['start']['choice']['choiceId'], start=state['start'], terminal=terminal,
                status=terminal['choice']['status'] if terminal else 'INCOMPLETE', gameExecutionStatus=game['execution']['status'],
                postOutcome=state['postOutcome'], censored=run['finished']['status'] == 'ABORTED' or game['execution']['status'] != 'NORMAL'
                or state['postOutcome'] or terminal is None or terminal['choice']['status'] == 'ERROR' or close in (None, 'CANCELLED', 'ERROR'),
                trainingReady=False, capability=CAPABILITY, evidence=state['evidence'], diagnosticValidation=diagnostics)


def accept_procedure(record, game):
    outer(record, (OUTER_FIELDS - {'choice'}) | {'procedure'}, 'AI_MULLIGAN_PROCEDURE')
    value = record.get('procedure')
    require(isinstance(value, dict) and integer(value.get('schemaVersion')) and value['schemaVersion'] == 1, 'unsupported procedure schema')
    require(game['start'] is not None and integer(value.get('playerId')) and value['playerId'] in game['players'], 'unknown procedure player/start mapping')
    if value.get('kind') == 'FORCED_KEEP_SELECTED':
        fields(value, 'schemaVersion kind playerId rule firstMulliganFree timesMulliganed firstPlayerId')
        procedure({k:value[k] for k in ('rule', 'firstMulliganFree', 'timesMulliganed', 'firstPlayerId')}, game['players'])
    else:
        fields(value, 'schemaVersion kind playerId handSize')
        require(value['kind'] == 'FINAL_HAND_FACT' and integer(value['handSize'], 32, 0), 'invalid scalar final-hand fact')
    game['mulliganFacts'].append(dict(record=record, postOutcome=game['outcome'] is not None))


def procedure_rows(runs):
    for run in runs:
        numbers = run['games'].ordered_keys() if hasattr(run['games'], 'ordered_keys') else sorted(run['games'])
        for number in numbers:
            game = run['games'][number]
            for fact in game['mulliganFacts']:
                record = fact['record']
                yield dict(mulliganProcedureDatasetSchemaVersion=1, runId=run['metadata']['runId'], game=number,
                           sourceEventIndex=record['eventIndex'], postOutcome=fact['postOutcome'],
                           censored=run['finished']['status'] == 'ABORTED' or game['execution']['status'] != 'NORMAL' or fact['postOutcome'],
                           procedure=record['procedure'])
