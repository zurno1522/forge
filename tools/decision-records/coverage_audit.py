"""Coverage of observed records, never an estimate of uninstrumented decisions."""
from collections import Counter
import json


def counts():
    return dict(records=0, contextStatuses=Counter(), inputBoundaries=Counter(),
                timings=Counter(), stateBases=Counter(), components=Counter(), omissionReasons=Counter(),
                omissionComponents=Counter(), optionBindings=Counter(),
                captureOmissionMetadata=Counter(), knownUnrecordedCaptures=Counter())


def add(count, context, audited, parent_omissions=None):
    count['records'] += 1
    count['inputBoundaries']['KNOWN_INPUT_BOUNDARY_V1' if audited else 'NO_ESTABLISHED_INPUT_BOUNDARY_V1'] += 1
    count['contextStatuses']['ABSENT' if context is None else context['status']] += 1
    count['optionBindings']['NO_CONTEXT' if context is None else 'DIAGNOSTIC_ONLY_V' + str(context['schemaVersion'])] += 1
    for kind, metadata in (parent_omissions or {}).items():
        count['captureOmissionMetadata'][kind + (':UNAVAILABLE' if metadata is None else ':DECLARED')] += 1
        if metadata is not None:
            for reason, value in metadata.items():
                count['knownUnrecordedCaptures'][kind + ':' + reason] += value
    if context is None:
        return
    if 'admission' in context:
        a = context['admission']
        count.setdefault('admissionStatuses', Counter())[a['status']] += 1
        if a['policy'] is not None:
            count.setdefault('admissionPolicies', Counter())[a['policy']] += 1
    count['timings'][context['timing']] += 1
    count['stateBases'][context['stateBasis']] += 1
    for component, value in context['coverage'].items():
        count['components'][component + ':' + value] += 1
    # Reasons count affected records; component/reason pairs count declarations.
    count['omissionReasons'].update(sorted({item['reason'] for item in context['omissions']}))
    count['omissionComponents'].update(sorted({item['component'] + ':' + item['reason'] for item in context['omissions']}))


class CoverageAudit:
    def __init__(self, boundary_groups, turn_groups, audited_boundaries, entry_inventory=None, entry_extensions=None, entry_extensions_v4=None, entry_extensions_v5=None, entry_extensions_v6=None, entry_extensions_v7=None, entry_extensions_v8=None, entry_extensions_v9=None, entry_extensions_v10=None, entry_extensions_v11=None, entry_extensions_v12=None, entry_extensions_v13=None, entry_extensions_v14=None, entry_extensions_v15=None, entry_extensions_v16=None, entry_extensions_v17=None, *, admission_groups=None):
        self.boundaries = boundary_groups
        self.turns = turn_groups
        self.audited = audited_boundaries
        self.total = counts()
        self.admission_configs = {} if admission_groups is None else admission_groups
        self.owners = Counter()
        self.has_v30 = False
        self.hand_limits = Counter()
        self.hand_limit_kinds = Counter()
        self.draw_requests = Counter()
        self.entry_inventory = entry_inventory or {}
        self.entries = {key: Counter() for key in ('statuses', 'kinds', 'timings', 'stateBases', 'reasons')}
        self.entry_owners = set()
        self.entry_extensions = {3: entry_extensions or {}, 4: entry_extensions_v4 or {}, 5: entry_extensions_v5 or {}, 6: entry_extensions_v6 or {}, 7: entry_extensions_v7 or {}, 8: entry_extensions_v8 or {}, 9: entry_extensions_v9 or {}, 10: entry_extensions_v10 or {}, 11: entry_extensions_v11 or {}, 12: entry_extensions_v12 or {}, 13: entry_extensions_v13 or {}, 14: entry_extensions_v14 or {}, 15: entry_extensions_v15 or {}, 16: entry_extensions_v16 or {}, 17: entry_extensions_v17 or {}}
        self.observed_entry_extensions = {}

    def observe(self, owner, boundary, context, *, run_id, game, turn, player, turn_basis, parent_omissions=None, entry_location=None, parameter_receipt=None):
        self.has_v30 |= context is not None and context['schemaVersion'] >= 30
        if context is not None and context['schemaVersion'] >= 31:
            self.hand_limits[context['coverage']['chooserHandLimit']] += 1
            hand_limit = ((context or {}).get('policy') or {}).get('chooserHandLimit')
            if hand_limit is not None: self.hand_limit_kinds[hand_limit['kind']] += 1
        if owner == 'CHOICE' and boundary == 'CONTROLLER_NUMBER_RANGE' and parameter_receipt is not None and parameter_receipt.get('kind') == 'DRAW_COUNT_REQUEST':
            self.draw_requests['completeReceivedRequests'] += 1
            projected = ((context or {}).get('policy') or {}).get('receivedParameters')
            self.draw_requests['withPermittedParameters' if projected is not None and projected.get('kind') == 'DRAW_COUNT_REQUEST' else 'withoutPermittedParameters'] += 1
        if entry_location is not None:
            self.entry_owners.add(owner)
            for version, inventory in self.entry_extensions.items():
                if boundary in inventory.get(owner, {}):
                    self.observed_entry_extensions.setdefault(version, {}).setdefault(owner, {})[boundary] = inventory[owner][boundary]
            for plural, field in (('statuses', 'status'), ('kinds', 'kind'), ('timings', 'timing'), ('stateBases', 'stateBasis'), ('reasons', 'reason')):
                if entry_location[field] is not None: self.entries[plural][entry_location[field]] += 1
            turn = entry_location['turn']
            turn_basis = 'ENTRY_LOCATION' if entry_location['status'] == 'CAPTURED' else 'ENTRY_LOCATION_UNAVAILABLE'
        audited = owner in ('DECISION', 'CHOICE') and boundary in self.audited
        self.owners[owner] += 1
        add(self.total, context, audited, parent_omissions)
        if context is not None and context.get('admission', {}).get('policy') is not None:
            a = context['admission']
            key = (a['policy'], a['denominator'], a['observationSeed'])
            row = self.admission_configs.get(key)
            if row is None:
                row = dict(policy=key[0], denominator=key[1], observationSeed=key[2], records=0, statuses={})
            row['records'] += 1
            row['statuses'][a['status']] = row['statuses'].get(a['status'], 0) + 1
            self.admission_configs[key] = row
        self._group(self.boundaries, (owner, boundary), dict(owner=owner, boundary=boundary), context, audited, parent_omissions)
        key = (run_id, game, turn, player, turn_basis)
        self._group(self.turns, key, dict(runId=run_id, game=game, turn=turn, playerId=player,
                                        turnBasis=turn_basis), context, audited, parent_omissions)

    @staticmethod
    def _group(store, key, identity, context, audited, parent_omissions):
        row = store.get(key)
        if row is None:
            row = dict(identity, counts=counts())
        add(row['counts'], context, audited, parent_omissions)
        store[key] = row

    def summary(self, sequence):
        result = dict(schemaVersion=1, scope='OBSERVED_RECORDS_ONLY',
                    knownInputBoundaryInventoryV1=dict(self.audited),
                    definitions=dict(
                        records='Parent decisions, standalone STARTED choices, nested target records and search operations; overlapping observations, not unique gameplay decisions. Terminals are not counted again. Includes incomplete, censored and post-outcome records; no learning eligibility claim.',
                        contextStatuses='One status per observed record; ABSENT means no inputContext. CAPTURED refers only to its named partial profile.',
                        inputBoundaries='Current version-1 audited boundary inventory for parent/standalone owners, not proof that a legacy producer captured it or every branch selected an option. A missing group means no observed record, not no choices.',
                        components='Declarations per present context, including unsupported stack/history/options. Missing contexts supply no component declarations.',
                        omissionReasons='Records carrying each explicit reason; one record can have multiple reasons. Component/reason pairs are also deduplicated within a record.',
                        optionBindings='Supported profiles have diagnostic options only; no model-facing selectable-option bindings are established. This does not describe diagnostic joins or target provenance.',
                        knownUnrecordedCaptures='Explicit parent target/search capture-omission counts, separate from observed-record denominators. Missing declarations mean unknown, not zero. Actual missing selector boundaries/times are unknown; attribution is to the parent container only.',
                        byTurn='Parent baseline or choice-start turn where available; nested/search records use their parent container, not an independently captured selector time. Null turn means unknown.'),
                    observedOwners=dict(self.owners), totals=self.total,
                    unobservedDecisionCount=None, completeLearningExampleCount=None,
                    byBoundary=sequence('audit_boundaries', self.boundaries.values()),
                    byTurn=sequence('audit_turns', self.turns.values()))
        if self.entries['statuses']:
            result['entryLocationAudit'] = dict(schemaVersion=1, scope='PRESENT_ENTRY_COMPONENTS_ONLY',
                                              records=sum(self.entries['statuses'].values()),
                                              knownInputBoundaryInventoryV2={key: value for key, value in self.entry_inventory.items()
                                                                            if key in self.entry_owners},
                                              **{key: dict(value) for key, value in self.entries.items()})
            for version, inventory in self.observed_entry_extensions.items():
                result['entryLocationAudit']['knownInputBoundaryInventoryExtensionV' + str(version)] = inventory
            result['definitions']['byTurn'] += ' Present entry components supply their own clock with ENTRY_LOCATION; unavailable entries stay null with ENTRY_LOCATION_UNAVAILABLE. playerId remains the owning chooser, not the turn player.'
        if self.has_v30:
            result['drawCountRequestAudit'] = dict(schemaVersion=1, scope='OBSERVED_COMPLETE_DRAW_RECEIPTS_ONLY',
                **{key:self.draw_requests[key] for key in ('completeReceivedRequests','withPermittedParameters','withoutPermittedParameters')},
                unobservedRequestCount=None, trainingReady=False)
        if self.hand_limits:
            result['chooserHandLimitAudit'] = dict(schemaVersion=1, scope='OBSERVED_V31_CONTEXT_REFERENCES_ONLY',
                records=sum(self.hand_limits.values()), coverage=dict(self.hand_limits), kinds=dict(self.hand_limit_kinds),
                unobservedRequestCount=None, trainingReady=False)
        if 'admissionStatuses' in self.total:
            result['admissionAudit'] = dict(schemaVersion=1, scope='OBSERVED_V29_PLUS_CONTEXT_REFERENCES_ONLY' if self.has_v30 else 'OBSERVED_V29_CONTEXT_REFERENCES_ONLY',
                                          records=sum(self.total['admissionStatuses'].values()),
                                          statuses=dict(self.total['admissionStatuses']),
                                          policies=dict(self.total.get('admissionPolicies', {})))
            result['definitions']['admission'] = ('V29 gate receipts, not successful captures or delivered callbacks. '
                'Repeated frozen references count repeatedly. Gaps and publication order do not establish lost attempts. '
                'Legacy/absent contexts have unknown admission and are outside this admission denominator. '
                'UNESTABLISHED can include failed charged work; BYPASSED is a known pre-gate refusal.')
            if self.total.get('admissionPolicies', {}).get('HASH_THINNED_V1', 0):
                result['admissionAudit']['byConfiguration'] = sequence('audit_admission_configurations', self.admission_configs.values())
                result['definitions']['admission'] += (' Configuration groups count observed known-gate references only. '
                    'Hash thinning is deterministic, not an unbiased probability of captured examples. '
                    'Sampled-out input does not mean a missing callback; seeds/ordinals are observation metadata outside features.')
        return result


def markdown(audit):
    yield '\n## Observed input coverage audit\n\n'
    if 'entryLocationAudit' in audit:
        yield 'Independent entry components: ' + json.dumps(audit['entryLocationAudit'], sort_keys=True) + '\n\n'
    if 'admissionAudit' in audit:
        admission = audit['admissionAudit']
        yield ('Observed V29+ admission receipts: ' if admission['scope'] == 'OBSERVED_V29_PLUS_CONTEXT_REFERENCES_ONLY' else 'Observed V29 admission receipts: ') + json.dumps({k: v for k, v in admission.items() if k != 'byConfiguration'}, sort_keys=True) + '\n\n'
        for configuration in admission.get('byConfiguration', ()):
            yield 'Observed configuration: ' + json.dumps(configuration, sort_keys=True) + '\n\n'
        yield audit['definitions']['admission'] + '\n\n'
    if 'chooserHandLimitAudit' in audit:
        yield 'Chooser hand-limit components (observed references only): ' + json.dumps(audit['chooserHandLimitAudit'], sort_keys=True) + '\n\n'
    if 'drawCountRequestAudit' in audit:
        yield 'Native draw-count receipts (not complete learning examples): ' + json.dumps(audit['drawCountRequestAudit'], sort_keys=True) + '\n\n'
    yield (f"Denominator: {audit['totals']['records']} observed records across parent decisions, standalone starts, "
           'nested target records and search operations. These overlap; they are not unique gameplay decisions. '
           'Unobserved decision count and complete learning-example count are unknown.\n\n')
    yield ('CAPTURED means the named partial profile was captured. Components are declarations per present context. '
           'Omission reasons count affected records and can overlap. Option bindings remain diagnostic-only. '
           'A known input boundary is the current audit inventory, not proof of fresh selection on every branch.\n\n')
    columns = '| Records | Absent | Captured | Partial | Unavailable | Unsupported reason | Truncated reason | Budget reason | Interrupted reason |\n'
    def values(row):
        c = row['counts']; s = c['contextStatuses']; reasons = c['omissionReasons']
        return ' | '.join(str(value) for value in (c['records'], *(s.get(k, 0) for k in ('ABSENT', 'CAPTURED', 'PARTIAL', 'UNAVAILABLE')),
                         *(reasons.get(k, 0) for k in ('UNSUPPORTED', 'OUTSIDE_CAPTURED_PREFIX', 'BUDGET_EXHAUSTED', 'INTERRUPTED'))))
    yield '| Owner | Boundary ' + columns
    yield '| --- | --- |' + ' ---: |' * 9 + '\n'
    for row in audit['byBoundary']:
        yield f"| {row['owner']} | {row['boundary']} | {values(row)} |\n"
    yield '\n| Run | Game | Turn | Player | Turn basis ' + columns
    yield '| --- | ---: | ---: | ---: | --- |' + ' ---: |' * 9 + '\n'
    for row in audit['byTurn']:
        run = str(row['runId']).replace('|', '\\|').replace('\n', ' ')
        turn = 'UNKNOWN' if row['turn'] is None else row['turn']
        yield f"| {run} | {row['game']} | {turn} | {row['playerId']} | {row['turnBasis']} | {values(row)} |\n"
    yield ('\nNested/search turn groups describe the parent container. Detailed component and omission counts are in coverage.json. '
           'Explicit parent target/search capture omissions are counted separately as knownUnrecordedCaptures, '
           'with captureOmissionMetadata distinguishing declarations from unavailable counts; lost selector boundaries/times are unknown.\n')
