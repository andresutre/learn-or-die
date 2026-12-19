package dev.everyday.mandarin.mixin;

import dev.everyday.mandarin.ActionHooks;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientWorld.class)
abstract class ClientWorldMixin {
    @Inject(method = "handleBlockUpdate", at = @At("RETURN"))
    private void everydayMandarin$updated(BlockPos pos, BlockState state, int flags, CallbackInfo info) {
        ActionHooks.updated((ClientWorld) (Object) this, pos, state);
    }

    @Inject(method = "processPendingUpdate", at = @At("RETURN"))
    private void everydayMandarin$resolved(BlockPos pos, BlockState state, Vec3d playerPos, CallbackInfo info) {
        ActionHooks.resolved((ClientWorld) (Object) this, pos, state);
    }
}
