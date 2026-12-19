package dev.everyday.mandarin;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.util.math.BlockPos;

public final class ActionHooks {
    static ActionDetector detector;

    private ActionHooks() {}

    public static void used(ClientWorld world, BlockPos pos) {
        if (detector != null) detector.useCrop(pos, world.getBlockState(pos));
    }

    public static void updated(ClientWorld world, BlockPos pos, BlockState state) {
        if (detector != null && world == MinecraftClient.getInstance().world) detector.cropUpdate(pos, state);
    }

    public static void broken(BlockPos pos, BlockState before) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (detector != null && client.world != null && client.player != null) {
            detector.record(pos, before, false);
        }
    }

    public static void placed(ItemPlacementContext context, BlockItem item) {
        if (!context.getWorld().isClient() || context.getPlayer() == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (detector == null || context.getWorld() != client.world || context.getPlayer() != client.player) return;
        BlockPos pos = context.getBlockPos();
        BlockState state = client.world.getBlockState(pos);
        if (!state.isAir() && (state.isOf(item.getBlock()) || state.getBlock().asItem() == item)) {
            detector.record(pos, state, true);
        }
    }

    public static void resolved(ClientWorld world, BlockPos pos, BlockState state) {
        if (detector != null && MinecraftClient.getInstance().world == world) {
            detector.resolve(pos, state);
        }
    }
}
