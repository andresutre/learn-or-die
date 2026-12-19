package dev.everyday.mandarin;

import net.minecraft.block.AbstractChestBlock;
import net.minecraft.block.AbstractGlassBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CarrotsBlock;
import net.minecraft.block.CropBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FlowerBlock;
import net.minecraft.block.PotatoesBlock;
import net.minecraft.block.StainedGlassPaneBlock;
import net.minecraft.block.TallFlowerBlock;
import net.minecraft.block.TorchBlock;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;
import java.util.Map;

final class ActionDetector {
    private static final int CONFIRM_TICKS = 40;
    private record Pending(Block block, boolean placed, String id, long expires) {}
    private record CropUse(BlockPos pos, CropBlock crop, String id, long expires) {}

    private final Map<BlockPos, Pending> pending = new HashMap<>();
    private CropUse harvest;
    private String confirmed;
    private long tick;

    void register() {
        ActionHooks.detector = this;
    }

    void reset() {
        pending.clear();
        harvest = null;
        confirmed = null;
    }

    void useCrop(BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof CropBlock crop)) return;
        String id = breaking(state);
        if (id != null) harvest = new CropUse(pos.toImmutable(), crop, id, tick + CONFIRM_TICKS);
    }

    void cropUpdate(BlockPos pos, BlockState state) {
        if (harvest == null || !harvest.pos().equals(pos)) return;
        if (state.isOf(harvest.crop()) && !harvest.crop().isMature(state)) confirmed = harvest.id();
        harvest = null;
    }

    void record(BlockPos pos, BlockState state, boolean placed) {
        String id = placed ? placement(state) : breaking(state);
        if (id == null) pending.remove(pos);
        else pending.put(pos.toImmutable(), new Pending(state.getBlock(), placed, id, tick + CONFIRM_TICKS));
    }

    void resolve(BlockPos pos, BlockState state) {
        Pending action = pending.remove(pos);
        if (action != null && state.isOf(action.block()) == action.placed()) confirmed = action.id();
    }

    String poll() {
        tick++;
        if (harvest != null && tick >= harvest.expires()) harvest = null;
        if (!pending.isEmpty()) pending.values().removeIf(action -> tick >= action.expires());
        String result = confirmed;
        confirmed = null;
        return result;
    }

    static String breaking(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof CropBlock crop) {
            if (!crop.isMature(state)) return null;
            if (block == Blocks.WHEAT) return "harvest_wheat";
            if (block instanceof CarrotsBlock) return "harvest_carrot";
            if (block instanceof PotatoesBlock) return "harvest_potato";
            return null;
        }
        if (state.isIn(BlockTags.LOGS) && !state.isIn(BlockTags.CRIMSON_STEMS)
                && !state.isIn(BlockTags.WARPED_STEMS)) return "chop";
        if (state.isIn(BlockTags.COAL_ORES)) return "mine_coal";
        if (state.isIn(BlockTags.IRON_ORES)) return "mine_iron";
        if (state.isIn(BlockTags.COPPER_ORES)) return "mine_copper";
        if (state.isIn(BlockTags.DIAMOND_ORES)) return "mine_diamond";
        if (stone(state)) return "mine_stone";
        if (block == Blocks.FARMLAND || block == Blocks.DIRT_PATH || (state.isIn(BlockTags.DIRT)
                && block != Blocks.MOSS_BLOCK && block != Blocks.MUDDY_MANGROVE_ROOTS)) return "dig_dirt";
        if (state.isIn(BlockTags.SAND)) return "dig_sand";
        if (block == Blocks.GRAVEL || block == Blocks.SUSPICIOUS_GRAVEL) return "dig_gravel";
        if (block == Blocks.CLAY) return "dig_clay";
        if (block instanceof FlowerBlock || block instanceof TallFlowerBlock || block == Blocks.PINK_PETALS
                || state.isIn(BlockTags.SMALL_FLOWERS) || state.isIn(BlockTags.TALL_FLOWERS)) return "pick_flower";
        return null;
    }

    static String placement(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof CropBlock || state.isIn(BlockTags.CROPS) || block == Blocks.NETHER_WART
                || block == Blocks.SWEET_BERRY_BUSH) return "plant";
        if (block instanceof TorchBlock) return "place_torch";
        if (block == Blocks.CRAFTING_TABLE) return "place_table";
        if (block instanceof AbstractChestBlock<?>) return "place_chest";
        if (block instanceof DoorBlock || state.isIn(BlockTags.DOORS)) return "place_door";
        if (block instanceof BedBlock || state.isIn(BlockTags.BEDS)) return "place_bed";
        if (state.isIn(BlockTags.PLANKS) || state.isIn(BlockTags.LOGS)) return "place_wood";
        if (stone(state)) return "place_stone";
        if (block instanceof AbstractGlassBlock || block instanceof StainedGlassPaneBlock
                || block == Blocks.GLASS_PANE) return "place_glass";
        return "place_block";
    }

    private static boolean stone(BlockState state) {
        return state.isIn(BlockTags.BASE_STONE_OVERWORLD) || state.isIn(BlockTags.STONE_BRICKS)
                || state.isOf(Blocks.COBBLESTONE) || state.isOf(Blocks.MOSSY_COBBLESTONE)
                || state.isOf(Blocks.COBBLED_DEEPSLATE) || state.isOf(Blocks.SMOOTH_STONE);
    }
}
