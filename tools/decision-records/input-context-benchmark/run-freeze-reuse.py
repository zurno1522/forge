"""Measure first/repeated detached-tree freezing with source-pinned event implementations."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ('classpath-file', 'java-home', 'output-dir'):
        parser.add_argument('--' + flag, type=Path, required=True)
    parser.add_argument('--reference', default='bb925f6c332')
    parser.add_argument('--order', choices=('before-first', 'after-first'), default='before-first')
    args = parser.parse_args()
    here = Path(__file__).resolve().parent
    repo = here.parents[2]
    out = args.output_dir.resolve()
    out.mkdir(parents=True, exist_ok=False)
    probe = out / 'probe'
    probe.mkdir()
    cp = args.classpath_file.read_text().strip()
    name = 'forge-ai/src/main/java/forge/ai/AiDecisionEvent.java'
    reference = subprocess.check_output(['git', 'rev-parse', args.reference + '^{commit}'], cwd=repo, text=True).strip()
    sources = [repo / name, here / 'FreezeReuseProbe.java', Path(__file__).resolve()]
    meta = dict(scope='SYNTHETIC_DETACHED_FREEZE_NOT_GAMES', reference=reference,
                sources={str(p.relative_to(repo)): sha(p) for p in sources}, implementations={}, commands={})
    meta['javaVersion'] = subprocess.check_output([str(args.java_home / 'bin/java'), '-version'], stderr=subprocess.STDOUT, text=True)
    for label in ('before', 'after'):
        directory = out / label
        directory.mkdir()
        source = directory / 'AiDecisionEvent.java'
        source.write_bytes(subprocess.check_output(['git', 'show', reference + ':' + name], cwd=repo)
                           if label == 'before' else (repo / name).read_bytes())
        classes = directory / 'classes'
        classes.mkdir()
        subprocess.run([str(args.java_home / 'bin/javac'), '--release', '17', '-cp', cp, '-d', str(classes), str(source)], check=True)
        meta['implementations'][label] = dict(sourceSha256=sha(source), classes={str(p.relative_to(classes)): sha(p) for p in classes.rglob('*.class')})
    subprocess.run([str(args.java_home / 'bin/javac'), '-cp', str(out / 'after/classes') + os.pathsep + cp,
                    '-d', str(probe), str(here / 'FreezeReuseProbe.java')], check=True)
    for label in (('before', 'after') if args.order == 'before-first' else ('after', 'before')):
        command = [str(args.java_home / 'bin/java'), '-Xms128m', '-Xmx512m', '-cp', os.pathsep.join((str(out / label / 'classes'), str(probe), cp)),
                   'forge.ai.FreezeReuseProbe', str(out / label / 'measurements.json')]
        meta['commands'][label] = command
        (out / 'metadata.json').write_text(json.dumps(meta, indent=2) + '\n')
        print('Running detached freeze', label, flush=True)
        with (out / (label + '.log')).open('w') as log:
            subprocess.run(command, stdout=log, stderr=subprocess.STDOUT, check=True, timeout=300)
    for name, digest in meta['sources'].items():
        if sha(repo / name) != digest:
            raise ValueError('Freeze source changed')
    for label, receipt in meta['implementations'].items():
        if sha(out / label / 'AiDecisionEvent.java') != receipt['sourceSha256'] or any(sha(out / label / 'classes' / n) != h for n, h in receipt['classes'].items()):
            raise ValueError('Effective event implementation changed')
    print('Completed detached-tree cohort; played games: zero', flush=True)


if __name__ == '__main__':
    main()
