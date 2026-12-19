package dev.everyday.mandarin;

import java.time.LocalDate;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

final class ImmersionScreen extends Screen {
    private static final int PAPER = 0xfff4f0e2;
    private static final int JADE = 0xff8adfb9;
    private static final int GOLD = 0xfff1cd83;
    private static final int MUTED = 0xffbacbc4;
    private static final int RULE = 0xff425b51;
    private static final int HEIGHT = 228;

    private enum Page {
        HOME("沉浸练习  Immersion"), RESCUE("没听懂？  Ask for help"),
        PROGRESS("我的进度  Progress"), SETTINGS("练习设置  Settings"), TEACHERS("选老师  Choose a teacher");
        final String title;
        Page(String title) { this.title = title; }
    }

    private final MandarinScreen parent;
    private Page page = Page.HOME;
    private int x, y, w;
    private int phrase;
    private boolean explain;

    ImmersionScreen(MandarinScreen parent) {
        super(Text.literal("Mandarin immersion"));
        this.parent = parent;
    }

    @Override public boolean shouldPause() { return false; }

    private void open(Page next) {
        MandarinAudio.stop();
        page = next;
        clearAndInit();
    }

    private void listen(String category) {
        client.setScreen(new ListeningScreen(this, category));
    }

    @Override protected void init() {
        w = Math.min(374, width - 12);
        x = (width - w) / 2;
        y = (height - HEIGHT) / 2;
        int half = (w - 33) / 2;
        button(w - 76, 11, 62, "Back", this::close);
        switch (page) {
            case HOME -> {
                button(14, 48, w - 28, "每日听力   Daily mix   ·   5", () -> listen("daily"));
                button(14, 76, half, "物品  Objects", () -> listen("objects"));
                button(19 + half, 76, half, "数字  Numbers", () -> listen("numbers"));
                button(14, 102, half, "时间  Time", () -> listen("time"));
                button(19 + half, 102, half, "声调  Tones", () -> listen("tones"));
                button(14, 137, half, "求助  Ask for help", () -> {
                    open(Page.RESCUE);
                    MandarinAudio.play(line(), false);
                });
                button(19 + half, 137, half, "今日挑战  Challenge", () -> parent.challenge(
                        Math.floorMod(LocalDate.now().toEpochDay(), parent.lessonCount())))
                        .setTooltip(Tooltip.of(Text.literal("Try a new situation aloud. Check an example only when ready.")));
                button(14, 164, half, "进度  Progress", () -> open(Page.PROGRESS));
                button(19 + half, 164, half, "设置  Settings", () -> open(Page.SETTINGS));
            }
            case RESCUE -> {
                button(14, 128, half, "重听  Replay", () -> MandarinAudio.play(line(), false));
                button(19 + half, 128, half, "慢速  Slow", () -> MandarinAudio.play(line(), true));
                button(14, 156, half, explain ? "隐藏  Hide" : "解释  Meaning", () -> {
                    explain = !explain;
                    clearAndInit();
                });
                button(19 + half, 156, half, "下一句  Next", () -> {
                    phrase = (phrase + 1) % Recovery.PHRASES.size();
                    explain = false;
                    clearAndInit();
                    MandarinAudio.play(line(), false);
                });
            }
            case SETTINGS -> {
                setting(14, 43, half, Immersion.Setting.ACTIONS).setTooltip(Tooltip.of(Text.literal(
                        "Describe what you do in Chinese. Use the tutor language setting to fade translations.")));
                setting(19 + half, 43, half, Immersion.Setting.PORTRAIT);
                setting(14, 68, half, Immersion.Setting.LISTEN);
                setting(19 + half, 68, half, Immersion.Setting.CUES);
                setting(14, 93, half, Immersion.Setting.LABELS);
                setting(19 + half, 93, half, Immersion.Setting.PINYIN).active = Immersion.labels();
                setting(14, 118, w - 28, Immersion.Setting.PACE).setTooltip(Tooltip.of(Text.literal(
                        "Time between questions. Action captions can appear sooner. Listen only skips questions. Off hides all world prompts.")));
                button(14, 143, half, "Teacher · " + Immersion.teacher().name, () -> open(Page.TEACHERS));
                setting(19 + half, 143, half, Immersion.Setting.VOICE);
                setting(14, 168, w - 28, Immersion.Setting.GUIDANCE).setTooltip(Tooltip.of(Text.literal(
                        "Show a Chinese clue if you pause. Waiting never sends a message.")));
            }
            case TEACHERS -> {
                teacherCard(Teacher.MEI, 14, half);
                teacherCard(Teacher.LIN, 19 + half, half);
            }
            case PROGRESS -> {}
        }
    }

    private Lesson.Line line() { return Immersion.cue(Recovery.PHRASES.get(phrase)); }

    private void teacherCard(Teacher teacher, int dx, int size) {
        String title = teacher.title + "  " + teacher.name;
        var sample = ActionLesson.find("chop");
        var line = teacher == Teacher.MEI ? sample.example() : sample.line();
        addDrawableChild(new ButtonWidget(x + dx, y + 46, size, 140, Text.literal(title), b -> {
            Immersion.chooseTeacher(teacher);
            MandarinAudio.play(line, false);
        }, narration -> narration.get()) {
            @Override protected void renderButton(DrawContext ctx, int mx, int my, float delta) {
                int l = getX(), t = getY(), center = l + size / 2;
                boolean selected = Immersion.teacher() == teacher;
                boolean hover = isHovered() || isFocused();
                ctx.fill(l, t, l + size, t + height, selected ? JADE : hover ? PAPER : RULE);
                ctx.fill(l + 1, t + 1, l + size - 1, t + height - 1, hover ? 0xff293f38 : 0xff12221f);
                int mouth = selected ? MandarinAudio.mouth() : 0;
                var pose = TeacherPose.speaking(client.inGameHud.getTicks(), mouth);
                ActionHud.teacher(ctx, teacher, pose, center - 34, t + 88, 68);
                ctx.fill(l + 1, t + 88, l + size - 1, t + 89, selected ? JADE : RULE);
                if (selected) ctx.drawText(textRenderer, "Active", l + 5, t + 5, JADE, false);
                ctx.drawText(textRenderer, title, center - textRenderer.getWidth(title) / 2, t + 95, PAPER, false);
                ctx.drawText(textRenderer, teacher.focus, center - textRenderer.getWidth(teacher.focus) / 2, t + 110, MUTED, false);
                ctx.drawText(textRenderer, line.zh(), center - textRenderer.getWidth(line.zh()) / 2, t + 124, GOLD, false);
            }
        });
    }

    private ButtonWidget setting(int x, int y, int width, Immersion.Setting setting) {
        return button(x, y, width, Immersion.label(setting), () -> {
            Immersion.cycle(setting);
            clearAndInit();
        });
    }

    private ButtonWidget button(int dx, int dy, int size, String label, Runnable action) {
        int height = page == Page.SETTINGS ? 19 : 21;
        return addDrawableChild(new ButtonWidget(x + dx, y + dy, size, height, Text.literal(label),
                b -> action.run(), narration -> narration.get()) {
            @Override protected void renderButton(DrawContext ctx, int mx, int my, float delta) {
                int l = getX(), t = getY();
                boolean highlight = active && (isHovered() || isFocused());
                boolean primary = page == Page.HOME && dy == 48;
                ctx.fill(l, t, l + size, t + height, highlight ? PAPER : primary ? JADE : RULE);
                ctx.fill(l + 1, t + 1, l + size - 1, t + height - 1,
                        primary ? highlight ? 0xffb7f4d8 : JADE : highlight ? 0xff355146 : 0xff253a32);
                ctx.drawText(textRenderer, getMessage(), l + (size - textRenderer.getWidth(getMessage())) / 2,
                        t + (height - textRenderer.fontHeight) / 2, primary ? 0xff10231b : active ? PAPER : MUTED, false);
            }
        });
    }

    @Override public void close() {
        if (page == Page.HOME) client.setScreen(parent);
        else if (page == Page.TEACHERS) open(Page.SETTINGS);
        else open(Page.HOME);
    }

    @Override public void removed() {
        MandarinAudio.stop();
        super.removed();
    }

    @Override public void render(DrawContext ctx, int mx, int my, float delta) {
        ctx.fillGradient(0, 0, width, height, 0x6806100f, 0xbd040909);
        ctx.fill(x + 3, y + 3, x + w + 3, y + HEIGHT + 3, 0x76000000);
        ctx.fill(x, y, x + w, y + HEIGHT, RULE);
        ctx.fillGradient(x + 1, y + 1, x + w - 1, y + HEIGHT - 1, 0xff20362e, 0xff131e1c);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 3, JADE);
        ctx.fill(x + 1, y + 39, x + w - 1, y + 40, RULE);
        label(ctx, "EVERYDAY MANDARIN", 14, 8, JADE);
        label(ctx, page.title, 14, 22, PAPER);
        switch (page) {
            case HOME -> {
                ctx.fill(x + 14, y + 130, x + w - 14, y + 131, RULE);
                note(ctx, "Listen before reading. Choose what you hear, then say the reply aloud.", MUTED);
            }
            case SETTINGS -> note(ctx, Immersion.error() != null ? Immersion.error()
                    : "Use the keys shown during play. Set a hold-to-speak key in Controls for local voice replies.", MUTED);
            case TEACHERS -> note(ctx, Immersion.error() != null ? Immersion.error()
                    : "Choose a teacher to hear a sample. Use your Hint key during an action caption for a tip.", MUTED);
            case RESCUE -> {
                label(ctx, (phrase + 1) + " / " + Recovery.PHRASES.size(), 14, 49, GOLD);
                var matrices = ctx.getMatrices();
                matrices.push();
                matrices.translate(x + 14, y + 66, 0);
                matrices.scale(1.45f, 1.45f, 1);
                ctx.drawText(textRenderer, line().zh(), 0, 0, PAPER, false);
                matrices.pop();
                if (explain) {
                    label(ctx, line().py(), 14, 91, GOLD);
                    label(ctx, line().en(), 14, 106, MUTED);
                }
                note(ctx, phrase == 4 ? "Use this when pointing to an unfamiliar object."
                        : "Say or type this in a listen-first tutor session for local help. It costs no reply.", MUTED);
            }
            case PROGRESS -> drawProgress(ctx);
        }
        super.render(ctx, mx, my, delta);
    }

    private void drawProgress(DrawContext ctx) {
        label(ctx, "Practice", 14, 51, MUTED);
        label(ctx, "Solo", w - 153, 51, JADE);
        label(ctx, "Help", w - 103, 51, GOLD);
        label(ctx, "Tries", w - 55, 51, MUTED);
        for (var skill : PracticeLog.Skill.values()) {
            int row = 73 + skill.ordinal() * 26;
            String name = switch (skill) {
                case LISTEN -> "听力  Listening";
                case SPEAK -> "口语  Speaking";
                case READ -> "阅读  Reading";
                case RECALL -> "回想  Recall";
            };
            PracticeLog.Totals totals = Immersion.log().totals(skill);
            ctx.fill(x + 14, y + row - 6, x + w - 14, y + row - 5, RULE);
            label(ctx, name, 14, row, PAPER);
            label(ctx, Integer.toString(totals.independent()), w - 153, row, JADE);
            label(ctx, Integer.toString(totals.helped()), w - 103, row, GOLD);
            label(ctx, Integer.toString(totals.attempts()), w - 55, row, PAPER);
        }
        String error = Immersion.log().error();
        note(ctx, error != null ? error : "Solo and Help count successes. Shadowing counts as guided speaking. The mic cannot grade tones.", MUTED);
    }

    private void note(DrawContext ctx, String value, int ink) {
        int row = y + 192;
        for (var line : textRenderer.wrapLines(Text.literal(value), w - 28)) {
            ctx.drawText(textRenderer, line, x + 14, row, ink, false);
            row += 11;
        }
    }

    private void label(DrawContext ctx, String value, int dx, int dy, int ink) {
        ctx.drawText(textRenderer, value, x + dx, y + dy, ink, false);
    }
}
