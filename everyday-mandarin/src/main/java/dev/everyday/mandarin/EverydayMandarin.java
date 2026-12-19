package dev.everyday.mandarin;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.EnumSet;
import java.util.List;

public final class EverydayMandarin implements ClientModInitializer {
    private enum Context {
        TRADE("market"),
        EAT("cafe"),
        RIDE("directions");

        private final String lessonId;

        Context(String lessonId) {
            this.lessonId = lessonId;
        }
    }

    private final EnumSet<Context> seen = EnumSet.noneOf(Context.class);
    private List<Lesson> lessons;
    private KeyBinding openLessons;
    private int suggested = -1;
    private boolean suggestionHintPending;
    private boolean joinHintPending = true;

    @Override
    public void onInitializeClient() {
        lessons = Lesson.load();
        openLessons = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.everyday_mandarin.open_lessons", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_HOME,
                "key.categories.everyday_mandarin"));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            seen.clear();
            suggested = -1;
            suggestionHintPending = false;
            joinHintPending = true;
        });
    }

    private void onTick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player != null && client.world != null) {
            if (client.currentScreen instanceof MerchantScreen) {
                suggest(Context.TRADE);
            } else if (player.isUsingItem() && player.getActiveItem().isFood()
                    && player.getItemUseTimeLeft() > 0 && player.getItemUseTimeLeft() <= 2) {
                suggest(Context.EAT);
            } else if (player.hasVehicle()) {
                suggest(Context.RIDE);
            }
        }

        while (openLessons.wasPressed()) {
            if (client.currentScreen == null && player != null && client.world != null) {
                client.setScreen(new MandarinScreen(lessons, suggested));
                suggested = -1;
                suggestionHintPending = false;
                joinHintPending = false;
            }
        }

        if (client.currentScreen != null || player == null || client.world == null || openLessons.isUnbound()
                || (!suggestionHintPending && !joinHintPending)) {
            return;
        }

        Text key = openLessons.getBoundKeyLocalizedText();
        if (suggestionHintPending) {
            client.inGameHud.setOverlayMessage(Text.translatable(
                    "message.everyday_mandarin.suggestion", lessons.get(suggested).title(), key), false);
            suggestionHintPending = false;
            joinHintPending = false;
        } else {
            client.inGameHud.setOverlayMessage(Text.translatable("message.everyday_mandarin.join", key), false);
            joinHintPending = false;
        }
    }

    private void suggest(Context context) {
        if (!seen.add(context)) {
            return;
        }

        for (int index = 0; index < lessons.size(); index++) {
            if (lessons.get(index).id().equals(context.lessonId)) {
                suggested = index;
                suggestionHintPending = true;
                return;
            }
        }
    }
}
