# Four-seat development rotation review

Source of schedule, verification and report: `2b738a3f550`. Regular Commander,
known development pods and four seat rotations per seed. The focal deck was
The Thirteenth Doctor and Yasmin Khan. Opponents were Emmara, Soul of the Accord,
The Ur-Dragon and Atarka, World Render. Each policy pair had the same seating
and seed. These lists were selected to exercise the runner. Their power bracket
has not been qualified.

| Block | Seed | NORMAL | Gameplay timeout | Focal wins in completed games | Rollouts |
| --- | ---: | ---: | ---: | ---: | ---: |
| H/H, identical policy settings | 12051301 | 6 | 2 | 0 of 6 | 0 recorded in completed games |
| H/M, only the focal seat enables search | 12051302 | 8 | 0 | 0 of 8 | 282 at the focal seat, 0 at opponents |

All 16 parent dispositions and child artifact hashes were reconciled, and both
reports regenerated from the frozen plans and receipts. Three H/H pairs had
identical observed starts and winners. Both games in the remaining pair reached
the 90-second gameplay limit. H/M starts agreed in all four pairs. One seed per
condition cannot establish policy strength or justify changing a deck's bracket.
The H/H failure-sensitive focal win difference spans −0.25 to +0.25. H/M has
zero observed difference and its single-block confidence interval spans −1 to +1.

The 16 serialized attempts consumed approximately 1,158 seconds of launch-to-reap
wall time on this Cloud host. The largest observed individual-child peak RSS was
917,724 KiB. Startup, game time and failed attempts are included. These figures
are development evidence for this exact configuration.

**Gap review.** V1 only wrote the first-turn seat in the terminal record. The
two censored attempts retain unknown starts, even though gameplay continued.
F4-E4-T1-ST5 owns an independently observable first-turn record and its reader
before further corpus work. F4-E2-T1-ST3 owns actual list conformance and power
review. F4-E4-T3-ST4 still needs an external owner that can verify termination
after loss of the supervisor.
