package dev.everyday.mandarin;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class EverydayMandarin implements ClientModInitializer {
    private final WorldSense sense = new WorldSense();
    private final ActionDetector actions = new ActionDetector();
    private final WorldPace pace = new WorldPace();
    private List<Lesson> lessons;
    private ReviewBook progress;
    private KeyBinding openLessons;
    private WorldConversation conversation;
    private ClientWorld world;
    private boolean joinHint = true;

    @Override
    public void onInitializeClient() {
        Immersion.init();
        actions.register();
        MandarinItems.register();
        lessons = Lesson.load();
        progress = ReviewBook.load(FabricLoader.getInstance().getConfigDir().resolve("everyday-mandarin.json"));
        openLessons = binding("open_lessons", GLFW.GLFW_KEY_HOME);
        conversation = new WorldConversation(binding("reply_left", GLFW.GLFW_KEY_INSERT),
                binding("reply_right", GLFW.GLFW_KEY_END), binding("help", GLFW.GLFW_KEY_BACKSLASH),
                binding("speak", GLFW.GLFW_KEY_UNKNOWN), openLessons);

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClient() && player == MinecraftClient.getInstance().player && entity instanceof LivingEntity) {
                sense.attacked();
            }
            return ActionResult.PASS;
        });
        HudRenderCallback.EVENT.register((ctx, delta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (conversation.busy() && visible(client)) conversation.draw(ctx);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            reset(null);
            joinHint = true;
            MandarinAudio.stop();
        });
    }

    private static KeyBinding binding(String id, int key) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.everyday_mandarin." + id,
                InputUtil.Type.KEYSYM, key, "key.categories.everyday_mandarin"));
    }

    private void reset(ClientWorld next) {
        world = next;
        conversation.stop();
        pace.reset();
        sense.reset();
        actions.reset();
        Immersion.clearRecentEvent();
    }

    private static boolean visible(MinecraftClient client) {
        return client.currentScreen == null && client.getOverlay() == null && !client.options.hudHidden
                && client.isWindowFocused() && client.player != null && client.player.isAlive()
                && !client.player.isSleeping() && !client.player.isSpectator();
    }

    private void onTick(MinecraftClient client) {
        MandarinAudio.tick();
        if (world != client.world) reset(client.world);
        boolean inWorld = world != null && client.player != null;
        while (openLessons.wasPressed()) {
            if (inWorld && client.currentScreen == null) {
                conversation.stop();
                pace.dismiss();
                client.setScreen(new MandarinScreen(lessons, progress));
                joinHint = false;
            }
        }
        if (!inWorld || Immersion.pace() == Immersion.Pace.OFF) {
            actions.reset();
            Immersion.clearRecentEvent();
            conversation.tick(false, pace);
            pace.dismiss();
            return;
        }

        WorldSense.Sample sample = sense.sample(client);
        boolean visible = visible(client);
        boolean blocked = !client.isWindowFocused() || client.options.hudHidden || !client.player.isAlive()
                || client.player.isSpectator() || client.currentScreen instanceof MandarinScreen;
        if (blocked) {
            actions.reset();
            pace.dismiss();
            conversation.tick(false, pace);
            return;
        }
        if (sample.event() != null && !sample.danger()) Immersion.observeEvent(sample.event());
        boolean allowed = visible && !sample.danger();
        conversation.tick(allowed, pace);
        String id = actions.poll();
        if (allowed && id != null && Immersion.actions() && conversation.canNarrate()) {
            ActionLesson lesson = ActionLesson.find(id);
            if (lesson != null && pace.narrate(id, Immersion.pace())) conversation.narrate(lesson);
        }
        WorldEvent event = pace.tick(sample.event(), sample.danger(), visible && !conversation.busy(),
                sample.active(), Immersion.pace().seconds);
        if (event != null) {
            conversation.begin(event, pace);
        }
        if (joinHint && visible && !sample.danger() && !openLessons.isUnbound()) {
            joinHint = false;
            int due = progress.due(lessons, System.currentTimeMillis()).size();
            Text key = openLessons.getBoundKeyLocalizedText();
            Text tip = switch (due) {
                case 0 -> Text.translatable("message.everyday_mandarin.join", key);
                case 1 -> Text.translatable("message.everyday_mandarin.join_due_one", key);
                default -> Text.translatable("message.everyday_mandarin.join_due", key, due);
            };
            client.inGameHud.setOverlayMessage(tip, false);
        }
    }
}
