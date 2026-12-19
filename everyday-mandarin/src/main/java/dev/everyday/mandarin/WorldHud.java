package dev.everyday.mandarin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;

final class WorldHud {
    private static final int PAPER = 0xfffff8e9;
    private static final int JADE = 0xff9fe6d2;
    private static final int MUTED = 0xffc7d8d6;
    private static final int GOLD = 0xffffcf86;
    private static final int MAX_BODY = 184;
    private static final int PAD = 9;

    record Position(int center, float y, float scale) {
        static Position fit(int width, int height, int panelWidth, int panelHeight, boolean portrait, boolean subtitles) {
            int right = portrait ? ActionHud.portraitWidth(width, height) + 10 : 8;
            if (subtitles) right = Math.max(right, 96);
            int available = width - right - (subtitles ? 8 : right);
            int bottom = height - 62;
            float room = Math.max(height / 6f, bottom - height / 2f - 8);
            float scale = height >= 480 ? 1.5f : 1;
            scale = Math.min(scale, Math.min(room / panelHeight, (float) available / panelWidth));
            int center = width / 2;
            if (subtitles) center = Math.min(center, (int) (width - right - panelWidth * scale / 2));
            return new Position(center, bottom - panelHeight * scale, scale);
        }
    }

    private WorldHud() {}

    static void draw(DrawContext ctx, WorldCaption caption, ActionLesson action, TutorLanguage language,
                     TeacherPose pose) {
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer font = client.textRenderer;
        boolean portrait = Immersion.portrait();
        if (portrait) ActionHud.corner(ctx, pose);
        boolean tip = action != null && !caption.detail().isEmpty();
        ActionCaption words = action == null ? null : ActionHud.caption(action, tip ? TutorLanguage.ENGLISH : language);
        List<OrderedText> detail = wrap(font, tip ? Immersion.teacher().hint(action) : caption.detail());
        List<OrderedText> meaning = wrap(font, caption.translation());
        boolean choices = caption.left() != null;
        int lineHeight = caption.line().isEmpty() ? 0 : choices ? 13 : 20;
        boolean hasHeader = !caption.heading().isEmpty();
        int body = font.getWidth(caption.line()) * 2;
        int height;
        if (words != null) {
            body = Math.max(words.textWidth(), words.englishWidth());
            height = words.height() + (tip ? 3 : 0);
        } else {
            if (hasHeader) body = choices ? MAX_BODY : Math.max(152, body);
            height = (hasHeader ? 19 : 9) + lineHeight + (choices ? 32 : 0);
        }
        for (var line : detail) body = Math.max(body, font.getWidth(line));
        for (var line : meaning) body = Math.max(body, font.getWidth(line));
        body = Math.min(MAX_BODY, body);
        height += 11 * (detail.size() + meaning.size());
        var pos = Position.fit(ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), body + PAD * 2,
                height, portrait, client.options.getShowSubtitles().getValue());
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(pos.center(), pos.y(), 0);
        matrices.scale(pos.scale(), pos.scale(), 1);
        backdrop(ctx, body / 2 + PAD, height);
        if (words != null) {
            ActionHud.words(ctx, words, 0, 0, body);
            lines(ctx, font, detail, words.height(), GOLD);
        } else {
            if (hasHeader) header(ctx, font, caption, body);
            int y = hasHeader ? 15 : 5;
            if (lineHeight > 0) {
                centered(ctx, font, caption.line(), 0, y + lineHeight / 2f, body,
                        choices ? 1.25f : 2, caption.success() ? JADE : PAPER);
                y += lineHeight;
            }
            y = lines(ctx, font, detail, y + 1, JADE);
            y = lines(ctx, font, meaning, y, MUTED);
            if (choices) {
                int key = Math.min(64, Math.max(font.getWidth(caption.left().key()), font.getWidth(caption.right().key())) + 10);
                choice(ctx, font, caption.left(), key, y);
                choice(ctx, font, caption.right(), key, y + 16);
            }
        }
        matrices.pop();
    }

    private static void backdrop(DrawContext ctx, int half, int height) {
        ctx.fillGradient(-half, 0, half, height, 0xb80a1118, 0xd9091119);
        ctx.fill(-half + 1, -1, half - 1, 0, 0x980a1118);
        ctx.fill(-half + 1, height, half - 1, height + 1, 0xb0091119);
    }

    static void study(DrawContext ctx, ActionLesson lesson, TutorLanguage language, boolean showMeaning,
                      int center, int top, int ticks) {
        boolean portrait = Immersion.portrait();
        if (portrait) {
            var pose = TeacherPose.speaking(ticks, MandarinAudio.mouth());
            ActionHud.teacher(ctx, Immersion.teacher(), pose, center + 65, top + 67, 64);
            center -= 34;
        }
        TutorLanguage reveal = showMeaning || language == TutorLanguage.ENGLISH ? TutorLanguage.ENGLISH
                : language == TutorLanguage.BILINGUAL ? TutorLanguage.CHINESE_FIRST : TutorLanguage.CHINESE_ONLY;
        ActionCaption words = ActionHud.caption(lesson, reveal);
        var teacher = Immersion.teacher();
        String tip = language.englishTask() || showMeaning ? teacher.hint(lesson)
                : teacher == Teacher.MEI ? lesson.example().zh() : "";
        int y = top + 26 - (words.height() + (tip.isEmpty() ? 0 : 14)) / 2;
        ActionHud.words(ctx, words, center, y, MAX_BODY);
        if (!tip.isEmpty()) centered(ctx, MinecraftClient.getInstance().textRenderer, tip, center,
                y + words.height() + 8, MAX_BODY, 1, GOLD);
    }

    private static String shortcut(WorldCaption.Key key) {
        return key == null ? "" : "[" + key.key() + "] " + key.label();
    }

    private static void header(DrawContext ctx, TextRenderer font, WorldCaption caption, int width) {
        String help = shortcut(caption.help());
        String extra = shortcut(caption.extra());
        String controls = (help + "  " + extra).strip();
        int title = font.getWidth(caption.heading());
        int keys = font.getWidth(controls);
        float scale = Math.min(1, (float) width / (title + keys + 8));
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(0, 8 - 4 * scale, 0);
        matrices.scale(scale, scale, 1);
        int half = Math.round(width / (2 * scale));
        ctx.drawText(font, caption.heading(), keys == 0 ? -title / 2 : -half, 0, caption.success() ? JADE : GOLD, false);
        if (keys > 0) ctx.drawText(font, controls, half - keys, 0, MUTED, false);
        matrices.pop();
    }

    private static void choice(DrawContext ctx, TextRenderer font, WorldCaption.Key item, int key, int y) {
        int left = -MAX_BODY / 2;
        ctx.fill(left, y, left + key, y + 14, 0xc3395051);
        ctx.fill(left + key + 1, y, -left, y + 14, 0x4834454b);
        centered(ctx, font, item.key(), left + key / 2f, y + 7, key - 6, 1, JADE);
        centered(ctx, font, item.label(), key / 2f, y + 7, MAX_BODY - key - 8, 1.25f, PAPER);
    }

    private static void centered(DrawContext ctx, TextRenderer font, String text, float x, float y,
                                 int width, float preferred, int color) {
        int measured = font.getWidth(text);
        float size = Math.min(preferred, (float) width / measured);
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(x - measured * size / 2, y - 4 * size, 0);
        matrices.scale(size, size, 1);
        ctx.drawText(font, text, 0, 0, color, false);
        matrices.pop();
    }

    private static List<OrderedText> wrap(TextRenderer font, String text) {
        return text.isEmpty() ? List.of() : font.wrapLines(Text.literal(text), MAX_BODY);
    }

    private static int lines(DrawContext ctx, TextRenderer font, List<OrderedText> lines, int y, int color) {
        for (OrderedText line : lines) {
            ctx.drawText(font, line, -font.getWidth(line) / 2, y, color, false);
            y += 11;
        }
        return y;
    }
}
