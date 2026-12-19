package dev.everyday.mandarin;

import dev.everyday.mandarin.TutorBridge.Choice;
import dev.everyday.mandarin.TutorBridge.Context;
import dev.everyday.mandarin.TutorBridge.Message;
import dev.everyday.mandarin.TutorBridge.Reply;
import dev.everyday.mandarin.TutorBridge.Request;
import dev.everyday.mandarin.TutorBridge.Turn;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

final class TutorScreen extends Screen {
    private enum Page { HOME, SCENES, CHAT, TEACH, SETTINGS, ACCOUNTS, MODELS, WELCOME }
    private enum Style { PLAIN, PRIMARY, SELECTED, SIGN_IN }
    private enum Reveal {
        HIDDEN, CHINESE, PINYIN, ENGLISH;

        boolean includes(Reveal layer) {
            return ordinal() >= layer.ordinal();
        }
    }

    private enum Action {
        STATUS("Checking connection…"),
        LOGIN("Finish signing in in your browser."),
        DISMISS("Saving confirmation…"),
        LOGOUT("Signing out…"),
        MODELS("Loading available models…"),
        TURN("Waiting for your tutor…"),
        TEACH("Preparing an example…");

        private final String status;

        Action(String status) {
            this.status = status;
        }
    }

    private record Evidence(boolean helped, boolean heard, boolean read, boolean readingHelp, boolean spoken,
                            TutorPlan.Support support) {
        boolean recallHelp() {
            return helped || !heard;
        }
    }
    private record Pending(Action action, String answer, Evidence evidence) {}
    private record TeachingOrigin(ActionLesson action, int scroll, String status, String error) {}
    private record Pick(String label, String detail, boolean selected, Runnable choose) {}
    private record Line(OrderedText text, int color, float scale) {}

    private static final int PAPER = 0xfff4f0e2;
    private static final int JADE = 0xff8adfb9;
    private static final int GOLD = 0xfff1cd83;
    private static final int MUTED = 0xffbacbc4;
    private static final int RULE = 0xff425b51;
    private static final int INK = 0xff14231f;
    private static final int CARD = 0xff152823;
    private static final int PANEL_HEIGHT = 228;
    private static final int PAD = 12;
    private static final int MAX_REPLIES = 5;
    private static final int MAX_ANSWER = 240;
    private static final int PICKS_PER_PAGE = 5;
    private static final int CHAT_TEXT_TOP = 71;
    private static final int CHAT_TEXT_END = 152;
    private static final URI USAGE = URI.create("https://chatgpt.com/settings/usage");
    private static final String SIGN_IN = "Continue with ChatGPT";
    private static final String PRIVACY = "Start, Send and Ask share scene and conversation text with ChatGPT.";
    private static final String RECOVERY_TIP = "你能再说一遍吗？ Replay\n请说慢一点。 Slow\n我没听懂。 Show meaning\nThese phrases stay on this device.";

    private final MandarinScreen parent;
    private final List<Lesson> lessons;
    private final ReviewBook progress;
    private final String suggestedScene;
    private final TutorPlan plan;
    private final boolean immersion = Immersion.enabled();
    private final TutorBridge bridge = new TutorBridge();
    private final SpeakingPractice microphone = new SpeakingPractice();
    private TutorVoice voice;
    private final List<Message> history = new ArrayList<>();
    private Page page = Page.HOME;
    private Page settingsReturn = Page.HOME;
    private Page welcomeReturn = Page.HOME;
    private List<Context> contexts;
    private List<Choice> accounts = List.of();
    private List<Choice> models = List.of();
    private Pending pending;
    private Action homeRetry;
    private WorldEvent recentEvent;
    private ActionLesson recentAction;
    private Turn turn;
    private TutorHint hint;
    private TeachingChat teaching;
    private String question = "";
    private TeachingOrigin origin;
    private boolean showMeaning;
    private int scene;
    private int pickPage;
    private int replies;
    private int chatScroll;
    private int chatOverflow;
    private String activeAccount = "";
    private String accountChoice = "";
    private String model = "";
    private String draft = "";
    private String status = "";
    private String error = "";
    private boolean opened;
    private boolean needsLogin;
    private boolean recordingAttempt;
    private boolean cancelling;
    private Reveal reveal = Reveal.HIDDEN;
    private Reveal mostRevealed = Reveal.HIDDEN;
    private boolean englishAudio;
    private boolean chineseNote;
    private boolean feedbackVisible;
    private boolean feedbackSeen;
    private boolean goalHelpSeen;
    private boolean heardPrompt;
    private boolean usedSlow;
    private boolean uneditedTranscript;
    private TextFieldWidget composer;
    private ButtonWidget sendButton;
    private ButtonWidget teachButton;
    private ButtonWidget secondPreset;
    private ButtonWidget recordButton;
    private ButtonWidget playButton;
    private ButtonWidget exampleButton;
    private ButtonWidget slowButton;
    private ButtonWidget stopButton;
    private int left;
    private int top;
    private int panelWidth;

    TutorScreen(MandarinScreen parent, List<Lesson> lessons, int suggested, ReviewBook progress) {
        super(Text.literal("Mandarin tutor"));
        this.parent = parent;
        this.lessons = List.copyOf(lessons);
        this.progress = progress;
        boolean selected = suggested >= 0 && suggested < lessons.size();
        WorldEvent recent = Immersion.recentEvent();
        suggestedScene = selected ? lessons.get(suggested).id() : recent == null ? "" : recent.scene();
        plan = Immersion.tutor();
        refreshContexts();
        if (selected) {
            for (int i = 1; i < contexts.size(); i++) {
                if (contexts.get(i).scene().equals(suggestedScene)) {
                    scene = i;
                    break;
                }
            }
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(424, width - 12);
        left = (width - panelWidth) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        composer = null;
        sendButton = null;
        teachButton = null;
        secondPreset = null;
        recordButton = null;
        playButton = null;
        exampleButton = null;
        slowButton = null;
        stopButton = null;
        if (!opened) {
            opened = true;
            submit(Action.STATUS, "", "");
        }
        switch (page) {
            case HOME -> buildHome();
            case SCENES -> buildPicker(scenePicks(), Page.HOME);
            case CHAT -> buildChat();
            case TEACH -> buildTeaching();
            case SETTINGS -> buildSettings();
            case ACCOUNTS -> buildPicker(accountPicks(), Page.SETTINGS);
            case MODELS -> buildModels();
            case WELCOME -> {
                button(PAD, 164, contentWidth(), 24, "Got it", Style.PRIMARY, () -> {
                    show(welcomeReturn);
                    submitAndRefresh(Action.DISMISS, activeAccount, "");
                });
                usage(panelWidth - 102, 207, 90);
            }
        }
    }

    private void buildHome() {
        recentEvent = Immersion.recentEvent();
        recentAction = Immersion.recentAction();
        button(panelWidth - 76, 12, 64, 21, "Settings", Style.PLAIN, () -> settings(Page.HOME))
                .active = idle();
        int half = (contentWidth() - 6) / 2;
        button(PAD, 45, half, 20, "Daily practice", scene == 0 ? Style.SELECTED : Style.PLAIN, () -> {
            refreshContexts();
            selectScene(0);
        }).active = idle();
        button(PAD + half + 6, 45, contentWidth() - half - 6, 20, "Choose a scene",
                scene == 0 ? Style.PLAIN : Style.SELECTED, () -> {
                    pickPage = Math.max(0, scene - 1) / PICKS_PER_PAGE;
                    show(Page.SCENES);
                }).active = idle();
        ButtonWidget language = button(20, 115, panelWidth - 40, 19, plan.languageLabel(),
                Style.PLAIN, () -> {
                    plan.cycleLanguage();
                    clearAndInit();
                });
        language.active = idle();
        language.setTooltip(Tooltip.of(Text.literal(
                "Auto uses more Chinese after three correct replies without extra help. Two retries bring back help. "
                        + "Click to choose a fixed stage or return to Auto."
                        + (immersion ? "" : " Turn on Listen first in Immersion settings for automatic speech."))));
        int onlineX = PAD + half + 6;
        int onlineWidth = contentWidth() - half - 6;
        ButtonWidget local = button(PAD, 181, half, 21, "离线练习  Offline practice",
                homeRetry == null ? Style.PLAIN : Style.PRIMARY, this::localPractice);
        local.setTooltip(Tooltip.of(Text.literal("Practice a built-in dialogue for the selected scene or skill.")));
        if (homeRetry == Action.STATUS) {
            button(onlineX, 181, onlineWidth, 21, "Retry connection", Style.PLAIN,
                    () -> submitAndRefresh(Action.STATUS, "", "")).active = idle();
        } else if (connected()) {
            boolean retry = homeRetry == Action.TURN;
            ButtonWidget start = button(onlineX, 181, onlineWidth, 21, retry ? "重试  Retry" : "Start conversation",
                    retry ? Style.PLAIN : Style.PRIMARY, this::start);
            start.active = idle();
            start.setTooltip(Tooltip.of(Text.literal(PRIVACY)));
        } else {
            button(onlineX, 181, onlineWidth, 21, SIGN_IN, Style.SIGN_IN, () -> {
                if (!accounts.isEmpty() && activeAccount.isEmpty()) {
                    settings(Page.HOME);
                } else {
                    submitAndRefresh(Action.LOGIN, activeAccount, "");
                }
            }).active = idle();
        }
        button(PAD, 207, 64, 16, "返回  Back", Style.PLAIN, this::close);
        if (recentAction != null) {
            int width = panelWidth - 188;
            int teachWidth = (width - 4) * 3 / 5;
            ButtonWidget recent = button(82, 207, teachWidth, 16, language("Teach this", "教这句"),
                    Style.SELECTED, () -> openTeaching(recentAction));
            recent.active = idle();
            recent.setTooltip(Tooltip.of(Text.literal(recentAction.line().zh())));
            ButtonWidget retry = button(86 + teachWidth, 207, width - teachWidth - 4, 16,
                    language("Try it", "练一练"), Style.PLAIN, () -> LocalPracticeScreen.openWorld(this, client));
            retry.active = idle();
            retry.setTooltip(Tooltip.of(Text.literal(language(
                    "Practice the question about this action offline.", "离线练习刚才的问题。"))));
        } else if (recentEvent != null) {
            ButtonWidget recent = button(82, 207, panelWidth - 188, 16, "刚才 · " + recentEvent.title(),
                    Style.SELECTED, () -> LocalPracticeScreen.openWorld(this, client));
            recent.setTooltip(Tooltip.of(Text.literal("Offline practice for your recent world event.")));
        }
        if (connected() || limitReached()) {
            usage(panelWidth - 102, 207, 90);
        }
    }

    private void localPractice() {
        var practice = LocalPractice.scene(lessons, context(), ThreadLocalRandom.current());
        client.setScreen(new LocalPracticeScreen(this, practice, null, plan.language()));
    }

    private void selectScene(int index) {
        if (scene != index && homeRetry == Action.TURN && !limitReached()) {
            homeRetry = null;
            error = "";
            status = "";
        }
        scene = index;
        show(Page.HOME);
    }

    private void buildChat() {
        button(panelWidth - 91, 12, 79, 21, "End session", Style.PLAIN, this::endSession);
        int audioLeft = panelWidth - (immersion ? 136 : 192);
        playButton = button(audioLeft, 46, 37, 18, "Play", Style.PLAIN, () -> playPrompt(false));
        slowButton = button(audioLeft + 41, 46, 37, 18, "Slow", Style.PLAIN, () -> playPrompt(true));
        stopButton = button(audioLeft + 82, 46, 37, 18, "Stop", Style.PLAIN, voice::stop);
        if (immersion) {
            buildReveal();
        } else {
            button(panelWidth - 69, 46, 54, 18, reveal == Reveal.ENGLISH ? "Hide" : "Hints",
                    reveal == Reveal.ENGLISH ? Style.SELECTED : Style.PLAIN,
                    () -> changeReveal(reveal == Reveal.ENGLISH ? Reveal.CHINESE : Reveal.ENGLISH));
        }
        if (complete()) {
            button(PAD, 178, contentWidth(), 22, "Back to tutor", Style.PRIMARY, this::endSession);
        } else {
            teachButton = button(panelWidth - 171, 207, 65, 16, language("Teach me", "教教我"),
                    Style.SELECTED, () -> openTeaching(null));
            teachButton.setTooltip(Tooltip.of(Text.literal(language(
                    "Ask about this line or try a reply without using a turn.", "这句话怎么答？在这里提问或试一试，不占回合。"))));
            buildComposer("Type or paste your reply");
        }
        usage(panelWidth - 102, 207, 90);
        refreshComposer();
    }

    private String language(String english, String chinese) {
        return plan.language().englishTask() ? english : chinese;
    }

    private void openTeaching(ActionLesson action) {
        origin = new TeachingOrigin(action, chatScroll, status, error);
        if (action == null) {
            hint.interrupt();
            voice.stop();
            heardPrompt |= voice.heard();
        } else {
            resetActionLesson(action);
            voice = new TutorVoice();
        }
        chatScroll = 0;
        status = error = "";
        show(Page.TEACH);
    }

    private void resetActionLesson(ActionLesson action) {
        teaching = new TeachingChat(action.line().zh());
        question = "";
        showMeaning = false;
        chatScroll = 0;
    }

    private void leaveTeaching() {
        if (pending != null) {
            cancelRequest();
            pending = null;
        }
        microphone.cancel();
        recordingAttempt = false;
        boolean fromHome = origin.action() != null;
        if (fromHome) {
            MandarinAudio.stop();
            teaching = null;
            question = "";
        } else if (teaching.latest() == null) {
            heardPrompt |= voice.heard();
        }
        voice.close();
        chatScroll = origin.scroll();
        status = fromHome && homeRetry == null ? "" : origin.status();
        error = fromHome && homeRetry == null ? "" : origin.error();
        origin = null;
        show(fromHome ? Page.HOME : Page.CHAT);
    }

    private void buildTeaching() {
        ActionLesson action = origin.action();
        String back = action == null ? language("Back to chat", "返回对话") : language("Back to tutor", "返回导师");
        button(panelWidth - 91, 12, 79, 21, pending == null ? back
                : language("Cancel", "取消"), Style.PLAIN, this::leaveTeaching);
        boolean optionalMeaning = plan.language() == TutorLanguage.BILINGUAL || plan.language() == TutorLanguage.CHINESE_FIRST;
        if (teaching.latest() == null) {
            boolean example = action != null && Immersion.teacher() == Teacher.MEI;
            int half = (contentWidth() - 66 - (example ? 56 : 0)) / 2;
            if (action == null) {
                teachButton = preset(20, half, language("How do I answer?", "我该怎么回答？"));
                secondPreset = preset(24 + half, half, language("A polite reply?", "怎么说更有礼貌？"));
            } else {
                boolean compact = half < 108;
                teachButton = preset(20, half, language(compact ? "Meaning?" : "What does it mean?", "这句话是什么意思？"));
                if (optionalMeaning) meaningButton(24 + half, half);
                else secondPreset = preset(24 + half, half, language(compact ? "Usage?" : "How do I use it?", "这句话怎么用？"));
                if (example) {
                    exampleButton = button(panelWidth - 118, 46, 52, 18, language("Example", "例词"), Style.PLAIN,
                            () -> MandarinAudio.play(action.example(), false));
                }
            }
            playButton = button(panelWidth - 62, 46, 42, 18, language("Play", "播放"), Style.PLAIN, () -> {
                if (action == null) playPrompt(false);
                else MandarinAudio.play(action.line(), false);
            });
        } else {
            if (optionalMeaning) meaningButton(20, panelWidth - 168);
            int audioLeft = panelWidth - 140;
            playButton = button(audioLeft, 46, 37, 18, language("Play", "播放"), Style.PLAIN,
                    () -> voice.play(teaching.latest().zh(), false));
            slowButton = button(audioLeft + 41, 46, 37, 18, language("Slow", "慢速"), Style.PLAIN,
                    () -> voice.play(teaching.latest().zh(), true));
            stopButton = button(audioLeft + 82, 46, 37, 18, language("Stop", "停止"), Style.PLAIN, voice::stop);
        }
        buildComposer(teaching.latest() == null ? language("Ask in English or Chinese", "用中文或英文提问")
                : language("Try a reply or ask more", "试着回答，或继续提问"));
        if (action == null || connected() || limitReached()) usage(panelWidth - 102, 207, 90);
        refreshComposer();
    }

    private void meaningButton(int x, int w) {
        button(x, 46, w, 18, showMeaning ? language("Hide meaning", "隐藏拼音和翻译")
                : language("Show meaning", "显示拼音和翻译"), Style.PLAIN, () -> {
            showMeaning = !showMeaning;
            chatScroll = 0;
            clearAndInit();
        });
    }

    private ButtonWidget preset(int x, int w, String prompt) {
        return button(x, 46, w, 18, prompt, Style.PLAIN, () -> {
            composer.setText(prompt);
            setInitialFocus(composer);
        });
    }

    private void buildComposer(String prompt) {
        boolean practice = page == Page.TEACH;
        composer = addDrawableChild(new TextFieldWidget(textRenderer, left + PAD, top + 178,
                panelWidth - 146, 22, Text.literal(prompt)));
        composer.setMaxLength(practice ? 1000 : MAX_ANSWER);
        composer.setEditableColor(PAPER & 0xffffff);
        composer.setPlaceholder(Text.literal(prompt));
        composer.setText(practice ? question : draft);
        composer.setChangedListener(value -> {
            if (practice) {
                question = value;
            } else if (!draft.equals(value)) {
                hint.interrupt();
                uneditedTranscript = false;
                draft = value;
            }
            refreshComposer();
        });
        if (immersion && !practice) {
            composer.setTooltip(Tooltip.of(Text.literal(RECOVERY_TIP)));
            composer.setTooltipDelay(500);
        }
        recordButton = button(panelWidth - 130, 178, 57, 22, "Record", Style.PLAIN, this::record);
        recordButton.setTooltip(Tooltip.of(Text.literal(practice
                ? language("Speak Mandarin for up to 8 seconds. Check the text before sending.",
                "说中文，最多八秒。发送前请核对文字。")
                : "Up to 8 seconds. Audio stays on this device.")));
        sendButton = button(panelWidth - 69, 178, 57, 22, "Send", limitReached() ? Style.PLAIN : Style.PRIMARY, () -> {
            if (connected() || recovery() != Recovery.Action.NONE) send();
            else settings(page);
        });
        if (idle() && !microphone.busy()) setInitialFocus(composer);
    }

    private void buildReveal() {
        String label = switch (reveal) {
            case HIDDEN -> "Show Chinese";
            case CHINESE -> "Show pinyin";
            case PINYIN -> "Show English";
            case ENGLISH -> "English shown";
        };
        button(20, 71, 88, 16, label, Style.PLAIN, () -> changeReveal(switch (reveal) {
            case HIDDEN -> Reveal.CHINESE;
            case CHINESE -> Reveal.PINYIN;
            case PINYIN, ENGLISH -> Reveal.ENGLISH;
        })).active = reveal != Reveal.ENGLISH;
        button(112, 71, 42, 16, "Hide", Style.PLAIN, () -> changeReveal(Reveal.HIDDEN))
                .active = reveal != Reveal.HIDDEN;
        if (hasFeedback()) {
            button(panelWidth - 82, 71, 62, 16, "Feedback", feedbackVisible ? Style.SELECTED : Style.PLAIN, () -> {
                hint.interrupt();
                feedbackVisible = !feedbackVisible;
                feedbackSeen = true;
                chatScroll = feedbackVisible ? Integer.MAX_VALUE : 0;
                clearAndInit();
            });
        }
    }

    private void changeReveal(Reveal next) {
        hint.interrupt();
        reveal = next;
        if (next.includes(mostRevealed)) {
            mostRevealed = next;
        }
        chatScroll = 0;
        clearAndInit();
    }

    private void playPrompt(boolean slow) {
        hint.interrupt();
        heardPrompt |= voice.heard();
        usedSlow |= slow;
        voice.play(turn.zh(), slow);
    }

    private void buildSettings() {
        button(panelWidth - 76, 12, 64, 21, "Back", Style.PLAIN, this::leaveSettings);
        button(PAD, 83, contentWidth(), 20, "Choose account", Style.PLAIN, () -> {
            pickPage = 0;
            show(Page.ACCOUNTS);
        }).active = idle();
        int signInWidth = accountChoice.isEmpty() ? contentWidth() : contentWidth() - 76;
        button(PAD, 109, signInWidth, 21, SIGN_IN, Style.SIGN_IN,
                () -> submitAndRefresh(Action.LOGIN, accountChoice, "")).active = idle();
        if (!accountChoice.isEmpty()) {
            button(panelWidth - 82, 109, 70, 21, "Sign out", Style.PLAIN,
                    () -> submitAndRefresh(Action.LOGOUT, accountChoice, "")).active = idle();
        }
        if (connected()) {
            button(PAD, 136, contentWidth(), 20, "Model: " + label(models, model, "Automatic"), Style.PLAIN, () -> {
                pickPage = 0;
                show(Page.MODELS);
                if (models.isEmpty()) {
                    submitAndRefresh(Action.MODELS, activeAccount, "");
                }
            }).active = idle();
        }
        usage(panelWidth - 102, 207, 90);
    }

    private void buildPicker(List<Pick> picks, Page back) {
        button(panelWidth - 76, 12, 64, 21, "Back", Style.PLAIN, () -> show(back));
        int start = pickPage * PICKS_PER_PAGE;
        for (int i = start; i < Math.min(picks.size(), start + PICKS_PER_PAGE); i++) {
            Pick pick = picks.get(i);
            ButtonWidget option = button(PAD, 46 + (i - start) * 27, contentWidth(), 22, pick.label(),
                    pick.selected() ? Style.SELECTED : Style.PLAIN, pick.choose());
            if (!pick.detail().isEmpty()) {
                option.setTooltip(Tooltip.of(Text.literal(pick.detail())));
            }
        }
        addPager(picks.size());
    }

    private void buildModels() {
        buildPicker(models.stream().map(choice -> new Pick(choice.label(), "", choice.id().equals(model), () -> {
            model = choice.id();
            show(Page.SETTINGS);
        })).toList(), Page.SETTINGS);
        if (models.isEmpty() && idle() && connected()) {
            button(PAD, 96, contentWidth(), 23, "Try again", Style.PRIMARY,
                    () -> submitAndRefresh(Action.MODELS, activeAccount, ""));
        }
        usage(panelWidth - 102, 207, 90);
    }

    private List<Pick> scenePicks() {
        List<Pick> picks = new ArrayList<>();
        for (int i = 1; i < contexts.size(); i++) {
            int index = i;
            Context option = contexts.get(i);
            picks.add(new Pick(sceneName(option.scene()), goal(option), i == scene, () -> selectScene(index)));
        }
        return picks;
    }

    private List<Pick> accountPicks() {
        List<Pick> picks = new ArrayList<>();
        picks.add(new Pick("Add a new account", "Continue with ChatGPT to connect another account.",
                accountChoice.isEmpty(), () -> selectAccount("")));
        for (Choice account : accounts) {
            String label = account.id().equals(activeAccount) && connected() ? account.label() + "  •  Active"
                    : account.label();
            picks.add(new Pick(label, "", account.id().equals(accountChoice), () -> selectAccount(account.id())));
        }
        return picks;
    }

    private void selectAccount(String id) {
        accountChoice = id;
        show(Page.SETTINGS);
    }

    private void addPager(int count) {
        if (count > PICKS_PER_PAGE) {
            button(PAD, 207, 60, 16, "Previous", Style.PLAIN, () -> {
                pickPage--;
                clearAndInit();
            }).active = pickPage > 0;
            button(PAD + 64, 207, 48, 16, "Next", Style.PLAIN, () -> {
                pickPage++;
                clearAndInit();
            }).active = (pickPage + 1) * PICKS_PER_PAGE < count;
        }
    }

    private void usage(int x, int y, int w) {
        button(x, y, w, 16, "Manage usage", limitReached() ? Style.PRIMARY : Style.PLAIN,
                () -> Util.getOperatingSystem().open(USAGE));
    }

    private ButtonWidget button(int x, int y, int w, int h, String label, Style style, Runnable action) {
        return addDrawableChild(new TutorButton(left + x, top + y, w, h, label, style, action));
    }

    private void settings(Page returnTo) {
        settingsReturn = returnTo;
        accountChoice = activeAccount;
        if (origin != null && origin.action() != null) MandarinAudio.stop();
        if (voice != null) {
            voice.stop();
        }
        microphone.cancel();
        recordingAttempt = false;
        show(Page.SETTINGS);
    }

    private void leaveSettings() {
        if (pending != null && pending.action() == Action.LOGIN) {
            cancelRequest();
            pending = null;
            status = "Sign-in cancelled.";
        }
        show(settingsReturn);
    }

    private void show(Page next) {
        page = next;
        clearAndInit();
    }

    private void refreshContexts() {
        long now = System.currentTimeMillis();
        contexts = plan.choices(suggestedScene, lessons, progress, now, Immersion.deck().weakSkills(now));
    }

    private Context context() {
        int level = page == Page.TEACH ? plan.language().teachingLevel() : plan.language().level();
        if (page == Page.TEACH && origin.action() != null) {
            ActionLesson action = origin.action();
            WorldEvent event = action.question().event();
            String situation = "The learner heard this action in Minecraft. " + action.line().en();
            if (Immersion.teacher() == Teacher.MEI) {
                situation += " Mei also showed the related expression " + Teacher.MEI.hint(action) + ".";
            }
            return new Context(event.scene(), situation,
                    "Describe the same action in everyday Mandarin.", "description", level, "");
        }
        Context chosen = contexts.get(scene);
        return level == chosen.level() ? chosen : new Context(chosen.scene(), chosen.situation(), chosen.goal(),
                chosen.focus(), level, chosen.review());
    }

    private boolean connected() {
        return !activeAccount.isEmpty() && !needsLogin;
    }

    private boolean idle() {
        return pending == null && !bridge.busy();
    }

    private boolean limitReached() {
        return error.equals("limit");
    }

    private boolean complete() {
        return turn != null && (turn.done() || replies >= MAX_REPLIES);
    }

    private void start() {
        if (idle() && connected()) {
            submitAndRefresh(Action.TURN, activeAccount, "");
        }
    }

    private Reveal initialReveal() {
        return switch (plan.language()) {
            case ENGLISH -> Reveal.ENGLISH;
            case BILINGUAL -> Reveal.PINYIN;
            case CHINESE_FIRST -> Reveal.CHINESE;
            case CHINESE_ONLY -> immersion ? Reveal.HIDDEN : Reveal.CHINESE;
        };
    }

    private void send() {
        if (canSend()) {
            if (page == Page.TEACH) {
                submitAndRefresh(Action.TEACH, activeAccount, question.strip());
                return;
            }
            Recovery.Action action = recovery();
            if (action == Recovery.Action.NONE) {
                submitAndRefresh(Action.TURN, activeAccount, draft.strip());
            } else {
                recover(action);
            }
        }
    }

    private boolean canSend() {
        if (composer == null || !idle() || microphone.busy() || recordingAttempt) return false;
        if (page == Page.TEACH) return connected() && !question.isBlank();
        return (connected() || recovery() != Recovery.Action.NONE) && !draft.isBlank();
    }

    private boolean waitingForReply() {
        return page == Page.CHAT && !complete() && teaching.latest() == null
                && Immersion.guidance() && connected() && error.isEmpty()
                && client.currentScreen == this && client.isWindowFocused() && client.getOverlay() == null
                && draft.isEmpty() && idle() && !recordingAttempt && !microphone.busy() && !voice.busy();
    }

    private Recovery.Action recovery() {
        return page == Page.CHAT && immersion ? Recovery.action(draft) : Recovery.Action.NONE;
    }

    private void recover(Recovery.Action action) {
        composer.setText("");
        status = "";
        switch (action) {
            case REPEAT -> playPrompt(false);
            case SLOW -> playPrompt(true);
            case EXPLAIN -> changeReveal(Reveal.ENGLISH);
            case NONE -> { }
        }
    }

    private void record() {
        if (!idle() || complete()) {
            return;
        }
        if (microphone.recording()) {
            microphone.finish();
        } else if (!microphone.busy() && client.isWindowFocused()) {
            voice.stop();
            MandarinAudio.stop();
            microphone.start();
            recordingAttempt = true;
            status = "";
            error = "";
        }
        refreshComposer();
    }

    private void refreshComposer() {
        boolean micBusy = microphone.busy() || recordingAttempt;
        if (composer != null) {
            boolean practice = page == Page.TEACH;
            boolean ready = idle() && !micBusy;
            if (teachButton != null) {
                teachButton.active = ready && (practice ? question.isBlank() : connected());
                if (secondPreset != null) secondPreset.active = teachButton.active;
            }
            Recovery.Action action = recovery();
            composer.setEditable(ready);
            sendButton.active = (connected() || action != Recovery.Action.NONE) ? canSend() : ready;
            sendButton.setMessage(Text.literal(switch (action) {
                case NONE -> !connected() ? language("Sign in", "登录") : practice ? language("Ask", "提问") : "Send";
                case REPEAT -> "Repeat";
                case SLOW -> "Slow";
                case EXPLAIN -> "Explain";
            }));
            boolean recording = microphone.recording();
            recordButton.active = idle() && (recording || !micBusy && (!practice || question.isBlank()));
            String label = recording ? "Finish" : micBusy ? "Working…" : "Record";
            recordButton.setMessage(Text.literal(practice
                    ? language(label, recording ? "完成" : micBusy ? "处理中" : "录音") : label));
        }
        if (playButton != null) playButton.active = !micBusy && idle();
        if (exampleButton != null) exampleButton.active = !micBusy && idle();
        if (slowButton != null) {
            slowButton.active = !micBusy && idle();
            stopButton.active = !micBusy && !voice.status().isEmpty();
        }
    }

    private void submitAndRefresh(Action action, String account, String answer) {
        if (idle()) {
            status = "";
            error = "";
            submit(action, account, answer);
            clearAndInit();
        }
    }

    private void submit(Action action, String account, String answer) {
        boolean inference = action == Action.TURN || action == Action.TEACH;
        Evidence evidence = action == Action.TURN && !answer.isEmpty() ? evidence() : null;
        pending = new Pending(action, answer, evidence);
        if (inference && !answer.isEmpty()) {
            voice.stop();
            if (action == Action.TEACH && origin.action() != null) MandarinAudio.stop();
        }
        List<Message> messages = switch (action) {
            case TURN -> List.copyOf(history);
            case TEACH -> teaching.history();
            default -> List.of();
        };
        bridge.submit(new Request(action.name().toLowerCase(Locale.ROOT), account, inference ? model : "",
                inference ? context() : null, messages, answer));
    }

    private Evidence evidence() {
        boolean read = mostRevealed.includes(Reveal.CHINESE);
        boolean heard = heardPrompt || voice.heard();
        boolean coached = feedbackSeen || goalHelpSeen || hint.seen() || turn.result().equals("retry") || usedSlow
                || teaching.latest() != null;
        boolean readingHelp = mostRevealed.includes(Reveal.PINYIN) || coached || englishAudio;
        boolean helped = read || coached || englishAudio;
        TutorPlan.Support support;
        if (coached || !initialReveal().includes(mostRevealed) || (!heard && !read)) {
            support = TutorPlan.Support.HELP;
        } else if (immersion ? helped : readingHelp) {
            support = plan.automaticLanguage() ? TutorPlan.Support.AUTO : TutorPlan.Support.HELP;
        } else {
            support = TutorPlan.Support.NONE;
        }
        return new Evidence(helped, heard, read, readingHelp, uneditedTranscript, support);
    }

    @Override
    public void tick() {
        if (hint != null) {
            hint.tick(waitingForReply());
        }
        if (cancelling && !bridge.busy()) {
            cancelling = false;
            clearAndInit();
        }
        if (composer != null) {
            composer.tick();
        }
        if (!client.isWindowFocused() && (recordingAttempt || microphone.busy())) {
            microphone.cancel();
            recordingAttempt = false;
        }
        if (recordingAttempt && !microphone.busy()) {
            recordingAttempt = false;
            String transcript = microphone.transcript();
            if (transcript.isEmpty()) {
                status = microphone.status();
            } else {
                composer.setText(transcript);
                if (page == Page.CHAT) uneditedTranscript = transcript.equals(draft);
                setInitialFocus(composer);
                status = page == Page.TEACH ? language("Check the text, then press Ask.", "核对文字后按「提问」。")
                        : immersion ? "Check the transcript, then send." : "Transcript ready. Edit it, then send.";
            }
        }
        Reply reply = bridge.poll();
        if (reply != null && pending != null) {
            Pending completed = pending;
            pending = null;
            if (reply.ok()) {
                accept(completed, reply);
            } else {
                reject(completed.action(), reply.error());
            }
            clearAndInit();
        } else if (page == Page.HOME && (recentEvent != Immersion.recentEvent()
                || !Objects.equals(recentAction, Immersion.recentAction()))) {
            clearAndInit();
        } else if (page == Page.CHAT && immersion && mostRevealed == Reveal.HIDDEN && voice.unavailable()) {
            changeReveal(Reveal.CHINESE);
        }
        refreshComposer();
    }

    private void accept(Pending completed, Reply reply) {
        switch (completed.action()) {
            case STATUS, LOGIN, LOGOUT, DISMISS -> {
                homeRetry = null;
                String previous = activeAccount;
                activeAccount = reply.active();
                accountChoice = activeAccount;
                accounts = List.copyOf(reply.accounts());
                if (completed.action() == Action.LOGIN || !activeAccount.equals(previous)) {
                    needsLogin = false;
                    model = "";
                    models = List.of();
                }
                if (!activeAccount.equals(previous)) {
                    if (!history.isEmpty()) {
                        endSession();
                        settingsReturn = Page.HOME;
                    } else if (!previous.isEmpty() && origin != null && origin.action() != null) {
                        resetActionLesson(origin.action());
                    }
                }
                if (reply.welcome()) {
                    welcomeReturn = page;
                    page = Page.WELCOME;
                }
            }
            case MODELS -> {
                models = List.copyOf(reply.models());
                model = models.isEmpty() ? "" : models.get(0).id();
            }
            case TURN -> acceptTurn(completed, reply.turn());
            case TEACH -> {
                if (origin.action() == null && teaching.latest() == null) heardPrompt |= voice.heard();
                teaching.accept(completed.answer(), reply.teaching());
                question = "";
                chatScroll = 0;
                showMeaning = false;
                if (immersion) voice.play(teaching.example(plan.language()), false);
            }
        }
    }

    private void acceptTurn(Pending completed, Turn received) {
        homeRetry = null;
        needsLogin = false;
        chineseNote = plan.language() == TutorLanguage.CHINESE_ONLY;
        String answer = completed.answer();
        if (!answer.isEmpty()) {
            history.add(new Message("user", answer));
            replies++;
            if (received.result().equals("pass") || received.result().equals("retry")) {
                recordPractice(received, completed.evidence());
            }
        }
        history.add(new Message("assistant", received.zh()));
        if (history.size() > 10) {
            history.subList(0, 2).clear();
        }
        if (turn == null) {
            voice = new TutorVoice();
        }
        turn = received;
        teaching = new TeachingChat(received.zh());
        question = "";
        showMeaning = false;
        hint = new TutorHint(received.guide());
        reveal = initialReveal();
        englishAudio = false;
        if (immersion) {
            TutorSpeech speech = TutorSpeech.lesson(plan.language(), context().goal(), received);
            englishAudio = !speech.english().isEmpty();
            voice.play(speech, false);
        }
        mostRevealed = reveal;
        feedbackVisible = false;
        feedbackSeen = !immersion && !turn.better().isEmpty();
        goalHelpSeen = false;
        heardPrompt = false;
        usedSlow = false;
        uneditedTranscript = false;
        draft = "";
        chatScroll = 0;
        page = Page.CHAT;
    }

    private void recordPractice(Turn received, Evidence evidence) {
        long now = System.currentTimeMillis();
        plan.record(context(), received, now, evidence.support());
        PracticeLog log = Immersion.log();
        String id = "ai." + received.focus();
        boolean pass = received.result().equals("pass");
        log.record(PracticeLog.Skill.RECALL, id, pass, evidence.recallHelp(), now);
        if (evidence.read()) {
            log.record(PracticeLog.Skill.READ, id, pass, evidence.readingHelp(), now);
        }
        if (evidence.spoken()) {
            log.record(PracticeLog.Skill.SPEAK, id, pass, evidence.helped(), now);
        }
    }

    private void reject(Action action, String code) {
        if (page == Page.HOME && (action == Action.TURN || action == Action.STATUS)) {
            homeRetry = action;
        }
        error = code == null ? "" : code;
        status = switch (error) {
            case "signin" -> "Sign in again in Settings to continue.";
            case "denied" -> "ChatGPT sign-in was declined.";
            case "plan" -> "Plan or workspace blocked access. Try another account in Settings.";
            case "permission" -> "ChatGPT has not granted tutor access. Try offline practice.";
            case "missing" -> "Tutor companion missing. Offline practice is available.";
            case "timeout" -> "That took too long. Try again.";
            case "busy" -> "The companion is busy. Try again in a moment.";
            case "limit" -> "ChatGPT usage limit reached. Open Manage usage.";
            case "network" -> "Connection interrupted. Try again.";
            case "model" -> "Model unavailable. Choose another in Settings.";
            case "invalid" -> page == Page.HOME ? "Unreadable reply. Practice offline or retry."
                    : "The tutor could not read that reply. Try again.";
            default -> page == Page.HOME ? "No reply from ChatGPT. Practice offline or retry."
                    : "ChatGPT is unavailable. Try again.";
        };
        if (error.equals("signin") && (action == Action.TURN || action == Action.TEACH || action == Action.MODELS)) {
            needsLogin = true;
        }
        if (action == Action.LOGIN && error.equals("denied")) {
            submit(Action.STATUS, "", "");
        } else if (action == Action.LOGOUT && error.equals("unavailable")) {
            status = "Sign-out could not be confirmed. Disconnect the app in ChatGPT settings.";
            submit(Action.STATUS, "", "");
        }
    }

    private void endSession() {
        stopAttempts();
        pending = null;
        turn = null;
        teaching = null;
        origin = null;
        question = "";
        hint = null;
        history.clear();
        draft = "";
        status = "";
        error = "";
        homeRetry = null;
        replies = 0;
        reveal = Reveal.HIDDEN;
        mostRevealed = Reveal.HIDDEN;
        uneditedTranscript = false;
        recordingAttempt = false;
        chatScroll = 0;
        refreshContexts();
        show(Page.HOME);
    }

    private void cancelRequest() {
        bridge.cancel();
        cancelling = bridge.busy();
    }

    private void stopAttempts() {
        cancelRequest();
        microphone.cancel();
        if (origin != null && origin.action() != null) MandarinAudio.stop();
        if (voice != null) {
            voice.close();
        }
    }

    @Override
    public void close() {
        if (page == Page.TEACH) leaveTeaching();
        else client.setScreen(parent);
    }

    @Override
    public void removed() {
        if (page == Page.HOME && pending != null) {
            if (pending.action() == Action.STATUS || pending.action() == Action.TURN) {
                homeRetry = pending.action();
            }
            pending = null;
        }
        stopAttempts();
        super.removed();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        var focused = getFocused();
        if (focused != null && (!children().contains(focused)
                || page == Page.TEACH && (focused == teachButton || focused == secondPreset))) {
            setFocused(null);
            if (composer != null && idle()) setInitialFocus(composer);
        }
        return handled;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (composer != null && composer.isFocused()
                && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && canSend()) {
            send();
            return true;
        }
        if ((page == Page.CHAT || page == Page.TEACH) && (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN)
                && chatOverflow > 0) {
            scrollChat(key == GLFW.GLFW_KEY_PAGE_UP ? -36 : 36);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if ((page == Page.CHAT || page == Page.TEACH) && mouseX >= left + PAD && mouseX <= left + panelWidth - PAD
                && mouseY >= top + chatTextTop() && mouseY <= top + CHAT_TEXT_END && chatOverflow > 0) {
            scrollChat((int) Math.round(-amount * 24));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    private void scrollChat(int distance) {
        if (distance != 0 && hint != null) hint.interrupt();
        chatScroll = Math.max(0, Math.min(chatOverflow, chatScroll + distance));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0x6806100f, 0xbd040909);
        box(ctx, 3, 3, panelWidth + 3, PANEL_HEIGHT + 3, 0x76000000);
        box(ctx, 0, 0, panelWidth, PANEL_HEIGHT, RULE);
        ctx.fillGradient(left + 1, top + 1, left + panelWidth - 1, top + PANEL_HEIGHT - 1,
                0xff20362e, 0xff131e1c);
        box(ctx, 1, 1, panelWidth - 1, 3, JADE);
        box(ctx, 1, 39, panelWidth - 1, 40, RULE);
        box(ctx, 1, 204, panelWidth - 1, PANEL_HEIGHT - 1, 0xff101b19);
        text(ctx, page == Page.CHAT || page == Page.TEACH ? plan.languageLabel() : "EVERYDAY MANDARIN  /  TUTOR",
                PAD, 8, JADE);
        heading(ctx, switch (page) {
            case HOME -> "Mandarin tutor";
            case SCENES -> "Choose a scene";
            case CHAT -> sceneName(context().scene());
            case TEACH -> origin.action() == null ? language("Teach me", "教教我") + " · " + sceneName(context().scene())
                    : language("Your recent action", "刚才的动作") + " · " + origin.action().question().event().title();
            case SETTINGS -> "ChatGPT settings";
            case ACCOUNTS -> "Choose an account";
            case MODELS -> "Choose a model";
            case WELCOME -> "ChatGPT connected";
        }, PAD, 21, page == Page.WELCOME ? contentWidth() : panelWidth - 111, 1.24f, PAPER);
        switch (page) {
            case HOME -> drawHome(ctx);
            case CHAT, TEACH -> drawChat(ctx);
            case SETTINGS -> drawSettings(ctx);
            case SCENES -> drawPager(ctx, contexts.size() - 1);
            case ACCOUNTS -> drawPager(ctx, accounts.size() + 1);
            case MODELS -> {
                drawPager(ctx, models.size());
                if (models.isEmpty()) {
                    paragraph(ctx, currentStatus(), PAD, 56, contentWidth(), 32, GOLD);
                }
            }
            case WELCOME -> drawWelcome(ctx);
        }
        super.render(ctx, mouseX, mouseY, delta);
        if ((page == Page.HOME || page == Page.CHAT) && !plan.language().englishTask()) {
            drawGoalTooltip(ctx, mouseX, mouseY);
        }
    }

    private void drawHome(DrawContext ctx) {
        Context chosen = context();
        card(ctx, 71, 140);
        heading(ctx, sceneName(chosen.scene()), 20, 78, contentWidth() - 28, 1.17f, PAPER);
        paragraph(ctx, goal(chosen), 20, 95, contentWidth() - 16, 20, GOLD);
        String accountStatus = connected() ? "Signed in to ChatGPT" : "ChatGPT not connected";
        text(ctx, accountStatus, PAD, 145, connected() ? JADE : MUTED);
        String summary = plan.summary(System.currentTimeMillis());
        int summaryWidth = contentWidth() - textRenderer.getWidth(accountStatus) - 12;
        String shortSummary = trimmed(summary, summaryWidth);
        text(ctx, shortSummary, panelWidth - PAD - textRenderer.getWidth(shortSummary), 145, MUTED);
        String message = currentStatus();
        if (message.isEmpty()) {
            message = plan.error();
        }
        paragraph(ctx, message == null || message.isEmpty() ? PRIVACY : message,
                PAD, 157, contentWidth(), 21, message == null || message.isEmpty() ? MUTED : GOLD);
    }

    private void drawChat(DrawContext ctx) {
        card(ctx, 43, 155);
        if (page == Page.TEACH) {
            if (teaching.latest() != null && (plan.language() == TutorLanguage.ENGLISH
                    || plan.language() == TutorLanguage.CHINESE_ONLY)) {
                text(ctx, language("Example", "例句"), 20, 51, JADE);
            }
        } else {
            String progressLabel = complete() ? "Session complete" : "Reply " + (replies + 1) + " / " + MAX_REPLIES;
            text(ctx, progressLabel, 20, 51, complete() ? GOLD : JADE);
        }
        box(ctx, 19, 67, panelWidth - 19, 68, RULE);
        if (page == Page.TEACH && origin.action() != null && teaching.latest() == null) {
            chatOverflow = chatScroll = 0;
            WorldHud.study(ctx, origin.action(), plan.language(), showMeaning,
                    left + panelWidth / 2, top + 86, client.inGameHud.getTicks());
        } else {
            drawTranscript(ctx);
        }
        String message = currentStatus();
        if (!microphone.status().isEmpty() && recordingAttempt) {
            message = microphone.status();
        } else if (message.isEmpty()) {
            message = voice.status();
        }
        if (message.isEmpty()) {
            message = plan.error();
        }
        String guide = waitingForReply() ? hint.show() : "";
        String fallback = guide.isEmpty() ? defaultChatStatus() : language(
                "Need an example? Choose Teach me.", "想看例句？点「教教我」。");
        paragraph(ctx, message == null || message.isEmpty() ? fallback : message,
                PAD, 157, contentWidth(), 19, message == null || message.isEmpty() ? MUTED : GOLD);
        if (page == Page.TEACH) {
            text(ctx, language("Ask sends this chat to ChatGPT.", "提问会将本段练习发给 ChatGPT。"), PAD, 211, JADE);
        } else if (guide.isEmpty()) {
            String account = connected() ? "Signed in to ChatGPT" : "ChatGPT disconnected";
            text(ctx, trimmed(account, contentWidth() - (complete() ? 96 : 165)),
                    PAD, 211, connected() ? JADE : GOLD);
        } else {
            String clue = (plan.language().englishTask() ? "Hint  " : "提示  ") + guide;
            float scale = Math.min(1f, (contentWidth() - 165f) / textRenderer.getWidth(clue));
            scaled(ctx, Text.literal(clue).asOrderedText(), PAD, 211, scale, JADE);
        }
    }

    private void drawTranscript(DrawContext ctx) {
        List<Line> lines = page == Page.TEACH ? teachingLines() : chatLines();
        int textHeight = lines.stream().mapToInt(this::lineHeight).sum();
        int textTop = chatTextTop();
        int visibleHeight = CHAT_TEXT_END - textTop;
        chatOverflow = Math.max(0, textHeight - visibleHeight);
        scrollChat(0);
        ctx.enableScissor(left + 19, top + textTop, left + panelWidth - 18, top + CHAT_TEXT_END);
        int y = textTop - chatScroll;
        for (Line line : lines) {
            scaled(ctx, line.text(), 20, y, line.scale(), line.color());
            y += lineHeight(line);
        }
        ctx.disableScissor();
        if (chatOverflow > 0) {
            int thumb = Math.max(8, visibleHeight * visibleHeight / textHeight);
            int position = textTop + (visibleHeight - thumb) * chatScroll / chatOverflow;
            box(ctx, panelWidth - 17, textTop, panelWidth - 15, CHAT_TEXT_END, RULE);
            box(ctx, panelWidth - 17, position, panelWidth - 15, position + thumb, JADE);
        }
    }

    private List<Line> teachingLines() {
        List<Line> lines = new ArrayList<>();
        TutorLanguage language = plan.language();
        var lesson = teaching.latest();
        if (lesson == null) {
            append(lines, taskLabel(), GOLD, 1);
            if (reveal.includes(Reveal.CHINESE)) append(lines, turn.zh(), PAPER, 1.24f);
            if (reveal.includes(Reveal.ENGLISH)) append(lines, turn.en(), MUTED, 1);
            append(lines, language("Try a reply or ask me about this line. Press Ask when you're ready.",
                    "试着回答，或者问问我这句话的意思。准备好后按「提问」。"), JADE, 1);
            return lines;
        }
        append(lines, lesson.explanation(), PAPER, 1);
        if (language == TutorLanguage.ENGLISH) append(lines, lesson.en(), MUTED, 1);
        append(lines, lesson.zh(), PAPER, 1.36f);
        if (language.englishTask() || showMeaning) append(lines, lesson.py(), GOLD, 1);
        if (showMeaning) append(lines, lesson.en(), MUTED, 1);
        append(lines, lesson.practice(), JADE, 1);
        return lines;
    }

    private List<Line> chatLines() {
        List<Line> lines = new ArrayList<>();
        append(lines, taskLabel(), GOLD, 1);
        boolean englishFirst = plan.language() == TutorLanguage.ENGLISH;
        if (englishFirst && reveal.includes(Reveal.ENGLISH)) {
            append(lines, turn.en(), PAPER, 1);
        }
        if (reveal.includes(Reveal.CHINESE)) {
            append(lines, turn.zh(), PAPER, 1.36f);
        }
        if (reveal.includes(Reveal.PINYIN)) {
            append(lines, turn.py(), GOLD, 1);
        }
        if (!englishFirst && reveal.includes(Reveal.ENGLISH)) {
            append(lines, turn.en(), MUTED, 1);
        }
        if (immersion ? feedbackVisible : hasClassicFeedback()) {
            appendFeedback(lines);
        }
        return lines;
    }

    private boolean hasFeedback() {
        return !turn.better().isEmpty() || !turn.note().isEmpty();
    }

    private boolean hasClassicFeedback() {
        return !turn.better().isEmpty() || (showsNote() && !turn.note().isEmpty());
    }

    private boolean showsNote() {
        return immersion || reveal.includes(Reveal.PINYIN) || chineseNote;
    }

    private void appendFeedback(List<Line> lines) {
        if (!turn.better().isEmpty()) {
            append(lines, (plan.language().englishTask() ? "Try  " : "试试  ") + turn.better(), JADE, 1.12f);
        }
        if (showsNote()) {
            append(lines, turn.note(), turn.better().isEmpty() ? JADE : PAPER, 1);
        }
    }

    private int chatTextTop() {
        return page == Page.CHAT && immersion ? 91 : CHAT_TEXT_TOP;
    }

    private String defaultChatStatus() {
        if (page == Page.TEACH) {
            if (chatOverflow > 0) return language("Scroll for more · PgUp / PgDn", "滚动查看更多 · PgUp / PgDn");
            if (origin.action() != null && teaching.latest() == null) {
                return connected() ? language("Ask about the phrase or try saying it your way.", "问问这句话的用法，或试着用自己的话说。")
                        : language("Sign in to ask a question or get feedback.", "登录后可以提问或请老师点评。");
            }
            return teaching.latest() == null
                    ? language("An example counts as help, but costs no turn.", "看例句算作使用提示，不占回合。")
                    : language("Try it here or ask another question.", "试着回答，或继续提问。");
        }
        if (chatOverflow > 0) {
            return "Scroll for more · PgUp / PgDn";
        }
        if (complete()) {
            return plan.summary(System.currentTimeMillis());
        }
        if (teaching.latest() != null) return language("Try it in your own words.", "请用自己的话回答。");
        if (reveal == Reveal.HIDDEN && !heardPrompt && !voice.heard()) {
            return plan.language().englishTask() ? "Use Play or Show Chinese." : "请重听或显示中文。";
        }
        return plan.language().englishTask() ? "Reply in Mandarin. You can type pinyin." : "请用中文回答。";
    }

    private void drawGoalTooltip(DrawContext ctx, int mouseX, int mouseY) {
        boolean inChat = page == Page.CHAT;
        int lineTop = inChat ? chatTextTop() - chatScroll : 95;
        int visibleTop = inChat ? chatTextTop() : 95;
        int visibleBottom = inChat ? CHAT_TEXT_END : 115;
        if (mouseY < top + Math.max(visibleTop, lineTop) || mouseY >= top + visibleBottom) {
            return;
        }
        String task = inChat ? taskLabel() : Immersion.goal(context());
        int taskWidth = inChat ? panelWidth - 42 : contentWidth() - 16;
        int taskHeight = textRenderer.wrapLines(Text.literal(task), taskWidth).size() * (textRenderer.fontHeight + 2);
        if (mouseX >= left + 20 && mouseX < left + 20 + Math.min(taskWidth, textRenderer.getWidth(task))
                && mouseY < top + lineTop + taskHeight) {
            ctx.drawOrderedTooltip(textRenderer,
                    textRenderer.wrapLines(Text.literal(context().goal()), Math.min(220, contentWidth())),
                    mouseX, mouseY);
            goalHelpSeen |= inChat;
        }
    }

    private String goal(Context chosen) {
        return plan.language().englishTask() ? chosen.goal() : Immersion.goal(chosen);
    }

    private String taskLabel() {
        return (plan.language().englishTask() ? "Goal  " : "任务  ") + goal(context());
    }

    private void append(List<Line> lines, String value, int color, float scale) {
        if (!value.isEmpty()) {
            for (OrderedText part : textRenderer.wrapLines(Text.literal(value), (int) ((panelWidth - 42) / scale))) {
                lines.add(new Line(part, color, scale));
            }
        }
    }

    private int lineHeight(Line line) {
        return (int) Math.ceil(textRenderer.fontHeight * line.scale()) + 2;
    }

    private void drawSettings(DrawContext ctx) {
        card(ctx, 45, 77);
        String label = accountChoice.isEmpty() ? "Sign in to ChatGPT"
                : label(accounts, accountChoice, "Saved account");
        text(ctx, trimmed(label, contentWidth() - 16), 20, 50, PAPER);
        String detail = accountChoice.equals(activeAccount) && connected() ? "Active account"
                : accountChoice.isEmpty() ? "Eligible tutor requests use your plan or credits."
                : "Continue with ChatGPT to activate this account.";
        text(ctx, trimmed(detail, contentWidth() - 16), 20, 63, MUTED);
        String message = currentStatus();
        paragraph(ctx, message.isEmpty() ? PRIVACY + " Speech recognition runs on this device." : message,
                PAD, 164, contentWidth(), 34, message.isEmpty() ? MUTED : GOLD);
        if (connected()) {
            text(ctx, "Signed in to ChatGPT", PAD, 211, JADE);
        }
    }

    private void drawWelcome(DrawContext ctx) {
        card(ctx, 52, 151);
        text(ctx, "ChatGPT", 20, 63, JADE);
        heading(ctx, "You're signed in to ChatGPT", 20, 80, contentWidth() - 16, 1.2f, PAPER);
        paragraph(ctx, "Eligible tutor requests use your ChatGPT plan or credits. Review your usage and limits in ChatGPT settings.",
                20, 105, contentWidth() - 16, 40, MUTED);
    }

    private void drawPager(DrawContext ctx, int count) {
        int pages = (count + PICKS_PER_PAGE - 1) / PICKS_PER_PAGE;
        if (pages > 1) {
            text(ctx, (pickPage + 1) + " / " + pages, 132, 211, MUTED);
        }
    }

    private String currentStatus() {
        if (pending == null) return status;
        return pending.action() == Action.TEACH ? language(pending.action().status, "正在准备例句…") : pending.action().status;
    }

    private String sceneName(String id) {
        if (!plan.language().englishTask() && Immersion.scene(id) != null) return Immersion.scene(id).name();
        for (Lesson lesson : lessons) {
            if (lesson.id().equals(id)) {
                return lesson.title();
            }
        }
        return switch (id) {
            case "shopping" -> "Clothes shopping";
            case "clinic" -> "Book an appointment";
            case "renting" -> "Rent an apartment";
            case "social" -> "Weekend plans";
            case "transport" -> "At the train station";
            case "restaurant" -> "At a restaurant";
            default -> "Everyday conversation";
        };
    }

    private static String label(List<Choice> choices, String id, String fallback) {
        return choices.stream().filter(choice -> choice.id().equals(id)).findFirst().map(Choice::label).orElse(fallback);
    }

    private int contentWidth() {
        return panelWidth - 2 * PAD;
    }

    private void card(DrawContext ctx, int y, int bottom) {
        box(ctx, PAD, y, panelWidth - PAD, bottom, RULE);
        box(ctx, PAD + 1, y + 1, panelWidth - PAD - 1, bottom - 1, CARD);
        box(ctx, PAD, y, PAD + 2, bottom, JADE);
    }

    private void box(DrawContext ctx, int x, int y, int right, int bottom, int color) {
        ctx.fill(left + x, top + y, left + right, top + bottom, color);
    }

    private void text(DrawContext ctx, String value, int x, int y, int color) {
        ctx.drawText(textRenderer, value, left + x, top + y, color, false);
    }

    private String trimmed(String value, int width) {
        return textRenderer.getWidth(value) <= width ? value : textRenderer.trimToWidth(value, width - 7) + "…";
    }

    private void heading(DrawContext ctx, String value, int x, int y, int w, float scale, int color) {
        String title = trimmed(value, (int) (w / scale));
        scaled(ctx, Text.literal(title).asOrderedText(), x, y, scale, color);
    }

    private void scaled(DrawContext ctx, OrderedText line, int x, int y, float scale, int color) {
        var matrices = ctx.getMatrices();
        matrices.push();
        matrices.translate(left + x, top + y, 0);
        matrices.scale(scale, scale, 1);
        ctx.drawText(textRenderer, line, 0, 0, color, false);
        matrices.pop();
    }

    private void paragraph(DrawContext ctx, String value, int x, int y, int w, int h, int color) {
        int bottom = y + h;
        for (OrderedText line : textRenderer.wrapLines(Text.literal(value), w)) {
            if (y + textRenderer.fontHeight > bottom) {
                break;
            }
            ctx.drawText(textRenderer, line, left + x, top + y, color, false);
            y += textRenderer.fontHeight + 1;
        }
    }

    private final class TutorButton extends ButtonWidget {
        private final Style style;

        private TutorButton(int x, int y, int w, int h, String label, Style style, Runnable action) {
            super(x, y, w, h, Text.literal(label), button -> action.run(), DEFAULT_NARRATION_SUPPLIER);
            this.style = style;
        }

        @Override
        protected void renderButton(DrawContext ctx, int mouseX, int mouseY, float delta) {
            boolean highlight = active && (isHovered() || isFocused());
            int border = highlight ? PAPER : style == Style.SELECTED || style == Style.PRIMARY ? JADE : RULE;
            int fill = switch (style) {
                case PLAIN -> highlight ? 0xff355146 : 0xff243731;
                case PRIMARY -> highlight ? 0xffb7f4d8 : JADE;
                case SELECTED -> highlight ? 0xff3d6555 : 0xff315347;
                case SIGN_IN -> 0xff101010;
            };
            int ink = switch (style) {
                case PRIMARY -> INK;
                case SELECTED -> JADE;
                case PLAIN, SIGN_IN -> PAPER;
            };
            ctx.fill(getX(), getY(), getX() + width, getY() + height, active ? border : RULE);
            ctx.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1,
                    active ? fill : 0xff1a2924);
            String label = trimmed(getMessage().getString(), width - 10);
            int x = getX() + (width - textRenderer.getWidth(label)) / 2;
            int y = getY() + (height - textRenderer.fontHeight) / 2 + 1;
            ctx.drawText(textRenderer, label, x, y, active ? ink : 0xff9aafa5, false);
        }
    }
}
