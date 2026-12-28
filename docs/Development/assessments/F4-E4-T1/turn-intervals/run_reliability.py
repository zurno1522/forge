"""Launch exactly the ST74.2 fixed TestNG sequence once in a prepared directory."""
from hashlib import sha256
import json
import os
from pathlib import Path
import subprocess
import sys

from reliability import RUNS, collect, reference


def digest_tree(directory):
    return "".join(f"{sha256(p.read_bytes()).hexdigest()}  ./{p.relative_to(directory).as_posix()}\n"
                   for p in sorted(directory.rglob("*.class")))


def environment(cp):
    hashes = []
    for path in map(Path, cp.split(os.pathsep)):
        if not path.is_absolute():
            raise ValueError("expected absolute test classpath")
        data = digest_tree(path).encode() if path.is_dir() else path.read_bytes()
        hashes.append(sha256(data).hexdigest())
    cgroup = Path("/sys/fs/cgroup")
    return dict(java=subprocess.check_output(["java", "-version"], stderr=subprocess.STDOUT, text=True),
                classPathSha256=sha256(json.dumps(hashes).encode()).hexdigest(),
                cpuMax=(cgroup / "cpu.max").read_text().strip(),
                memoryMax=(cgroup / "memory.max").read_text().strip())


def run_once(root):
    expected = reference()
    cp = os.environ["CP"]
    args = ["-Djava.awt.headless=true", "-Xmx1g", "-Dstudy.repeat=true"]
    manifests = {build: digest_tree(root / build) for build in ("toggle", "waits")}
    if any(not value for value in manifests.values()) or manifests["toggle"] == manifests["waits"]:
        raise ValueError("expected both prepared builds")
    schedule = [(run, vm) for run, vms in RUNS.items() for vm in vms]
    targets = [root / f"{vm}-{run}" for run, vm in schedule]
    if any(folder.exists() for folder in targets):
        raise ValueError("fixed JVMs require fresh homes")
    inputs = dict(environment(cp), commonArguments=args, schedule=schedule, timeoutSeconds=240,
                  builds={k: sha256(m.encode()).hexdigest() for k, m in manifests.items()})
    with (root / "environment.json").open("x") as out:
        json.dump(inputs, out, indent=2)
        out.write("\n")
    for (run, vm), folder in zip(schedule, targets, strict=True):
        folder.mkdir()
        build = vm[:-1]
        if digest_tree(root / build) != manifests[build]:
            raise ValueError("compiled classes changed during study")
        (folder / "classes.sha256").write_text(manifests[build])
        command = ["java", *args, f"-Duser.home={folder / 'home'}", f"-Dstudy.dir={folder}",
                   "-Dstudy.reverse=" + str(vm.endswith("B")).lower(),
                   "-cp", str(root / build) + os.pathsep + cp, "org.testng.TestNG",
                   "-d", folder / "results", "-testclass", "forge.view.TurnFixture"]
        with (folder / "log").open("x") as log:
            subprocess.run(command, cwd="forge-gui-desktop", stdout=log, stderr=subprocess.STDOUT,
                           timeout=240, check=True)
        sample = collect(root, run, vm, expected)
        print(run, vm, len(sample["rows"]), "positions verified", flush=True)


if __name__ == "__main__":
    run_once(Path(sys.argv[1]).resolve())
