package dev.xantha.vss.networking.server.session;

import dev.xantha.vss.common.VSSLogger;
import dev.xantha.vss.networking.payloads.WorldgenProfileS2CPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/**
 * Server-side cache equivalent to the WorldgenSyncHolder.  Registry
 * encoding is cached per requested dimension and worldgen lifetime, not once
 * per player login or refresh broadcast.
 */
public final class WorldgenProfileHolder {
    private static MinecraftServer owner;
    private static final java.util.LinkedHashMap<ResourceKey<Level>, WorldgenProfileS2CPayload>
            payloads = new java.util.LinkedHashMap<>(8, .75f, true);

    private WorldgenProfileHolder() {
    }

    public static synchronized WorldgenProfileS2CPayload payloadFor(
            MinecraftServer server, long revision) {
        return payloadFor(server, revision, null);
    }
    public static synchronized WorldgenProfileS2CPayload payloadFor(MinecraftServer server, long revision,
            ResourceKey<Level> dimension) {
        if (server == null) {
            throw new IllegalArgumentException("server cannot be null");
        }
        if (!server.isSameThread()) throw new IllegalStateException("Worldgen capture requires the server thread");
        if (owner != server) { payloads.clear(); owner = server; }
        WorldgenProfileS2CPayload cached = cachedFor(server, revision, dimension);
        if (cached != null) return cached;
        long started = System.nanoTime();
        WorldgenProfileS2CPayload built = WorldgenProfileBuilder.build(server, revision, dimension);
        owner = server;
        payloads.put(dimension, built);
        while (payloads.size() > 4) payloads.remove(payloads.keySet().iterator().next());
        VSSLogger.info("VSS built worldgen profile for " + built.dimensions().size()
                + " dimensions in " + ((System.nanoTime() - started) / 1_000_000L) + " ms");
        return built;
    }

    /** Lookup only: a handshake must never invoke registry codecs on a miss. */
    static synchronized WorldgenProfileS2CPayload cachedFor(MinecraftServer server, long revision,
                                                            ResourceKey<Level> dimension) {
        if (owner != server) return null;
        WorldgenProfileS2CPayload cached = payloads.get(dimension);
        if (cached != null && cached.revision() != revision) {
            // Rate/generation toggles change revision; only reload/clear changes worldgen inputs.
            cached = new WorldgenProfileS2CPayload(cached.formatVersion(), cached.seed(), revision,
                    cached.registriesCompression(), cached.registriesRawSize(), cached.registries(), cached.dimensions());
            payloads.put(dimension, cached);
        }
        return cached;
    }

    public static synchronized void clear() {
        owner = null;
        payloads.clear();
        StructureTemplateService.clear();
        WorldgenTemplateCatalog.clear();
    }
}
