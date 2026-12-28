package dev.xantha.vss.networking.server.storage;

/** Tracks terrain sections in any NBT order. Buried dark sections may omit skylight. */
final class NbtSkyLightCoverage {
    private int highestTerrain = Integer.MIN_VALUE;
    private int highestMissing = Integer.MIN_VALUE;
    private int lowestLit = Integer.MAX_VALUE;

    void observe(int y, boolean present, boolean lit) {
        highestTerrain = Math.max(highestTerrain, y);
        // A correctly sized all-zero layer is present even though it emits no light.
        if (!present) highestMissing = Math.max(highestMissing, y);
        else if (lit) lowestLit = Math.min(lowestLit, y);
    }

    boolean complete() {
        return highestMissing == Integer.MIN_VALUE
                || (highestMissing < highestTerrain && highestMissing < lowestLit);
    }
}
