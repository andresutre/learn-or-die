package dev.everyday.mandarin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

import java.util.EnumMap;
import java.util.Random;

final class WorldConversation {
    private final EnumMap<WorldEvent, Integer> visits = new EnumMap<>(WorldEvent.class);
    private final SpeakingPractice microphone = new SpeakingPractice();
    private final Random random = new Random();
    private final Control left, right, help, speak;
    private WorldTurn turn;
    private ActionLesson action;
    private int portraitTicks;
    private boolean capturing;
    private String status = "";

    WorldConversation(KeyBinding left, KeyBinding right, KeyBinding help, KeyBinding speak) {
        this.left = new Control(left);
        this.right = new Control(right);
        this.help = new Control(help);
        this.speak = new Control(speak);
    }

    boolean busy() { return turn != null; }

    boolean canNarrate() {
        return turn == null || turn.canYieldToAction();
    }

    void narrate(ActionLesson lesson) {
        stop();
        action = lesson;
        Immersion.rememberAction(lesson);
        turn = new WorldTurn(lesson.question().event(), lesson.line());
        play(false);
    }

    private boolean canAnswer() {
        return !left.binding.isUnbound() && !right.binding.isUnbound();
    }

    void begin(WorldEvent event, WorldPace pace) {
        int visit = visits.merge(event, 1, Integer::sum) - 1;
        boolean listenOnly = Immersion.pace() == Immersion.Pace.AMBIENT || !canAnswer();
        boolean question = switch (event) {
            case VILLAGER, TRADE -> true;
            case WAKE_CLEAR, WAKE_RAIN, RAIN, DUSK, HUNGRY, HARVEST, WALK -> visit % 2 == 1;
            default -> visit % 2 == 0;
        };
        if (question && !listenOnly) {
            pace.asked(Immersion.pace());
            turn = new WorldTurn(Immersion.deck().next(event, System.currentTimeMillis()), random.nextBoolean());
            Immersion.rememberPrompt(turn.card);
        } else {
            var lines = WorldTurn.thoughts(event);
            turn = new WorldTurn(event, lines.get((listenOnly ? visit : visit / 2) % lines.size()));
        }
        play(false);
    }

    void stop() {
        if (turn != null) {
            microphone.cancel();
            MandarinAudio.stop();
            capturing = false;
            status = "";
            action = null;
            portraitTicks = 0;
            turn = null;
        }
    }

    void tick(boolean allowed, WorldPace pace) {
        boolean chooseLeft = left.press();
        boolean chooseRight = right.press();
        boolean ask = help.press();
        boolean record = speak.press();
        if (!allowed) {
            stop();
            return;
        }
        if (turn == null) return;
        portraitTicks++;
        if (capturing) {
            if (microphone.recording() && !speak.held) microphone.finish();
            if (!microphone.busy()) {
                capturing = false;
                acceptSpeech();
            }
            return;
        }
        boolean quiet = Immersion.guidance() && !ask && !record && !chooseLeft && !chooseRight;
        if (!turn.advance(quiet)) {
            if (action != null && turn.stage() == WorldTurn.Stage.THOUGHT && canAnswer()
                    && pace.followUp(Immersion.pace())) {
                turn = new WorldTurn(action.question(), random.nextBoolean());
                play(false);
            } else {
                stop();
            }
        } else if (ask) {
            help();
        } else if (turn.choicesVisible()) {
            if (record && speak.held && !speak.binding.isUnbound() && !microphone.busy()) {
                MandarinAudio.stop();
                capturing = true;
                microphone.start();
            } else if (chooseLeft != chooseRight) {
                answer(chooseLeft == turn.firstCorrect, false);
            }
        }
    }

    private void acceptSpeech() {
        String text = microphone.transcript();
        turn.extend();
        if (turn.matches(text)) {
            answer(true, true);
        } else {
            switch (Recovery.action(text)) {
                case REPEAT -> play(false);
                case SLOW -> help();
                case EXPLAIN -> {
                    turn.explain();
                    help();
                }
                case NONE -> status = text.isEmpty() ? "没听清 · 用按键" : "再试一次 · 用按键";
            }
        }
        microphone.cancel();
    }

    private static final class Control {
        private final KeyBinding binding;
        private boolean held;

        Control(KeyBinding binding) {
            this.binding = binding;
        }

        boolean press() {
            boolean tapped = false;
            while (binding.wasPressed()) tapped = true;
            boolean fresh = tapped && !held;
            held = binding.isPressed();
            return fresh;
        }

        String label() {
            return "[" + binding.getBoundKeyLocalizedText().getString() + "]";
        }
    }

    private void help() {
        turn.explain();
        play(true);
    }

    private void answer(boolean correct, boolean spoken) {
        turn.answer(correct, spoken, Immersion.cues() && MandarinAudio.heard(), Immersion.enabled(),
                Immersion.log(), System.currentTimeMillis());
        play(turn.stage() == WorldTurn.Stage.RETRY);
    }

    private void play(boolean slow) {
        status = "";
        if (Immersion.cues()) MandarinAudio.play(turn.line(), slow);
    }

    void draw(DrawContext ctx) {
        if (action != null && turn.stage() == WorldTurn.Stage.THOUGHT) {
            TutorLanguage language = turn.help().manual() ? TutorLanguage.ENGLISH : Immersion.tutor().language();
            ActionHud.draw(ctx, action, language, Immersion.portrait());
            if (turn.help().manual()) {
                WorldHud.draw(ctx, new WorldCaption(action.verb(), action.tip(), "", "", "", "",
                        turn.ticks(), false));
            }
        } else {
            WorldHud.draw(ctx, caption());
        }
        if (Immersion.portrait()) ActionHud.teacher(ctx, TeacherPose.at(portraitTicks, turn, MandarinAudio.mouth()));
    }

    WorldCaption caption() {
        if (turn == null) return null;
        boolean show = turn.choicesVisible();
        String heading = switch (turn.stage()) {
            case RETRY -> "换个说法";
            case CORRECT -> "说得好";
            case MODEL -> "可以这样说";
            default -> turn.event.title();
        };
        String hint = help.binding.isUnbound() ? "" : help.label() + (turn.help().manual() ? " 解释" : " 提示");
        if (show && !speak.binding.isUnbound()) hint += "  " + speak.label() + " 按住说";
        if (!status.isEmpty()) hint = status;
        if (capturing) {
            hint = microphone.opening() ? "准备录音…" : microphone.recording() ? "录音中 · 松开结束" : "识别中…";
        }
        String detail = turn.displayDetail();
        String line = turn.line().zh();
        if (turn.help() == WorldTurn.Help.HINT) {
            line = turn.card.simpler().zh();
        } else if (turn.asking() && !turn.help().manual() && Immersion.enabled() && Immersion.cues()
                && (!turn.choicesVisible() || MandarinAudio.heard())) {
            line = turn.choicesVisible() ? "" : "听一听…";
        }
        return new WorldCaption(heading, line, detail,
                show ? left.label() + " " + choice(true) : "",
                show ? right.label() + " " + choice(false) : "",
                hint, turn.ticks(), turn.stage() == WorldTurn.Stage.CORRECT);
    }

    private String choice(boolean first) {
        return first == turn.firstCorrect ? turn.card.answer().zh() : turn.card.other();
    }
}
