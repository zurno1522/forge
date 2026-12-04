"""Fixed reactive-root accounting, distinct from subordinate callbacks and evidence."""
from collections import Counter

MAX_LONG = (1 << 63) - 1
SCOPE = 'ORIGINAL_AI_ENGINE_REACTIVE_PRIORITY'
FIELDS = ('entered prepared omittedUnsupported omittedClosed omittedFailure callbackStarted callbackReturned callbackThrew '
          'finished publicationAttempts publicationReturned collectorReceived observationFailures').split()


def require(ok, message):
    if not ok: raise ValueError('priority accounting: ' + message)


def integer(value):
    return isinstance(value, int) and not isinstance(value, bool) and 0 <= value <= MAX_LONG


def validate(metadata, finished, game_count, collected):
    declared = metadata.get('priorityObservationAccountingSchemaVersion'); value = finished.get('priorityObservationAccounting')
    if declared is None:
        require(value is None, 'undeclared ledger'); return
    require(integer(declared) and declared == 1 and metadata.get('reactivePrioritySchemaVersion') == 1, 'unsupported capability')
    require(isinstance(value, dict) and set(value) == {'schemaVersion','scope','cutoff','gamesAccounted','counts'}, 'invalid envelope')
    require(integer(value['schemaVersion']) and value['schemaVersion'] == 1 and value['scope'] == SCOPE
            and value['cutoff'] == 'GAME_CAPTURE_CLOSED', 'invalid scope/version/cutoff')
    require(integer(value['gamesAccounted']) and value['gamesAccounted'] <= game_count, 'invalid accounted games')
    counts = value['counts']
    require(isinstance(counts, dict) and set(counts) == set(FIELDS) | {'overflowed','scopeComplete'}, 'invalid fixed counts')
    require(all(integer(counts[k]) for k in FIELDS) and all(isinstance(counts[k], bool) for k in ('overflowed','scopeComplete')), 'invalid counter/flag')
    require(counts['finished'] <= counts['entered'], 'finished exceeds entered')
    require(min(MAX_LONG, counts['callbackReturned'] + counts['callbackThrew']) <= counts['callbackStarted'] <= counts['entered'], 'callback counts disagree')
    require(counts['publicationReturned'] <= counts['publicationAttempts'] <= counts['prepared'] <= counts['entered'], 'publication counts disagree')
    require(counts['collectorReceived'] == collected and collected <= counts['publicationAttempts'], 'collector receipt differs from actual parents/attempts')
    accounted = min(MAX_LONG, sum(counts[k] for k in ('prepared','omittedUnsupported','omittedClosed','omittedFailure')))
    require(accounted <= counts['entered'], 'prepared/omissions exceed entries')
    if counts['scopeComplete']:
        require(value['gamesAccounted'] == game_count and counts['finished'] == counts['entered'], 'complete scope retains unfinished/unaccounted work')
        if not counts['overflowed']: require(accounted == counts['entered'], 'complete entry partition does not reconcile')


def summarize(runs):
    totals = Counter(); present = 0; complete = True; overflow = False
    for run in runs:
        value = run['finished'].get('priorityObservationAccounting')
        if value is None: continue
        present += 1; counts = value['counts']; totals.update({k: counts[k] for k in FIELDS})
        complete &= counts['scopeComplete'] and value['gamesAccounted'] == len(run['games'])
        overflow |= counts['overflowed']
    if not present: return None
    return dict(schemaVersion=1,scope=SCOPE,runsPresent=present,runsNotDeclared=len(runs)-present,
                scopeComplete=complete,overflowed=overflow,counts=dict(totals),
                invocationsInFlightAtCutoffs=None if overflow else totals['entered']-totals['finished'],
                callbacksInFlightAtCutoffs=None if overflow else totals['callbackStarted']-totals['callbackReturned']-totals['callbackThrew'],
                preparedParentsMissingAtCutoffs=totals['prepared']-totals['collectorReceived'] if complete and not overflow else None,
                uninstrumentedPriorityQuestionCount=None)
