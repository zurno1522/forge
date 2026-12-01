"""Scoped DRAW_COUNT_REQUEST_V1 eligibility over already validated choice lifecycles.

Profile/revision declarations are trusted producer provenance, not binary attestation.
This module never reads hidden engine state, future trace facts or deck contents.
"""
import collections
import re

FAMILY = 'DRAW_COUNT_REQUEST_V1'
OPTION = 'draw-count-request-v1'
PROFILE = 'PERMITTED_CHOICE_VIEW_V31'
CAPABILITY = dict(family=FAMILY, observationProfile=PROFILE, requestKind='DRAW_COUNT_REQUEST',
                  inputProjection='DRAW_COUNT_INPUT_V1', eligibility='DRAW_COUNT_ELIGIBILITY_V1')
PROVENANCE_POLICY = 'CLEAN_FULL_REVISION_V1'
PRODUCER_FOUNDATION = 'f8bb84f606546ae85952ed1c27e017302fd34840'
REASONS = ('UNSUPPORTED_CAPABILITY', 'UNPROVED_PROVENANCE', 'SEMANTICS_UNPROVED', 'UNSUPPORTED_SEMANTIC_SCOPE',
           'UNSUPPORTED_ENTRY', 'UNRESOLVED_OPERATION', 'INPUT_UNAVAILABLE', 'INPUT_BINDING_UNPROVED',
           'REQUEST_MISMATCH', 'UNSUPPORTED_REQUEST', 'INVALID_RETURN', 'INCOMPLETE_CHOICE',
           'CENSORED_LIFETIME', 'REQUIRED_EVIDENCE_FAILED')
INPUT_KEYS = ('turn','phase','turnPlayer','chooser','players','cards','stack','prompt','receivedParameters','chooserHandLimit')


def integer(value): return isinstance(value, int) and not isinstance(value, bool) and -(1 << 31) <= value < 1 << 31


def evaluate(row, metadata, game):
    """Return one immutable-in-meaning ledger projection; caller validated the source stream first."""
    start = row['start']; choice = start['choice']; ctx = choice.get('inputContext') or {}
    policy = ctx.get('policy') or {}; coverage = ctx.get('coverage') or {}; entry = choice.get('entryLocation') or {}
    receipt = choice['options'].get('callbackParameters') or {}; raw = receipt.get('values') or {}
    parameters = policy.get('receivedParameters') or {}; prompt = policy.get('prompt') or {}; stack = policy.get('stack') or {}
    reasons = set(); native = receipt.get('kind') == 'DRAW_COUNT_REQUEST'
    if ctx.get('schemaVersion') != 31 or ctx.get('profile') != PROFILE: reasons.add('UNSUPPORTED_CAPABILITY')
    revision = metadata.get('engineRevision')
    if not (isinstance(revision, str) and re.fullmatch(r'[0-9a-fA-F]{40}', revision)
            and set(revision) != {'0'} and metadata.get('engineDirty') == 'false'): reasons.add('UNPROVED_PROVENANCE')
    if not native:
        reasons.add('SEMANTICS_UNPROVED' if receipt.get('kind') in (None,'NONE') else 'UNSUPPORTED_SEMANTIC_SCOPE')
    if not (choice['chooserKind'] == 'AI' and entry.get('status') == 'CAPTURED' and entry.get('kind') == 'SELECTOR'
            and entry.get('timing') == ctx.get('timing') == 'BEFORE_SELECTOR'
            and entry.get('stateBasis') == ctx.get('stateBasis') == 'RULES_STATE' and choice['stage'] == 'RESOLUTION'
            and ctx.get('perspective', {}).get('chooserPlayerId') == ctx.get('perspective', {}).get('controllingPlayerId')
            and entry.get('phase') != 'UNESTABLISHED' and entry.get('turn', 0) > 0
            and game['start'] is not None and start['eventIndex'] > game['start']['eventIndex']): reasons.add('UNSUPPORTED_ENTRY')
    bindings = (ctx.get('diagnostics') or {}).get('stackBindings') or []
    resolving = stack.get('resolving')
    if native and not (stack.get('isResolving') is True and stack.get('resolvingCoverage') == 'CAPTURED'
            and resolving is not None and choice.get('resolvingAbilityId') is not None
            and any(b['entityRef'] == resolving and b['abilityId'] == choice['resolvingAbilityId'] for b in bindings)):
        reasons.add('UNRESOLVED_OPERATION')
    if not (ctx.get('status') == 'CAPTURED' and ctx.get('omissions') == [] and policy
            and coverage.get('playerView') == 'PERMITTED_CURRENT_FIELDS_V1'
            and coverage.get('stack') == 'PUBLIC_ROOT_STACK_V1'
            and coverage.get('prompt') == 'CONTROLLER_REQUEST_V1'
            and coverage.get('receivedParameters') == 'RECEIVED_CALLBACK_PARAMETERS_V1'
            and coverage.get('chooserHandLimit') == 'CURRENT_CHOOSER_HAND_LIMIT_V1'
            and policy.get('chooserHandLimit') is not None): reasons.add('INPUT_UNAVAILABLE')
    entries = stack.get('entries') or []
    if (policy and (policy.get('turnPlayer') is None or policy.get('chooser') is None
            or len(policy.get('players', [])) != len(game['players'])
            or any(c.get('owner') is None or c.get('controller') is None for c in policy.get('cards', []))
            or stack.get('truncated') is not False or not entries
            or any(e.get('controller') is None or e.get('source') is None or e.get('targetsCoverage') != 'ROOT_TARGETS_ONLY'
                   or e.get('targets') is None for e in entries))
            or any(o['reason'] in ('UNRESOLVED_BINDING','OUTSIDE_CAPTURED_PREFIX') for o in ctx.get('omissions', []))):
        reasons.add('INPUT_BINDING_UNPROVED')
    minimum = raw.get('minimum'); maximum = raw.get('maximum')
    if native:
        if not (integer(minimum) and minimum == 0 and integer(maximum) and maximum > 0): reasons.add('UNSUPPORTED_REQUEST')
        if not (receipt.get('coverage') == 'COMPLETE' and parameters.get('kind') == 'DRAW_COUNT_REQUEST'
                and raw.get('drawer') == dict(type='PLAYER', id=choice['chooserPlayerId'])
                and parameters.get('drawer') == policy.get('chooser') and prompt.get('kind') == 'NUMBER_RANGE'
                and (minimum, maximum) == (choice['options'].get('minimum'), choice['options'].get('maximum'))
                == (parameters.get('minimum'), parameters.get('maximum')) == (prompt.get('minimum'), prompt.get('maximum'))):
            reasons.add('REQUEST_MISMATCH')
    terminal = row['terminal']; completed = terminal is not None and terminal['choice']['status'] == 'COMPLETED'
    value = ((terminal or {}).get('choice', {}).get('selection') or {}).get('value')
    if not completed: reasons.add('INCOMPLETE_CHOICE')
    elif not integer(value) or not integer(choice['options'].get('minimum')) or not integer(choice['options'].get('maximum')) \
            or not choice['options']['minimum'] <= value <= choice['options']['maximum']:
        reasons.add('INVALID_RETURN')
    if row['censored'] or row['gameExecutionStatus'] != 'NORMAL': reasons.add('CENSORED_LIFETIME')
    if entry.get('reason') == 'CAPTURE_FAILED' or any(o['reason'] == 'CAPTURE_FAILED' for o in ctx.get('omissions', [])):
        reasons.add('REQUIRED_EVIDENCE_FAILED')
    eligible = not reasons
    return dict(drawCountDatasetSchemaVersion=1, family=FAMILY, runId=row['runId'], game=row['game'],
                choiceId=row['choiceId'], sourceEventIndex=start['eventIndex'], inputProfile=ctx.get('profile'),
                inputActionEligible=eligible, eligibilityReasons=[r for r in REASONS if r in reasons],
                input={k:policy[k] for k in INPUT_KEYS} if eligible else None,
                action=dict(value=value) if eligible else None)


def rows(runs, choice_rows):
    for run in runs:
        for row in choice_rows([run]):
            choice = row['start']['choice']
            if choice['choiceType'] == 'NUMBER_SELECTION' and choice['boundary'] == 'CONTROLLER_NUMBER_RANGE':
                yield evaluate(row, run['metadata'], run['games'][row['game']])


def summarize(runs, choice_rows):
    retained = accepted = 0; counts = collections.Counter()
    for row in rows(runs, choice_rows):
        retained += 1; accepted += int(row['inputActionEligible']); counts.update(row['eligibilityReasons'])
    return dict(drawCountManifestSchemaVersion=1, capability=dict(CAPABILITY), provenancePolicy=PROVENANCE_POLICY,
                producerFoundation=PRODUCER_FOUNDATION, retained=retained, accepted=accepted, refused=retained-accepted,
                reasonCounts={r:counts[r] for r in REASONS if counts[r]}, unobservedRequestCount=None,
                scope='RETAINED_NUMBER_RANGE_LIFECYCLES_ONLY',
                sources=[dict(runId=r['metadata']['runId'], sourceSha256=r['metadata']['sourceSha256'],
                              engineRevision=r['metadata']['engineRevision'], engineDirty=r['metadata']['engineDirty']) for r in runs])
