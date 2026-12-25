package dev.xantha.vss.networking.client;

import dev.xantha.vss.networking.FarMountPolicy;
import java.util.UUID;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;

final class FarPlayerHandoff {
    private FarPlayerHandoff() {}

    static boolean preferTracked(ClientLevel level, UUID uuid, int proxyId, boolean close, boolean nativeSeat) {
        for (AbstractClientPlayer player : level.players()) {
            if (player.getId() == proxyId || player.isRemoved() || !uuid.equals(player.getUUID())) {
                continue;
            }
            Entity mount = player.getVehicle();
            return FarMountPolicy.preferTrackedRider(close,
                    mount == null ? null : BuiltInRegistries.ENTITY_TYPE.getKey(mount.getType()), nativeSeat);
        }
        return false;
    }
}
