"""Measure and reap one Linux benchmark child and its descendants.

Run in a fresh, single-purpose supervisor process. The JSON result is process
evidence only. The caller still owns the schedule and validation of game receipts.
"""
import argparse
import ctypes
import json
import math
import os
from pathlib import Path
import signal
import subprocess
import sys
import time


def become_subreaper():
    if sys.platform != "linux" or len(list(Path("/proc/self/task").iterdir())) != 1:
        raise RuntimeError("requires a fresh single-threaded Linux supervisor")
    signal.signal(signal.SIGCHLD, signal.SIG_DFL)
    try:
        os.waitid(os.P_ALL, 0, os.WEXITED | os.WNOHANG | os.WNOWAIT)
    except ChildProcessError:
        pass
    else:
        raise RuntimeError("supervisor already owns a child")
    # Linux reparents orphaned descendants to this process, including processes
    # that started a new session. No other children may be launched here.
    pr_set_child_subreaper = 36
    libc = ctypes.CDLL(None, use_errno=True)
    if libc.prctl(pr_set_child_subreaper, 1, 0, 0, 0) != 0:
        code = ctypes.get_errno()
        raise OSError(code, os.strerror(code))


def direct_children():
    children_file = Path("/proc/thread-self/children")
    if children_file.exists():
        return [int(value) for value in children_file.read_text().split()]
    # Some Linux kernels omit the optional per-task children file.
    mine = f"PPid:\t{os.getpid()}"
    children = []
    for entry in Path("/proc").iterdir():
        if entry.name.isdecimal():
            try:
                if mine in (entry / "status").read_text(errors="replace").splitlines():
                    children.append(int(entry.name))
            except (FileNotFoundError, ProcessLookupError, PermissionError):
                continue
    return children


def reap_descendants(deadline):
    reaped = 0
    while True:
        try:
            pid, _ = os.waitpid(-1, os.WNOHANG)
        except ChildProcessError:
            return reaped
        if pid:
            reaped += 1
        else:
            # Only signal our own unwaited children. A child that exits during
            # this pass remains a zombie and its PID cannot be recycled.
            for child_pid in direct_children():
                try:
                    os.kill(child_pid, signal.SIGKILL)
                except ProcessLookupError:
                    pass
            time.sleep(0.01)
        if time.monotonic() >= deadline:
            raise RuntimeError("descendant termination could not be verified before cleanup deadline")


def wait_for_child(child, start, wall_seconds, handshake, validate_ready=None):
    deadline = start + wall_seconds
    clock = "WALL"
    game_start = None
    while True:
        now = time.monotonic()
        if now >= deadline:
            return clock, game_start
        waiting_for_ready = handshake is not None and game_start is None
        if waiting_for_ready:
            ready, go, game_seconds = handshake
            if ready.is_file():
                if validate_ready is not None and not validate_ready():
                    return None, None
                now = time.monotonic()
                if now >= deadline:
                    return clock, None
                game_start = now
                if now + game_seconds < deadline:
                    deadline = now + game_seconds
                    clock = "GAME"
                go.touch(exist_ok=False)
                continue
        remaining = deadline - now
        try:
            child.wait(timeout=min(.05, remaining) if waiting_for_ready else remaining)
        except subprocess.TimeoutExpired:
            continue
        # wait() can return a clean exit after its timeout if the OS suspended
        # the supervisor. We can attest only to when completion was observed.
        return (clock if time.monotonic() >= deadline else None), game_start


def visible_limits(membership=Path("/proc/self/cgroup"), root=Path("/sys/fs/cgroup")):
    """Raw cgroup v2 limits, leaf first. Hidden ancestors remain unknown."""
    try:
        groups = [line[3:] for line in membership.read_text().splitlines() if line.startswith("0::")]
        if len(groups) != 1 or not groups[0].startswith("/") or ".." in Path(groups[0]).parts:
            return None
        current = root / groups[0].lstrip("/")
        if not (current / "cgroup.controllers").is_file():
            return None
    except (OSError, UnicodeError):
        return None

    def read_limit(path):
        try:
            return path.read_text().strip() or None
        except (OSError, UnicodeError):
            return None

    levels = []
    while True:
        levels.append({"cpu.max": read_limit(current / "cpu.max"),
                       "memory.max": read_limit(current / "memory.max")})
        if current == root:
            return levels
        current = current.parent


def supervise(command, wall_seconds, cleanup_seconds, *, handshake=None, validate_ready=None, cwd=None, log=None):
    if not all(math.isfinite(x) and x > 0 for x in (wall_seconds, cleanup_seconds)):
        raise ValueError("wall and cleanup limits must be finite and positive")
    if handshake:
        ready, go, game_seconds = handshake
        if ready.exists() or go.exists() or not math.isfinite(game_seconds) or game_seconds <= 0:
            raise ValueError("expected fresh handshake paths and a finite positive game limit")
    become_subreaper()
    system = os.uname()
    host = {"os": system.sysname, "kernel": system.release, "architecture": system.machine,
            "affinityCpuCount": len(os.sched_getaffinity(0)), "cgroupV2Limits": visible_limits()}
    import resource
    before = resource.getrusage(resource.RUSAGE_CHILDREN)
    start = time.monotonic()
    child = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=log or sys.stderr, stderr=log, cwd=cwd, start_new_session=True)
    try:
        timeout, game_start = wait_for_child(child, start, wall_seconds, handshake, validate_ready)
    finally:
        cleanup_start = time.monotonic()
        deadline = cleanup_start + cleanup_seconds
        if child.poll() is None:
            child.kill()
            child.wait(timeout=max(0, deadline - time.monotonic()))
        descendants = reap_descendants(deadline)
    reaped = time.monotonic()
    after = resource.getrusage(resource.RUSAGE_CHILDREN)
    return {"version": "COMMANDER_PROCESS_V1", "host": host,
            "userCpuSeconds": after.ru_utime - before.ru_utime,
            "systemCpuSeconds": after.ru_stime - before.ru_stime,
            # A preceding systemctl query may already have set a high-water mark.
            "largestChildMaxRssKiB": after.ru_maxrss if after.ru_maxrss > before.ru_maxrss else None,
            "exitCode": child.returncode, "wallTimeout": timeout == "WALL",
            "gameTimeout": timeout == "GAME",
            "launchToGameSeconds": None if game_start is None else game_start - start,
            "descendantsReaped": descendants, "launchToReapSeconds": reaped - start,
            "supervisorCleanupSeconds": reaped - cleanup_start}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--wall-seconds", type=float, required=True)
    parser.add_argument("--cleanup-seconds", type=float, required=True)
    parser.add_argument("command", nargs=argparse.REMAINDER)
    args = parser.parse_args()
    command = args.command[1:] if args.command[:1] == ["--"] else args.command
    if not command:
        parser.error("a direct child executable is required")
    try:
        print(json.dumps(supervise(command, args.wall_seconds, args.cleanup_seconds)))
    except (OSError, RuntimeError, ValueError, subprocess.TimeoutExpired) as error:
        parser.exit(2, f"supervisor failure: {error}\n")


if __name__ == "__main__":
    main()
