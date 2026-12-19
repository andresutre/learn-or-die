package dev.everyday.mandarin;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;

import static dev.everyday.mandarin.TeacherPose.*;

final class ActionHud {
    private static final Identifier TEACHER = new Identifier("everyday_mandarin", "textures/gui/teacher.png");
    private static final int PAD = 10;
    private static final int HOTBAR_CLEARANCE = FabricLoader.getInstance().isModLoaded("inventoryhud") ? 124 : 96;

    private record Layout(ActionLesson lesson, TutorLanguage language, TextRenderer font, ActionCaption caption) {}
    private static Layout layout;

    private ActionHud() {}

    static void draw(DrawContext ctx, ActionLesson lesson, TutorLanguage language, boolean portrait) {
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer font = client.textRenderer;
        if (layout == null || layout.lesson() != lesson || layout.language() != language || layout.font() != font) {
            layout = new Layout(lesson, language, font,
                    ActionCaption.of(lesson.line(), lesson.verb(), language, font::getWidth));
        }
        ActionCaption caption = layout.caption();
        int screenWidth = ctx.getScaledWindowWidth();
        int screenHeight = ctx.getScaledWindowHeight();
        int width = Math.max(caption.textWidth(), caption.englishWidth()) + 2 * PAD;
        int side = client.options.getShowSubtitles().getValue() ? 76 : 56;
        if (portrait) side = Math.max(side, teacherWidth(screenWidth, screenHeight) + 8);
        int available = screenWidth - 2 * side;
        float scale = screenHeight >= 430 ? 2 : screenHeight >= 320 ? 1.5f : 1;
        scale = Math.min(scale, Math.max(1, available) / (float) width);
        int center = screenWidth / 2;
        int top = screenHeight - 62 - Math.round(scale * caption.height());
        int left = center - Math.round(scale * width / 2);
        int right = center + Math.round(scale * width / 2);
        panel(ctx, left, top, right, screenHeight - 62);

        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(center, top, 0);
        matrices.scale(scale, scale, 1);
        int start = -caption.textWidth() / 2;
        for (ActionCaption.Word word : caption.words()) {
            if (!word.pinyin().isEmpty()) {
                ctx.drawText(font, word.pinyin(), start + word.pinyinX(), 24, word.color(), false);
            }
        }
        if (!caption.english().isEmpty()) {
            ctx.drawText(font, caption.english(), -caption.englishWidth() / 2, 36, 0xffc7d8d6, false);
        }
        matrices.translate(start, 4, 0);
        matrices.scale(2, 2, 1);
        for (ActionCaption.Word word : caption.words()) {
            matrices.push();
            matrices.translate(word.hanziX() / 2f, 0, 0);
            ctx.drawText(font, word.hanzi(), 0, 0, word.color(), false);
            matrices.pop();
        }
        matrices.pop();
    }

    private static void panel(DrawContext ctx, int x, int y, int right, int bottom) {
        ctx.fill(x + 2, y + 3, right - 2, bottom + 2, 0x660a101a);
        ctx.fill(x + 2, y, right - 2, bottom, 0xe516212c);
        ctx.fill(x, y + 2, x + 2, bottom - 2, 0xed16212c);
        ctx.fill(right - 2, y + 2, right, bottom - 2, 0xed16212c);
        ctx.fill(x + 3, y, right - 3, y + 1, 0xff5d978f);
        ctx.fill(x + 3, bottom - 1, right - 3, bottom, 0xff385859);
        ctx.fill(x + 1, y + 1, x + 4, y + 3, 0xffffce7b);
        ctx.fill(right - 4, y + 1, right - 1, y + 3, 0xffffce7b);
    }

    private static int teacherWidth(int width, int height) {
        int preferred = height >= 480 ? 128 : height >= 360 ? 96 : 64;
        return Math.min(preferred, Math.max(32, width / 2 - HOTBAR_CLEARANCE));
    }

    static void teacher(DrawContext ctx, TeacherPose pose) {
        int width = ctx.getScaledWindowWidth();
        int height = ctx.getScaledWindowHeight();
        int w = teacherWidth(width, height);
        int h = w * 5 / 4;
        var client = MinecraftClient.getInstance();
        boolean offhand = client.player != null && !client.player.getOffHandStack().isEmpty()
                && client.player.getMainArm() == Arm.LEFT;
        int clearance = client.options.getShowSubtitles().getValue() ? 80 : offhand ? 26 : 0;
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(width - w - 3, height - clearance - h, 0);
        matrices.scale((float) w / WIDTH, (float) h / (HEIGHT - 2), 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        ctx.drawTexture(TEACHER, 0, 0, pose.eyesX(), pose.y() + 1, WIDTH, SPLIT - 1, SHEET_WIDTH, SHEET_HEIGHT);
        ctx.drawTexture(TEACHER, 0, SPLIT - 1, pose.mouthX(), pose.y() + SPLIT, WIDTH, HEIGHT - SPLIT - 1,
                SHEET_WIDTH, SHEET_HEIGHT);
        RenderSystem.disableBlend();
        matrices.pop();
    }
}
