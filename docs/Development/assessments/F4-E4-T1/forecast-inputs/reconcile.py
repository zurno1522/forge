"""Reconcile the two fixed native worker windows using the existing log reader."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[5] / "tools/commander-benchmark"))
import combat_timing


def reconcile(lines):
    workers = {}
    observations = {}
    for line in lines:
        if line.startswith(combat_timing.PREFIX):
            worker = combat_timing.parse(line)
            if worker.game in workers or (worker.wait, worker.outcome) != ("RETURNED", "RETURNED"):
                raise ValueError("ambiguous or unfinished worker")
            workers[worker.game] = worker
        elif line.startswith(b"FORECAST_WINDOW "):
            _, game, calls, empty, aborted, elapsed = line.decode("ascii").split()
            if game in observations:
                raise ValueError("duplicate observation")
            observations[game] = tuple(map(int, (calls, empty, aborted, elapsed)))
    if workers.keys() != observations.keys() or set(workers) != {"MAIN", "COPY"}:
        raise ValueError("incomplete worker comparison")
    for game, worker in workers.items():
        calls, empty, aborted, elapsed = observations[game]
        if (calls, empty, aborted) != (worker.calls, worker.empty, worker.aborted):
            raise ValueError("prediction counts disagree")
        if not 0 < worker.elapsed <= elapsed <= worker.duration:
            raise ValueError("outer prediction window does not enclose the worker timer")
    return observations


if __name__ == "__main__":
    with Path(sys.argv[1]).open("rb") as source:
        print(reconcile(source))
