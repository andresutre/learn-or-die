package dev.everyday.mandarin;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.FarmlandBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.FurnaceScreen;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.gui.screen.ingame.SmokerScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.lwjgl.glfw.GLFW;

import java.util.EnumSet;
import java.util.List;

public final class EverydayMandarin implements ClientModInitializer {
    private static final int FOCUS_TICKS = 20;
    private static final int HINT_COOLDOWN_TICKS = 120;

    private enum Context {
        TRADE("market"),
        EAT("cafe"),
        RIDE("directions"),
        FARM("farm"),
        KITCHEN("kitchen"),
        ANIMALS("animals"),
        FURNITURE("furniture"),
        BUILDING("building");

        private final String lessonId;

        Context(String lessonId) {
            this.lessonId = lessonId;
        }
    }

    private static final int CONTEXT_COUNT = Context.values().length;

    private final EnumSet<Context> seen = EnumSet.noneOf(Context.class);
    private final EnumSet<Context> pending = EnumSet.noneOf(Context.class);
    private List<Lesson> lessons;
    private ReviewBook progress;
    private KeyBinding openLessons;
    private Context suggested;
    private Context focus;
    private int focusTicks;
    private int hintCooldown;
    private boolean joinHintPending = true;

    @Override
    public void onInitializeClient() {
        Immersion.init();
        MandarinItems.register();
        lessons = Lesson.load();
        progress = ReviewBook.load(FabricLoader.getInstance().getConfigDir().resolve("everyday-mandarin.json"));
        openLessons = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.everyday_mandarin.open_lessons", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_HOME,
                "key.categories.everyday_mandarin"));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            MandarinAudio.stop();
            seen.clear();
            pending.clear();
            suggested = null;
            updateFocus(null);
            hintCooldown = 0;
            joinHintPending = true;
        });
    }

    private void onTick(MinecraftClient client) {
        MandarinAudio.tick();
        ClientPlayerEntity player = client.player;
        boolean inWorld = player != null && client.world != null;
        if (inWorld && !(client.currentScreen instanceof MandarinScreen) && !openLessons.isUnbound()) {
            if (hintCooldown > 0) {
                hintCooldown--;
            }
            if (seen.size() < CONTEXT_COUNT) {
                observeContext(client, player);
            }
        }

        while (openLessons.wasPressed()) {
            if (inWorld && client.currentScreen == null) {
                client.setScreen(new MandarinScreen(lessons, lessonIndex(takeSuggestion()), progress));
                suggested = null;
                updateFocus(null);
                joinHintPending = false;
                return;
            }
        }

        if (!inWorld || client.currentScreen != null || openLessons.isUnbound() || hintCooldown > 0
                || (pending.isEmpty() && !joinHintPending)) {
            return;
        }

        Text key = openLessons.getBoundKeyLocalizedText();
        if (!pending.isEmpty()) {
            int index = lessonIndex(takeSuggestion());
            if (index >= 0) {
                if (Immersion.cues() && client.isWindowFocused()) {
                    MandarinAudio.play(Immersion.cue(lessons.get(index).id()), false);
                }
                client.inGameHud.setOverlayMessage(Text.translatable(
                        "message.everyday_mandarin.suggestion", Immersion.enabled()
                                ? Immersion.scene(lessons.get(index).id()).name() : lessons.get(index).title(), key), false);
                hintCooldown = HINT_COOLDOWN_TICKS;
            }
        } else {
            if (Immersion.cues() && client.isWindowFocused()) {
                long hour = Math.floorMod(client.world.getTimeOfDay(), 24000L);
                String greeting = hour < 5500 ? "morning" : hour < 12500 ? "day" : "night";
                MandarinAudio.play(Immersion.cue(greeting), false);
            }
            int due = progress.due(lessons, System.currentTimeMillis()).size();
            Text tip = switch (due) {
                case 0 -> Text.translatable("message.everyday_mandarin.join", key);
                case 1 -> Text.translatable("message.everyday_mandarin.join_due_one", key);
                default -> Text.translatable("message.everyday_mandarin.join_due", key, due);
            };
            client.inGameHud.setOverlayMessage(tip, false);
            joinHintPending = false;
            hintCooldown = HINT_COOLDOWN_TICKS;
        }
    }

    private void observeContext(MinecraftClient client, ClientPlayerEntity player) {
        Screen screen = client.currentScreen;
        if (screen instanceof MerchantScreen) {
            suggest(Context.TRADE);
        } else if (player.isUsingItem() && player.getActiveItem().isFood()
                && player.getItemUseTimeLeft() > 0 && player.getItemUseTimeLeft() <= 2) {
            suggest(Context.EAT);
        } else if (player.hasVehicle()) {
            suggest(Context.RIDE);
        }

        if (screen != null || !pending.isEmpty()) {
            updateFocus(null);
            if (screen != null && pending.isEmpty()) {
                Context context = screenContext(screen);
                if (context != null) {
                    suggest(context);
                }
            }
            return;
        }

        Context context = worldContext(client, player);
        updateFocus(context != null && !seen.contains(context) ? context : null);
        if (focusTicks == FOCUS_TICKS) {
            suggest(focus);
        }
    }

    private static Context screenContext(Screen screen) {
        if (screen instanceof FurnaceScreen || screen instanceof SmokerScreen) {
            return Context.KITCHEN;
        }
        return switch (screen.getClass().getName()) {
            case "vectorwing.farmersdelight.client.gui.CookingPotScreen",
                 "com.nhoryzon.mc.farmersdelight.client.screen.CookingPotScreen" -> Context.KITCHEN;
            case "net.conczin.immersive_furniture.client.gui.ArtisansWorkstationScreen" -> Context.FURNITURE;
            default -> null;
        };
    }

    private static Context worldContext(MinecraftClient client, ClientPlayerEntity player) {
        HitResult hit = client.crosshairTarget;
        if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof AnimalEntity) {
            return Context.ANIMALS;
        }
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = client.world.getBlockState(blockHit.getBlockPos());
            Block block = state.getBlock();
            if (block instanceof FarmlandBlock || block instanceof CropBlock || state.isIn(BlockTags.CROPS)
                    || state.isOf(Blocks.NETHER_WART) || state.isOf(Blocks.SWEET_BERRY_BUSH)) {
                return Context.FARM;
            }
            if (state.isOf(Blocks.FURNACE) || state.isOf(Blocks.SMOKER)) {
                return Context.KITCHEN;
            }

            Identifier id = Registries.BLOCK.getId(block);
            Context context = switch (id.getNamespace()) {
                case "farmersdelight" -> switch (id.getPath()) {
                    case "cooking_pot", "stove", "skillet", "cutting_board" -> Context.KITCHEN;
                    case "rich_soil_farmland" -> Context.FARM;
                    default -> id.getPath().endsWith("_cabinet") ? Context.FURNITURE : null;
                };
                case "handcrafted", "immersive_furniture" -> Context.FURNITURE;
                case "dustydecorations" -> id.getPath().endsWith("_chair") || id.getPath().endsWith("_shelf")
                        ? Context.FURNITURE : null;
                case "animal_feeding_trough" -> Context.ANIMALS;
                default -> null;
            };
            if (context != null) {
                return context;
            }
        }
        return isBuildingMaterial(player.getMainHandStack()) || isBuildingMaterial(player.getOffHandStack())
                ? Context.BUILDING : null;
    }

    private static boolean isBuildingMaterial(ItemStack stack) {
        return stack.isIn(ItemTags.PLANKS) || stack.isOf(Items.BRICKS) || stack.isOf(Items.BRICK)
                || stack.isOf(Items.STONE_BRICKS);
    }

    private void updateFocus(Context context) {
        if (context == null) {
            focusTicks = 0;
        } else if (context == focus) {
            focusTicks++;
        } else {
            focusTicks = 1;
        }
        focus = context;
    }

    private void suggest(Context context) {
        if (seen.add(context)) {
            pending.add(context);
        }
    }

    private Context takeSuggestion() {
        if (!pending.isEmpty()) {
            suggested = pending.iterator().next();
            pending.remove(suggested);
        }
        return suggested;
    }

    private int lessonIndex(Context context) {
        if (context == null) {
            return -1;
        }
        for (int index = 0; index < lessons.size(); index++) {
            if (lessons.get(index).id().equals(context.lessonId)) {
                return index;
            }
        }
        return -1;
    }
}
