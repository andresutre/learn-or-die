package dev.everyday.mandarin;

import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagGroupLoader;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.resource.LifecycledResourceManagerImpl;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.VanillaDataPackProvider;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ActionDetectorTest {
    @BeforeAll
    static void loadVanillaBlockTags() {
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
        var blocks = Registries.BLOCK;
        var loader = new TagGroupLoader<RegistryEntry<Block>>(
                id -> blocks.getOrEmpty(id).map(blocks::getEntry), "tags/blocks");
        try (var resources = new LifecycledResourceManagerImpl(ResourceType.SERVER_DATA,
                List.of(new VanillaDataPackProvider().getResourcePack()))) {
            Map<TagKey<Block>, List<RegistryEntry<Block>>> tags = new HashMap<>();
            loader.load(resources).forEach((id, entries) ->
                    tags.put(TagKey.of(RegistryKeys.BLOCK, id), List.copyOf(entries)));
            blocks.populateTags(tags);
        }
    }

    @AfterAll
    static void clearBlockTags() {
        Registries.BLOCK.clearTags();
    }

    @Test
    void onlyNarratesLocalActionsThatSurviveServerConfirmation() {
        var detector = new ActionDetector();
        var pos = BlockPos.ORIGIN;
        var log = Blocks.OAK_LOG.getDefaultState();
        var air = Blocks.AIR.getDefaultState();
        detector.record(pos, log, false);
        detector.resolve(pos.up(), air);
        assertNull(detector.poll());
        detector.resolve(pos, log);
        assertNull(detector.poll());
        detector.record(pos, log, true);
        detector.resolve(pos, air);
        assertNull(detector.poll());
        detector.record(pos, log, false);
        detector.record(pos.up(), log, true);
        detector.resolve(pos, air);
        assertEquals("chop", detector.poll());
        detector.resolve(pos.up(), log);
        assertEquals("place_wood", detector.poll());
        assertNull(detector.poll());
    }

    @Test
    void rightClickNeedsTheSameRipeCropToBeReplantedAtTheClickedPosition() {
        var detector = new ActionDetector();
        var pos = BlockPos.ORIGIN;
        var carrots = (CropBlock) Blocks.CARROTS;
        var ripe = carrots.withAge(carrots.getMaxAge());
        var replanted = carrots.withAge(0);
        detector.cropUpdate(pos, replanted);
        assertNull(detector.poll());
        detector.useCrop(pos, ripe);
        detector.cropUpdate(pos.up(), replanted);
        assertNull(detector.poll());
        detector.cropUpdate(pos, replanted);
        assertEquals("harvest_carrot", detector.poll());
        detector.useCrop(pos, ripe);
        detector.cropUpdate(pos, Blocks.WHEAT.getDefaultState());
        assertNull(detector.poll());
        detector.useCrop(pos, replanted);
        detector.cropUpdate(pos, replanted);
        assertNull(detector.poll());
        detector.useCrop(pos, ripe);
        for (int i = 0; i < 40; i++) detector.poll();
        detector.cropUpdate(pos, replanted);
        assertNull(detector.poll());
    }

    @Test
    void lateOrStaleConfirmationsNeverStartALesson() {
        var detector = new ActionDetector();
        var pos = BlockPos.ORIGIN;
        var log = Blocks.OAK_LOG.getDefaultState();
        detector.record(pos, log, true);
        for (int i = 0; i < 40; i++) assertNull(detector.poll());
        detector.resolve(pos, log);
        assertNull(detector.poll());
        detector.record(pos, log, true);
        detector.reset();
        detector.resolve(pos, log);
        assertNull(detector.poll());
    }

    @Test
    void distinguishesMaterialsAndNeverCallsLeavesFlowers() {
        assertEquals("chop", breaking(Blocks.CHERRY_LOG));
        assertEquals("mine_stone", breaking(Blocks.DEEPSLATE));
        assertEquals("mine_coal", breaking(Blocks.COAL_ORE));
        assertEquals("mine_iron", breaking(Blocks.DEEPSLATE_IRON_ORE));
        assertEquals("mine_copper", breaking(Blocks.COPPER_ORE));
        assertEquals("mine_diamond", breaking(Blocks.DEEPSLATE_DIAMOND_ORE));
        assertEquals("dig_dirt", breaking(Blocks.GRASS_BLOCK));
        assertEquals("dig_sand", breaking(Blocks.RED_SAND));
        assertEquals("dig_gravel", breaking(Blocks.GRAVEL));
        assertEquals("dig_clay", breaking(Blocks.CLAY));
        assertEquals("pick_flower", breaking(Blocks.POPPY));
        assertEquals("pick_flower", breaking(Blocks.SUNFLOWER));
        assertNull(breaking(Blocks.CHERRY_LEAVES));
        assertNull(breaking(Blocks.MANGROVE_PROPAGULE));
        assertNull(breaking(Blocks.CRIMSON_STEM));
        assertNull(breaking(Blocks.MOSS_BLOCK));
        assertNull(breaking(Blocks.GOLD_ORE));
        assertNull(breaking(Blocks.OAK_PLANKS));
    }

    @Test
    void requiresMaturityAndAKnownCropToNarrateHarvests() {
        Map.of(Blocks.WHEAT, "harvest_wheat", Blocks.CARROTS, "harvest_carrot",
                Blocks.POTATOES, "harvest_potato").forEach((block, expected) -> {
            CropBlock crop = (CropBlock) block;
            assertNull(ActionDetector.breaking(crop.withAge(crop.getMaxAge() - 1)));
            assertEquals(expected, ActionDetector.breaking(crop.withAge(crop.getMaxAge())));
            assertEquals("plant", placing(block));
        });
        CropBlock beetroot = (CropBlock) Blocks.BEETROOTS;
        assertNull(ActionDetector.breaking(beetroot.withAge(beetroot.getMaxAge())));
        assertEquals("plant", placing(Blocks.PUMPKIN_STEM));
    }

    @Test
    void describesThePlacedBlockAndUsesTheGenericLineForOtherBlocks() {
        assertEquals("place_torch", placing(Blocks.WALL_TORCH));
        assertEquals("place_table", placing(Blocks.CRAFTING_TABLE));
        assertEquals("place_chest", placing(Blocks.CHEST));
        assertEquals("place_door", placing(Blocks.OAK_DOOR));
        assertEquals("place_bed", placing(Blocks.RED_BED));
        assertEquals("place_wood", placing(Blocks.OAK_LOG));
        assertEquals("place_wood", placing(Blocks.CHERRY_PLANKS));
        assertEquals("place_stone", placing(Blocks.STONE));
        assertEquals("place_stone", placing(Blocks.COBBLESTONE));
        assertEquals("place_glass", placing(Blocks.GLASS));
        assertEquals("place_glass", placing(Blocks.BLUE_STAINED_GLASS_PANE));
        assertEquals("place_block", placing(Blocks.IRON_BARS));
        assertEquals("place_block", placing(Blocks.SMITHING_TABLE));
    }

    private static String breaking(Block block) {
        return ActionDetector.breaking(block.getDefaultState());
    }

    private static String placing(Block block) {
        return ActionDetector.placement(block.getDefaultState());
    }
}
