package dev.xantha.vss.networking.server.storage;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;

/** The section counters and palette framing written by this target's LevelChunkSection. */
final class ColumnWireLayout {
    static final int SECTION_HEADER_BYTES = 2 * Short.BYTES;
    static final boolean HAS_STORAGE_LENGTH = false;

    private ColumnWireLayout() {}

    static Registry<Biome> biomes(RegistryAccess access) {
        return access.lookupOrThrow(Registries.BIOME);
    }
}
