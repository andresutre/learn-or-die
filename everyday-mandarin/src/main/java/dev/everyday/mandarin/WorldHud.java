package dev.everyday.mandarin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.toast.Toast;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;

final class WorldHud {
    private static final int PAPER = 0xfff4f0e2;
    private static final int JADE = 0xff8adfb9;
    private static final int MUTED = 0xffbacbc4;
    private static final int RULE = 0xff425b51;
    private static final int PANEL = 0xe013201d;
    private static final int CHOICE = 0xf02a4238;
    private static final int PAD = 4;
    private static final int GAP = 3;
    private static final int MAX_WIDTH = 230;

    private WorldHud() {}

    static void draw(DrawContext ctx, WorldCaption caption) {
        if (caption.ticksLeft() <= 0) {
            return;
        }

        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        int screenWidth = ctx.getScaledWindowWidth();
        int maxWidth = Math.min(MAX_WIDTH, screenWidth * 2 / 3) - 2 * PAD;
        if (maxWidth < 1) {
            return;
        }

        boolean hasHint = !caption.hint().isEmpty();
        boolean hasHeader = !caption.heading().isEmpty() || hasHint;
        boolean hasChoices = !caption.left().isEmpty();
        int headingWidth = font.getWidth(caption.heading());
        int headerWidth = headingWidth + font.getWidth(caption.hint());
        if (hasHint && headingWidth > 0) {
            headerWidth += 2 * GAP;
        }
        int bodyWidth = Math.max(font.getWidth(caption.line()), font.getWidth(caption.detail()));
        int choiceWidth = hasChoices
                ? Math.max(font.getWidth(caption.left()), font.getWidth(caption.right())) + 2 * GAP : 0;
        int choicesWidth = hasChoices ? 2 * choiceWidth + GAP : 0;
        int width = Math.min(maxWidth, Math.max(headerWidth, Math.max(bodyWidth, choicesWidth)));
        if (width == 0) {
            return;
        }

        boolean paired = hasChoices && choicesWidth <= width;
        int chipWidth = paired ? choiceWidth : width;
        List<OrderedText> line = wrap(font, caption.line(), width);
        List<OrderedText> detail = wrap(font, caption.detail(), width);
        List<OrderedText> left = wrap(font, caption.left(), Math.max(1, chipWidth - 2 * GAP));
        List<OrderedText> right = wrap(font, caption.right(), Math.max(1, chipWidth - 2 * GAP));
        int stride = font.fontHeight + 2;
        int leftHeight = left.size() * stride + GAP;
        int rightHeight = right.size() * stride + GAP;
        int height = 2 * PAD + (hasHeader ? stride + 2 : 0) + (line.size() + detail.size()) * stride;
        if (hasChoices) {
            height += GAP + (paired ? Math.max(leftHeight, rightHeight) : leftHeight + GAP + rightHeight);
        }
        int top = 7;
        if ((screenWidth - width) / 2 - PAD < 160) {
            Toast toast = MinecraftClient.getInstance().getToastManager().getToast(Toast.class, Toast.TYPE);
            if (toast != null) top = toast.getHeight() + 2;
        }
        top = Math.max(2, Math.min(top, ctx.getScaledWindowHeight() / 2 - height - 5));

        int x = (screenWidth - width) / 2;
        int center = x + width / 2;
        int y = top + PAD;
        ctx.fill(x - PAD + 1, top + 1, x + width + PAD + 1, top + height + 1, 0x66000000);
        ctx.fill(x - PAD, top, x + width + PAD, top + height, PANEL);
        ctx.fill(x - PAD, top, x + width + PAD, top + 1, caption.success() ? JADE : RULE);
        if (hasHeader) {
            String heading = font.trimToWidth(caption.heading(), width);
            ctx.drawText(font, heading, x, y, JADE, false);
            if (hasHint) {
                int hintWidth = width - headingWidth - (headingWidth > 0 ? GAP : 0);
                if (hintWidth > 0) {
                    String hint = font.trimToWidth(caption.hint(), hintWidth);
                    ctx.drawText(font, hint, x + width - font.getWidth(hint), y, MUTED, false);
                }
            }
            y += stride + 2;
        }
        y = drawLines(ctx, font, line, center, y, caption.success() ? JADE : PAPER);
        y = drawLines(ctx, font, detail, center, y, MUTED);
        if (hasChoices) {
            y += GAP;
            int leftX = paired ? center - choicesWidth / 2 : x;
            drawChoice(ctx, font, left, leftX, y, chipWidth, leftHeight);
            int rightX = paired ? leftX + chipWidth + GAP : x;
            int rightY = paired ? y : y + leftHeight + GAP;
            drawChoice(ctx, font, right, rightX, rightY, chipWidth, rightHeight);
        }
    }

    private static List<OrderedText> wrap(TextRenderer font, String text, int width) {
        return text.isEmpty() ? List.of() : font.wrapLines(Text.literal(text), width);
    }

    private static int drawLines(DrawContext ctx, TextRenderer font, List<OrderedText> lines,
                                 int center, int y, int color) {
        for (OrderedText line : lines) {
            ctx.drawText(font, line, center - font.getWidth(line) / 2, y, color, false);
            y += font.fontHeight + 2;
        }
        return y;
    }

    private static void drawChoice(DrawContext ctx, TextRenderer font, List<OrderedText> lines,
                                   int x, int y, int width, int height) {
        ctx.fill(x, y, x + width, y + height, CHOICE);
        drawLines(ctx, font, lines, x + width / 2, y + GAP / 2, PAPER);
    }
}
