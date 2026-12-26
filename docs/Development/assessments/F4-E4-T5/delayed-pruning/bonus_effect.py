"""ST5d.2d.6. Reuse the same two-option outcomes under a small set of heuristic bonuses."""
import csv

from compare import SENSITIVE, STREAMS, load
from draw_model import BONUSES, agreement, company_probability, percent
from margins import COLUMNS, HERE, reconcile


def report(records, trials):
    default = reconcile(records, trials)
    print("hits bonus cap company toBaloth toCompany veto matches switchesAcrossCaps modelCompany modelAgreement")
    for hits in SENSITIVE.positions:
        for bonus in BONUSES:
            replay = reconcile(records, trials, bonus=bonus)
            earlier = None
            for cap in SENSITIVE.horizons:
                keys = [(hits, stream, cap) for stream in STREAMS]
                picks = [replay[k].choice for k in keys]
                changed = [replay[k].choice for k in keys if replay[k].choice != default[k].choice]
                matches = sum(a == b for a, b in zip(picks[::2], picks[1::2]))
                switches = "-" if earlier is None else sum(a != b for a, b in zip(earlier, picks))
                p = company_probability(hits, cap, bonus=bonus)
                print(hits, bonus, cap, sum(picks), changed.count(0), changed.count(1),
                      sum(replay[k].veto for k in keys), matches, switches, percent(p), percent(agreement(p)))
                earlier = picks


if __name__ == "__main__":
    with (HERE / "scores.csv").open(newline="") as source:
        reader = csv.reader(source)
        if tuple(next(reader)) != COLUMNS:
            raise ValueError("Unexpected score columns")
        report(list(reader), load(HERE / SENSITIVE.filename, SENSITIVE))
