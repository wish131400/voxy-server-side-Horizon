package dev.xantha.vss.networking.server.hints;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;

final class FlightPlatform {
    private static final TicketType RECOVERY = new TicketType(8, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION);

    static long tickNanos(MinecraftServer server) { return server.getAverageTickTimeNanos(); }
    static int minY(ServerLevel level) { return level.getMinY(); }

    static void recover(ServerLevel level, ServerPlayer player) {
        level.getChunkSource().addTicketWithRadius(RECOVERY, player.chunkPosition(), 3);
    }
}
