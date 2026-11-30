"""Source-pinned named-boundary memory study, separate from CPU/native-game timing."""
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
    for flag in ('classpath-file', 'java-home', 'user-home', 'output-dir'):
        parser.add_argument('--' + flag, type=Path, required=True)
    parser.add_argument('--reference', default='bb925f6c332')
    parser.add_argument('--workload', choices=('boundary', 'stack-identities', 'collector-owners', 'parent-lifetimes'), default='boundary')
    args = parser.parse_args()
    here = Path(__file__).resolve().parent
    repo = here.parents[2]
    out = args.output_dir.resolve()
    out.mkdir(parents=True, exist_ok=False)
    classes = out / 'common'
    classes.mkdir()
    cp = args.classpath_file.read_text().strip()
    exports = ['--add-exports=java.base/' + n + '=ALL-UNNAMED' for n in ('jdk.internal.org.objectweb.asm', 'jdk.internal.org.objectweb.asm.commons')]
    opens = ['java.lang', 'java.util', 'java.math', 'java.util.concurrent.atomic', 'java.io', 'sun.nio.cs']
    names = ['InputContextPhaseAgent', 'InputContextPhaseMetrics', 'InputContextWorkloadProbe', 'InputContextPipelineProbe',
             'TraceCollectorProbeSink', 'TraceWriterProbeSink', 'BoundaryFootprint', 'BoundaryMemorySamples', 'BoundaryMemoryAgent',
             'TraceMemoryProbeSink', 'BoundaryMemoryProbe', 'BoundaryMemoryChecks', 'WriterMemoryChecks', 'OwnerFieldPolicy']
    stack_workload = args.workload == 'stack-identities'
    owner_workload = args.workload == 'collector-owners'
    parent_workload = args.workload == 'parent-lifetimes'
    current_only = stack_workload or owner_workload or parent_workload
    if stack_workload:
        names.append('StackIdentityMemoryProbe')
    if owner_workload or parent_workload:
        names += ['CollectorOwnerMemoryProbe', 'OwnerMemoryChecks']
    if parent_workload:
        names.append('ParentLifetimeMemoryProbe')
    sources = [here / (n + '.java') for n in names]
    sources += [here / 'fixtures/boundary-memory/forge/game/MemoryEngineSentinel.java']
    event_name = 'forge-ai/src/main/java/forge/ai/AiDecisionEvent.java'
    writer_name = 'forge-gui-desktop/src/main/java/forge/view/SimulationTraceWriter.java'
    producer = ['forge-ai/src/main/java/forge/ai/' + n + '.java' for n in
                ('AiInputContext', 'AiContextDisclosures', 'AiInputAdmission', 'PlayerControllerAi', 'AiDecisionEvent', 'AiChoiceRecorder')]
    producer += ['forge-gui-desktop/src/main/java/forge/view/' + n + '.java' for n in ('SimulationTraceCollector', 'SimulationTraceWriter')]
    producer += ['forge-ai/src/main/java/forge/ai/' + n + '.java' for n in ('AiObservationAccounting', 'AiInputCaptureConfig', 'AiActionReference')]
    if parent_workload:
        producer += ['forge-ai/src/main/java/forge/ai/' + n + '.java' for n in ('AiDecisionRecorder', 'AiActionTracker', 'AiTargetProvenance', 'AiCaptureAccounting', 'AiTargetChoiceRecorder')]
    validation_sources = [here / 'summarize-writer-costs.py'] + [p for p in here.parent.glob('*.py') if not p.name.startswith('test')]
    if owner_workload:
        validation_sources.append(here / 'validate-collector-owner-memory.py')
    if parent_workload:
        validation_sources.append(here / 'validate-parent-lifetime-memory.py')
    reference = subprocess.check_output(['git', 'rev-parse', args.reference + '^{commit}'], cwd=repo, text=True).strip()
    scope = ('PARENT_PROVENANCE_LIFETIMES_NOT_EXCLUSIVE_NOT_PEAK_NOT_TIMING' if parent_workload else
             'TYPED_COLLECTOR_OWNER_FIELDS_NOT_EXCLUSIVE_NOT_PEAK_NOT_TIMING' if owner_workload else
             'STACK_IDENTITY_LIFETIMES_NOT_PEAK_NOT_TIMING' if stack_workload else 'NAMED_BOUNDARY_MEMORY_NOT_PEAK_NOT_TIMING')
    meta = dict(scope=scope, workload=args.workload, trainingReady=False, reference=reference,
                revision=subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=repo, text=True).strip(),
                dirty=bool(subprocess.check_output(['git', 'status', '--porcelain'], cwd=repo)),
                sources={str(p.relative_to(repo)): sha(p) for p in sources + [Path(__file__).resolve(), here / 'validate-boundary-memory.py']
                         + ([here / 'validate-stack-identity-memory.py'] if stack_workload else []) + validation_sources + [repo / n for n in producer]},
                implementations={}, commands={}, completed=[], artifacts={})
    selected = [repo / 'forge-ai/target/classes/forge/ai' / (n + '.class') for n in
                ('AiInputContext', 'AiInputContext$Capture', 'AiInputContext$State', 'AiContextDisclosures', 'AiInputAdmission',
                 'PlayerControllerAi', 'AiController', 'AiChoiceRecorder', 'AiNumberChoiceRecorder', 'AiDecisionRecorder', 'AiActionTracker',
                 'AiObservationAccounting', 'AiInputCaptureConfig', 'AiActionReference')]
    selected += [repo / 'forge-gui-desktop/target/classes/forge/view/SimulationTraceCollector.class', repo / 'forge-game/target/classes/forge/game/Game.class']
    if parent_workload:
        for prefix in ('AiDecisionRecorder', 'AiActionTracker', 'AiCaptureAccounting', 'AiTargetProvenance', 'AiTargetChoiceRecorder'):
            selected += list((repo / 'forge-ai/target/classes/forge/ai').glob(prefix + '*.class'))
    meta['productionClassSha256'] = {str(p.relative_to(repo)): sha(p) for p in selected}
    meta['javaVersion'] = subprocess.check_output([str(args.java_home / 'bin/java'), '-version'], stderr=subprocess.STDOUT, text=True)
    for label in (('CURRENT',) if current_only else ('PRE_REUSE', 'CURRENT')):
        directory = out / label
        directory.mkdir()
        source = directory / 'AiDecisionEvent.java'
        source.write_bytes(subprocess.check_output(['git', 'show', reference + ':' + event_name], cwd=repo)
                           if label == 'PRE_REUSE' else (repo / event_name).read_bytes())
        compiled = directory / 'classes'
        compiled.mkdir()
        subprocess.run([str(args.java_home / 'bin/javac'), '--release', '17', '-cp', cp, '-d', str(compiled), str(source)], check=True)
        meta['implementations'][label] = dict(sourceSha256=sha(source), classes={str(p.relative_to(compiled)): sha(p) for p in compiled.rglob('*.class')})
    writer = out / 'writer'
    writer.mkdir()
    source = writer / 'SimulationTraceWriter.java'
    source.write_bytes((repo / writer_name).read_bytes())
    subprocess.run([str(args.java_home / 'bin/javac'), '--release', '17', '-cp', cp, '-d', str(writer), str(source)], check=True)
    meta['writer'] = dict(sourceSha256=sha(source), classSha256=sha(writer / 'forge/view/SimulationTraceWriter.class'))
    subprocess.run([str(args.java_home / 'bin/javac'), *exports, '-cp', cp, '-d', str(classes), *map(str, sources)], check=True)
    meta['probeClasses'] = {str(p.relative_to(classes)): sha(p) for p in classes.rglob('*.class')}
    manifest = out / 'agent.mf'
    manifest.write_text('Premain-Class: forge.ai.BoundaryMemoryAgent\n\n')
    agent = out / 'agent.jar'
    subprocess.run([str(args.java_home / 'bin/jar'), 'cfm', str(agent), str(manifest), '-C', str(classes), '.'], check=True)
    meta['agentSha256'] = sha(agent)
    def command(main, enabled, extra=(), blocked=False, variant='CURRENT'):
        return ['xvfb-run', '-a', str(args.java_home / 'bin/java'), '-Xms256m', '-Xmx1g', *exports,
                '-Duser.home=' + str(args.user_home.resolve()), '-Dforge.memory.enabled=' + str(enabled).lower(),
                '-javaagent:' + str(agent), *['--add-opens=java.base/' + p + '=ALL-UNNAMED' for p in ([] if blocked else opens)],
                '-cp', os.pathsep.join((str(out / variant / 'classes'), str(writer), str(classes), cp)), main, *map(str, extra)]
    def freeze():
        for group in ('sources', 'productionClassSha256'):
            if any(sha(repo / n) != h for n, h in meta[group].items()):
                raise ValueError('Memory producer/probe changed')
        for label, receipt in meta['implementations'].items():
            if any(sha(out / label / 'classes' / n) != h for n, h in receipt['classes'].items()):
                raise ValueError('Effective event changed')
        if sha(agent) != meta['agentSha256'] or any(sha(classes / n) != h for n, h in meta['probeClasses'].items()):
            raise ValueError('Memory agent/probe classes changed')
        if sha(writer / 'forge/view/SimulationTraceWriter.class') != meta['writer']['classSha256']:
            raise ValueError('Effective writer changed')
    checks = [('walker', 'forge.ai.BoundaryMemoryChecks', False, (), False),
              ('blocked', 'forge.ai.BoundaryMemoryChecks', False, ('blocked',), True),
              ('buffers', 'forge.view.WriterMemoryChecks', False, (), False),
              ('instrumented-failure', 'forge.ai.BoundaryMemoryChecks', True, (), False)]
    if owner_workload or parent_workload:
        checks.append(('owner-fields', 'forge.ai.OwnerMemoryChecks', False, (), False))
    for label, main, enabled, extra, blocked in checks:
        cmd = command(main, enabled, extra, blocked)
        meta['commands'][label] = cmd
        with (out / (label + '.log')).open('w') as log:
            subprocess.run(cmd, cwd=repo / 'forge-gui-desktop', stdout=log, stderr=subprocess.STDOUT, check=True, timeout=120)
        freeze()
    trials = [('CONTROL', False, 'CURRENT'), ('CURRENT', True, 'CURRENT')] if current_only else [
        ('CONTROL', False, 'CURRENT'), ('PRE_REUSE', True, 'PRE_REUSE'), ('CURRENT', True, 'CURRENT')]
    for label, enabled, variant in trials:
        directory = out / label / 'results'
        cmd = command('forge.ai.ParentLifetimeMemoryProbe' if parent_workload else 'forge.ai.CollectorOwnerMemoryProbe' if owner_workload else
                      'forge.ai.StackIdentityMemoryProbe' if stack_workload else 'forge.ai.BoundaryMemoryProbe',
                      enabled, (directory, str(enabled).lower()), variant=variant)
        meta['commands'][label] = cmd
        (out / 'metadata.json').write_text(json.dumps(meta, indent=2) + '\n')
        print('Running boundary-memory', label, flush=True)
        with (out / (label + '.log')).open('w') as log:
            subprocess.run(cmd, cwd=repo / 'forge-gui-desktop', stdout=log, stderr=subprocess.STDOUT, check=True, timeout=600)
        freeze()
        meta['artifacts'][label] = {'measurementsSha256': sha(directory / 'measurements.json'),
                                   'files': {p.name: {'bytes': p.stat().st_size, 'sha256': sha(p)} for p in directory.glob('*.jsonl')}}
        meta['completed'].append(label)
        (out / 'metadata.json').write_text(json.dumps(meta, indent=2) + '\n')
    freeze()
    print('Completed memory controls and real named-boundary fixtures; played games: zero', flush=True)


if __name__ == '__main__':
    main()
