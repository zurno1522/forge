"""Bind a development game to a systemd user service on a unified Linux hierarchy."""
from contextlib import contextmanager
import fcntl
import os
from pathlib import Path
import re
import subprocess

CGROUP = Path("/sys/fs/cgroup")


@contextmanager
def exclusive_root(root):
    # Lock a stable directory inode. The active marker outlives this kernel lock.
    fd = os.open(root, os.O_RDONLY | os.O_DIRECTORY)
    try:
        fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        yield
    finally:
        os.close(fd)


def host_identity():
    return {"boot": Path("/proc/sys/kernel/random/boot_id").read_text().strip(),
            "uid": os.geteuid(), "namespace": os.readlink("/proc/self/ns/cgroup"),
            "mountNamespace": os.readlink("/proc/self/ns/mnt")}


def identify_service(unit):
    if not re.fullmatch(r"forge-benchmark-[a-zA-Z0-9-]+\.service", unit):
        raise ValueError("expected a dedicated forge-benchmark-*.service")
    proc = subprocess.run(["systemctl", "--user", "show", unit, "--property",
                           "MainPID,InvocationID,ControlGroup,KillMode,Delegate,Restart"],
                          capture_output=True, text=True, check=True, timeout=10)
    props = dict(line.split("=", 1) for line in proc.stdout.splitlines())
    group = props["ControlGroup"]
    if (props["MainPID"] != str(os.getpid()) or props["KillMode"] != "control-group"
            or props["Delegate"] != "no" or props["Restart"] != "no"
            or not re.fullmatch("[0-9a-f]{32}", props["InvocationID"])
            or not group.startswith("/") or Path(group).name != unit or ".." in Path(group).parts
            or f"0::{group}" not in Path("/proc/self/cgroup").read_text().splitlines()):
        raise ValueError("runner must be the main process of the dedicated non-restarting service")
    path = CGROUP / group.lstrip("/")
    # Require an observable cgroup v2 subtree on this mount before admitting work.
    if "populated 1" not in (path / "cgroup.events").read_text().splitlines():
        raise ValueError("cannot observe populated service cgroup")
    return {"unit": unit, "invocation": props["InvocationID"], "group": group,
            "host": host_identity(), "inode": path.stat().st_ino,
            "parentInode": path.parent.stat().st_ino, "device": path.stat().st_dev}


def verify_empty(scope):
    if scope["host"] != host_identity():
        raise ValueError("recovery requires the original boot, user and namespace view")
    group = Path(scope["group"])
    if not group.is_absolute() or ".." in group.parts or group.name != scope["unit"]:
        raise ValueError("invalid recorded service cgroup")
    path = CGROUP / group.relative_to("/")
    parent = path.parent.stat()
    if (parent.st_dev, parent.st_ino) != (scope["device"], scope["parentInode"]):
        raise ValueError("service parent cgroup changed")
    try:
        identity = path.stat()
    except FileNotFoundError:
        # A cgroup can only be removed once its subtree is empty.
        return
    if (identity.st_dev, identity.st_ino) != (scope["device"], scope["inode"]):
        raise ValueError("service cgroup was replaced")
    if "populated 0" not in (path / "cgroup.events").read_text().splitlines():
        raise ValueError("service still owns processes")
