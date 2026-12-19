package dev.everyday.mandarin.mixin;

import dev.everyday.mandarin.ActionHooks;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
abstract class ClientPlayerInteractionManagerMixin {
    @Unique private BlockState everydayMandarin$originalState;

    @Inject(method = "interactBlock", at = @At("HEAD"))
    private void everydayMandarin$beforeUse(ClientPlayerEntity player, Hand hand, BlockHitResult hit,
                                           CallbackInfoReturnable<ActionResult> result) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == player && client.world != null) ActionHooks.used(client.world, hit.getBlockPos());
    }

    @Inject(method = "breakBlock", at = @At("HEAD"))
    private void everydayMandarin$beforeBreak(BlockPos pos, CallbackInfoReturnable<Boolean> result) {
        MinecraftClient client = MinecraftClient.getInstance();
        everydayMandarin$originalState = client.interactionManager == (Object) this && client.world != null
                ? client.world.getBlockState(pos) : null;
    }

    @Inject(method = "breakBlock", at = @At("RETURN"))
    private void everydayMandarin$afterBreak(BlockPos pos, CallbackInfoReturnable<Boolean> result) {
        BlockState before = everydayMandarin$originalState;
        everydayMandarin$originalState = null;
        if (result.getReturnValueZ() && before != null) ActionHooks.broken(pos, before);
    }
}
