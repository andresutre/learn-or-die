package dev.everyday.mandarin.mixin;

import dev.everyday.mandarin.ActionHooks;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.util.ActionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {
    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;",
            at = @At("RETURN"))
    private void everydayMandarin$afterPlace(ItemPlacementContext context, CallbackInfoReturnable<ActionResult> result) {
        if (result.getReturnValue().isAccepted()) ActionHooks.placed(context, (BlockItem) (Object) this);
    }
}
