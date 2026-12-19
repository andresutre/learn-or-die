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
import net.fabricmc.loader.api.FabricLoader;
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
    private enum Page { HOME, SCENES, CHAT, SETTINGS, ACCOUNTS, MODELS, WELCOME }
    private enum Style { PLAIN, PRIMARY, SELECTED, SIGN_IN }
    private enum Action {
        STATUS("Checking connection…"),
        LOGIN("Finish signing in in your browser."),
        DISMISS("Saving confirmation…"),
        LOGOUT("Signing out…"),
        MODELS("Loading available models…"),
        TURN("Waiting for your tutor…");

        private final String status;

        Action(String status) {
            this.status = status;
        }
    }

    private record Pending(Action action, String answer) {}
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
    private static final String PRIVACY = "Start and Send share the scene, review phrase and conversation text with ChatGPT.";

    private final MandarinScreen parent;
    private final List<Lesson> lessons;
    private final ReviewBook progress;
    private final String suggestedScene;
    private final TutorPlan plan;
    private final TutorBridge bridge = new TutorBridge();
    private final SpeakingPractice microphone = new SpeakingPractice();
    private final TutorVoice voice = new TutorVoice();
    private final List<Message> history = new ArrayList<>();
    private Page page = Page.HOME;
    private Page settingsReturn = Page.HOME;
    private Page welcomeReturn = Page.HOME;
    private List<Context> contexts;
    private List<Choice> accounts = List.of();
    private List<Choice> models = List.of();
    private Pending pending;
    private Turn turn;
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
    private int helpOverride = -1;
    private int displayedHelp;
    private TextFieldWidget composer;
    private ButtonWidget sendButton;
    private ButtonWidget recordButton;
    private ButtonWidget playButton;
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
        suggestedScene = suggested >= 0 && suggested < lessons.size() ? lessons.get(suggested).id() : "";
        plan = TutorPlan.load(FabricLoader.getInstance().getConfigDir().resolve("everyday-mandarin-tutor.json"));
        refreshContexts();
        if (!suggestedScene.isEmpty()) {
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
        recordButton = null;
        playButton = null;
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
        button(panelWidth - 76, 12, 64, 21, "Settings", Style.PLAIN, () -> settings(Page.HOME))
                .active = idle();
        int half = (contentWidth() - 6) / 2;
        button(PAD, 45, half, 20, "Daily practice", scene == 0 ? Style.SELECTED : Style.PLAIN, () -> {
            scene = 0;
            refreshContexts();
            clearAndInit();
        }).active = idle();
        button(PAD + half + 6, 45, contentWidth() - half - 6, 20, "Choose a scene",
                scene == 0 ? Style.PLAIN : Style.SELECTED, () -> {
                    pickPage = Math.max(0, scene - 1) / PICKS_PER_PAGE;
                    show(Page.SCENES);
                }).active = idle();
        String help = switch (context().level()) {
            case 0 -> "Pinyin + English";
            case 1 -> "Pinyin";
            default -> "Chinese only";
        };
        button(20, 115, panelWidth - 40, 19, (helpOverride < 0 ? "Auto · " : "Help · ") + help,
                Style.PLAIN, () -> {
                    helpOverride = helpOverride == 2 ? -1 : helpOverride + 1;
                    clearAndInit();
                }).active = idle();
        if (connected()) {
            button(PAD, 181, contentWidth(), 21, "Start conversation", limitReached() ? Style.PLAIN : Style.PRIMARY,
                    this::start).active = idle();
        } else {
            button(PAD, 181, contentWidth(), 21, SIGN_IN, Style.SIGN_IN, () -> {
                if (!accounts.isEmpty() && activeAccount.isEmpty()) {
                    settings(Page.HOME);
                } else {
                    submitAndRefresh(Action.LOGIN, activeAccount, "");
                }
            }).active = idle();
        }
        button(PAD, 207, 70, 16, "Offline", Style.PLAIN, this::close);
        if (connected() || limitReached()) {
            usage(panelWidth - 102, 207, 90);
        }
    }

    private void buildChat() {
        button(panelWidth - 91, 12, 79, 21, "End session", Style.PLAIN, this::endSession);
        playButton = button(panelWidth - 192, 46, 37, 18, "Play", Style.PLAIN, () -> voice.play(turn.zh(), false));
        slowButton = button(panelWidth - 151, 46, 37, 18, "Slow", Style.PLAIN, () -> voice.play(turn.zh(), true));
        stopButton = button(panelWidth - 110, 46, 37, 18, "Stop", Style.PLAIN, voice::stop);
        button(panelWidth - 69, 46, 54, 18, displayedHelp == 0 ? "Hide" : "Hints",
                displayedHelp == 0 ? Style.SELECTED : Style.PLAIN, () -> {
                    displayedHelp = displayedHelp == 0 ? 2 : 0;
                    chatScroll = 0;
                    clearAndInit();
                });
        if (complete()) {
            button(PAD, 178, contentWidth(), 22, "Back to tutor", Style.PRIMARY, this::endSession);
        } else {
            composer = addDrawableChild(new TextFieldWidget(textRenderer, left + PAD, top + 178,
                    panelWidth - 146, 22, Text.literal("Your reply")));
            composer.setMaxLength(MAX_ANSWER);
            composer.setEditableColor(PAPER & 0xffffff);
            composer.setPlaceholder(Text.literal("Type or paste your reply"));
            composer.setText(draft);
            composer.setChangedListener(value -> {
                draft = value;
                refreshComposer();
            });
            recordButton = button(panelWidth - 130, 178, 57, 22, "Record", Style.PLAIN, this::record);
            recordButton.setTooltip(Tooltip.of(Text.literal("Up to 8 seconds. Audio stays on this device.")));
            sendButton = button(panelWidth - 69, 178, 57, 22, connected() ? "Send" : "Sign in",
                    limitReached() ? Style.PLAIN : Style.PRIMARY,
                    () -> {
                        if (connected()) {
                            send();
                        } else {
                            settings(Page.CHAT);
                        }
                    });
            if (idle() && !microphone.busy()) {
                setInitialFocus(composer);
            }
        }
        usage(panelWidth - 102, 207, 90);
        refreshComposer();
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
            picks.add(new Pick(sceneName(option.scene()), option.goal(), i == scene, () -> {
                scene = index;
                show(Page.HOME);
            }));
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
        voice.stop();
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
        contexts = plan.choices(suggestedScene, lessons, progress, System.currentTimeMillis());
    }

    private Context context() {
        Context chosen = contexts.get(scene);
        return helpOverride < 0 ? chosen : new Context(chosen.scene(), chosen.situation(), chosen.goal(),
                chosen.focus(), helpOverride, chosen.review());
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
            displayedHelp = context().level();
            submitAndRefresh(Action.TURN, activeAccount, "");
        }
    }

    private void send() {
        if (canSend()) {
            voice.stop();
            submitAndRefresh(Action.TURN, activeAccount, draft.strip());
        }
    }

    private boolean canSend() {
        return page == Page.CHAT && !complete() && connected() && idle()
                && !microphone.busy() && !recordingAttempt && !draft.isBlank();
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
            composer.setEditable(idle() && !micBusy);
            sendButton.active = connected() ? canSend() : idle() && !micBusy;
            recordButton.active = idle() && (!micBusy || microphone.recording());
            recordButton.setMessage(Text.literal(microphone.recording() ? "Finish" : micBusy ? "Working…" : "Record"));
        }
        if (playButton != null) {
            playButton.active = !micBusy;
            slowButton.active = !micBusy;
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
        pending = new Pending(action, answer);
        boolean inference = action == Action.TURN;
        bridge.submit(new Request(action.name().toLowerCase(Locale.ROOT), account, inference ? model : "",
                inference ? context() : null, inference ? List.copyOf(history) : List.of(), answer));
    }

    @Override
    public void tick() {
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
                setInitialFocus(composer);
                status = "Transcript ready. Edit it, then send.";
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
        }
        refreshComposer();
    }

    private void accept(Pending completed, Reply reply) {
        switch (completed.action()) {
            case STATUS, LOGIN, LOGOUT, DISMISS -> {
                String previous = activeAccount;
                activeAccount = reply.active();
                accountChoice = activeAccount;
                accounts = List.copyOf(reply.accounts());
                if (completed.action() == Action.LOGIN || !activeAccount.equals(previous)) {
                    needsLogin = false;
                    model = "";
                    models = List.of();
                }
                if (!activeAccount.equals(previous) && !history.isEmpty()) {
                    endSession();
                    settingsReturn = Page.HOME;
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
            case TURN -> acceptTurn(completed.answer(), reply.turn());
        }
    }

    private void acceptTurn(String answer, Turn received) {
        if (!answer.isEmpty()) {
            history.add(new Message("user", answer));
            replies++;
            if (received.result().equals("pass") || received.result().equals("retry")) {
                plan.record(context(), received, System.currentTimeMillis());
            }
        }
        history.add(new Message("assistant", received.zh()));
        if (history.size() > 10) {
            history.subList(0, 2).clear();
        }
        turn = received;
        draft = "";
        chatScroll = 0;
        page = Page.CHAT;
    }

    private void reject(Action action, String code) {
        error = code == null ? "" : code;
        status = switch (error) {
            case "signin" -> "Sign in again to continue.";
            case "denied" -> "ChatGPT sign-in was declined.";
            case "plan" -> "Plan or workspace blocked access. Try another account in Settings.";
            case "permission" -> "ChatGPT has not granted this tutor access. Use Offline.";
            case "missing" -> "Tutor companion missing. Offline practice is available.";
            case "timeout" -> "That took too long. Try again.";
            case "busy" -> "The companion is busy. Try again in a moment.";
            case "limit" -> "ChatGPT usage limit reached. Open Manage usage.";
            case "network" -> "Connection interrupted. Try again.";
            case "model" -> "Model unavailable. Choose another in Settings.";
            case "invalid" -> "The tutor could not read that reply. Try again.";
            default -> "ChatGPT is unavailable. Try again.";
        };
        if (error.equals("signin") && (action == Action.TURN || action == Action.MODELS)) {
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
        history.clear();
        draft = "";
        status = "";
        error = "";
        replies = 0;
        displayedHelp = 0;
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
        voice.stop();
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void removed() {
        stopAttempts();
        super.removed();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (composer != null && composer.isFocused()
                && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && canSend()) {
            send();
            return true;
        }
        if (page == Page.CHAT && (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN)
                && chatOverflow > 0) {
            scrollChat(key == GLFW.GLFW_KEY_PAGE_UP ? -36 : 36);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (page == Page.CHAT && mouseX >= left + PAD && mouseX <= left + panelWidth - PAD
                && mouseY >= top + CHAT_TEXT_TOP && mouseY <= top + CHAT_TEXT_END && chatOverflow > 0) {
            scrollChat((int) Math.round(-amount * 24));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    private void scrollChat(int distance) {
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
        text(ctx, "EVERYDAY MANDARIN  /  TUTOR", PAD, 8, JADE);
        heading(ctx, switch (page) {
            case HOME -> "Mandarin tutor";
            case SCENES -> "Choose a scene";
            case CHAT -> sceneName(context().scene());
            case SETTINGS -> "ChatGPT settings";
            case ACCOUNTS -> "Choose an account";
            case MODELS -> "Choose a model";
            case WELCOME -> "ChatGPT connected";
        }, PAD, 21, page == Page.WELCOME ? contentWidth() : panelWidth - 111, 1.24f, PAPER);
        switch (page) {
            case HOME -> drawHome(ctx);
            case CHAT -> drawChat(ctx);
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
    }

    private void drawHome(DrawContext ctx) {
        Context chosen = context();
        card(ctx, 71, 140);
        heading(ctx, sceneName(chosen.scene()), 20, 78, contentWidth() - 28, 1.17f, PAPER);
        paragraph(ctx, chosen.goal(), 20, 95, contentWidth() - 16, 20, GOLD);
        String focus = switch (chosen.focus()) {
            case "price" -> "Prices";
            case "quantity" -> "Quantities";
            case "ordering" -> "Ordering";
            case "directions" -> "Directions";
            case "time" -> "Time";
            case "requests" -> "Requests";
            case "description" -> "Descriptions";
            case "location" -> "Location";
            default -> "";
        };
        text(ctx, focus, PAD, 145, JADE);
        String summary = plan.summary(System.currentTimeMillis());
        int summaryWidth = contentWidth() - textRenderer.getWidth(focus) - 12;
        String shortSummary = trimmed(summary, summaryWidth);
        text(ctx, shortSummary, panelWidth - PAD - textRenderer.getWidth(shortSummary), 145, MUTED);
        String message = currentStatus();
        if (message.isEmpty()) {
            message = plan.error();
        }
        paragraph(ctx, message == null || message.isEmpty() ? PRIVACY : message,
                PAD, 157, contentWidth(), 21, message == null || message.isEmpty() ? MUTED : GOLD);
        text(ctx, connected() ? "Using ChatGPT plan" : "Use your ChatGPT plan", 88, 211, connected() ? JADE : MUTED);
    }

    private void drawChat(DrawContext ctx) {
        card(ctx, 43, 155);
        String progressLabel = complete() ? "Session complete" : "Reply " + (replies + 1) + " / " + MAX_REPLIES;
        text(ctx, progressLabel, 20, 51, complete() ? GOLD : JADE);
        box(ctx, 19, 67, panelWidth - 19, 68, RULE);
        List<Line> lines = chatLines();
        int textHeight = lines.stream().mapToInt(this::lineHeight).sum();
        int visibleHeight = CHAT_TEXT_END - CHAT_TEXT_TOP;
        chatOverflow = Math.max(0, textHeight - visibleHeight);
        scrollChat(0);
        ctx.enableScissor(left + 19, top + CHAT_TEXT_TOP, left + panelWidth - 18, top + CHAT_TEXT_END);
        int y = CHAT_TEXT_TOP - chatScroll;
        for (Line line : lines) {
            scaled(ctx, line.text(), 20, y, line.scale(), line.color());
            y += lineHeight(line);
        }
        ctx.disableScissor();
        if (chatOverflow > 0) {
            int thumb = Math.max(8, visibleHeight * visibleHeight / textHeight);
            int position = CHAT_TEXT_TOP + (visibleHeight - thumb) * chatScroll / chatOverflow;
            box(ctx, panelWidth - 17, CHAT_TEXT_TOP, panelWidth - 15, CHAT_TEXT_END, RULE);
            box(ctx, panelWidth - 17, position, panelWidth - 15, position + thumb, JADE);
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
        paragraph(ctx, message == null || message.isEmpty()
                        ? chatOverflow > 0 ? "Scroll for more · PgUp / PgDn"
                        : complete() ? plan.summary(System.currentTimeMillis())
                        : displayedHelp == 2 ? "请用中文回答。" : context().goal()
                        : message,
                PAD, 157, contentWidth(), 19, message == null || message.isEmpty() ? MUTED : GOLD);
        text(ctx, connected() ? "Using ChatGPT plan" : "ChatGPT disconnected", PAD, 211, connected() ? JADE : GOLD);
    }

    private List<Line> chatLines() {
        List<Line> lines = new ArrayList<>();
        append(lines, turn.zh(), PAPER, 1.36f);
        if (displayedHelp <= 1) {
            append(lines, turn.py(), GOLD, 1);
        }
        if (displayedHelp == 0) {
            append(lines, turn.en(), MUTED, 1);
        }
        if (!turn.note().isEmpty() || !turn.better().isEmpty()) {
            if (!turn.better().isEmpty()) {
                append(lines, "试试  " + turn.better(), JADE, 1.12f);
            }
            if (displayedHelp < 2 || context().level() == 2) {
                append(lines, turn.note(), turn.better().isEmpty() ? JADE : PAPER, 1);
            }
        }
        return lines;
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
        String label = accountChoice.isEmpty() ? "Use your ChatGPT plan"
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
            text(ctx, "Using ChatGPT plan", PAD, 211, JADE);
        }
    }

    private void drawWelcome(DrawContext ctx) {
        card(ctx, 52, 151);
        text(ctx, "ChatGPT", 20, 63, JADE);
        heading(ctx, "You're using your ChatGPT plan", 20, 80, contentWidth() - 16, 1.2f, PAPER);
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
        return pending == null ? status : pending.action().status;
    }

    private String sceneName(String id) {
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
