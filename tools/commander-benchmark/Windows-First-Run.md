# Run your first four-player Forge benchmark on Windows 11

**Already completed the first run?** Follow the [optional local checks](Windows-Local-Runs.md) for the Doctor challenge or to package your existing results without replaying games.

Start with one game. Forge will play all four decks and save the result. You can then run the same matchup with a different pilot and compare the two receipts. Allow time for the initial download and build. After that, each game has a 90-second gameplay limit and a 120-second overall limit.

## 1. Find and open Ubuntu in WSL

Windows Subsystem for Linux (WSL) runs Ubuntu as a Linux distribution. You can launch it directly from PowerShell even if Ubuntu has no Start menu shortcut. Open **PowerShell** with your usual Windows account and run

```powershell
wsl --list --verbose
```

**If Ubuntu is listed**, use the exact name in the `NAME` column. Ignore the `*` marking the default distribution. `Stopped` means Ubuntu is installed and will start when you open it. The `VERSION` column shows the WSL version. If it says `1`, first run `wsl --set-version Ubuntu 2` with your distribution's exact name, then check the list again.

| Name in the list | Launch command in PowerShell |
| --- | --- |
| `Ubuntu` | `wsl -d Ubuntu` |
| `Ubuntu-24.04` | `wsl -d Ubuntu-24.04` |

**If you see “Windows Subsystem for Linux has no installed distributions”**, WSL has no distribution registered for this Windows account. Finish any pending Windows restart and check the list again. If it's still empty, install Ubuntu from PowerShell under your usual account. Approve elevation if prompted.

```powershell
wsl --install -d Ubuntu-24.04
```

If the download hangs at 0%, try `wsl --install --web-download -d Ubuntu-24.04`. If the installer says Ubuntu is already installed but the list is still empty, check that you're using the same Windows account that installed it. Save the full install message and the output of `wsl --status` for troubleshooting.

Restart Windows if prompted. If Ubuntu hasn't opened automatically, use the list and launch commands above in regular PowerShell. If registration fails with `HCS_E_HYPERV_NOT_INSTALLED`, follow the [WSL2 startup checks](#wsl2-startup-checks) below. [Microsoft's WSL installation help](https://learn.microsoft.com/windows/wsl/install)

**Inside Ubuntu**, complete any first-launch prompts for a Linux username and password. Password entry shows no characters. Press Enter when done. You'll use this password for `sudo` in step 2. Once the Linux prompt appears (usually ending in `$`), check the Ubuntu release and move to your Linux home directory.

```bash
cat /etc/os-release
cd ~
```

This guide uses Ubuntu 24.04. If your `PRETTY_NAME` shows another release, check the tool versions in step 2 carefully. To return to PowerShell later, type `exit`.

## 2. Install and check the Linux tools

**Run every remaining block in Ubuntu.** Paste one block at a time. Wait for the prompt to return and check the stated result before moving on. Ubuntu has its own Java installation. You can leave Windows Java as it is.

```bash
sudo apt update
sudo apt install -y git openjdk-21-jdk maven python3 xvfb xauth
```

```bash
java -version
mvn -version
python3 --version
nproc
free -h
df -h ~
```

Look for Java 21 in **both** Java and Maven output, Maven 3.8.1 or newer, and Python 3.11 or newer. Ubuntu 24.04 typically supplies Python 3.12. `nproc` counts logical processors available inside WSL. In the `Mem:` row, `total` is RAM visible to Ubuntu and `available` is its estimate of usable headroom. `df` shows disk space for the checkout, dependencies and results. Leave several GiB free. The Windows hardware report describes the physical host. For comparing runs, retain these Ubuntu readings too.

## 3. Download the benchmark branch and build Forge

This makes a separate checkout in your Linux home folder. The benchmark and four development decks are included. From Ubuntu:

```bash
cd ~
git clone --depth 1 --branch goldfish-trace https://github.com/zurno1522/forge.git forge-benchmark
cd ~/forge-benchmark
git branch --show-current
git rev-parse --short HEAD
```

Expect `goldfish-trace` and a short revision. Keep that revision with your results. If you already have this Linux checkout, enter it with `cd ~/forge-benchmark`, check the branch, and use `git pull --ff-only` to update it.

```bash
xvfb-run -a mvn -B -pl forge-gui-desktop -am -Dtest=CommanderPodInspectionTest -Dsurefire.failIfNoSpecifiedTests=false clean test
```

The clean step removes previous build outputs from the selected modules. Maven downloads dependencies, builds the desktop engine and runs a deck-inspection test. The virtual display lets the test run from a terminal. Wait for **BUILD SUCCESS**. If the build fails, keep the first Maven error and stop here. Repeat this build after changing Forge revisions.

## 4. Prepare the four decks and the two pilot settings

```bash
cd ~/forge-benchmark
python3 tools/commander-benchmark/prepare_first_run.py ~/forge-first-run
```

Wait for **Prepared four decks**. The helper uses Forge to inspect the Doctor/Yasmin, Emmara, Ur-Dragon and Atarka lists. It saves the local runtime settings in `config.json` and the deck, seat, seed and pilot assignments in `plan.json`. Keep the checkout and output directory in place while running the comparison. An existing output directory is protected. If preparation fails during deck inspection, read `tail -40 ~/forge-first-run/inspection.log`. To repeat a failed **preparation** after fixing its cause, choose a fresh folder such as `~/forge-first-run-2` and use that same name in the remaining commands.

## 5. Play one game and read its receipt

```bash
cd ~/forge-benchmark
python3 tools/commander-benchmark/run_slot.py ~/forge-first-run/plan.json ~/forge-first-run/config.json 0/0/candidate ~/forge-first-run/runs
```

The terminal may stay quiet while Forge plays. Leave Ubuntu open and let the command return. This first assignment seats Doctor/Yasmin with Monte Carlo search enabled at seat 1 and the three opponents on their usual heuristics. The slot ID identifies block 0, seat rotation 0 and the candidate pilot. Read the saved result in a more readable form:

```bash
python3 -m json.tool ~/forge-first-run/runs/*/0/0/candidate/attempt.json
```

| In the receipt | What to look for |
| --- | --- |
| `result.status` | `NORMAL` means the parent verified a finished game. `TIMEOUT` means a deadline elapsed. Keep that result when assessing your machine. |
| `result.winnerSeat` | On a normal win this identifies the winning seat. A timeout has no winner. |
| `process.launchToReapSeconds` | Total elapsed time including startup and cleanup. `process.gameTimeout` and `process.wallTimeout` identify the deadline hit. |
| `process.host.cgroupV2Limits` | Linux CPU and RAM limits, starting with the current group. Check parent groups too. A null value means unavailable. |
| `process.largestChildMaxRssKiB` | Peak child memory when available. Divide by 1024 to get MiB. |

If you see `CHILD_FAILURE`, read `tail -40 ~/forge-first-run/runs/*/0/0/candidate/child.log`. If the runner refuses the launch, keep its terminal error. An already-used slot cannot be overwritten. An `active` marker after an interruption needs investigation before another launch. Leave that run directory intact.

## 6. Compare with the heuristic pilot and open the results in Windows

Once the first command returns with a recorded normal game or timeout, run the matching control. It uses the same seed, decks and seats. All four pilots now use heuristics.

```bash
cd ~/forge-benchmark
python3 tools/commander-benchmark/run_slot.py ~/forge-first-run/plan.json ~/forge-first-run/config.json 0/0/control ~/forge-first-run/runs
python3 tools/commander-benchmark/report.py ~/forge-first-run/plan.json ~/forge-first-run/runs --alpha 0.05 > ~/forge-first-run/report.json
python3 -m json.tool ~/forge-first-run/report.json
python3 tools/commander-benchmark/resource_report.py ~/forge-first-run/plan.json ~/forge-first-run/runs > ~/forge-first-run/resources.json
python3 -m json.tool ~/forge-first-run/resources.json
```

The plan contains eight slots. After this pair, expect three `MISSING_RECEIPT` entries **per arm** for the other three rotations. A timeout has its own status. This pair gives an initial completion and timing comparison. A strength estimate needs more games.

In **resources.json**, open each arm's `byHostView` section. Compare
`totalLaunchToReapSeconds` for elapsed time and `largestChildMaxRssKiB` for
memory. With one game per arm, the median, p95 and maximum for each observed
measurement will all be the same. A null value means the measurement is
unavailable. Timed-out games still use CPU time and count toward the total.

On newer builds you can also compare `nativeMatchSeconds` for time inside
the game, `slotPreparationSeconds` for setting up that attempt and
`supervisorCleanupSeconds` for cleanup after the supervisor stops waiting.
The elapsed time already includes gameplay and cleanup. Older runs may show
null for all three measurements. Keep those original results for comparison.

```bash
cd ~/forge-first-run
explorer.exe .
```

File Explorer opens your Linux results folder. To have someone compare the runs, share **report.json**, **resources.json** and the **attempt.json** from each of the `candidate` and `control` folders under `runs/<plan digest>/0/0/`. Include **child.jsonl** from each game for rollout counts in the final `OUTCOME` record of a completed game. A rollout is a simulated continuation the pilot used to evaluate a choice. Keep the arm names with the files so the two receipts are easy to distinguish.

## WSL2 startup checks

Use these checks if Ubuntu downloaded but Windows failed to create the virtual machine. Once Ubuntu opens, continue with step 2.

1. Press **Ctrl+Shift+Esc** and open **Performance → CPU**. Check **Virtualization**. If it reads **Enabled**, proceed to the next step. If it reads **Disabled** on a physical PC, use **Windows Settings → System → Recovery → Advanced startup → Restart now**, then **Troubleshoot → Advanced options → UEFI Firmware Settings → Restart**. Enable CPU virtualization, save and exit. On AMD Ryzen boards this setting is commonly called **SVM Mode** or **AMD-V**. Consult your motherboard manual if the menu differs.
2. In **PowerShell as administrator**, run `wsl.exe --install --no-distribution` to enable the Windows prerequisites. Save your work and **restart Windows**.
3. In regular PowerShell run `wsl.exe --list --verbose`. If Ubuntu appears, launch it by its listed name. If the list is empty, retry `wsl.exe --install -d Ubuntu-24.04` under your usual Windows account.

If the same error persists with virtualization enabled, check the Windows feature and boot settings in **PowerShell as administrator**.

```powershell
Get-WindowsOptionalFeature -Online -FeatureName VirtualMachinePlatform | Select-Object FeatureName, State
bcdedit.exe /enum '{current}' | Select-String hypervisorlaunchtype
```

The feature should say `Enabled`. If the second command explicitly shows `Off`, the Windows hypervisor is disabled at boot. An empty result alone is inconclusive. [Microsoft's WSL troubleshooting guide](https://learn.microsoft.com/windows/wsl/troubleshooting)

## Optional check for supervisor crash recovery

This check is independent of hardware timing. It needs the Linux checkout
from step 3 and Python 3.11 or newer. You can skip the Maven build for this
check. Use your normal Ubuntu account. The check starts a disposable test
service, interrupts its supervisor and checks whether its child processes
are gone before a new game can start. It uses a small Python test program
in place of Forge and leaves your existing results alone.

1. Open Ubuntu using step 1. If you already have the separate checkout from
   this walkthrough, check the branch in Ubuntu.

```bash
cd ~/forge-benchmark
git branch --show-current
```

2. When the branch reads `goldfish-trace`, run `git pull --ff-only` and
   check that the update succeeded. Run this block in the same Ubuntu window.
   Wait for the prompt to return.

```bash
python3 -B tools/commander-benchmark/qualify_service.py > ~/forge-service-check.json
cat ~/forge-service-check.json
```

3. Look for `status` near the end. `PASSED` means the recovery check
   succeeded. `BLOCKED` includes the missing prerequisite. If the user
   manager is unavailable, run `systemctl --user show --property=Version`
   and keep its output. `FAILED` means the test ran into an error. Save
   the terminal messages as well. A blocked or failed check leaves the
   ordinary single-game walkthrough available.

4. To find the JSON in Windows, run `cd ~` and then `explorer.exe .`
   from Ubuntu. Look for **forge-service-check.json** in your Linux home folder. This file
   contains the check result, software versions and source hashes.

## Check managed campaign restart

Use this follow-up when testing the campaign controller. It repeats the
single-game service check, then interrupts a temporary campaign and restarts
it under a fresh service. It requires no Maven build, Forge game or hardware
timing run. Leave the previous JSON file in place.

1. Open Ubuntu and run `cd ~/forge-benchmark`. Check that
   `git branch --show-current` prints `goldfish-trace`.
2. Run `git pull --ff-only`. Once it succeeds, paste the following in Ubuntu.

```bash
python3 -B tools/commander-benchmark/qualify_service.py --campaign > ~/forge-campaign-check.json
cat ~/forge-campaign-check.json
```

3. A successful result shows `COMMANDER_CAMPAIGN_SERVICE_CHECK_V1`,
   `PASSED` and ten checks ending with `NEXT_SLOT_ADVANCED_ONCE`. Keep the
   JSON for review. For `BLOCKED` or `FAILED`, keep the terminal messages
   too. To find the file in Windows, run `cd ~` followed by `explorer.exe .`.
