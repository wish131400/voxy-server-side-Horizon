package dev.xantha.vss.client.prediction;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.xantha.vss.common.worldgen.WorldgenFeatureSteps;
import dev.xantha.vss.common.worldgen.WorldgenJson;
import dev.xantha.vss.testutil.TerrainPredictionFixtures;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class WorldgenFeatureStepsTest {
    @BeforeAll static void bootstrap() { TerrainPredictionFixtures.bootstrap(); }

    /** A wrapped source must send its numbering even when its visible biome is vanilla. */
    private static JsonObject snapshot() {
        var access = TerrainPredictionFixtures.access();
        var plains = access.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
        var server = new NoiseBasedChunkGenerator(new FixedBiomeSource(plains) { }, TerrainPredictionFixtures.noise().generatorSettings());
        var root = new JsonObject();
        WorldgenFeatureSteps.write(root, server, access);
        assertTrue(root.has(WorldgenFeatureSteps.FIELD));
        return root;
    }

    @Test void unknownSlotsPreserveTheServersSubsequentIndices() {
        var root = snapshot();
        var access = TerrainPredictionFixtures.access();
        var client = TerrainPredictionFixtures.noise();
        var own = WorldgenFeatureSteps.of(client);
        var sent = root.getAsJsonArray(WorldgenFeatureSteps.FIELD);
        int index = 0;
        while (sent.get(index).getAsJsonArray().size() == 0) index++;
        var shifted = new JsonArray();
        shifted.add("test:unavailable");
        shifted.addAll(sent.get(index).getAsJsonArray());
        sent.set(index, shifted);
        var identity = WorldgenJson.sha256(sent);
        assertEquals(identity, WorldgenFeatureSteps.identity(root, client.getBiomeSource(), access));
        assertEquals(identity, WorldgenFeatureSteps.restore(root, client, access));
        var restored = WorldgenFeatureSteps.of(client).get(index);
        for (int n = 0; n < own.get(index).features().size(); n++) {
            var expected = own.get(index).features().get(n);
            assertSame(expected, restored.features().get(n + 1));
            assertEquals(n + 1, restored.indexMapping().applyAsInt(expected));
        }
    }

    @Test void incompleteOrMissingNumberingPreservesTheClientsOwnSort() {
        var client = TerrainPredictionFixtures.noise();
        var access = TerrainPredictionFixtures.access();
        var own = WorldgenFeatureSteps.of(client);
        var broken = snapshot();
        broken.add(WorldgenFeatureSteps.FIELD, new JsonArray());
        for (var root : java.util.List.of(broken, new JsonObject())) {
            assertNull(WorldgenFeatureSteps.identity(root, client.getBiomeSource(), access));
            assertNull(WorldgenFeatureSteps.restore(root, client, access));
            assertSame(own, WorldgenFeatureSteps.of(client));
        }
    }
}
