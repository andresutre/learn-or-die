package dev.everyday.mandarin;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import static dev.everyday.mandarin.TeacherPose.*;

final class ActionHud {
    private static final Identifier TEACHER = new Identifier("everyday_mandarin", "textures/gui/teacher.png");
    private static final Identifier FRAME = new Identifier("everyday_mandarin", "textures/gui/dialogue.png");
    private static final Identifier PLAIN = new Identifier("everyday_mandarin", "textures/gui/dialogue_plain.png");

    private record Layout(ActionLesson lesson, TutorLanguage language, TextRenderer font, ActionCaption caption) {}
    private static Layout layout;

    private ActionHud() {}

    static void frame(DrawContext ctx, boolean portrait, TeacherPose pose, int height) {
        int width = portrait ? 256 : 192;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        ctx.drawTexture(portrait ? FRAME : PLAIN, 0, 0, width, height, 0, 0, width * 3, 204, width * 3, 204);
        RenderSystem.disableBlend();
        if (!portrait) return;
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(186, height - 85, 0);
        matrices.scale((float) 66 / WIDTH, (float) 82 / (HEIGHT - 2), 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        ctx.drawTexture(TEACHER, 0, 0, pose.eyesX(), pose.y() + 1, WIDTH, SPLIT - 1, SHEET_WIDTH, SHEET_HEIGHT);
        ctx.drawTexture(TEACHER, 0, SPLIT - 1, pose.mouthX(), pose.y() + SPLIT, WIDTH, HEIGHT - SPLIT - 1,
                SHEET_WIDTH, SHEET_HEIGHT);
        RenderSystem.disableBlend();
        matrices.pop();
    }

    static void words(DrawContext ctx, ActionLesson lesson, TutorLanguage language) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        if (layout == null || layout.lesson() != lesson || layout.language() != language || layout.font() != font) {
            layout = new Layout(lesson, language, font,
                    ActionCaption.of(lesson.line(), lesson.verb(), language, font::getWidth));
        }
        ActionCaption caption = layout.caption();
        var matrices = ctx.getMatrices();
        int start = -caption.textWidth() / 2;
        float scale = Math.min(1, 166f / Math.max(caption.textWidth(), caption.englishWidth()));
        matrices.push();
        matrices.translate(96, 41 - caption.height() * scale / 2, 0);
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
