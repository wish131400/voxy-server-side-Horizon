package dev.xantha.vss.mixin.minecraft;

import dev.xantha.vss.networking.server.hints.FlightCruise;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class FlightRiderMixin {
    @Inject(method = "getInBlockState", at = @At("HEAD"), cancellable = true)
    private void vss$feet(CallbackInfoReturnable<BlockState> result) {
        if ((Object)this instanceof ServerPlayer player && FlightCruise.overGap(player))
            result.setReturnValue(Blocks.AIR.defaultBlockState());
    }

    @Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
    private void vss$wall(CallbackInfoReturnable<Boolean> result) {
        if ((Object)this instanceof ServerPlayer player && FlightCruise.overGap(player))
            result.setReturnValue(false);
    }

}
