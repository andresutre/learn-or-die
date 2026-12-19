package dev.everyday.mandarin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;

final class WorldHud {
    private static final int PAPER = 0xfffff3dd;
    private static final int JADE = 0xff91ebd0;
    private static final int GOLD = 0xffffd78d;
    private static final int MUTED = 0xffc7d9de;
    private static final int INK = 0xff102733;
    private static final int CENTER = 96;
    private static final int BODY = 166;

    record Position(float x, float y, float scale) {
        static Position fit(int width, int height, int panelHeight, boolean portrait, boolean subtitles) {
            int panelWidth = portrait ? 256 : 192;
            int bottom = height - 61;
            float space = Math.max(height / 6f, bottom - height / 2f - 8);
            float scale = Math.min(1.75f, Math.min(height / 270f, space / panelHeight));
            scale = Math.min(scale, (width - 16f) / panelWidth);
            float x = (width - panelWidth * scale) / 2;
            if (subtitles) {
                float shift = portrait ? Math.min(68, 58 * scale - 8) : 68;
                x = Math.max(6, x - shift);
            }
            return new Position(x, bottom - panelHeight * scale, scale);
        }
    }

    private WorldHud() {}

    static void draw(DrawContext ctx, WorldCaption caption, ActionLesson action, TutorLanguage language,
                     TeacherPose pose) {
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer font = client.textRenderer;
        boolean portrait = Immersion.portrait();
        boolean showTip = action != null && !caption.detail().isEmpty();
        List<OrderedText> detail = action == null ? wrap(font, caption.detail()) : List.of();
        List<OrderedText> meaning = wrap(font, caption.translation());
        boolean choices = caption.left() != null;
        int height = 68;
        if (choices && !caption.line().isEmpty()) height += 10 * detail.size();
        if (!choices && detail.size() + meaning.size() > 2) height += 10 * (detail.size() + meaning.size() - 2);
        var position = Position.fit(ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), height, portrait,
                client.options.getShowSubtitles().getValue());
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(position.x(), position.y(), 0);
        matrices.scale(position.scale(), position.scale(), 1);
        ActionHud.frame(ctx, portrait, pose, height);
        if (showTip) {
            centered(ctx, font, action.tip(), 8, GOLD, 1);
        } else {
            header(ctx, font, caption, pose.mouth());
        }
        if (action != null) {
            ActionHud.words(ctx, action, showTip ? TutorLanguage.ENGLISH : language);
        } else if (choices) {
            choices(ctx, font, caption, detail);
        } else {
            int lines = detail.size() + meaning.size();
            int y = 41 - Math.min(2, lines) * 6 - 8;
            centered(ctx, font, caption.line(), y, caption.success() ? JADE : PAPER, 1.8f);
            int next = lines(ctx, font, detail, y + 20, JADE);
            lines(ctx, font, meaning, next + 1, MUTED);
        }
        matrices.pop();
    }

    static void study(DrawContext ctx, ActionLesson lesson, TutorLanguage language, boolean showMeaning,
                      int center, int top, int ticks) {
        boolean portrait = Immersion.portrait();
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(center - (portrait ? 128 : 96), top, 0);
        ActionHud.frame(ctx, portrait, TeacherPose.speaking(ticks, MandarinAudio.mouth()), 68);
        boolean tip = language.englishTask() || showMeaning;
        centered(ctx, MinecraftClient.getInstance().textRenderer, tip ? lesson.tip() : lesson.verb(), 8, GOLD, 1);
        TutorLanguage reveal = showMeaning || language == TutorLanguage.ENGLISH ? TutorLanguage.ENGLISH
                : language == TutorLanguage.BILINGUAL ? TutorLanguage.CHINESE_FIRST : TutorLanguage.CHINESE_ONLY;
        ActionHud.words(ctx, lesson, reveal);
        matrices.pop();
    }

    private static void header(DrawContext ctx, TextRenderer font, WorldCaption caption, int mouth) {
        int color = caption.success() ? JADE : GOLD;
        if (caption.success()) {
            for (int i = 0; i < 4; i++) ctx.fill(14 + i, 10 + i, 16 + i, 12 + i, JADE);
            for (int i = 0; i < 7; i++) ctx.fill(18 + i, 12 - i, 20 + i, 14 - i, JADE);
        } else {
            for (int i = 0; i < 5; i++) {
                int bar = i == 2 ? 3 + mouth : i == 1 || i == 3 ? 2 + mouth / 2 : 1;
                ctx.fill(13 + i * 3, 11 - bar, 15 + i * 3, 12 + bar, JADE);
            }
        }
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(30, 7, 0);
        int help = shortcutWidth(font, caption.help());
        int extra = shortcutWidth(font, caption.extra());
        int total = font.getWidth(caption.heading()) + help + extra;
        float scale = Math.min(1, 150f / total);
        matrices.translate(0, 4 * (1 - scale), 0);
        matrices.scale(scale, scale, 1);
        ctx.drawText(font, caption.heading(), 0, 0, color, false);
        int end = Math.round(150 / scale);
        shortcut(ctx, font, caption.help(), end - extra);
        shortcut(ctx, font, caption.extra(), end);
        matrices.pop();
    }

    private static int shortcutWidth(TextRenderer font, WorldCaption.Key item) {
        if (item == null) return 0;
        return font.getWidth(item.key()) + font.getWidth(item.label()) + 17;
    }

    private static void shortcut(DrawContext ctx, TextRenderer font, WorldCaption.Key item, int end) {
        if (item == null) return;
        int label = end - font.getWidth(item.label());
        int left = label - font.getWidth(item.key()) - 9;
        ctx.fill(left, -2, label - 3, 10, 0xff42626a);
        ctx.fill(left + 1, -1, label - 4, 9, 0xff213e47);
        ctx.drawText(font, item.key(), left + 3, 0, PAPER, false);
        ctx.drawText(font, item.label(), label, 0, MUTED, false);
    }

    private static void choices(DrawContext ctx, TextRenderer font, WorldCaption caption, List<OrderedText> detail) {
        boolean prompt = !caption.line().isEmpty();
        int y = 21;
        if (prompt) {
            centered(ctx, font, caption.line(), 19, PAPER, 1.1f);
            y = lines(ctx, font, detail, 31, JADE) + 1;
        }
        int height = prompt ? 14 : 18;
        int key = Math.min(62, Math.max(font.getWidth(caption.left().key()), font.getWidth(caption.right().key())) + 8);
        choice(ctx, font, caption.left(), key, y, height);
        choice(ctx, font, caption.right(), key, y + height + 2, height);
    }

    private static void choice(DrawContext ctx, TextRenderer font, WorldCaption.Key item, int key, int y, int height) {
        int x = CENTER - BODY / 2;
        ctx.fill(x, y, x + BODY, y + height, 0xff244149);
        ctx.fill(x, y + height - 1, x + BODY, y + height, 0xff3f6770);
        ctx.fill(x + 2, y + 2, x + key + 2, y + height - 2, JADE);
        float scale = Math.min(1, (key - 6f) / font.getWidth(item.key()));
        text(ctx, font, item.key(), x + 2 + key / 2f, y + height / 2f, scale, INK);
        float size = Math.min(height == 14 ? 1f : 1.25f, (BODY - key - 10f) / font.getWidth(item.label()));
        text(ctx, font, item.label(), CENTER + key / 2f, y + height / 2f, size, PAPER);
    }

    private static void text(DrawContext ctx, TextRenderer font, String text, float x, float y, float scale, int color) {
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(x - font.getWidth(text) * scale / 2, y - 4 * scale, 0);
        matrices.scale(scale, scale, 1);
        ctx.drawText(font, text, 0, 0, color, false);
        matrices.pop();
    }

    private static void centered(DrawContext ctx, TextRenderer font, String text, int top, int color, float size) {
        float scale = Math.min(size, (float) BODY / font.getWidth(text));
        text(ctx, font, text, CENTER, top + 4 * size, scale, color);
    }

    private static List<OrderedText> wrap(TextRenderer font, String text) {
        return text.isEmpty() ? List.of() : font.wrapLines(Text.literal(text), BODY);
    }

    private static int lines(DrawContext ctx, TextRenderer font, List<OrderedText> lines, int y, int color) {
        for (OrderedText line : lines) {
            ctx.drawText(font, line, CENTER - font.getWidth(line) / 2, y, color, false);
            y += 10;
        }
        return y;
    }
}
