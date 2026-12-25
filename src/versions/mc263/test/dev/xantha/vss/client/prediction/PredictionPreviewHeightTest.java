package dev.xantha.vss.client.prediction;

import static org.junit.jupiter.api.Assertions.*;
import dev.xantha.vss.networking.payloads.WorldgenProfileS2CPayload.DimensionProfile;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Reproduces a terrain roof skipped by the former 16-block preview march. */
class PredictionPreviewHeightTest {
    @BeforeAll static void bootstrap() { dev.xantha.vss.testutil.TerrainPredictionFixtures.bootstrap(); }

    private static ClientTerrainSampler sampler(DensityFunction density, DensityFunction initial) {
        var base = ModernDensityFixtures.settings(NoiseGeneratorSettings.OVERWORLD);
        var zero = DensityFunctions.zero();
        var settings = new NoiseGeneratorSettings(NoiseSettings.create(-64,384),
                base.defaultBlock(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                new NoiseRouter(zero,zero,zero,zero,zero,zero,initial,density), base.materialRule(),
                java.util.List.of(), -64, true, java.util.Optional.empty(), false, NoiseGeneratorSettings.DebugFunctions.EMPTY);
        var profile = new DimensionProfile(Identifier.withDefaultNamespace("overworld"),
                5052304137288917019L,-64,384,"noise","minecraft:overworld",0L);
        var plains = ModernDensityFixtures.lookup().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        var generator = new NoiseBasedChunkGenerator(new net.minecraft.world.level.biome.FixedBiomeSource(plains),
                net.minecraft.core.Holder.direct(settings));
        return new ClientTerrainSampler(profile.seed(),profile,generator,ModernDensityFixtures.random(settings,profile.seed()),
                net.minecraft.world.level.LevelHeightAccessor.create(-64,384),-64);
    }

    @Test void previewKeepsUpperTerrainInsteadOfTheLowerCaveFloor() {
        var y = DensityFunctions.yClampedGradient(-64,320,-64,320);
        var density = DensityFunctions.rangeChoice(y,216,219,DensityFunctions.constant(1),
                DensityFunctions.rangeChoice(y,-64,156,DensityFunctions.constant(1),DensityFunctions.constant(-1)));
        try (var sampler = sampler(density,DensityFunctions.yClampedGradient(-1,1,216,218))) {
            for (int[] pos : new int[][]{{703,1727},{704,1728},{-1,-1}}) {
                assertEquals(219,sampler.surfaceY(pos[0],pos[1]));
                assertEquals(219,sampler.previewSurfaceY(pos[0],pos[1]));
                var preview = sampler.samplePreview(pos[0],pos[1]);
                assertEquals(219,preview.surfaceY());
                assertTrue(preview.approximate(),"cheap preview materials still require their later surface stage");
                assertNull(preview.volume(),"height correctness does not require building underground columns");
            }
        }
    }

    @Test void previewHeightHitsRefreshRecencyWithoutRecomputingDensity() {
        try (var source = sampler(DensityFunctions.constant(-1), DensityFunctions.zero())) {
            var terrain = new ClientTerrainSampler(source, null) {
                int probes;
                @Override int densitySurfaceY(int x, int z) {
                    probes++;
                    return x == 0 ? 0 : -64;
                }
            };
            for (int i = 0; i < 4096; i++) terrain.previewSurfaceY(-i, i);
            assertEquals(4096, terrain.probes);
            assertEquals(0, terrain.previewSurfaceY(0, 0)); // Refresh the oldest key, including zero height.
            assertEquals(-64, terrain.previewSurfaceY(-4096, 4096));
            assertEquals(0, terrain.previewSurfaceY(0, 0));
            assertEquals(-64, terrain.previewSurfaceY(-2, 2));
            assertEquals(4097, terrain.probes);
            assertEquals(-64, terrain.previewSurfaceY(-1, 1)); // Only the least recently used key was evicted.
            assertEquals(4098, terrain.probes);
        }
    }

    @Test void previewRetainsOneBlockHeightPrecision() {
        try (var sampler = sampler(DensityFunctions.yClampedGradient(201,217,1,-1),
                DensityFunctions.yClampedGradient(201,217,1,-1))) {
            assertEquals(209,sampler.surfaceY(0,0));
            assertEquals(209,sampler.previewSurfaceY(0,0));
            assertEquals(209,sampler.previewSurfaceY(0,0),"cached heights retain the same boundary");
        }
    }
}
