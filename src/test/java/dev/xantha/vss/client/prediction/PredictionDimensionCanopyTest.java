package dev.xantha.vss.client.prediction;

import static org.junit.jupiter.api.Assertions.*;
import dev.xantha.vss.testutil.NoiseFixtures;
import dev.xantha.vss.testutil.TerrainPredictionFixtures;
import dev.xantha.vss.testutil.VanillaBlockTagFixtures;
import dev.xantha.vss.networking.payloads.WorldgenProfileS2CPayload.DimensionProfile;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CancellationException;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.*;
import org.junit.jupiter.api.*;

class PredictionDimensionCanopyTest {
    @BeforeAll static void setup() {
        TerrainPredictionFixtures.bootstrap();
        VanillaBlockTagFixtures.bootstrap();
    }

    private static ClientTerrainSampler sampler(ResourceKey<Biome> biome, boolean end) {
        var lookup = TerrainPredictionFixtures.sourceLookup();
        var settings = lookup.lookupOrThrow(Registries.NOISE_SETTINGS)
                .getOrThrow(end ? NoiseGeneratorSettings.END : NoiseGeneratorSettings.NETHER);
        var generator = new NoiseBasedChunkGenerator(new FixedBiomeSource(
                lookup.lookupOrThrow(Registries.BIOME).getOrThrow(biome)), settings);
        var random = NoiseFixtures.create(lookup, settings.value(), 42);
        var profile = new DimensionProfile((end ? Level.END : Level.NETHER).identifier(), 42, 0, 256,
                "noise", end ? "minecraft:end" : "minecraft:nether", 1);
        return new ClientTerrainSampler(42, profile, generator, random, LevelHeightAccessor.create(0,256),
                end ? 0 : 32, null, TerrainPredictionFixtures.access());
    }

    private static PredictionVoxySource.Run layer(int y,int top,Block block) {
        return new PredictionVoxySource.Run(y,top,block.defaultBlockState());
    }
    private static PredictionVoxySource.Tile tile(boolean end,int step,String biome,PredictionVoxySource.Run... layers) {
        int axis=64/step;
        var columns=new PredictionVoxySource.Column[axis*axis];
        Arrays.fill(columns,new PredictionVoxySource.Column(List.of(layers),biome));
        var key=new PredictionTileManager.PredictionTileKey(end ? Level.END : Level.NETHER,-2,-3,0);
        return new PredictionVoxySource.Tile(key,-128,-192,64,axis,step,columns,List.of(),1024,false,0);
    }
    private static List<PredictionVoxySource.Box> display(PredictionFarDecorations service,PredictionVoxySource.Tile tile) {
        var result=service.templatesOnly(tile,null,true,k->false,()->true);
        assertTrue(PredictionVoxelCache.validTemplates(result));
        return result.features();
    }

    @Test void chorusRequiresRealEndStoneAndNeverBorrowsTheTileEdge() {
        var context=sampler(Biomes.END_HIGHLANDS,true);
        var service=new PredictionFarDecorations(context);
        String highlands=Biomes.END_HIGHLANDS.identifier().toString();
        for(int step:new int[]{1,4,16}) {
            var endStone=layer(20,64,Blocks.END_STONE);
            var base=tile(true,step,highlands,endStone);
            var boxes=display(service,base);
            assertTrue(boxes.stream().anyMatch(b->b.minY()==64 && b.state().is(Blocks.CHORUS_PLANT)));
            assertTrue(boxes.stream().anyMatch(b->b.state().is(Blocks.CHORUS_FLOWER)));
            assertTrue(boxes.stream().allMatch(b->b.minY()>=64 && PredictionVegetation.vegetation(b.state())));
            assertEquals(boxes,display(service,base));
            assertTrue(display(service,tile(true,step,highlands)).isEmpty());
            assertTrue(display(service,tile(true,step,highlands,layer(20,64,Blocks.GRASS_BLOCK))).isEmpty());
            assertTrue(display(service,tile(true,step,highlands,endStone,layer(64,65,Blocks.WATER))).isEmpty());
            assertTrue(display(service,tile(true,step,"minecraft:end_barrens",endStone)).isEmpty());
            assertTrue(service.preview(base,null,true,k->true,()->true).features().isEmpty());
        }
        var model=new PredictionFarDecoration(context,true,8,()->true);
        assertTrue(model.templateAttempts>0);
        assertEquals(0,model.templateFailures);
    }

    @Test void registeredFungiUseBothCavernsAndNeverTheRoofOrLava() {
        for(var biome:List.of(Biomes.WARPED_FOREST,Biomes.CRIMSON_FOREST)) {
            var context=sampler(biome,false);
            assertTrue(PredictionFarDecorations.supported(context));
            var service=new PredictionFarDecorations(context);
            boolean red=biome==Biomes.CRIMSON_FOREST;
            var soil=red ? Blocks.CRIMSON_NYLIUM : Blocks.WARPED_NYLIUM;
            var stem=red ? Blocks.CRIMSON_STEM : Blocks.WARPED_STEM;
            String name=biome.identifier().toString();
            for(int step:new int[]{1,2,4,8,16}) {
                var roof=layer(106,124,Blocks.NETHERRACK);
                var floor=layer(30,31,soil);
                var base=tile(false,step,name,floor,layer(56,75,Blocks.NETHERRACK),layer(75,76,soil),
                        roof,layer(124,128,Blocks.BEDROCK));
                var boxes=display(service,base);
                for(int y:new int[]{31,76})
                    assertTrue(boxes.stream().anyMatch(b->b.minY()==y && b.state().is(stem)));
                assertTrue(boxes.stream().allMatch(b->b.minY()>=31 && b.maxY()<=56 || b.minY()>=76 && b.maxY()<=106));
                if(step==1) {
                    assertTrue(boxes.stream().anyMatch(b->b.state().is(red ? Blocks.CRIMSON_ROOTS : Blocks.WARPED_ROOTS)));
                    assertTrue(boxes.stream().anyMatch(b->b.state().is(red ? Blocks.WEEPING_VINES : Blocks.TWISTING_VINES)));
                }
                assertEquals(boxes,display(service,base));
                assertTrue(display(service,tile(false,step,name,floor,layer(31,55,Blocks.LAVA),roof)).isEmpty());
                assertTrue(display(service,tile(false,step,name,layer(0,32,Blocks.NETHERRACK),roof)).isEmpty());
                assertTrue(display(service,tile(false,step,name,layer(30,31,red ? Blocks.WARPED_NYLIUM : Blocks.CRIMSON_NYLIUM),roof)).isEmpty());
                assertTrue(display(service,tile(false,step,"minecraft:nether_wastes",floor,roof)).isEmpty());
                assertTrue(display(service,tile(false,step,name,floor)).isEmpty());
                assertTrue(service.preview(base,null,true,k->true,()->true).features().isEmpty());
                assertTrue(service.preview(base,null,false,k->false,()->true).features().isEmpty());
                assertThrows(CancellationException.class,()->service.preview(base,null,true,k->false,()->false));
            }
        }
    }
}

