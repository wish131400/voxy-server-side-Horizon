package dev.xantha.vss.client.prediction;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Per-world raw preview rows only. Never expose these to display, exact, or decoration lookups. */
final class PredictionPreviewRows {
    private static final int SIZE = 16384, BYTES = 40, STAGING = 64 * BYTES;
    private static final int WAYS = 4;
    private final byte[] next = new byte[SIZE / WAYS];
    private final long[] keys = new long[SIZE];
    private final byte[] records = new byte[SIZE * BYTES];
    private long hits, generation;

    PredictionPreviewRows() { clear(0); }
    synchronized void clear(long generation) {
        this.generation = generation;
        Arrays.fill(next, (byte) 0);
        Arrays.fill(keys, Long.MIN_VALUE); // z == Integer.MIN_VALUE is outside the native world
    }
    synchronized long hits() { return hits; }
    // X is in the low word. Within the Minecraft border bits 30 and 31
    // agree, leaving one bit to distinguish Vulkan's coarse reference rows.
    private static long cacheKey(long xz, boolean guided) {
        return guided ? xz : xz ^ (1L << 30);
    }

    private static int group(long key) {
        long h = (key ^ (key >>> 33)) * 0xff51afd7ed558ccdL;
        h = (h ^ (h >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return (int)(h ^ (h >>> 33)) & (SIZE - WAYS);
    }

    // Bounded four-way FIFO. Concurrent workers filling the same miss
    // update a single slot without advancing the replacement cursor.
    private int slot(long key, boolean insert) {
        int base = group(key);
        for (int i = base; i < base + WAYS; i++) if (keys[i] == key) return i;
        if (!insert) return -1;
        int group = base / WAYS;
        int way = next[group];
        next[group] = (byte) ((way + 1) % WAYS);
        return base + way;
    }

    boolean readOne(ByteBuffer input, ByteBuffer output, long epoch) {
        return readOne(input, output, epoch, true);
    }

    synchronized boolean readOne(ByteBuffer input, ByteBuffer output, long epoch, boolean guided) {
        long key = cacheKey(input.getLong(0), guided);
        if (epoch != generation || key == Long.MIN_VALUE) return false;
        int at = slot(key, false);
        if (at < 0) return false;
        output.put(0, records, at * BYTES, BYTES);
        hits++;
        return true;
    }

    // Compact the JNI input in place. Staging past row 63 keeps a stable snapshot
    // even if another worker replaces the same cache slot while JNI is running.
    long gather(ByteBuffer input, ByteBuffer output, int count, long epoch) {
        return gather(input, output, count, epoch, true);
    }

    synchronized long gather(ByteBuffer input, ByteBuffer output, int count, long epoch, boolean guided) {
        if (epoch != generation) return 0;
        long mask = 0;
        int missing = 0;
        for (int i = 0; i < count; i++) {
            long xz = input.getLong(i * 8);
            long key = cacheKey(xz, guided);
            int at = slot(key, false);
            if (key != Long.MIN_VALUE && at >= 0) {
                output.put(STAGING + i * BYTES, records, at * BYTES, BYTES);
                mask |= 1L << i;
            } else {
                if (missing != i) input.putLong(missing * 8, xz);
                missing++;
            }
        }
        hits += count - missing;
        return mask;
    }

    // Restore original order before the Java biome and surface passes. Never
    // publish an incomplete JNI response or repopulate after a colormap reload.
    void scatter(ByteBuffer input, ByteBuffer output, int count, long mask, long epoch) {
        scatter(input, output, count, mask, epoch, true);
    }

    synchronized void scatter(ByteBuffer input, ByteBuffer output, int count, long mask, long epoch, boolean guided) {
        int missing = count - Long.bitCount(mask);
        for (int i = count - 1; i >= 0; i--) {
            if ((mask & (1L << i)) != 0) {
                output.put(i * BYTES, output, STAGING + i * BYTES, BYTES);
            } else {
                int row = --missing;
                if (epoch == generation) {
                    long key = cacheKey(input.getLong(row * 8), guided);
                    int at = slot(key, true);
                    output.get(row * BYTES, records, at * BYTES, BYTES);
                    keys[at] = key;
                }
                if (i != row) output.put(i * BYTES, output, row * BYTES, BYTES);
            }
        }
    }
}
