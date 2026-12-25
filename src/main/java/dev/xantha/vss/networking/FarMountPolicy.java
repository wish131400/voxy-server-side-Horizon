package dev.xantha.vss.networking;

import dev.xantha.vss.networking.payloads.FarPlayersS2CPayload.VehicleSnapshot;
import net.minecraft.resources.Identifier;

/** Cobblemon owns seat assignments. A VSS player has no entry in its seat table. */
public final class FarMountPolicy {
    private static final Identifier POKEMON = Identifier.fromNamespaceAndPath("cobblemon", "pokemon");

    private FarMountPolicy() {}

    public static boolean requiresNativeSeat(Identifier type) {
        return POKEMON.equals(type);
    }

    public static boolean hasNativeSeat(VehicleSnapshot[] chain) {
        if (chain != null) {
            for (VehicleSnapshot vehicle : chain) {
                if (vehicle != null && requiresNativeSeat(vehicle.entityTypeId())) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean preferTrackedRider(boolean close, Identifier mountedType, boolean nativeSeatSnapshot) {
        // Vanilla passenger packets and VSS snapshots can arrive in either order.
        return close || nativeSeatSnapshot || requiresNativeSeat(mountedType);
    }
}
