package dev.everyday.mandarin;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;

import static dev.everyday.mandarin.TeacherPose.*;

final class ActionHud {
    private static final Identifier TEACHER = new Identifier("everyday_mandarin", "textures/gui/teacher.png");

    private record Layout(ActionLesson lesson, TutorLanguage language, TextRenderer font, ActionCaption caption) {}
    private static Layout layout;

    private ActionHud() {}

    static int portraitWidth(int width, int height) {
        return Math.max(0, Math.min(Math.min(96, height / 5), width / 2 - 128));
    }

    static void corner(DrawContext ctx, TeacherPose pose) {
        MinecraftClient client = MinecraftClient.getInstance();
        int width = ctx.getScaledWindowWidth();
        int height = ctx.getScaledWindowHeight();
        int size = portraitWidth(width, height);
        boolean offhand = client.player != null && client.player.getMainArm() == Arm.LEFT
                && !client.player.getOffHandStack().isEmpty();
        int clearance = client.options.getShowSubtitles().getValue() ? 80 : offhand ? 26 : 0;
        teacher(ctx, pose, width - size - 4, height - clearance, size);
    }

    static void teacher(DrawContext ctx, TeacherPose pose, int left, int bottom, int size) {
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(left, bottom - size * 5 / 4f, 0);
        matrices.scale((float) size / WIDTH, size * 1.25f / (HEIGHT - 2), 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        ctx.drawTexture(TEACHER, 0, 0, pose.eyesX(), pose.y() + 1, WIDTH, SPLIT - 1, SHEET_WIDTH, SHEET_HEIGHT);
        ctx.drawTexture(TEACHER, 0, SPLIT - 1, pose.mouthX(), pose.y() + SPLIT, WIDTH, HEIGHT - SPLIT - 1,
                SHEET_WIDTH, SHEET_HEIGHT);
        RenderSystem.disableBlend();
        matrices.pop();
    }

    static ActionCaption caption(ActionLesson lesson, TutorLanguage language) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        if (layout == null || layout.lesson() != lesson || layout.language() != language || layout.font() != font) {
            layout = new Layout(lesson, language, font,
                    ActionCaption.of(lesson.line(), lesson.verb(), language, font::getWidth));
        }
        return layout.caption();
    }

    static void words(DrawContext ctx, ActionCaption caption, int center, int top, int width) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        var matrices = ctx.getMatrices();
        int start = -caption.textWidth() / 2;
        float scale = Math.min(1, (float) width / Math.max(caption.textWidth(), caption.englishWidth()));
        matrices.push();
        matrices.translate(center, top + caption.height() * (1 - scale) / 2, 0);
        matrices.scale(scale, scale, 1);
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
}
