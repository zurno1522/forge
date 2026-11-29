package forge.ai;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import jdk.internal.org.objectweb.asm.*;
import jdk.internal.org.objectweb.asm.commons.AdviceAdapter;
import jdk.internal.org.objectweb.asm.commons.Method;

/** Separate development memory agent: never installed in production or CPU studies. */
public final class BoundaryMemoryAgent {
    public static Instrumentation instrumentation;
    public static int transformed;
    public static void premain(String ignored, Instrumentation value) {
        instrumentation = value;
        if (!Boolean.getBoolean("forge.memory.enabled")) { return; }
        value.addTransformer(new ClassFileTransformer() {
            @Override public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
                if (!java.util.List.of("forge/ai/AiInputContext", "forge/ai/AiDecisionEvent", "forge/game/Game", "forge/view/SimulationTraceWriter").contains(name)) { return null; }
                var reader = new ClassReader(bytes); var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
                reader.accept(new ClassVisitor(Opcodes.ASM8, writer) {
                    @Override public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] exceptions) {
                        var visitor = super.visitMethod(access, method, desc, signature, exceptions);
                        int kind = name.equals("forge/ai/AiInputContext") && method.equals("capture") ? 0
                                : name.equals("forge/ai/AiDecisionEvent") && method.equals("freezeMap") ? 1
                                : name.equals("forge/game/Game") && method.equals("fireEvent") ? 2
                                : name.equals("forge/view/SimulationTraceWriter") && java.util.List.of("write", "flush", "close").contains(method) ? 3 : -1;
                        if (kind < 0) { return visitor; }
                        return new AdviceAdapter(Opcodes.ASM8, visitor, access, method, desc) {
                            final Type hook = Type.getType(BoundaryMemorySamples.class); final Label start = new Label();
                            @Override protected void onMethodEnter() {
                                push(kind);
                                if (kind == 1 || kind == 2) { loadArg(0); } else if (kind == 3) { loadThis(); } else { visitInsn(ACONST_NULL); }
                                if (kind == 3 && method.equals("write")) { loadArg(0); } else { visitInsn(ACONST_NULL); }
                                push(method); invokeStatic(hook, new Method("enter", "(ILjava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)V")); mark(start);
                            }
                            @Override protected void onMethodExit(int opcode) {
                                if (opcode == ATHROW) { return; }
                                if (kind == 1) { dup(); } else { visitInsn(ACONST_NULL); }
                                push(kind); push(false); invokeStatic(hook, new Method("exit", "(Ljava/lang/Object;IZ)V"));
                            }
                            @Override public void visitMaxs(int stack, int locals) {
                                Label end = new Label(), handler = new Label(); mark(end); visitTryCatchBlock(start, end, handler, "java/lang/Throwable"); mark(handler);
                                visitFrame(F_NEW, 0, new Object[0], 1, new Object[]{"java/lang/Throwable"});
                                visitInsn(ACONST_NULL); push(kind); push(true); invokeStatic(hook, new Method("exit", "(Ljava/lang/Object;IZ)V")); throwException();
                                super.visitMaxs(stack, locals);
                            }
                        };
                    }
                }, ClassReader.EXPAND_FRAMES);
                transformed++; return writer.toByteArray();
            }
        });
    }
}
