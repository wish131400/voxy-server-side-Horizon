package dev.xantha.vss.client.prediction;

import static org.junit.jupiter.api.Assertions.*;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

class PredictionIrisHookTest {
    @Test void commonObserverCoversNormalAndShaderPipelines() throws Exception {
        var render = new ClassNode();
        try (var jar = new JarFile(System.getProperty("vss.voxyJar"))) {
            new ClassReader(jar.getInputStream(jar.getJarEntry("me/cortex/voxy/client/core/VoxyRenderSystem.class"))).accept(render, 0);
        }
        var mixin = new ClassNode();
        new ClassReader(getClass().getResourceAsStream("/dev/xantha/vss/mixin/voxy/StrictVoxyVisibilityMixin.class")).accept(mixin, 0);
        var opaque = render.methods.stream().filter(m -> m.name.equals("renderOpaque")).toList();
        assertFalse(opaque.isEmpty());
        for (var entry : opaque) {
            String handler = switch (entry.desc) {
                case "(Lme/cortex/voxy/client/core/rendering/Viewport;)V" -> "vss$strictFrameLegacy";
                case "(Lme/cortex/voxy/client/core/rendering/Viewport;II)V" -> "vss$strictFrameTextures";
                default -> throw new AssertionError("Unsupported renderOpaque: " + entry.desc);
            };
            assertCalls(mixin, handler, "vss$strictFrameCommon");
        }
        assertCalls(mixin, "vss$strictFrameCommon", "observeUnifiedView");
    }

    private static void assertCalls(ClassNode owner, String caller, String target) {
        var method = owner.methods.stream().filter(m -> m.name.equals(caller)).findFirst().orElseThrow();
        assertTrue(java.util.stream.StreamSupport.stream(method.instructions.spliterator(), false)
                .anyMatch(i -> i instanceof MethodInsnNode call && call.name.equals(target)), caller + " -> " + target);
    }
}
