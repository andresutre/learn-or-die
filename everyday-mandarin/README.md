# Everyday Mandarin

Start playing Homestead. When you get hungry, listen for 我有点饿了。 Say what you want to do next, such as 我去做饭。 Look at a villager for a second and you can hear a question. Try answering aloud before the two Chinese replies appear.

The mod uses simplified Chinese, tone-marked pinyin and English learning aids. World prompts are in Mandarin. The tutor starts with spoken English guidance and gradually switches to Mandarin. It runs on the client with Fabric and Fabric API for Minecraft Java 1.20.1. Homestead 2.0.2 includes both dependencies.

Chinese characters use a [subset of Noto Sans SC Medium](src/main/resources/assets/everyday_mandarin/font/PROVENANCE.md) wherever Minecraft uses its default font, including in other mods. English and pinyin keep their usual lettering. The JAR includes the font and its [SIL Open Font License](src/main/resources/assets/everyday_mandarin/font/OFL.txt).

## Learn while you play

Chop a log and the teacher says **我在砍树。** (*Wǒ zài kǎn shù*). It means “I'm chopping down a tree.” The caption pairs each Chinese word with its pinyin in the same color. Look for **我在** before the verb for an action in progress, the action in orange and the object in green. Press **Backslash** while the caption is visible to hear it slowly and see a tip. As the tutor moves to **Chinese first**, the English line disappears. **Chinese only** hides pinyin too.

Choose **Home → Immersion → Settings → Teacher** to see both teachers and hear a sample. Your choice is saved locally. **梅老师 (Méi)** is the default. She connects each of the 24 actions to an everyday expression, such as **砍价** (*kǎn jià*, to haggle). **林老师 (Lín)** explains the original words, such as **砍** (to chop). The portrait and tutor voice settings stay independent.

When a question is due, the teacher might follow up with **要我帮你搬木头吗？** (“Want me to help carry the wood?”). You can answer **好，谢谢你。** (“Yes, thanks.”). Press **Home → AI tutor → Teach this** to revisit the phrase, play it and read the tip offline. With Mei, **Play** repeats the action and **Example** plays the related expression. **Try it** reopens the question. To get personal feedback, type or choose a question or try your own sentence, then press **Ask**. This sends the lesson and your message to the connected tutor.

The 24 actions include mining, digging, planting, harvesting and placing blocks. The mod waits for Minecraft to confirm the block change. In Homestead, right-clicking ripe carrots, potatoes or wheat also works when RightClickHarvest replants the crop. Custom crops and tools that bypass ordinary block updates may go unnoticed. A different action can play after four seconds on Normal, three on Often or ten on Calm. Repeating the same action waits for the full prompt interval. A new action leaves an open question alone.

The client also listens for changes in your surroundings. You can hear the morning weather after waking up, a reminder to pick a ripe crop or a suggestion to head home at dusk. There are also lines for starting a ride, walking, shopping, eating, cooking, farming, animals, furniture, building and rain. The phrase appears just above the hotbar. The animated teacher stays in the lower right. Keep playing if you want to skip it. The game never pauses, opens a quiz or counts an ignored line against you.

While you play, a caption shows just the phrase and your learning aids. When the teacher asks a question, you’ll see your current shortcuts beside the replies. Listening practice gives you time to answer aloud before the choices appear. These are the default keys.

- **Insert** picks the first reply. **End** picks the second. A matching answer turns green and plays aloud. In **English first** and **Bilingual** you also see the pinyin and meaning. If you miss, the speaker asks again in simpler Chinese. Another miss plays a model reply.
- **Backslash** replays the line slowly and reveals pinyin. Press it again for the English meaning. If you already see both, **Replay** keeps them visible. With sound off, **More time** keeps the line on screen.
- To answer by voice, bind **Hold to speak · local Mandarin reply** under **Options > Controls > Key Binds > Everyday Mandarin**. It starts unbound. When the choices appear, hold your key, wait for 录音中, say the matching reply and release. A local recognizer checks the displayed wording, ignoring spaces and punctuation. It also understands requests such as 能再说一遍吗？ and 请说慢一点。 If it cannot match your words, try again or press a reply key. It never scores an unmatched transcript as a mistake.
- **Home** opens the lessons. Select **刚才 · Practice this moment** to revisit a recent event. The tutor offers the same practice under **Try it** for a narrated action or **刚才** for other events. You can rebind all four keyboard shortcuts in Controls.

If you heard a question, this shortcut replays it. After an observation, such as a change in the weather, it offers a question about that event. Choose a Chinese reply and listen to the example. **提示 Help** reveals pinyin and English. **再练 Again** lets you try again without affecting your score.

If you pause, a simpler Chinese question and a clue appear in the world caption after about nine seconds. For example, when a villager asks 你住哪儿？ the clue is 想想家离这里有多远。 In **刚才** and **Offline practice**, look for a Chinese clue above the question after about twelve seconds. You can turn these clues and the tutor's automatic hints off under **Home → Immersion → Settings → Hints after a pause**. Manual help still works.

The client remembers one event for up to two minutes. For the first 30 seconds, walking or a change in the weather won't replace an interaction such as a trade. Changing worlds or turning off world prompts clears the event.

These are local conversations. Villagers still trade normally. Your answers do not change trades, appear in chat or go to a server. World prompts use packaged audio and never start ChatGPT or turn on the microphone by themselves. A screen, loss of focus or detected danger cancels the current prompt and any recording. Damage, attacks and nearby visible hostile mobs are some of the danger signals. The mod cannot anticipate every threat.

**Home → 听力 Immersion → Settings → World prompts** sets the minimum interval for world prompts and follow-up questions. Normal allows a prompt every 45 seconds, Often every 20 and Calm every 90. Repeated situations wait longer. A prompt also needs a fresh activity, so you can go longer without hearing one. Choose **Listen only** for short observations without reply choices or **Off** to disable them. **Action captions** controls action narration and its questions. **Teacher portrait** shows or hides the animated teacher. She winks when you get an answer right. **World audio** controls sound separately. With audio off, questions appear in writing.

Your first answer to a question updates the listening schedule. A hint, a visible transcript or muted playback counts as assistance. An extra try after a miss is free. After you answer both beginner questions for a situation independently, a longer question becomes available. The next session can bring back missed phrases, and another situation can practice the same skill. The tutor's **Daily practice** can use a weak skill to choose a new roleplay after any pending tutor and lesson reviews. It receives the usual roleplay task, with no raw world events or recordings.

## Practice on demand

1. Find a safe spot. The world keeps running while the screen is open. **Esc** closes it.
2. Press **Home → 听力 Immersion → Daily mix** for five listening questions. Each round draws from 36 prompts about objects, numbers, times and tones. You can also pick one topic. In **Tones**, listen for the last syllable after 我说的是… and pick its tone. The synthetic training clips exaggerate the pitch changes.
3. Use **Replay** as often as you need. **Slow**, **Transcript** and **English** count as help. After answering, hover over **Prompt** for the meanings. Play the model reply and repeat it aloud. **Shadow → Record** lets you check what the local recognizer heard.
4. Choose one of eight conversations on the **Home** screen. Listen and answer aloud before choosing **Show replies**. Use **Show words & meaning** for text and translation. After three turns, say the new request in **Free practice** before you open the example.
5. Try **Immersion → Challenge** for a different real-life task each day. Say it once in the game and use it again away from the screen. **Explain** gives you the English instructions. **Try with AI tutor** starts the corresponding scene with its usual tutor goal.

Hover over one of 139 supported items to see the Chinese name and a short everyday phrase. An apple shows 苹果 and 洗两个苹果。 Hold **Shift** for pinyin. The original item names stay visible. The vocabulary includes items from Farmer's Delight and Let's Do mods.

In **Immersion → Settings**, turn off **Listen first** to return to reading mode. You can separately change **Item names**, **Item pinyin**, **World audio** and **Tutor voice**. The tutor rotates among three voices between conversations unless you pick a fixed voice. Rebind **Home** under **Options > Controls > Key Binds > Everyday Mandarin**.

## Talk with the Mandarin tutor

1. Press **Home** and open **中文 AI tutor**. You can also choose **Try with AI tutor** from a lesson's free practice.
2. Select **Continue with ChatGPT**. Finish sign-in in your browser and choose whether to authorize use of your ChatGPT plan. Return to Minecraft. **Settings** lets you select a saved account, add another, choose an available model or sign out.
3. **Daily practice** picks a task for you. It considers your recent mistakes, due phrases, offline reviews and recent activity. **Choose a scene** lets you pick a different topic. Opening the tutor from a specific lesson keeps that lesson selected.
4. Choose **Start conversation**. Listen to the speaker, then type, paste Chinese text or click **Record**. Check the transcript before clicking **Send** or pressing Enter. **Show Chinese**, **Show pinyin** and **Show English** reveal one layer at a time. **Hide** returns to listening.
5. After a correction, try saying the improved sentence in your own words. For example, 我要两苹果 is missing the measure word 个. Try 我要两个苹果. The tutor can accept different wording that meets the same goal. Scroll inside the conversation or use Page Up and Page Down to see longer feedback.

### Ask your tutor to teach you

During a conversation, choose **Teach me** (**教教我**) to pause on the current line. Try **How do I answer?** or **A polite reply?** to fill the box. You can also type a question in English, Mandarin or pinyin, or use **Record** to speak Mandarin. Check the text, then choose **Ask** (**提问**) or press Enter.

For example, after 你要几个苹果？ ask “Why do I need 个?” The tutor can explain how to count apples, model 我要两个苹果 and ask you to try ordering three. Try 我要三个苹果 in the same box and choose **Ask** for feedback. **Play** repeats the speaker’s line before you ask. Once you get an example, **Play** and **Slow** replay it. The language setting controls how much English and pinyin you see.

**Back to chat** or Escape returns to the shopkeeper with your draft intact. Practice here uses no roleplay turns. Receiving a lesson counts as help on the current reply. Opening the page alone has no effect on your progress. Cancelling a request stops the local wait. A request already sent may still count toward ChatGPT usage.

### Ask the speaker for help

To practice asking for help, open **Immersion → Ask for help**. In a listen-first tutor conversation, try typing or recording one of these requests on its own.

- 能再说一遍吗？ replays the line.
- 请说慢一点。 plays it slowly.
- 我没听懂。 or 这是什么意思？ reveals the meaning.

When **Send** changes to **Repeat**, **Slow** or **Explain**, confirming the request acts locally and leaves your turn open. If the button still says **Send**, check the text. Confirming it sends a normal reply.

### How the tutor changes languages

Leave **Auto** on to let the tutor choose the language, speaking level and visible text. The English coach and Mandarin speaker use local voices. Each roleplay lasts up to five replies.

1. **English first** explains the task in English, gives the meaning of the speaker's line, then plays the Mandarin. You can read the characters and pinyin.
2. **Bilingual** plays Mandarin first and gives the English meaning afterward. The written translation is optional.
3. **Chinese first** gives the opening task in English. The conversation continues in Mandarin with Chinese text.
4. **Chinese only** starts each turn with Mandarin audio and a Chinese goal. Reveal the text or meaning whenever you need it.

The counter beside **Auto** shows progress toward the next stage. Three correct replies using just the support provided at your stage move you forward. An extra hint or correction lets you practice without advancing. Two retries bring back a stage of support. Silence never lowers your level. The daily goal of three unaided replies counts separately.

Click **Auto** to select a fixed stage. Keep clicking to return to Auto and resume your saved progress. **Play** and **Slow** replay just the Mandarin line. Turning off **Listen first** in Immersion settings lets you read the tutor's lines without automatic narration. Offline tutor exercises use your selected language stage and leave your course progress unchanged.

With **Hints after a pause** on, the tutor asks ChatGPT for a short Chinese clue along with its next line. For example, after 你要几个？ you might see **提示  想想要买几个**. The clue appears below the reply box after about twelve seconds of silence. The timer waits for playback to finish and for Minecraft to have focus. Typing, recording or replaying interrupts it. If the tutor receives no usable clue, it encourages you to try one or two words.

Waiting sends no request, activates no microphone and costs no attempt. If you see a clue and answer, the tutor counts your answer as assisted. Ignoring a world prompt leaves your score unchanged.

The tutor can make mistakes. Its assessments affect the tutor schedule and practice totals. If a conversation fails to start, select **离线练习 Offline practice** to practice the selected scene or a related skill with recorded audio. **返回 Back** takes you back to the same scene. **重试 Retry** makes a new request to ChatGPT. Opening offline practice never sends a request. If tutor audio is muted or fails, the Chinese line appears automatically.

### Account, usage and privacy

The optional tutor uses OpenAI's [Sign in with ChatGPT](https://developers.openai.com/siwc/token-sharing-open-source) flow. Eligible requests use your plan allowance or permitted credits. Select **Manage usage** to [review your limits](https://chatgpt.com/settings/usage). Plan availability and models depend on your account. The mod never asks for an API key.

Opening the tutor only checks local account status. Opening the model picker or starting a conversation can request the available models. **Start conversation** shares the scenario, goal, skill, help level and selected review phrase with OpenAI. **Send** also shares your confirmed reply and recent lines in this conversation. **Ask** shares the scene, current speaker's line, your confirmed question or attempt, and up to two recent teaching exchanges about this line. Questions stay out of roleplay history. Opening **Teach me** and choosing a suggested question send nothing. Use fictional details. The tutor has no game tools and receives no microphone audio, Minecraft chat, server address or player inventory. The mod sends these text requests with `store: false`. Review [OpenAI's data controls](https://developers.openai.com/api/docs/guides/your-data) for service-side policies.

The mod keeps tutor progress in `config/everyday-mandarin-tutor.json` for the whole instance. It stores the language preference, course progress, practice targets from a fixed phrase list, skill levels, mistake counts, schedules and the daily count. It does not save raw replies, recordings or conversation history. Different ChatGPT accounts in the same instance share the learner's progress. To start over, close Minecraft and move the tutor progress file elsewhere.

If the tutor says “ChatGPT is unavailable,” check `minecraft/everyday-mandarin/tutor/last-failure.json`. The helper records the stage of the latest failed model lookup or conversation request. When available, it includes the HTTP status and recognized error codes, types and parameter names. It omits credentials, conversation text and server messages. A successful conversation or teaching reply clears the file.

An HTTP status of `200` means the request got a response. The conversation can still fail while the tutor reads it. For `stage` set to `stream`, check `reason`. For example, `failed` means the service reported a failure and `invalid_event_json` means the helper could not parse an event. The optional `hint` is a clue based on a recognized error phrase or reason.

The Windows helper keeps credentials encrypted for your Windows user under `%LOCALAPPDATA%\EverydayMandarin`. Sign out in **Settings** before moving or deleting an installation. The helper attempts to revoke the session, clears the local tokens and keeps the account registration for future sign-in. If it cannot confirm revocation, disconnect the app in ChatGPT settings.

## Revisit difficult phrases

**Immersion → Progress** separates independent successes, successes with help and total attempts across listening, reading, speaking and recall. Listening rounds prioritize retries and due questions. Skipping a question counts as an attempt. Written choices count toward reading. Reading the tutor prompt counts as help for recall. A recognized repetition of a model answer counts as guided speaking practice. The tutor counts an assessed voice reply toward speaking only if you send the transcript unchanged.

Choose **Review due** for the oldest due conversation turns. A missed first choice brings that turn back in ten minutes. Correct independent first choices on new or due turns schedule the next review in 1, 3, 7, 14 and then 30 days. Immediate retries and early correct replays do not advance the schedule. In listen-first mode, a correct answer with help preserves the level and brings a due turn back in ten minutes. In reading mode, English fades first, then pinyin. **Reveal hints** restores both.

The instance shares practice across worlds and servers. The `config` folder holds `everyday-mandarin.json` for conversation reviews, `everyday-mandarin-practice.tsv` for skill totals and listening schedules, and `everyday-mandarin-immersion.json` for settings. To reset one, close Minecraft and move the corresponding file elsewhere.

## Practice speaking

On a reply or example, click **Speak**, then **Start recording**. Wait for **Listening...**, say the line and click **Stop recording**. Recording stops after eight seconds. Leaving the page or switching away from Minecraft cancels the attempt.

Compare the local transcript with the target. Speech recognition can substitute similar-sounding characters. It cannot reliably judge tones or pronunciation and does not affect reviews.

The mod keeps audio in memory and passes it to a local process. Offline speaking practice never sends a transcript. In the AI tutor, you can edit the transcript before sending it as text. Other voice chat apps and mods have their own microphone settings. Mute them if you want to practice privately.

## Build and install

Use JDK 17 or 21. In this directory, run `gradlew.bat build` on Windows or `./gradlew build` on macOS and Linux. Close Minecraft and put `build/libs/everyday-mandarin-1.12.1.jar` in the instance's `mods` directory. Move any older Everyday Mandarin JAR out of that directory first. Servers need no changes.

Offline lessons, reviews and both playback speeds work with the JAR alone. If your tutor helper predates 1.8.0, rerun the installer for **Teach me** and **Teach this**. The installer also adds the English pronunciation dictionary if it is missing. To install or update the tutor, local transcription and local speech synthesis, use 64-bit Python 3.11 on Windows. Run this command from this directory, using the Minecraft folder that contains `mods`.

```powershell
py -3.11 tools/install_tutor.py "C:\path\to\minecraft"
```

Setup downloads and verifies the [Mandarin Paraformer model](https://huggingface.co/csukuangfj/sherpa-onnx-paraformer-zh-2024-03-09) and [Kokoro Mandarin voice](https://huggingface.co/hexgrad/Kokoro-82M-v1.1-zh). It creates a Python environment under `minecraft/everyday-mandarin`. Keep Python installed. For just offline transcription, run `tools/install_voice.py` instead. To run the helper tests without using a ChatGPT account, run

```powershell
& "C:\path\to\minecraft\everyday-mandarin\voice\Scripts\python.exe" -I -B -m unittest discover -s tools/tests
```

To uninstall, close the game and move the JAR out of `mods`. You can remove the helper directory and review file separately. Check for any backups you want to keep first.

## Edit a lesson

The original dialogues live in [lessons.json](src/main/resources/assets/everyday_mandarin/lessons.json). A review is tied to the scene ID and the exact correct Chinese reply. Changing either starts a new review for that turn.

[actions.json](src/main/resources/assets/everyday_mandarin/actions.json) pairs each action with a sentence, a tip and a practice question. Use one space-separated syllable per Chinese character in the action line and keep the 我在 + verb + object pattern.

## Animate the teacher

Both teachers use 64 × 80 pixel art. The top 40 rows control the eyes, and the bottom 40 rows control the mouth. Edit [mei.mjs](tools/mei.mjs) for Mei or [portrait.mjs](tools/portrait.mjs) for Lin. With Node.js 24, run `npm ci --prefix tools` and `npm run portrait --prefix tools` from this directory. The generator checks that the eyes and mouth can animate independently and writes both sprite sheets bundled with the mod.

Each digit in `mouth.json` selects a mouth shape for 50 milliseconds. The audio generator estimates the shapes from each recording’s loudness and frequency distribution. To rebuild the timing alone, run `python tools/generate_mouth.py` with NumPy and SoundFile installed.

## Generate audio

The bundled audio uses [Kokoro Mandarin](https://huggingface.co/hexgrad/Kokoro-82M-v1.1-zh). To add lines, unpack the [sherpa-onnx Kokoro model](https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-int8-multi-lang-v1_1.tar.bz2) outside the source tree. In a separate Python 3.11 environment, run

```powershell
python -m pip install numpy==2.4.6 sherpa-onnx==2.0.4 soundfile==0.14.0 praat-parselmouth==0.4.7
python tools/generate_audio.py "C:\path\to\kokoro-int8-multi-lang-v1_1"
```

The generator reads `lessons.json`, `ear.json`, `everyday.json`, `thoughts.json`, `world.json` and `actions.json`, creates missing normal and slow clips and rebuilds the sound list. Pass `--refresh-tones` to regenerate the nine tone prompts or `--force` to replace all clips. Recheck the final syllable timing if you change the tone prompts or the voice. Listen to both speeds, remove unused recordings, update the answer checks and run the build again.

Everyday Mandarin is an independent client mod. It includes no Learn or Die code, recordings or lesson content.
