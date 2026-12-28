package dev.xantha.vss.client.prediction;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.*;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.condition.NotCondition;

/** Evaluates the synced Minecraft surface rules against predicted column geometry. */
final class ClientSurfaceResolver {
    static void installDensityWarnings() {
        // The logging backend is optional and may be replaced by a launcher.
        try { PredictionDensityWarnings.install(DensityFunctions.class); }
        catch (LinkageError | RuntimeException unavailable) { /* Keep vanilla logging. */ }
    }

    private final NoiseBasedChunkGenerator generator;
    private final RandomState randomState;
    private final LevelHeightAccessor heights;
    private final Registry<Biome> biomes;
    private final PredictionBiomeCache biomeCache;
    private final PredictionBiomeCache previewBiomeCache;
    private static final int WORKERS_PER_THREAD = 8;
    private final ThreadLocal<java.util.LinkedHashMap<Long, Worker>> workers =
            ThreadLocal.withInitial(() -> new java.util.LinkedHashMap<>(WORKERS_PER_THREAD, 0.75f, true));
    private final ThreadLocal<java.util.LinkedHashMap<Long, Worker>> previewWorkers =
            ThreadLocal.withInitial(() -> new java.util.LinkedHashMap<>(WORKERS_PER_THREAD, 0.75f, true));
    private final ThreadLocal<java.util.LinkedHashMap<Long, Worker>> stagedWorkers =
            ThreadLocal.withInitial(() -> new java.util.LinkedHashMap<>(WORKERS_PER_THREAD, 0.75f, true));
    private volatile BiomeManager stagedZoom;

    void bindStagedZoom(long seed) {
        if (stagedZoom == null) stagedZoom = new BiomeManager(biomeCache::get, BiomeManager.obfuscateSeed(seed));
    }

    private final ThreadLocal<Boolean> requestActive = new ThreadLocal<>();

    ClientTerrainSampler.SamplingScope request() {
        if (Boolean.TRUE.equals(requestActive.get())) return () -> {};
        requestActive.set(true);
        return () -> {
            // Rules may hold an upstream pooled tile. Retain them only for the
            // current prediction task, never in an idle worker across worlds.
            workers.remove();
            previewWorkers.remove();
            stagedWorkers.remove();
            requestActive.remove();
        };
    }

    // The registry key alone does not prove that a pack kept vanilla rule
    // implementations. Custom compilers can retain the first density volume.
    private volatile Boolean reusablePreview;

    boolean reusablePreview() {
        Boolean known = reusablePreview;
        if (known != null) return known;
        return checkPreviewRules();
    }

    private synchronized boolean checkPreviewRules() {
        if (reusablePreview != null) return reusablePreview;
        try {
            var rule = generator.generatorSettings().value().materialRule();
            reusablePreview = rule.is(net.minecraft.data.worldgen.material.OverworldMaterialRules.OVERWORLD)
                    && rule.value() instanceof SequenceRule
                    && reusableRule(rule.value(), 0, new java.util.IdentityHashMap<>());
        } catch (RuntimeException | LinkageError unsupported) {
            reusablePreview = false;
        }
        return reusablePreview;
    }

    private static boolean reusableRule(Object value, int depth, java.util.IdentityHashMap<Object, Boolean> seen) {
        if (depth > 64 || seen.size() > 4096) return false;
        var prior = seen.putIfAbsent(value, false);
        if (prior != null) return prior;
        boolean safe = switch (value) {
            case MaterialRule.HolderHolder ref -> reusableRule(ref.holder().value(), depth+1, seen);
            case MaterialCondition.HolderHolder ref -> reusableRule(ref.holder().value(), depth+1, seen);
            case SequenceRule seq -> seq.sequence().stream().allMatch(r -> reusableRule(r, depth+1, seen));
            case ConditionRule test -> reusableRule(test.ifTrue(), depth+1, seen)
                    && reusableRule(test.thenRun(), depth+1, seen);
            case NotCondition not -> reusableRule(not.target(), depth+1, seen);
            case MaterialRule leaf -> leaf.getClass().getPackage() == MaterialRule.class.getPackage();
            case MaterialCondition leaf -> leaf.getClass().getPackage() == MaterialCondition.class.getPackage();
            default -> false;
        };
        seen.put(value, safe);
        return safe;
    }

    private Worker worker(int x, int z, ClientTerrainSampler.TerrainFunction terrain, boolean preview)
            throws ReflectiveOperationException {
        if (preview && terrain instanceof PredictionPreviewBatch batch && ((x | z) & 15) == 0) {
            if (batch.worker == null)
                batch.worker = new Worker(true, false, x, z, terrain);
            batch.worker.x = x;
            batch.worker.z = z;
            return batch.worker;
        }
        return worker(x, z, terrain, preview, false);
    }

    private Worker worker(int x, int z, ClientTerrainSampler.TerrainFunction terrain, boolean preview, boolean staged)
            throws ReflectiveOperationException {
        var cache = (staged ? stagedWorkers : preview ? previewWorkers : workers).get();
        long key = ((long) (x >> 4) & 0xffffffffL) | ((long) (z >> 4) << 32);
        Worker worker = cache.get(key);
        if (worker == null || worker.columns >= 4096) {
            worker = new Worker(preview, staged, x, z, terrain);
            cache.put(key, worker);
            if (cache.size() > WORKERS_PER_THREAD) cache.remove(cache.keySet().iterator().next());
        }
        worker.columns++;
        worker.x = x;
        worker.z = z;
        worker.terrain = terrain;
        return worker;
    }

    ClientSurfaceResolver(NoiseBasedChunkGenerator generator, RandomState randomState,
                          LevelHeightAccessor heights, Registry<Biome> biomes) {
        this(generator, randomState, heights, biomes,
                new PredictionBiomeCache(generator.getBiomeSource(), new PredictionClimateSampler(randomState, generator.generatorSettings().value().noiseRouter()).sampler()));
    }

    ClientSurfaceResolver(NoiseBasedChunkGenerator generator, RandomState randomState,
                          LevelHeightAccessor heights, Registry<Biome> biomes, PredictionBiomeCache biomeCache) {
        this.generator = generator;
        this.randomState = randomState;
        this.heights = heights;
        this.biomes = biomes;
        this.biomeCache = biomeCache;
        this.previewBiomeCache = new PredictionBiomeCache(generator.getBiomeSource(), new PredictionClimateSampler(randomState, generator.generatorSettings().value().noiseRouter()).sampler());
    }

    ClientColumnSample resolve(ClientColumnSample sample, int x, int z,
                                ClientTerrainSampler.TerrainFunction terrain) {
        return resolve(sample, x, z, terrain, false);
    }

    ClientColumnSample resolvePreview(ClientColumnSample sample, int x, int z,
                                      ClientTerrainSampler.TerrainFunction terrain) {
        return resolve(sample, x, z, terrain, true);
    }

    /** Evaluate every solid run, including cave floors and ceilings, against the synced rules. */
    ClientColumnSample resolveInterior(ClientColumnSample sample, int x, int z,
                                       ClientTerrainSampler.TerrainFunction terrain) {
        return resolveVolume(sample, x, z, terrain, false);
    }

    /** Uses seeded surface biomes and the first non-air height (including fluid) for slope tests.
     * A null result requires the original chunk stage. */
    ClientColumnSample resolveStagedColumn(ClientColumnSample sample, int x, int z,
                                           ClientTerrainSampler.TerrainFunction terrain) {
        if (stagedZoom == null || terrain == null || sample == null) return null;
        return resolveVolume(sample, x, z, terrain, true);
    }

    private ClientColumnSample resolveVolume(ClientColumnSample sample, int x, int z,
                                             ClientTerrainSampler.TerrainFunction terrain, boolean staged) {
        var volume = sample.volume();
        if (volume == null || volume.size() == 0) return staged ? null : sample;
        try {
            Worker worker = worker(x, z, terrain, false, staged);
            int rawTop = volume.maxY();
            Biome frozen = null;
            BlockPos.MutableBlockPos at = null;
            if (staged) {
                int y = rawTop;
                at = new BlockPos.MutableBlockPos(x, y, z);
                var biome = worker.biomeAt(at);
                if (biome.is(Biomes.FROZEN_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN)) {
                    if (Extensions.OCEAN == null || Extensions.MIN == null) return null;
                    frozen = biome.value();
                } else if (biome.is(Biomes.ERODED_BADLANDS)) {
                    if (Extensions.BADLANDS == null) return null;
                    int base = heights.getMinY();
                    int[] rock = new int[heights.getHeight()];
                    java.util.Arrays.fill(rock, -1);
                    for (int i = 0; i < volume.size(); i++)
                        java.util.Arrays.fill(rock, volume.bottom(i) - base, volume.top(i) - base, volume.block(i));
                    BlockColumn view = new ColumnView(base, rock);
                    Extensions.BADLANDS.invokeExact(randomState.surfaceSystem(), view, x, z, rawTop, heights);
                    volume = resample(base, rock);
                }
            }
            worker.updateXZ(x,z);
            int min = frozen != null ? heights.getMinY() : volume.minY();
            int height = frozen != null ? heights.getHeight() : volume.maxY() - min;
            int[] blocks = new int[height];
            java.util.Arrays.fill(blocks, -1); // Volume sampling uses negative IDs for implicit air.
            int water = Integer.MIN_VALUE, above = 0;
            for (int i = volume.size() - 1; i >= 0; i--) {
                if (i + 1 < volume.size() && volume.top(i) < volume.bottom(i + 1)) {
                    water = Integer.MIN_VALUE; above = 0;
                }
                int bottom = volume.bottom(i), top = volume.top(i);
                if (volume.fluid(i) != 0) {
                    if (water == Integer.MIN_VALUE) water = top;
                    java.util.Arrays.fill(blocks, bottom - min, top - min, volume.block(i));
                    continue;
                }
                int solidBottom = bottom;
                for (int j = i - 1; j >= 0 && volume.top(j) == solidBottom && volume.fluid(j) == 0; j--)
                    solidBottom = volume.bottom(j);
                for (int y = top - 1; y >= bottom; y--) {
                    if ((y & 15) == 0 && Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
                    int block = volume.block(i);
                    above++;
                    // The new material pass applies to every non-fluid solid,
                    // including structure and earlier material states.
                    Access.UPDATE_Y.invokeExact(worker.context, above, y - solidBottom + 1, water, y);
                    BlockState state = (BlockState) Access.APPLY.invokeExact(worker.rule, x, y, z);
                    if (state != null) block = state.isAir() ? -1
                            : BuiltInRegistries.BLOCK.getId(state.getBlock());
                    blocks[y - min] = block;
                }
            }
            if (frozen != null) {
                int bottom = (int) Extensions.MIN.invokeExact(worker.context);
                BlockColumn view = new ColumnView(min, blocks);
                Extensions.OCEAN.invokeExact(randomState.surfaceSystem(), bottom, frozen, view, at, x, z, rawTop);
            }
            return resample(min, blocks).asSample();
        } catch (RuntimeException | Error failure) { throw failure; }
        catch (Throwable failure) { throw new IllegalStateException("Minecraft interior surface rules failed", failure); }
    }

    private record ColumnView(int base,int[] data) implements BlockColumn {
        public BlockState getBlock(int y) {
            int i=y-base;
            return i<0 || i>=data.length || data[i]<0 ? Blocks.AIR.defaultBlockState()
                    : BuiltInRegistries.BLOCK.byId(data[i]).defaultBlockState();
        }
        public void setBlock(int y, BlockState state) {
            int i=y-base;
            if (i>=0 && i<data.length)
                data[i] = state.isAir() ? -1 : BuiltInRegistries.BLOCK.getId(state.getBlock());
        }
    }
    private static PredictionColumnVolume resample(int min, int[] blocks) {
        return PredictionColumnVolume.sample(min, blocks.length, y -> blocks[y - min], block -> {
            var state = BuiltInRegistries.BLOCK.byId(block).defaultBlockState();
            return state.getFluidState().isEmpty() ? 0 : state.is(Blocks.LAVA) ? 2 : 1;
        });
    }
    private static final class Extensions {
        static final MethodHandle BADLANDS = find(MaterialSystem.class, "erodedBadlandsExtension", void.class,
                BlockColumn.class, int.class, int.class, int.class, LevelHeightAccessor.class);
        static final MethodHandle OCEAN = find(MaterialSystem.class, "frozenOceanExtension", void.class,
                int.class, Biome.class, BlockColumn.class, BlockPos.MutableBlockPos.class, int.class, int.class, int.class);
        static final MethodHandle MIN = find(Access.CONSTRUCTOR.getDeclaringClass(), "getMinSurfaceLevel", int.class);

        private static MethodHandle find(Class<?> owner, String name, Class<?> result, Class<?>... params) {
            try {
                var method = owner.getDeclaredMethod(name, params);
                if (java.lang.reflect.Modifier.isStatic(method.getModifiers()) || method.getReturnType() != result
                        || !method.trySetAccessible()) return null;
                var handle = MethodHandles.lookup().unreflect(method);
                return result == int.class ? handle.asType(MethodType.methodType(int.class, Object.class)) : handle;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                return null;
            }
        }
    }

    private ClientColumnSample resolve(ClientColumnSample sample, int x, int z,
                                ClientTerrainSampler.TerrainFunction terrain, boolean preview) {
        try {
            Worker worker = worker(x, z, terrain, preview);
            worker.updateXZ(x,z);
            int top = worker.material(sample, 0);
            int under = worker.material(sample, 1);
            int deep = worker.material(sample, 6);
            Biome biome = worker.biomeAt(new BlockPos(x, sample.hasFluid() ? sample.fluidY() : sample.surfaceY(), z)).value();
            int flags = sample.flags() & ~(ClientColumnSample.FLAG_SNOW | ClientColumnSample.FLAG_ICE);
            int weatherY = sample.hasFluid() ? sample.fluidY() - 1 : sample.surfaceY();
            if (weatherY >= heights.getMinY() && weatherY < (heights.getMaxY() + 1)
                    && biome.coldEnoughToSnow(new BlockPos(x, weatherY, z), generator.getSeaLevel())) {
                if (sample.hasFluid()) {
                    if (sample.fluid() == 1) flags |= ClientColumnSample.FLAG_ICE;
                } else if (sample.hasSurface() && PredictionMaterialPalette.supportsSnow(top)) {
                    // SurfaceRules produce the ground block. SnowAndFreezeFeature
                    // adds the covering layer later; expose it before decoration.
                    flags |= ClientColumnSample.FLAG_SNOW;
                }
            }
            return new ClientColumnSample(sample.surfaceY(), sample.fluidY(), sample.biomeIndex(),
                    top, sample.structureIndex(), sample.treeKind(), sample.treeDensity(), sample.treeHeight(),
                    sample.fluid(), flags, sample.groundFeatureKind(), under, deep,
                    sample.surfaceBottom(), sample.lowerTop(), sample.lowerBottom(), sample.spanFloor());
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Minecraft surface rule evaluation failed", failure);
        }
    }

    final class Worker {
        private final Object context;
        private final Object rule;
        private ClientTerrainSampler.TerrainFunction terrain;
        private int x;
        private int z;
        private int columns;
        private final boolean preview;
        private final BiomeManager stagedBiomes;

        @SuppressWarnings("unchecked")
        private Worker(boolean preview, boolean staged, int blockX, int blockZ,
                       ClientTerrainSampler.TerrainFunction initialTerrain) throws ReflectiveOperationException {
            this.stagedBiomes = staged ? stagedZoom : null;
            this.preview = preview; this.x=blockX; this.z=blockZ; this.terrain=initialTerrain;
            NoiseGeneratorSettings settings = generator.generatorSettings().value();
            DensityVolume volume = new DensityVolume(16,heights.getHeight(),16,x & ~15,heights.getMinY(),z & ~15);
            var samplerContext = SamplerContext.builder().enableCaches().build();
            context = Access.CONSTRUCTOR.newInstance(randomState.surfaceSystem(), randomState, volume,
                    randomState.samplersWithContext(samplerContext), (Function<BlockPos,Holder<Biome>>) this::biomeAt,
                    new WorldGenerationContext(generator,heights), generator.getBiomeSource().possibleBiomes());
            rule = settings.materialRule().value().compile((MaterialRuleContext)context);
        }

        private void updateXZ(int bx,int bz) throws Throwable {
            int startX = bx & ~15, startZ = bz & ~15;
            int gx=terrain.surfaceY(Math.min(bx+1,startX+15),bz)-terrain.surfaceY(Math.max(bx-1,startX),bz);
            int gz=terrain.surfaceY(bx,Math.min(bz+1,startZ+15))-terrain.surfaceY(bx,Math.max(bz-1,startZ));
            Access.UPDATE_XZ.invokeExact(context,bx,bz,gx,gz);
        }

        private Holder<Biome> biomeAt(BlockPos pos) {
            if (stagedBiomes != null) return stagedBiomes.getBiome(pos);
            return (preview ? previewBiomeCache : biomeCache).get(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2);
        }

        private int material(ClientColumnSample sample, int depth) throws Throwable {
            int y = Math.max(heights.getMinY(), sample.surfaceY() - 1 - depth);
            int floor = sample.floating() ? sample.surfaceBottom() : heights.getMinY();
            int water = sample.hasFluid() ? sample.fluidY() : Integer.MIN_VALUE;
            Access.UPDATE_Y.invokeExact(context, depth + 1, Math.max(1, y - floor + 1), water, y);
            BlockState state = (BlockState) Access.APPLY.invokeExact(rule, x, y, z);
            if (state == null) state = generator.generatorSettings().value().defaultBlock();
            return BuiltInRegistries.BLOCK.getId(state.getBlock());
        }
    }

    // The rule context is protected vanilla API. Resolve its signatures once;
    // workers reuse compiled rules and method handles, with no per-column lookup.
    private static final class Access {
        private static final Constructor<?> CONSTRUCTOR;
        private static final MethodHandle UPDATE_XZ;
        private static final MethodHandle UPDATE_Y;
        private static final MethodHandle APPLY;

        static {
            try {
                Class<?> contextType = MaterialRuleContext.class;
                Class<?> ruleType = RuleEvaluator.class;
                CONSTRUCTOR = contextType.getDeclaredConstructor(MaterialSystem.class, RandomState.class,
                        DensityVolume.class, DensitySamplerSet.class, Function.class, WorldGenerationContext.class, java.util.Set.class);
                CONSTRUCTOR.setAccessible(true);
                UPDATE_XZ = named(contextType, "updateXZ");
                UPDATE_Y = named(contextType, "updateY");
                APPLY = method(ruleType, BlockState.class, 3);
            } catch (ReflectiveOperationException failure) {
                throw new ExceptionInInitializerError(failure);
            }
        }

        // Both updates now have four integer parameters. Matching only their
        // shape aliases XZ and Y and silently corrupts material context state.
        private static MethodHandle named(Class<?> owner, String name) throws ReflectiveOperationException {
            var method = owner.getDeclaredMethod(name, int.class, int.class, int.class, int.class);
            method.setAccessible(true);
            return MethodHandles.lookup().unreflect(method).asType(
                    MethodType.methodType(void.class, Object.class, int.class, int.class, int.class, int.class));
        }

        private static MethodHandle method(Class<?> owner, Class<?> result, int integers)
                throws ReflectiveOperationException {
            Class<?>[] parameters = new Class<?>[integers];
            java.util.Arrays.fill(parameters, int.class);
            for (var method : owner.getDeclaredMethods()) {
                if (method.getReturnType() == result && java.util.Arrays.equals(method.getParameterTypes(), parameters)) {
                    method.setAccessible(true);
                    return MethodHandles.lookup().unreflect(method)
                            .asType(MethodType.methodType(result, Object.class, parameters));
                }
            }
            throw new NoSuchMethodException(owner.getName() + " with " + integers + " integer arguments");
        }
    }
}
