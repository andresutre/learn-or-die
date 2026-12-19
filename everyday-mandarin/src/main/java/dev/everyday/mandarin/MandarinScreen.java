package dev.everyday.mandarin;

import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

public final class MandarinScreen extends Screen {
    private enum Page { MENU, TURN, REPLY, PRACTICE, EXAMPLE }

    private static final int PAPER = 0xfff4f0e2;
    private static final int JADE = 0xff8adfb9;
    private static final int GOLD = 0xfff1cd83;
    private static final int MUTED = 0xffbacbc4;
    private static final int RULE = 0xff425b51;
    private static final int PANEL_HEIGHT = 228;

    private final List<Lesson> lessons;
    private final int suggested;
    private Page page = Page.MENU;
    private int scene;
    private int turn;
    private int reply;
    private int left;
    private int top;
    private int panelWidth;

    public MandarinScreen(List<Lesson> lessons, int suggested) {
        super(Text.literal("Everyday Mandarin"));
        this.lessons = List.copyOf(lessons);
        this.suggested = suggested;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(384, width - 12);
        left = (width - panelWidth) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        switch (page) {
            case MENU -> {
                for (int i = 0; i < lessons.size(); i++) {
                    int index = i;
                    String label = lessons.get(i).title() + (i == suggested ? "  (suggested)" : "");
                    button(42, 75 + i * 36, panelWidth - 56, 24, label, () -> start(index));
                }
                button(panelWidth - 78, 183, 64, 18, "Close", this::close);
            }
            case TURN -> {
                List<Lesson.Line> choices = currentTurn().choices();
                for (int i = 0; i < choices.size(); i++) {
                    int index = i;
                    Lesson.Line line = choices.get(i);
                    ButtonWidget choice = button(14, 133 + i * 23, panelWidth - 28, 21, line.zh(), () -> {
                        reply = index;
                        show(Page.REPLY);
                    });
                    choice.setTooltip(Tooltip.of(Text.literal(line.py() + "\n" + line.en())));
                }
            }
            case REPLY -> {
                boolean correct = reply == currentTurn().correct();
                String action = correct ? (turn + 1 == lesson().turns().size() ? "Speaking practice" : "Next turn") : "Try again";
                button(14, 180, 96, 22, "Conversations", () -> show(Page.MENU));
                button(panelWidth - 130, 180, 116, 22, action, () -> {
                    if (correct) {
                        turn++;
                    }
                    show(turn == lesson().turns().size() ? Page.PRACTICE : Page.TURN);
                });
            }
            case PRACTICE, EXAMPLE -> {
                if (page == Page.PRACTICE) {
                    button(14, 146, panelWidth - 28, 22, "Show an example", () -> show(Page.EXAMPLE));
                } else {
                    button(14, 146, panelWidth - 28, 22, "Try without hints", () -> show(Page.PRACTICE));
                }
                button(14, 178, 100, 24, "Replay scene", () -> start(scene));
                button(panelWidth - 116, 178, 102, 24, "Conversations", () -> show(Page.MENU));
            }
        }
    }

    private ButtonWidget button(int x, int y, int w, int h, String label, Runnable action) {
        return addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run())
                .dimensions(left + x, top + y, w, h).build());
    }

    private void start(int index) {
        scene = index;
        turn = 0;
        show(Page.TURN);
    }

    private void show(Page next) {
        page = next;
        clearAndInit();
    }

    private Lesson lesson() {
        return lessons.get(scene);
    }

    private Lesson.Turn currentTurn() {
        return lesson().turns().get(turn);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0x6806100f, 0xb0040909);
        int right = left + panelWidth;
        int bottom = top + PANEL_HEIGHT;
        ctx.fill(left + 3, top + 3, right + 3, bottom + 3, 0x65000000);
        ctx.fill(left, top, right, bottom, RULE);
        ctx.fillGradient(left + 1, top + 1, right - 1, bottom - 1, 0xff1a302b, 0xff141e1d);
        ctx.fill(left + 1, top + 1, right - 1, top + 3, JADE);
        ctx.fill(left + 1, top + 39, right - 1, top + 40, RULE);
        ctx.fill(left + 1, bottom - 20, right - 1, bottom - 1, 0xff101b19);
        text(ctx, "EVERYDAY MANDARIN", 14, 8, JADE);
        large(ctx, page == Page.MENU ? "Choose a conversation" : lesson().title(), 14, 21, PAPER);

        switch (page) {
            case MENU -> {
                wrapped(ctx, "Say your reply aloud before you click it.", 14, 52, panelWidth - 28, MUTED);
                for (int i = 0; i < lessons.size(); i++) {
                    int y = top + 75 + i * 36;
                    ctx.fill(left + 14, y, left + 38, y + 24, 0xff31443b);
                    ctx.drawItem(icon(lessons.get(i)), left + 18, y + 4);
                }
            }
            case TURN -> {
                progress(ctx);
                Lesson.Turn step = currentTurn();
                int y = utterance(ctx, speakerName(), step.speaker());
                text(ctx, "YOUR GOAL", 14, y + 4, GOLD);
                wrapped(ctx, step.goal(), 14, y + 15, panelWidth - 28, PAPER);
            }
            case REPLY -> {
                progress(ctx);
                Lesson.Turn step = currentTurn();
                boolean correct = reply == step.correct();
                int y = utterance(ctx, "YOU SAID", step.choices().get(reply));
                text(ctx, correct ? "THAT FITS" : "TRY ANOTHER REPLY", 14, y + 7, correct ? JADE : GOLD);
                wrapped(ctx, correct ? step.tip() : step.goal(), 14, y + 22, panelWidth - 28, PAPER);
            }
            case EXAMPLE -> utterance(ctx, "ONE WAY TO SAY IT", lesson().example());
            case PRACTICE -> {
                ctx.drawItem(icon(lesson()), right - 32, top + 16);
                text(ctx, "SCENE COMPLETE", 14, 58, JADE);
                large(ctx, "Say it out loud", 14, 78, PAPER);
                wrapped(ctx, lesson().practice(), 14, 102, panelWidth - 28, PAPER);
            }
        }

        text(ctx, "World stays live", 14, PANEL_HEIGHT - 14, MUTED);
        String help = page == Page.TURN ? "Hover for hints  /  Esc to close" : "Esc to close";
        text(ctx, help, panelWidth - 14 - textRenderer.getWidth(help), PANEL_HEIGHT - 14, MUTED);
        super.render(ctx, mouseX, mouseY, delta);
    }

    private int utterance(DrawContext ctx, String label, Lesson.Line line) {
        text(ctx, label, 19, 47, JADE);
        large(ctx, line.zh(), 19, 59, PAPER);
        int y = wrapped(ctx, line.py(), 19, 75, panelWidth - 38, GOLD);
        y = wrapped(ctx, line.en(), 19, y + 2, panelWidth - 38, MUTED);
        ctx.fill(left + 12, top + 47, left + 14, top + y - 1, RULE);
        return y;
    }

    private void progress(DrawContext ctx) {
        String label = "Turn " + (turn + 1) + " / " + lesson().turns().size();
        text(ctx, label, panelWidth - 14 - textRenderer.getWidth(label), 21, GOLD);
    }

    private String speakerName() {
        return switch (lesson().id()) {
            case "market" -> "FRUIT SELLER";
            case "cafe" -> "COUNTER STAFF";
            case "directions" -> "PASSERBY";
            default -> "SPEAKER";
        };
    }

    private ItemStack icon(Lesson item) {
        return switch (item.id()) {
            case "market" -> Items.APPLE.getDefaultStack();
            case "cafe" -> Items.BOWL.getDefaultStack();
            case "directions" -> Items.COMPASS.getDefaultStack();
            default -> Items.BOOK.getDefaultStack();
        };
    }

    private void text(DrawContext ctx, String value, int x, int y, int color) {
        ctx.drawText(textRenderer, value, left + x, top + y, color, false);
    }

    private void large(DrawContext ctx, String value, int x, int y, int color) {
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(left + x, top + y, 0);
        matrices.scale(1.25f, 1.25f, 1);
        ctx.drawText(textRenderer, value, 0, 0, color, false);
        matrices.pop();
    }

    private int wrapped(DrawContext ctx, String value, int x, int y, int maxWidth, int color) {
        for (OrderedText line : textRenderer.wrapLines(Text.literal(value), maxWidth)) {
            ctx.drawText(textRenderer, line, left + x, top + y, color, false);
            y += 10;
        }
        return y;
    }
}
