package dev.xantha.vss.networking;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** Only the Fabric registry accessors vary; the packet list and session negotiation are shared. */
final class FabricPayloadRegistries {
    private FabricPayloadRegistries() {}

    static PayloadTypeRegistry<FriendlyByteBuf> configurationS2C() {
        return PayloadTypeRegistry.clientboundConfiguration();
    }

    static PayloadTypeRegistry<RegistryFriendlyByteBuf> playS2C() {
        return PayloadTypeRegistry.clientboundPlay();
    }

    static PayloadTypeRegistry<RegistryFriendlyByteBuf> playC2S() {
        return PayloadTypeRegistry.serverboundPlay();
    }
}
