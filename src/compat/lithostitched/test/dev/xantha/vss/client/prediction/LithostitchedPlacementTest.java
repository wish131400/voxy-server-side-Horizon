package dev.xantha.vss.client.prediction;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.xantha.vss.client.prediction.feature.FeatureStampLevel;
import dev.xantha.vss.client.prediction.feature.PredictionLevelNoise;
import dev.xantha.vss.compat.transform.LithostitchedNoiseTransformer;
import dev.xantha.vss.testutil.TerrainPredictionFixtures;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class LithostitchedPlacementTest {
    @BeforeAll static void initialize() { TerrainPredictionFixtures.bootstrap(); }

    record Entry(Holder<PlacedFeature> value, int weight) {}
    record Weights(List<Entry> unwrap) {}

    @Test void expandsAllPositiveBranchesAndIgnoresUnsupportedConfigurations() throws Exception {
        var a = mock(PlacedFeature.class);
        var b = mock(PlacedFeature.class);
        var weighted = new Weights(List.of(new Entry(Holder.direct(a), 1), new Entry(Holder.direct(b), 3),
                new Entry(Holder.direct(a), 0)));
        var result = LithostitchedWeightedSelector.normalized(weighted);
        assertEquals(List.of(new LithostitchedWeightedSelector.Branch(a, .25),
                new LithostitchedWeightedSelector.Branch(b, .75)), result);
        assertNull(LithostitchedWeightedSelector.normalized(new Weights(List.of())));
        assertNull(LithostitchedWeightedSelector.branches(new Object()));
    }

    @Test void readsOnlyThePredictionContextsState() {
        var state = mock(RandomState.class);
        var level = new FeatureStampLevel(1L, TerrainPredictionFixtures.access(), Blocks.DIRT.defaultBlockState()) {
            @Override public RandomState predictionRandomState() { return state; }
        };
        assertSame(state, PredictionLevelNoise.placementState(level));
        var live = mock(WorldGenLevel.class, RETURNS_DEEP_STUBS);
        when(live.getLevel().getChunkSource().randomState()).thenReturn(state);
        assertNull(PredictionLevelNoise.randomState(live));
        assertSame(state, PredictionLevelNoise.placementState(live));
    }

    @Test void onlyACompleteNoiseLookupCanBeReplaced() {
        var node = new ClassNode();
        node.name = "dev/worldgen/lithostitched/worldgen/placementmodifier/NoiseSlopePlacement";
        var count = new MethodNode();
        count.name = "count";
        node.methods.add(count);
        count.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, "net/minecraft/class_5281",
                "method_8410", "()Lnet/minecraft/class_3218;", true));
        count.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/class_3218",
                "method_14178", "()Lnet/minecraft/class_3215;", false));
        assertEquals(0, LithostitchedNoiseTransformer.instrument(node));
        count.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/class_3215",
                "method_41248", "()Lnet/minecraft/class_7138;", false));
        assertEquals(1, LithostitchedNoiseTransformer.instrument(node));
        assertEquals(1, count.instructions.size());
        var call = (MethodInsnNode) count.instructions.getFirst();
        assertEquals("(Lnet/minecraft/class_5281;)Lnet/minecraft/class_7138;", call.desc);
        assertEquals("placementState", call.name);
        assertEquals(0, LithostitchedNoiseTransformer.instrument(node));
    }
}
