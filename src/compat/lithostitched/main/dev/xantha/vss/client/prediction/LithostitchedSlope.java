package dev.xantha.vss.client.prediction;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;

/** Each build owns the level and per-chunk counts. Only leading slopes sample a known origin. */
final class LithostitchedSlope {
    private final PredictionTemplateStampLevel level;
    private final PlacementContext placement;
    private final IdentityHashMap<PlacementModifier, Counts> byModifier = new IdentityHashMap<>();
    private final int minY;

    LithostitchedSlope(ClientTerrainSampler context) {
        level = new PredictionTemplateStampLevel(context.profile().seed(), context, Blocks.GRASS_BLOCK.defaultBlockState(), false);
        placement = new PlacementContext(level, context.generatorContext(), Optional.empty());
        minY = context.profile().minY();
    }

    static PlacementModifier leading(PlacedFeature feature) {
        var modifiers = feature.placement();
        if (modifiers.isEmpty()) return null;
        var first = modifiers.get(0);
        return switch (first.getClass().getName()) {
            case "dev.worldgen.lithostitched.worldgen.placementmodifier.NoiseSlopePlacement",
                 "dev.worldgen.lithostitched.impl.worldgen.placementmodifier.NoiseSlopePlacement" -> first;
            default -> null;
        };
    }

    int count(PlacementModifier modifier, int x, int z) {
        return byModifier.computeIfAbsent(modifier, Counts::new).at(x & ~15, z & ~15);
    }

    private final class Counts {
        private final PredictionPlacementExecutor.Plan plan;
        private final Long2IntOpenHashMap byChunk = new Long2IntOpenHashMap();

        Counts(PlacementModifier modifier) {
            // Use the original modifier implementation, including callback-based placement.
            plan = PredictionPlacementExecutor.compile(List.of(modifier), type -> false);
        }

        int at(int x, int z) {
            long key = BlockPos.asLong(x, 0, z);
            int count = byChunk.getOrDefault(key, -1);
            if (count >= 0) return count;
            int[] total = {0};
            plan.visit(placement, level.getRandom(), new BlockPos(x, minY, z), ignored -> total[0]++);
            byChunk.put(key, total[0]);
            return total[0];
        }
    }
}
