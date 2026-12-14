package dev.xantha.vss.client.prediction;

import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/** Immutable native preview pages shared across neighboring decoration jobs.
 * Writes and exact terrain are resolved separately by each decoration level. */
final class PredictionDecorationPages {
    private record Page(int x, int z, long generation, int[][] rows) { }
    // 32,768 columns, about 2 MiB per active native decoration sampler.
    private final AtomicReferenceArray<Page> pages = new AtomicReferenceArray<>(2048);

    // Fabric uses single-point native biome calls on local misses. Adjacent source
    // chunks overlap in quart space, including their vertical cave samples.
    private record Quart(int x, int y, int z, Holder<Biome> biome) { }
    private final AtomicReferenceArray<Quart> biomes = new AtomicReferenceArray<>(16384);

    @FunctionalInterface interface BiomeLoader { Holder<Biome> load(int x, int y, int z); }

    Holder<Biome> biome(int x, int y, int z, BiomeLoader loader) {
        int slot = (x & 15) | ((z & 15) << 4) | ((y & 63) << 8);
        Quart q = biomes.get(slot);
        if (q != null && q.x == x && q.y == y && q.z == z) return q.biome;
        Holder<Biome> value = loader.load(x, y, z);
        if (value != null) biomes.set(slot, new Quart(x, y, z, value));
        return value;
    }

    @FunctionalInterface interface Loader { int[][] load(int x, int z); }

    int[][] get(int x, int z, long generation, Loader loader) {
        int slot = ((x >> 2) & 63) | (((z >> 2) & 31) << 6);
        Page page = pages.get(slot);
        if (page != null && page.x == x && page.z == z && page.generation == generation) return page.rows;
        int[][] rows = loader.load(x, z);
        pages.set(slot, new Page(x, z, generation, rows));
        return rows;
    }
}
