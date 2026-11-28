"""Checked isolated V29 source edits; never writes production source or target/classes."""
from pathlib import Path


def replace_once(text, old, new):
    if text.count(old) != 1:
        raise ValueError('V29 candidate hook changed: ' + old[:80])
    return text.replace(old, new)


def generate(repo, destination):
    ai=Path(repo)/'forge-ai/src/main/java/forge/ai'
    context=(ai/'AiInputContext.java').read_text()
    if 'PERMITTED_CHOICE_VIEW_V29' not in context: raise ValueError('Candidate requires V29')
    context=replace_once(context,'private final AiInputAdmission admission = new AiInputAdmission();','private final AiInputAdmission admission;')
    context=replace_once(context,'State(final Player chooser) {','State(final Player chooser, final AiInputCaptureConfig config) {\n            admission = new AiInputAdmission(config, chooser.getId());')
    context=replace_once(context,'        if (!state.acquireWork()) { return unavailable(chooser, timing, stateBasis, "BUDGET_EXHAUSTED", admission); }',
        '        if ("SAMPLED_OUT".equals(admission.get("status"))) {\n            return unavailable(chooser, timing, stateBasis, "ADMISSION_SAMPLED", admission);\n        }\n        if (!state.acquireWork()) { return unavailable(chooser, timing, stateBasis, "BUDGET_EXHAUSTED", admission); }')
    controller=(ai/'PlayerControllerAi.java').read_text()
    controller=replace_once(controller,'    private AiInputContext.State inputContextState;',
        '    private AiInputContext.State inputContextState;\n    private AiInputCaptureConfig inputCaptureConfig = AiInputCaptureConfig.prefix();\n    private boolean inputCaptureConfigured;')
    controller=replace_once(controller,'    public synchronized void configureInputCapture() {',
        '    public synchronized void configureInputCapture() { configureInputCapture(AiInputCaptureConfig.prefix()); }\n\n    public synchronized void configureInputCapture(final AiInputCaptureConfig config) {\n        java.util.Objects.requireNonNull(config);')
    controller=replace_once(controller,'            throw new IllegalStateException("Input capture must be configured on the original controller before recording or disclosure intake");\n        }',
        '            throw new IllegalStateException("Input capture must be configured on the original controller before recording or disclosure intake");\n        }\n        if (inputCaptureConfigured && !inputCaptureConfig.equals(config)) { throw new IllegalStateException("Conflicting input capture policy"); }\n        inputCaptureConfig = config; inputCaptureConfigured = true;')
    controller=replace_once(controller,'new AiInputContext.State(player)','new AiInputContext.State(player, inputCaptureConfig)')
    destination=Path(destination);destination.mkdir(parents=True,exist_ok=False)
    paths=[]
    for name,source in (('AiInputContext.java',context),('PlayerControllerAi.java',controller)):
        path=destination/name;path.write_text(source);paths.append(path)
    return paths
