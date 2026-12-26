"""Create isolated study sources under a new directory. Run from the Forge root."""
from pathlib import Path
import sys

source = Path("forge-ai/src/main/java/forge/ai/simulation")
dest = Path(sys.argv[1])
dest.mkdir()


def patch(name, before, after):
    text = (source / name).read_text()
    if text.count(before) != 1:
        raise ValueError(f"Review changed picker source in {name}")
    (dest / name).write_text(text.replace(before, after))


patch("SearchEvidence.java", "private final long start;", "final long start;")
patch("RolloutGuard.java", "final long now = clock.applyAsLong(site);", """final long now;
        if (AdvanceProbe.markers && (site == Site.BEFORE_ADVANCE || site == Site.AFTER_ADVANCE)) {
            final AdvanceProbe.Boundary marker = new AdvanceProbe.Boundary();
            marker.begin();
            now = clock.applyAsLong(site);
            marker.end();
            marker.offset = now - work.boundaries.start;
            marker.before = site == Site.BEFORE_ADVANCE;
            marker.commit();
        } else {
            now = clock.applyAsLong(site);
        }""")
patch("FlatMonteCarloPicker.java", "sum[c] += value;", """AdvanceProbe.scores.add(value);
                    sum[c] += value;""")
