package dev.everyday.mandarin;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.FarmlandBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.FurnaceScreen;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.gui.screen.ingame.SmokerScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.item.ShieldItem;
import net.minecraft.item.TridentItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

final class WorldSense {
    private static final int FOCUS_TICKS = 20;
    private static final int IDLE_TICKS = 200;
    private static final int WAKE_SYNC_TICKS = 40;
    private static final int COMBAT_TICKS = 50;
    private static final int THREAT_SCAN_TICKS = 10;
    private static final double THREAT_RANGE = 8.0;
    private static final double WALK_DISTANCE = 24.0;

    record Sample(boolean danger, boolean active, WorldEvent event) {}

    private ClientWorld world;
    private State state;

    Sample sample(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (client.world == null || player == null) {
            reset();
            return new Sample(false, false, null);
        }
        if (client.world != world) {
            world = client.world;
            state = new State();
        }
        return state.sample(client, player);
    }

    void reset() {
        world = null;
        state = null;
    }

    void attacked() {
        if (state != null) state.combatTicks = COMBAT_TICKS;
    }

    private record Frame(Screen screen, Entity vehicle, boolean finishingFood, boolean sleeping, boolean hungry,
                         boolean raining, boolean dusk, float yaw, float pitch, Vec3d position) {}

    private record Focus(WorldEvent event, Object target) {}

    private static final class State {
        private Frame last;
        private Focus focus;
        private int focusTicks;
        private int idleTicks;
        private int wakeTicks;
        private int combatTicks;
        private int threatScanTicks;
        private boolean nearbyThreat;
        private boolean joined;
        private Vec3d walkStart;

        Sample sample(MinecraftClient client, ClientPlayerEntity player) {
            ClientWorld world = client.world;
            Screen screen = client.currentScreen;
            BlockPos pos = player.getBlockPos();
            long time = Math.floorMod(world.getTimeOfDay(), 24000L);
            Frame now = new Frame(screen, player.getVehicle(),
                    player.isUsingItem() && player.getActiveItem().isFood()
                            && player.getItemUseTimeLeft() > 0 && player.getItemUseTimeLeft() <= 2,
                    player.isSleeping(), player.getHungerManager().getFoodLevel() <= 14,
                    world.isRaining(), time >= 12000 && time < 13500,
                    player.getYaw(), player.getPitch(), player.getPos());

            boolean moving = player.input.movementForward != 0 || player.input.movementSideways != 0;
            boolean focused = client.isWindowFocused();
            boolean controls = focused && screen == null;
            boolean looked = last != null && (last.yaw() != now.yaw() || last.pitch() != now.pitch());
            boolean closedScreen = last != null && last.screen() != null && screen == null;
            boolean input = controls && (moving || looked || closedScreen || player.input.jumping || player.input.sneaking
                    || client.options.attackKey.isPressed() || client.options.useKey.isPressed());
            idleTicks = input ? 0 : Math.min(IDLE_TICKS, idleTicks + 1);
            boolean active = focused && idleTicks < IDLE_TICKS;
            boolean danger = danger(client, player);

            boolean justJoined = !joined && !(screen instanceof DownloadingTerrainScreen)
                    && world.getChunkManager().isChunkLoaded(
                            ChunkSectionPos.getSectionCoord(pos.getX()), ChunkSectionPos.getSectionCoord(pos.getZ()));
            if (last != null && last.sleeping() && !now.sleeping()) {
                wakeTicks = WAKE_SYNC_TICKS;
            }
            boolean morning = (justJoined || wakeTicks > 0) && !now.sleeping() && time < 5000;
            if (wakeTicks > 0) {
                wakeTicks = morning ? 0 : wakeTicks - 1;
            }
            WorldEvent environment = environmentEvent(world, now, BlockPos.ofFloored(player.getEyePos()),
                    morning, justJoined);
            joined |= justJoined;

            WorldEvent aimed = focusEvent(controls && active && !danger && !now.sleeping()
                    ? worldFocus(client, player) : null);
            WorldEvent event = null;
            if (screen != null && (last == null || screen != last.screen())) {
                event = screenEvent(screen);
            } else if (controls && now.finishingFood() && (last == null || !last.finishingFood())) {
                event = WorldEvent.EAT;
            } else if (controls && now.vehicle() != null && (last == null || now.vehicle() != last.vehicle())) {
                event = WorldEvent.RIDE;
            }
            if (event == null) {
                event = environment;
            }
            if (event == null && controls && now.hungry() && (last == null || !last.hungry())) {
                event = WorldEvent.HUNGRY;
            }
            if (event == null) {
                event = aimed;
            }
            if (walkStart == null || event != null || !controls || !active || danger || now.vehicle() != null
                    || now.sleeping() || (last != null && last.position().squaredDistanceTo(now.position()) > 16.0)) {
                walkStart = now.position();
            } else if (moving && player.isOnGround()
                    && horizontalDistanceSquared(walkStart, now.position()) >= WALK_DISTANCE * WALK_DISTANCE) {
                walkStart = now.position();
                event = WorldEvent.WALK;
            }
            last = now;
            return new Sample(danger, active, event);
        }

        private WorldEvent environmentEvent(ClientWorld world, Frame now, BlockPos pos,
                                            boolean morning, boolean justJoined) {
            if (!(joined || justJoined) || !World.OVERWORLD.equals(world.getRegistryKey())
                    || !world.getDimension().hasSkyLight() || world.getDimension().hasFixedTime()) {
                return null;
            }
            boolean rainStarted = joined && last != null && now.raining() && !last.raining();
            boolean duskStarted = joined && last != null && now.dusk() && !last.dusk();
            if (!(morning || rainStarted || duskStarted) || world.getLightLevel(LightType.SKY, pos) < 8) {
                return null;
            }
            if (morning) {
                if (!now.raining()) {
                    return WorldEvent.WAKE_CLEAR;
                }
                if (world.getBiome(pos).value().getPrecipitation(pos) == Biome.Precipitation.RAIN) {
                    return WorldEvent.WAKE_RAIN;
                }
            }
            if (rainStarted && world.hasRain(pos)) {
                return WorldEvent.RAIN;
            }
            return duskStarted ? WorldEvent.DUSK : null;
        }

        private boolean danger(MinecraftClient client, ClientPlayerEntity player) {
            boolean attacking = client.crosshairTarget instanceof EntityHitResult hit
                    && hit.getEntity() instanceof LivingEntity
                    && client.options.attackKey.isPressed();
            if (player.hurtTime > 0 || attacking || (player.isUsingItem() && weapon(player.getActiveItem()))) {
                combatTicks = COMBAT_TICKS;
            } else if (combatTicks > 0) {
                combatTicks--;
            }
            if (threatScanTicks == 0) {
                nearbyThreat = client.world.getEntitiesByClass(MobEntity.class,
                                player.getBoundingBox().expand(THREAT_RANGE),
                                mob -> mob instanceof Monster && mob.isAlive()
                                        && player.squaredDistanceTo(mob) <= THREAT_RANGE * THREAT_RANGE)
                        .stream().anyMatch(player::canSee);
                threatScanTicks = THREAT_SCAN_TICKS;
            }
            threatScanTicks--;
            return combatTicks > 0 || nearbyThreat || player.getHealth() <= player.getMaxHealth() / 3
                    || player.isOnFire() || (player.isSubmergedInWater() && player.getAir() <= 60);
        }

        private WorldEvent focusEvent(Focus target) {
            if (target == null) {
                focusTicks = 0;
            } else if (!target.equals(focus)) {
                focusTicks = 1;
            } else if (focusTicks <= FOCUS_TICKS) {
                focusTicks++;
            }
            focus = target;
            return focusTicks == FOCUS_TICKS ? focus.event() : null;
        }
    }

    private static double horizontalDistanceSquared(Vec3d from, Vec3d to) {
        double x = to.x - from.x;
        double z = to.z - from.z;
        return x * x + z * z;
    }

    private static boolean weapon(ItemStack stack) {
        return stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES)
                || stack.getItem() instanceof RangedWeaponItem || stack.getItem() instanceof TridentItem
                || stack.getItem() instanceof ShieldItem;
    }

    private static WorldEvent screenEvent(Screen screen) {
        if (screen instanceof MerchantScreen) {
            return WorldEvent.TRADE;
        }
        if (screen instanceof FurnaceScreen || screen instanceof SmokerScreen) {
            return WorldEvent.KITCHEN;
        }
        return switch (screen.getClass().getName()) {
            case "vectorwing.farmersdelight.client.gui.CookingPotScreen",
                 "com.nhoryzon.mc.farmersdelight.client.screen.CookingPotScreen" -> WorldEvent.KITCHEN;
            case "net.conczin.immersive_furniture.client.gui.ArtisansWorkstationScreen" -> WorldEvent.FURNITURE;
            default -> null;
        };
    }

    private static Focus worldFocus(MinecraftClient client, ClientPlayerEntity player) {
        HitResult hit = client.crosshairTarget;
        if (hit instanceof EntityHitResult entityHit) {
            Entity entity = entityHit.getEntity();
            if (entity instanceof VillagerEntity && entity.isAlive()) {
                return new Focus(WorldEvent.VILLAGER, entity);
            }
            if (entity instanceof AnimalEntity && entity.isAlive()) {
                return new Focus(WorldEvent.ANIMALS, entity);
            }
        }
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = blockHit.getBlockPos();
            WorldEvent event = blockEvent(client.world.getBlockState(pos));
            if (event != null) {
                return new Focus(event, pos);
            }
        }
        ItemStack main = player.getMainHandStack();
        ItemStack off = player.getOffHandStack();
        if (buildingMaterial(main)) {
            return new Focus(WorldEvent.BUILDING, main.getItem());
        }
        return buildingMaterial(off) ? new Focus(WorldEvent.BUILDING, off.getItem()) : null;
    }

    private static WorldEvent blockEvent(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof CropBlock crop && crop.isMature(state)) {
            return WorldEvent.HARVEST;
        }
        if (block instanceof FarmlandBlock || block instanceof CropBlock || state.isIn(BlockTags.CROPS)
                || state.isOf(Blocks.NETHER_WART) || state.isOf(Blocks.SWEET_BERRY_BUSH)) {
            return WorldEvent.FARM;
        }
        if (state.isOf(Blocks.FURNACE) || state.isOf(Blocks.SMOKER)) {
            return WorldEvent.KITCHEN;
        }
        Identifier id = Registries.BLOCK.getId(block);
        return switch (id.getNamespace()) {
            case "farmersdelight" -> switch (id.getPath()) {
                case "cooking_pot", "stove", "skillet", "cutting_board" -> WorldEvent.KITCHEN;
                case "rich_soil_farmland" -> WorldEvent.FARM;
                default -> id.getPath().endsWith("_cabinet") ? WorldEvent.FURNITURE : null;
            };
            case "handcrafted", "immersive_furniture" -> WorldEvent.FURNITURE;
            case "dustydecorations" -> id.getPath().endsWith("_chair") || id.getPath().endsWith("_shelf")
                    ? WorldEvent.FURNITURE : null;
            case "animal_feeding_trough" -> WorldEvent.ANIMALS;
            default -> null;
        };
    }

    private static boolean buildingMaterial(ItemStack stack) {
        return stack.isIn(ItemTags.PLANKS) || stack.isOf(Items.BRICKS) || stack.isOf(Items.BRICK)
                || stack.isOf(Items.STONE_BRICKS);
    }
}
