"""Run six sequential matched JVMs with fixed preconditioning and balanced strata."""
import argparse
import gzip
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def require(ok, reason):
    if not ok:
        raise ValueError('pipeline calibration: ' + reason)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ('classpath-file', 'java-home', 'user-home', 'output-dir'):
        parser.add_argument('--' + flag, type=Path, required=True)
    parser.add_argument('--reference', default='bb925f6c332')
    parser.add_argument('--smoke', action='store_true')
    args = parser.parse_args()
    here = Path(__file__).resolve().parent
    repo = here.parents[2]
    out = args.output_dir.resolve()
    out.mkdir(parents=True, exist_ok=False)
    common = out / 'common'
    common.mkdir()
    cp = args.classpath_file.read_text().strip()
    reference = subprocess.check_output(['git', 'rev-parse', args.reference + '^{commit}'], cwd=repo, text=True).strip()
    event_name = 'forge-ai/src/main/java/forge/ai/AiDecisionEvent.java'
    writer_name = 'forge-gui-desktop/src/main/java/forge/view/SimulationTraceWriter.java'
    exports = ['--add-exports=java.base/' + n + '=ALL-UNNAMED' for n in ('jdk.internal.org.objectweb.asm', 'jdk.internal.org.objectweb.asm.commons')]
    probes = [here / (n + '.java') for n in ('InputContextPhaseAgent', 'InputContextPhaseMetrics', 'InputContextWorkloadProbe',
                                          'TraceWriterProbeSink', 'TraceCollectorProbeSink', 'InputContextPipelineProbe', 'PipelineCalibrationProbe')]
    selected = [repo / 'forge-ai/target/classes/forge/ai' / n for n in
                ('AiInputContext.class', 'AiInputContext$State.class', 'AiInputContext$Capture.class', 'AiInputAdmission.class',
                 'AiInputCaptureConfig.class', 'PlayerControllerAi.class', 'AiChoiceRecorder.class')]
    selected += [repo / 'forge-game/target/classes/forge/game' / n for n in ('Game.class', 'GameAction.class')]
    selected += [repo / 'forge-gui-desktop/target/classes/forge/view/SimulationTraceCollector.class']
    meta = dict(scope='MATCHED_WITHIN_HOST_PIPELINE_CPU_DIAGNOSTIC', trainingReady=False, smoke=args.smoke, reference=reference,
                revision=subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=repo, text=True).strip(),
                dirty=bool(subprocess.check_output(['git', 'status', '--porcelain'], cwd=repo)), implementations={}, commands={},
                sources={str(p.relative_to(repo)): sha(p) for p in probes + [repo / event_name, repo / writer_name,
                         Path(__file__).resolve(), here / 'summarize-pipeline-calibration.py', here / 'summarize-pipeline-costs.py',
                         here / 'summarize-writer-costs.py']},
                productionClassSha256={str(p.relative_to(repo)): sha(p) for p in selected})
    meta['javaVersion'] = subprocess.check_output([str(args.java_home / 'bin/java'), '-version'], stderr=subprocess.STDOUT, text=True)
    for label in ('PRE_REUSE', 'RECOMPILED'):
        directory = out / label
        directory.mkdir()
        source = directory / 'AiDecisionEvent.java'
        source.write_bytes(subprocess.check_output(['git', 'show', reference + ':' + event_name], cwd=repo)
                           if label == 'PRE_REUSE' else (repo / event_name).read_bytes())
        classes = directory / 'classes'
        classes.mkdir()
        subprocess.run([str(args.java_home / 'bin/javac'), '--release', '17', '-cp', cp, '-d', str(classes), str(source)], check=True)
        meta['implementations'][label] = dict(sourceSha256=sha(source), classes={str(p.relative_to(classes)): sha(p) for p in classes.rglob('*.class')})
    installed = repo / 'forge-ai/target/classes'
    installed_files = list((installed / 'forge/ai').glob('AiDecisionEvent*.class'))
    meta['implementations']['INSTALLED'] = dict(sourceSha256=sha(repo / event_name),
                                               classes={str(p.relative_to(installed)): sha(p) for p in installed_files})
    require(set(meta['implementations']['INSTALLED']['classes']) == set(meta['implementations']['RECOMPILED']['classes']), 'installed/recompiled class families differ')
    meta['executableDisassembly'] = {}
    for name in meta['implementations']['INSTALLED']['classes']:
        hashes = {}
        for label, directory in (('INSTALLED', installed), ('RECOMPILED', out / 'RECOMPILED/classes')):
            text = subprocess.check_output([str(args.java_home / 'bin/javap'), '-c', '-p', str(directory / name)], text=True)
            # Constant-pool numbering is not an executable semantic difference.
            normalized = re.sub(r'#\d+', '#', text)
            filename = label + '-' + Path(name).stem + '.javap.txt'
            (out / filename).write_text(text)
            hashes[label] = dict(rawSha256=sha(out / filename), normalizedSha256=hashlib.sha256(normalized.encode()).hexdigest())
        require(hashes['INSTALLED']['normalizedSha256'] == hashes['RECOMPILED']['normalizedSha256'], 'unchanged executable disassembly differs: ' + name)
        meta['executableDisassembly'][name] = hashes
    writer_source = out / 'SimulationTraceWriter.java'
    writer_source.write_bytes((repo / writer_name).read_bytes())
    writer_classes = out / 'writer-classes'
    writer_classes.mkdir()
    subprocess.run([str(args.java_home / 'bin/javac'), '--release', '17', '-cp', cp, '-d', str(writer_classes), str(writer_source)], check=True)
    meta['effectiveWriter'] = dict(sourceSha256=sha(writer_source), classSha256=sha(writer_classes / 'forge/view/SimulationTraceWriter.class'))
    subprocess.run([str(args.java_home / 'bin/javac'), *exports, '-cp', cp, '-d', str(common), *map(str, probes)], check=True)
    meta['probeClassSha256'] = {str(p.relative_to(common)): sha(p) for p in common.rglob('*.class')}
    manifest = out / 'agent.mf'
    manifest.write_text('Premain-Class: forge.ai.InputContextPhaseAgent\n\n')
    agent = out / 'agent.jar'
    subprocess.run([str(args.java_home / 'bin/jar'), 'cfm', str(agent), str(manifest), '-C', str(common), '.'], check=True)
    meta['agentSha256'] = sha(agent)
    commands = [('smoke', False, 'RECOMPILED')] if args.smoke else [(pair, reverse, label)
        for pair, reverse, labels in (('a', False, ('PRE_REUSE', 'RECOMPILED', 'INSTALLED')),
                                     ('b', True, ('INSTALLED', 'RECOMPILED', 'PRE_REUSE')))
        for label in labels]
    meta['runOrder'] = [pair + '-' + label for pair, reverse, label in commands]
    meta['completedRuns'] = []
    meta['artifacts'] = {}
    def freeze():
        for group in ('sources', 'productionClassSha256'):
            require(all(sha(repo / n) == h for n, h in meta[group].items()), 'producer/probe source/class changed')
        for label, receipt in meta['implementations'].items():
            directory = installed if label == 'INSTALLED' else out / label / 'classes'
            require(all(sha(directory / n) == h for n, h in receipt['classes'].items()), 'effective event changed')
        require(sha(writer_source) == meta['effectiveWriter']['sourceSha256']
                and sha(writer_classes / 'forge/view/SimulationTraceWriter.class') == meta['effectiveWriter']['classSha256'], 'effective writer changed')
        require(all(sha(common / n) == h for n, h in meta['probeClassSha256'].items()), 'probe classes changed')
        require(sha(agent) == meta['agentSha256'], 'agent jar changed')
    for pair, reverse, label in commands:
        directory = out / pair
        directory.mkdir(exist_ok=True)
        overlay = [] if label == 'INSTALLED' else [str(out / label / 'classes')]
        command = ['xvfb-run', '-a', str(args.java_home / 'bin/java'), '-Xms256m', '-Xmx1g', *exports,
                   '-Duser.home=' + str(args.user_home.resolve()), '-Dforge.context.profile=false',
                   '-Dforge.pipeline.iterations=8', '-Dforge.pipeline.warmup=4', '-javaagent:' + str(agent),
                   *['--add-opens=java.base/' + n + '=ALL-UNNAMED' for n in ('java.util', 'java.lang', 'java.lang.reflect', 'java.text', 'java.time')],
                   '-cp', os.pathsep.join(overlay + [str(writer_classes), str(common), cp]), 'forge.ai.PipelineCalibrationProbe',
                   str(directory / label), str(reverse).lower(), str(args.smoke).lower()]
        key = pair + '-' + label
        meta['commands'][key] = command
        (out / 'metadata.json').write_text(json.dumps(meta, indent=2) + '\n')
        freeze()
        print('Running matched calibration', key, flush=True)
        with (out / (key + '.log')).open('w') as log:
            subprocess.run(command, cwd=repo / 'forge-gui-desktop', stdout=log, stderr=subprocess.STDOUT, check=True, timeout=600)
        freeze()
        validator = ['python3', str(here / 'summarize-pipeline-calibration.py'), str(directory), '--label', label,
                     '--output', str(directory / (label + '-validation.json'))]
        if args.smoke:
            validator.append('--smoke')
        subprocess.run(validator, check=True)
        archives = []
        for path in (directory / label).glob('*.jsonl'):
            raw = path.read_bytes()
            target = Path(str(path) + '.gz')
            target.write_bytes(gzip.compress(raw, mtime=0))
            require(gzip.decompress(target.read_bytes()) == raw, 'archive roundtrip failed')
            archives.append(dict(file=path.name, bytes=len(raw), sha256=sha(path), gzipSha256=sha(target)))
            path.unlink()
        (directory / (label + '-archives.json')).write_text(json.dumps(archives, indent=2) + '\n')
        meta['artifacts'][key] = dict(calibrationSha256=sha(directory / label / 'calibration.json'),
                                    archivesSha256=sha(directory / (label + '-archives.json')),
                                    validationSha256=sha(directory / (label + '-validation.json')))
        meta['completedRuns'].append(key)
        (out / 'metadata.json').write_text(json.dumps(meta, indent=2) + '\n')
    freeze()
    (out / 'metadata.json').write_text(json.dumps(meta, indent=2) + '\n')
    print('Completed declared calibration JVMs; played games: zero', flush=True)


if __name__ == '__main__':
    main()
