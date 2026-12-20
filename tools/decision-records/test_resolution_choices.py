"""Exercise the public exporter on full operation lifecycles."""
import copy
import json
from pathlib import Path
import tempfile
import unittest

from test_choice_events import choices_fixture, module


def sacrifice():
    rows = choices_fixture()
    card = dict(type='CARD', id=42, gameTimestamp=17)
    rows[2]['choice'].update(choiceType='RESOLUTION_CHOICE', boundary='OPTIONAL_PERMANENT_SACRIFICE',
        stage='RESOLUTION', resolvingAbilityId=19,
        entryLocation=dict(schemaVersion=1, status='CAPTURED', kind='OPERATION', timing='BEFORE_OPERATION',
                           stateBasis='RULES_STATE', turn=1, phase='MAIN1', turnPlayerId=0, reason=None),
        options=dict(version=1, affectedPlayerId=1, activatingPlayerId=0, minimum=0, maximum=1, eligible=[card]))
    rows[3]['choice']['selection'] = dict(confirmed=True, selector='RETURNED', proposed=[card],
                                          submitted=[card], returned=None)
    return rows


class ResolutionChoices(unittest.TestCase):
    def export(self, rows):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'trace.jsonl'
            path.write_text(''.join(json.dumps(row) + '\n' for row in rows))
            out = Path(tmp) / 'out'
            module.export([path], out)
            return json.loads((out / 'choices.jsonl').read_text())

    def test_preserves_independent_steps_as_diagnostics(self):
        for confirmed, selector, proposal in [(False, 'SKIPPED', None), (True, 'NULL_RETURN', None),
                                               (True, 'RETURNED', []), (True, 'RETURNED', 'cards')]:
            rows = sacrifice()
            selection = rows[3]['choice']['selection']
            if proposal != 'cards':
                selection.update(confirmed=confirmed, selector=selector, proposed=proposal, submitted=[], returned=[])
            result = self.export(rows)
            self.assertFalse(result['trainingReady'])
            self.assertEqual(result['terminal']['choice']['selection'], selection)
        for status in ('COMPLETED', 'ERROR'):
            rows = sacrifice()
            rows[2]['choice']['options']['eligible'] = None
            rows[3]['choice'].update(status=status, selection=None)
            self.assertEqual(self.export(rows)['censored'], status == 'ERROR')

    def test_refuses_wrong_scope_roles_and_unwitnessed_results(self):
        for part, changes in [
                ('start', dict(stage='EXECUTION')), ('start', dict(chooserKind='OTHER')),
                ('start', dict(resolvingAbilityId=None)), ('start', dict(inputContext={})),
                ('start', dict(boundary='PAYMENT_SACRIFICE_PICK')),
                ('entry', dict(stateBasis='PLANNING_WORKING_STATE')),
                ('entry', dict(kind='SELECTOR', timing='BEFORE_SELECTOR')),
                ('option', dict(version=2)), ('option', dict(affectedPlayerId=0)),
                ('option', dict(activatingPlayerId=45)), ('option', dict(extra=1)),
                ('option', dict(minimum=False)), ('option', dict(maximum=True)),
                ('option', dict(maximum=2**31)), ('option', dict(eligible=None)),
                ('option', dict(eligible=[dict(type='PLAYER', id=0)])),
                ('end', dict(status='DECLINED', selection=None)), ('end', dict(status='ERROR')),
                ('answer', dict(selector='NULL_RETURN')), ('answer', dict(confirmed=False)),
                ('answer', dict(extra=None)), ('answer', dict(submitted=None, returned=[])),
                ('answer', dict(returned=[dict(type='CARD', id=42, gameTimestamp=18)])),
                ('answer', dict(proposed=[dict(type='CARD', id=42, gameTimestamp=True)]))]:
            rows = sacrifice()
            start, end = rows[2]['choice'], rows[3]['choice']
            target = dict(start=start, option=start['options'], entry=start['entryLocation'],
                          end=end, answer=end['selection'])[part]
            target.update(changes)
            with self.subTest(part=part, changes=changes), self.assertRaises(module.InvalidData):
                self.export(rows)

    def test_terminal_needs_one_matching_start(self):
        for duplicate in (True, False):
            rows = sacrifice()
            if duplicate: rows.insert(4, copy.deepcopy(rows[3]))
            else: del rows[2]
            for i, row in enumerate(rows[1:-1], 1): row['eventIndex'] = i
            with self.assertRaises(module.InvalidData): self.export(rows)
