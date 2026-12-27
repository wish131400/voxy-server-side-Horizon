package dev.xantha.vss.client.prediction;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.stateproviders.*;
import net.minecraft.world.level.levelgen.placement.*;
import net.minecraft.world.level.material.Fluids;

/** Vanilla feature constructors and placement for the offline water oracle. */
final class PredictionWaterFixtures {
    static RandomState randomState(NoiseGeneratorSettings settings) {
        var noises = PredictionNetherDecorationTest.lookup.lookupOrThrow(net.minecraft.core.registries.Registries.NOISE);
        return RandomState.create(noises, 42, settings);
    }

    static Holder<PlacedFeature> disk(Block block, int smallest, int widest, int halfHeight, int count, boolean onBed, Block... targets) {
        var disk = new DiskFeature(BlockStateProvider.holderOf(block), BlockPredicate.matchesBlocks(targets),
                UniformInt.of(smallest, widest), halfHeight);
        PlacementModifier height = onBed ? HeightmapPlacement.onHeightmap(Heightmap.Types.OCEAN_FLOOR_WG)
                : HeightRangePlacement.uniform(VerticalAnchor.absolute(PredictionBedPatchesTest.BED), VerticalAnchor.absolute(PredictionBedPatchesTest.BED));
        return Holder.direct(new PlacedFeature(Holder.direct(disk), List.of(CountPlacement.of(count),
                InSquarePlacement.spread(), height, BlockPredicateFilter.forPredicate(BlockPredicate.matchesFluids(Fluids.WATER)), BiomeFilter.biome())));
    }

    static Holder<PlacedFeature> ice(int attempts) {
        var block = new SimpleBlockFeature(BlockStateProvider.of(Blocks.ICE));
        var scattered = new PlacedFeature(Holder.direct(block), List.of(CountPlacement.of(attempts),
                OffsetPlacement.of(UniformInt.of(0, 16), UniformInt.of(-1, -1)),
                BlockPredicateFilter.forPredicate(BlockPredicate.matchesBlocks(Blocks.WATER))));
        return Holder.direct(new PlacedFeature(Holder.direct(new RandomSelectorFeature(List.of(), Holder.direct(scattered))), List.of(CountPlacement.of(attempts),
                InSquarePlacement.spread(), HeightmapPlacement.onHeightmap(Heightmap.Types.WORLD_SURFACE_WG), BiomeFilter.biome())));
    }

    static Holder<PlacedFeature> broken(int[] asked) {
        var broken = new BlockStateProvider() {
            @Override public com.mojang.serialization.MapCodec<? extends BlockStateProvider> codec() { throw new UnsupportedOperationException(); }
            @Override public BlockState getState(net.minecraft.world.level.LevelAccessor level, RandomSource random, BlockPos pos) { asked[0]++; throw new NoSuchMethodError("other mod"); }
        };
        Holder<PlacedFeature> feature = Holder.direct(new PlacedFeature(Holder.direct(new SimpleBlockFeature(broken)), List.of()));
        return feature;
    }

    static void place(PlacedFeature feature, WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos pos) {
        new FeaturePlacer(level, generator).placeWithBiomeCheck(feature, random, pos);
    }
}
