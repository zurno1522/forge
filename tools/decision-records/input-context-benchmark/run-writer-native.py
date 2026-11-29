"""Compare one trace component in ordinary native games; never switch the checkout."""
import argparse
import json
import os
from pathlib import Path
import subprocess

from importlib.util import module_from_spec, spec_from_file_location

HERE = Path(__file__).resolve().parent
SPEC = spec_from_file_location('writer_native_helpers', HERE / 'run-hash-native.py')
native = module_from_spec(SPEC)
SPEC.loader.exec_module(native)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ('classpath-file', 'java-home', 'user-home', 'output-dir'):
        parser.add_argument('--' + flag, type=Path, required=True)
    parser.add_argument('--reference')
    parser.add_argument('--component', choices=('writer', 'event'), default='writer')
    args = parser.parse_args()
    repo = HERE.parents[2]
    out = args.output_dir.resolve()
    out.mkdir(parents=True, exist_ok=False)
    (out / 'games').mkdir()
    (out / 'wrapper').mkdir()
    cp = args.classpath_file.read_text().strip()
    reference_arg = args.reference or ('3339808b793' if args.component == 'writer' else 'bb925f6c332')
    reference = subprocess.check_output(['git', 'rev-parse', reference_arg + '^{commit}'], cwd=repo, text=True).strip()
    component_name = ('forge-gui-desktop/src/main/java/forge/view/SimulationTraceWriter.java'
                      if args.component == 'writer' else 'forge-ai/src/main/java/forge/ai/AiDecisionEvent.java')
    class_name = ('forge/view/SimulationTraceWriter.class' if args.component == 'writer' else 'forge/ai/AiDecisionEvent.class')
    sources = [Path(__file__).resolve(), HERE / 'run-hash-native.py', HERE / 'NativePolicyRngLauncher.java',
               *[repo / n for n in native.REFERENCE_SOURCES], repo / component_name,
               *[HERE.parent / n for n in ('export.py', 'input_context.py', 'coverage_audit.py')]]
    metadata = dict(scope='ORDINARY_NATIVE_WRITER_COMPATIBILITY' if args.component == 'writer' else 'ORDINARY_NATIVE_FREEZE_COMPATIBILITY', reference=reference,
                    revision=subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=repo, text=True).strip(),
                    dirty=bool(subprocess.check_output(['git', 'status', '--porcelain'], cwd=repo)), component=args.component,
                    sources={str(p.relative_to(repo)): native.sha(p) for p in sources}, writers={}, commands={})
    # Bind the same producer classes used for the optional-policy checkpoint. The
    # effective component is compiled explicitly below; exclude its installed class.
    prior = json.loads((repo / 'docs/Development/assessments/COV-008-optional-hash/native-metadata.json').read_text())
    metadata['productionClassSha256'] = {
        n: native.sha(repo / n) for n in prior['productionClassSha256']
        if not n.endswith('/' + Path(class_name).name)}
    metadata['javaVersion'] = subprocess.check_output([str(args.java_home / 'bin/java'), '-version'], stderr=subprocess.STDOUT, text=True)
    for label in ('before', 'after'):
        directory = out / label
        directory.mkdir()
        source = directory / Path(component_name).name
        source.write_bytes(subprocess.check_output(['git', 'show', reference + ':' + component_name], cwd=repo)
                           if label == 'before' else (repo / component_name).read_bytes())
        classes = directory / 'classes'
        classes.mkdir()
        subprocess.run([str(args.java_home / 'bin/javac'), '--release', '17', '-cp', cp, '-d', str(classes), str(source)], check=True)
        metadata['writers'][label] = dict(sourceSha256=native.sha(source),
                                         classSha256=native.sha(classes / class_name),
                                         classes={str(f.relative_to(classes)): native.sha(f) for f in classes.rglob('*.class')})
    subprocess.run([str(args.java_home / 'bin/javac'), '--release', '17', '-cp', cp,
                    '-d', str(out / 'wrapper'), str(HERE / 'NativePolicyRngLauncher.java')], check=True)
    templates = json.loads((repo / 'docs/Development/assessments/COV-008-native-admission/primary-metadata.json').read_text())['commands']
    reader = native.load('ordinary_writer_reader', HERE.parent / 'export.py')
    results = {}
    for case, labels, policy in (('damage', ('before', 'after'), 'PREFIX'),
                                 ('commander-a', ('after', 'before'), 'HASH4'),
                                 ('timeout', ('before', 'after'), 'PREFIX')):
        for label in labels:
            key = case + '-' + label
            command = [v for v in templates[case + '-production-0']['command'] if not v.startswith('-Dforge.admission.')]
            command[2] = str(args.java_home / 'bin/java')
            command[command.index('-cp') + 1] = os.pathsep.join((str(out / label / 'classes'), str(out / 'wrapper'), cp))
            command[command.index('forge.ai.GameAdmissionExperiment')] = 'forge.view.NativePolicyRngLauncher'
            command.insert(command.index('forge.view.NativePolicyRngLauncher'), '-Dforge.trace.rngSidecar=' + str(out / 'games' / (key + '-rng.json')))
            command[command.index('-D') + 1] = str(repo / ('tools/trace-test-decks' if case == 'damage' else 'tools/decision-records/hardening/decks'))
            command[command.index('-mc') + 1] = 'off'
            command[command.index('-c') + 1] = '1' if case == 'timeout' else '90'
            for flag, suffix in (('-log-game', '-full.jsonl'), ('-log-decisions', '-decisions.jsonl')):
                command[command.index(flag) + 1] = str(out / 'games' / (key + suffix))
            command = [('-Duser.home=' + str(args.user_home.resolve())) if v.startswith('-Duser.home=')
                       else '-Dforge.simulation.revision=' + metadata['revision'] if v.startswith('-Dforge.simulation.revision=')
                       else '-Dforge.simulation.dirty=' + str(metadata['dirty']).lower() if v.startswith('-Dforge.simulation.dirty=')
                       else v for v in command]
            if policy == 'HASH4':
                command += ['-input-policy', 'hash4', '-observation-seed', '7']
            metadata['commands'][key] = command
            (out / 'metadata.json').write_text(json.dumps(metadata, indent=2) + '\n')
            print('Running native', args.component, key, flush=True)
            with (out / 'games' / (key + '.log')).open('w') as log:
                subprocess.run(command, cwd=repo / 'forge-gui-desktop', stdout=log, stderr=subprocess.STDOUT, timeout=360, check=True)
            value = native.validate(out, key, command, reader, policy, False)
            records = [json.loads(s) for s in (out / 'games' / (key + '-full.jsonl')).read_text().splitlines()]
            body = [native.semantic(r) for r in records if r['type'] not in ('RUN_STARTED', 'RUN_FINISHED')]
            # Preserve the complete event interleaving, represented inputs and IDs.
            value['sequenceWithInputsSha256'] = native.digest(body)
            value['eventIndicesSha256'] = native.digest([r['eventIndex'] for r in records if 'eventIndex' in r])
            native.require(value['status'] == ('TIMEOUT' if case == 'timeout' else 'NORMAL'), 'unexpected run status: ' + key)
            results[key] = value
            (out / 'results.json').write_text(json.dumps(results, indent=2) + '\n')
        if case != 'timeout':
            before, after = (results[case + '-' + label] for label in ('before', 'after'))
            for field in ('sequenceWithInputsSha256', 'eventIndicesSha256'):
                native.require(before[field] == after[field], 'component changed native output: ' + case + ' ' + field)
            for field in ('rngCalls', 'rngStateSha256'):
                native.require(before['rng'][field] == after['rng'][field], 'component changed engine RNG: ' + case)
    for group in ('sources', 'productionClassSha256'):
        native.require(all(native.sha(repo / n) == h for n, h in metadata[group].items()), 'native source/class changed')
    for label, receipt in metadata['writers'].items():
        native.require(native.sha(out / label / Path(component_name).name) == receipt['sourceSha256']
                       and native.sha(out / label / 'classes' / class_name) == receipt['classSha256']
                       and all(native.sha(out / label / 'classes' / n) == h for n, h in receipt['classes'].items()), 'effective writer changed')
    print('Validated six native', args.component, 'runs; two normal full-sequence/RNG pairs, two censored timeouts', flush=True)


if __name__ == '__main__':
    main()
