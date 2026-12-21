# Run the Doctor Who challenge on Windows with WSL2

**Start with A when you have time.** Two games and one ZIP are useful on their own.
If you continue with B, the first pair counts toward all eight games.
C and D answer separate questions. No new games are required for the history audit.

| Run | What it tells us | Time after setup | File to upload |
| --- | --- | --- | --- |
| A · Quiet PC | Can both pilot settings finish on your PC? | 2 games, allow 5 minutes | `idle-2-attempts.zip` |
| B · All four seats | Does completion or search cost change with seating? | 6 more games, allow 15 minutes | `idle-8-attempts.zip` replaces A |
| C · Everyday use | How does your usual background workload affect the same pair? | 2 games, allow 5 minutes | `everyday-2-attempts.zip` alongside A or B |
| D · Old first run | Can we recover missing receipts from the earlier two-Dragon pod? | No games | `runs-2-attempts.zip` if both receipts exist |

Allow extra time for setup, especially Maven downloads. Each game has a 90-second
gameplay limit inside a 120-second process limit, plus preparation and cleanup.
The runs are serial. A timeout is useful evidence.

Your Doctor/Yasmin deck faces Atarka, Emmara and Y'shtola. In **control**,
all four use Forge's Default heuristics. In **candidate**, only the Doctor seat
enables standard Monte Carlo search. Both use the same development seed
`234324971772893`. These runs measure how this workload behaves on your PC.
They cannot establish deck balance or learned-pilot improvement.

## Optional Windows process check

Before closing anything, leave your usual apps open and keep Forge stopped.
Paste this whole block into **Windows PowerShell** as a normal user. Leave
the PC alone for about 20 seconds. No Ubuntu commands or downloads are needed.

```powershell
& {
    $ErrorActionPreference = 'Stop'
    $file = Join-Path $HOME "forge-processes-$(Get-Date -Format yyyyMMdd-HHmmss).json"
    $fields = 'Name','PercentProcessorTime','WorkingSetPrivate','IODataBytesPersec'
    $samples = foreach ($i in 1..6) {
        if ($i -gt 1) { Start-Sleep -Seconds 3 }
        $rows = Get-CimInstance Win32_PerfFormattedData_PerfProc_Process -Filter 'IDProcess > 0' -Property $fields
        if (-not $rows) { throw 'Windows returned no process counters.' }
        [pscustomobject]@{sample = $i; processes = @($rows | Select-Object -Property $fields)}
    }
    @{logicalProcessors = [Environment]::ProcessorCount; samples = $samples} |
        ConvertTo-Json -Depth 5 | Set-Content -Encoding UTF8 -LiteralPath $file
    Write-Output $file
}
```

PowerShell prints the file location in your Windows home folder. Review
the JSON before sharing. It lists process names, which can reveal apps you
use. It omits command lines, paths, window titles and account details. The
check never stops processes. Share the JSON separately from the run ZIP.

Look for repeated CPU or I/O activity across samples. A CPU value of 100
represents one logical processor. Private working set is in bytes and can
remain large for an inactive app. I/O includes network traffic. These
snapshots can miss short bursts and GPU activity. Leave Windows services
and security tools running. The check does not certify an idle PC.

## 1. Open Ubuntu and put the kit in place

If you already prepared A and are returning later, open Ubuntu and skip to **3**.
If you only want D, do this section and go directly to **6**.
If you have the new guide and helper in your checkout, follow the repository
option at the end of this section instead of copying the ZIP.

Open **Windows PowerShell**. Run the following command. If your distro is
named differently, use its exact name from `wsl.exe --list --verbose`.

```powershell
wsl.exe -d Ubuntu-24.04
```

**All remaining commands go in Ubuntu** at the prompt ending in `$`.
Paste one block at a time and wait for the prompt to return.

```bash
cd ~
explorer.exe .
```

In the Explorer window that opens, copy **Forge-Local-Runs.zip** from your
Windows Downloads folder into that Linux home folder. Leave the ZIP intact.
Check the filename if Windows added `(1)`. Back in Ubuntu, run this once.

```bash
cd ~
mkdir forge-local-kit && python3 -m zipfile -e Forge-Local-Runs.zip forge-local-kit
ls ~/forge-local-kit/local_replay.py
```

Expect a path ending in `local_replay.py`. Keep this folder in place.
If the folder already exists, use the original kit for an active run.
If the ZIP is missing, check the filename and location before extracting.
The kit contains the four decks, their reference data and a small helper.
It uses the checkout you already built in `~/forge-benchmark`.

**Using the repository without a ZIP?** If your checkout already contains
`tools/commander-benchmark/local_replay.py` and the challenge snapshots,
skip the copy and extraction. Use `tools/commander-benchmark/local_replay.py`
in place of `~/forge-local-kit/local_replay.py` below.

## 2. Check the build and prepare once

```bash
cd ~/forge-benchmark
git branch --show-current
git status --short
git rev-parse --short HEAD
java -version
mvn -version
python3 --version
systemctl --user show-environment >/dev/null && echo "User service available"
```

Expect `goldfish-trace`, no changed files, Java 21 in both version checks,
Python 3.11 or newer and `User service available`. If the checkout has edits
or the service is unavailable, stop and share the error. Keep your changes.
Your combined managed restart check already passed. You can skip repeating
it on the same setup. For a changed WSL or service setup, follow
**Check managed campaign restart** in `tools/commander-benchmark/Windows-First-Run.md`.

Use the existing branch revision for this comparison. Build it once. This
removes previous module build outputs and refreshes the classpath used
to inspect the decks. Use this step only for a new comparison.

```bash
cd ~/forge-benchmark
xvfb-run -a mvn -B -pl forge-gui-desktop -am -Dtest=CommanderPodInspectionTest -Dsurefire.failIfNoSpecifiedTests=false clean test
```

Wait for **BUILD SUCCESS**. If Maven fails, send the first error instead of
continuing. Now prepare the challenge in a fresh folder, separate from
`~/forge-first-run`.

```bash
cd ~/forge-benchmark
python3 -B ~/forge-local-kit/local_replay.py prepare ~/forge-doctor-check
```

Look for **Challenge ready**. The helper verifies the list files, cards
and printings. It creates `challenge.json` with the original seat order
and seed, bound to your local build. The first-run helper also writes
`plan.json`. Use **challenge.json** for A through C.

Keep the same files, directories, checkout, Java installation and build
until you finish the comparison. Do not prepare again to resume. If
preparation fails, keep the message and `~/forge-doctor-check/inspection.log`
if present. A directory already in use is protected.

## 3. A and B · Run one quiet pair at a time

For **A**, give Forge a quiet PC. Close other games even if they're paused,
pause videos and let large downloads or updates finish. Leave normal Windows
services running. Keep Windows awake and Ubuntu open. There's no need to
reach 0% CPU usage.

The `idle` folder and ZIP name identify the run. Forge doesn't check whether
the PC was quiet. If you had other apps running, keep the results and mention
what was open for each pair when uploading. Even a game waiting for input
can keep drawing frames.

Paste the entire block **once**. It starts a service with a fresh name and
waits. There may be no output until the first game ends.

```bash
cd ~/forge-benchmark
work="$HOME/forge-doctor-check"
unit="forge-benchmark-$(cat /proc/sys/kernel/random/uuid).service"
echo "$unit"
systemd-run --user --wait --pipe --service-type=exec --unit="$unit" \
  --property=KillMode=control-group -- python3 -B "$PWD/tools/commander-benchmark/campaign.py" \
  "$work/challenge.json" "$work/config.json" "$work/idle" \
  --alpha 0.05 --max-games 2 --service-unit "$unit"
```

Look near the start of the final JSON line for `reason`, `attempted` and
`remaining`. After A, expect `GAME_LIMIT`, 2 attempted and 6 remaining.
You can go straight to **5** to upload.

For **B**, repeat the same block **three more times** under similar quiet
conditions. Each session admits up to two more games. Stop at eight attempts.
If you paused mid-pair, use the actual remaining count.

| Total attempted | Remaining | What to do |
| --- | --- | --- |
| 2 | 6 | A is complete. Upload now or continue. |
| 4 | 4 | Run the block again when convenient. |
| 6 | 2 | One pair left. |
| 8 | 0 | Expect `SCHEDULE_EXHAUSTED`. Go to step 5. |

You can close the terminal **between** clean sessions and reopen Ubuntu later.
The next block uses the same results folder and skips published attempts.
The order of control and candidate alternates by rotation.

### Fresh quiet pair after a completed rotation

Use this only to repeat A with fewer background apps after finishing B.
Running the original block again with eight attempts gives
`SCHEDULE_EXHAUSTED` and `newAttempts` of zero. Repackaging that folder
includes the same eight games even if you rename the ZIP.

Keep the same build and prepared files. Close other games, pause video,
and wait a minute for the PC to settle. With no other campaign running,
paste this block once in Ubuntu. It creates a separate folder and stops
if that folder already exists.

```bash
(
  set -e
  cd ~/forge-benchmark
  src="$HOME/forge-doctor-check"
  out="$HOME/forge-quiet-pair"
  helper="$HOME/forge-local-kit/local_replay.py"
  if [ ! -f "$helper" ]; then helper=tools/commander-benchmark/local_replay.py; fi
  mkdir "$out"
  cp "$src"/{challenge.json,inspection.json,revision.txt} "$out/"
  unit="forge-benchmark-$(cat /proc/sys/kernel/random/uuid).service"
  systemd-run --user --wait --pipe --service-type=exec --unit="$unit" \
    --property=KillMode=control-group -- python3 -B "$PWD/tools/commander-benchmark/campaign.py" \
    "$out/challenge.json" "$src/config.json" "$out/idle" \
    --alpha 0.05 --max-games 2 --service-unit "$unit"
  python3 -B "$helper" idle "$out"
  cd "$out"
  mv idle-2-attempts.zip quiet-pair.zip
  explorer.exe .
)
```

Expect `GAME_LIMIT`, `newAttempts` of 2 and `remaining` of 6. Upload
`quiet-pair.zip` from the folder that opens and mention what was running.
This block includes packaging, so skip step 5 for this repeat. If it stops
early, keep the folder and share the output.

## 4. C · Optional everyday-use comparison

After A or B, use the **same prepared files** while doing something typical,
such as watching a video. Mention the activity when uploading. Avoid a stress
test or a second simultaneous Forge session. Run this block **once**. The
separate `everyday` folder starts with the same assignments as A.

```bash
cd ~/forge-benchmark
work="$HOME/forge-doctor-check"
unit="forge-benchmark-$(cat /proc/sys/kernel/random/uuid).service"
echo "$unit"
systemd-run --user --wait --pipe --service-type=exec --unit="$unit" \
  --property=KillMode=control-group -- python3 -B "$PWD/tools/commander-benchmark/campaign.py" \
  "$work/challenge.json" "$work/config.json" "$work/everyday" \
  --alpha 0.05 --max-games 2 --service-unit "$unit"
```

Stop after two attempts. Six remaining is expected. The repeat helps us
compare cost under load. It adds no independent seed.

## 5. Make the upload

Wait for the session to end. For **A or B**, run this block.

```bash
cd ~/forge-benchmark
python3 -B ~/forge-local-kit/local_replay.py idle ~/forge-doctor-check
```

For **C only**, also run this block.

```bash
cd ~/forge-benchmark
python3 -B ~/forge-local-kit/local_replay.py everyday ~/forge-doctor-check
```

Look for **Saved** and the ZIP path. Each filename reflects the actual number
of published attempts. A partial ZIP is fine. If the same ZIP already exists,
use that file. The helper refuses to overwrite it.

```bash
cd ~/forge-doctor-check
explorer.exe .
```

Copy the latest **idle** ZIP and, if available, the **everyday** ZIP to
Windows Downloads. Attach them here with a short note about background
activity and any unusual interruption. You can keep the originals in WSL.

The ZIP includes plan and inspection data, available revision and campaign
metadata, reports and the per-game receipts, assignments and child records.
For campaigns it also checks and includes the original receipt checksums.
It keeps each game and arm separate. Older checkouts may skip deadline
and search reports. Keep the original folders for follow-up. Review the ZIP
before sharing. It includes decklists, JVM and host details and may include
local service identifiers. The helper excludes raw logs, local config,
JARs and unrelated files. It never uploads anything.

## 6. D · Optional recovery of the earlier results

Only useful if the original `~/forge-first-run/runs` folder still exists
and the individual game receipts were missing from your previous upload.
This reads the old two-Dragon setup without launching Forge.

```bash
cd ~/forge-benchmark
python3 -B ~/forge-local-kit/local_replay.py first-run ~/forge-first-run
cd ~/forge-first-run
explorer.exe .
```

Upload the `runs-…-attempts.zip` if produced. If the files are gone or
the old format fails to load, skip this step. No replay is needed.

## If something goes wrong

- **TIMEOUT or EVALUATION_ABANDONED** counts as an attempt. Keep the receipt
  and move on. Never rerun a slot to replace an unknown outcome.
- **Need to pause early?** The simplest option is to wait for the current
  two-game session. To pause after the active game, open a second Ubuntu
  terminal and run `systemctl --user kill --kill-who=main --signal=INT UNIT`,
  replacing `UNIT` with the full service name printed at launch. Wait for
  the first terminal to return. Leave the service and its files intact.
- **Terminal lost during play?** On the same WSL boot, confirm the old
  service has stopped with `systemctl --user status UNIT`. Repeat the
  corresponding full launch block with a fresh unit name and the same
  results directory. A `recovered` line describes any preserved assignment.
  The session may then admit up to two further games. After a reboot during
  an active attempt, or if recovery is refused, stop and share the message.
- **INSPECT_FAILURE, invalid evidence, active marker or other error?** Stop
  and keep the exact terminal message. If the controller has exited cleanly
  and there is no active marker, try step 5 for partial results. Otherwise
  send the message first. Never delete an active marker, receipt or checksum.
  Review any separately requested logs for personal paths before sharing.

The separate 48-game balanced-pod screen and formal held-out pilot evaluation
are outside this walkthrough. Leave those seeds and schedules unassigned.
