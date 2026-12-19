# Everyday Mandarin

Press **Home** in a Minecraft world to practice Mandarin. Start with one of eight offline conversations, or open **中文 AI tutor** to try your own replies. At the fruit stall, listen to 想买点什么？, ask 苹果多少钱一个？ and finish the purchase.

The mod uses simplified Chinese, tone-marked pinyin and English learning aids. All speech is in Mandarin. It runs on the client with Fabric and Fabric API for Minecraft Java 1.20.1. Homestead 2.0.2 includes both dependencies.

## Practice in Homestead

1. Find a safe spot. The world keeps running while the screen is open. **Esc** closes it.
2. Press **Home** and choose a conversation. You can rebind the key under **Options > Controls > Key Binds > Everyday Mandarin**.
3. Listen with **Play** or **Slow**. Say your reply before choosing it. Hover over a reply for available hints or use **Reveal hints** for all three choices.
4. Check what your reply means. Replay it, practice speaking or try another reply. A short tip explains the useful wording when you get it right.
5. After three turns, open **Free practice**. Say the new request aloud before you click **Show an example**.

Trading, eating, riding, farming, cooking, animals, furniture and building materials can each suggest a conversation once per connection. All eight are always available. Practice buying fruit, ordering lunch, finding the subway, growing tomatoes, making dinner, feeding a cat, buying a table or booking a repair.

## Talk with the Mandarin tutor

1. Press **Home** and open **中文 AI tutor**. You can also choose **Try with AI tutor** from a lesson's free practice.
2. Select **Continue with ChatGPT**. Finish sign-in in your browser and choose whether to authorize use of your ChatGPT plan. Return to Minecraft. **Settings** lets you select a saved account, add another, choose an available model or sign out.
3. Use **Daily practice** or **Choose a scene**. The tutor covers the eight Homestead topics plus clothes shopping, booking an appointment, apartment hunting, making plans with a friend, finding your train and ordering at a restaurant.
4. Choose **Start conversation**. Read the goal and listen with **Play** or **Slow**. Type your own reply, paste Chinese text or click **Record**. Review the transcript before clicking **Send** or pressing Enter in the text box.
5. After a correction, try saying the improved sentence in your own words. For example, 我要两苹果 is missing the measure word 个. Try 我要两个苹果. The tutor can accept different wording that meets the same goal. Scroll inside the conversation or use Page Up and Page Down to see longer feedback.

The tutor aims for three successful replies per day. Each roleplay lasts up to five replies. If you have trouble with quantities at the fruit stall, a later task can ask you for the right number of seedlings. The daily plan uses your recent mistakes, due phrases and offline reviews. As recall improves, it hides English and then pinyin. Click **Auto** to select a different level of help. During a conversation, **Hide** and **Hints** control the current display.

The tutor can make mistakes. Its assessments affect the tutor schedule only. The offline answer keys and review queue stay separate. If the connection fails, use **Offline** to return to the original lessons.

### Account, usage and privacy

The optional tutor uses OpenAI's [Sign in with ChatGPT](https://developers.openai.com/siwc/token-sharing-open-source) flow. Eligible requests use your plan allowance or permitted credits. Select **Manage usage** to [review your limits](https://chatgpt.com/settings/usage). Plan availability and models depend on your account. The mod never asks for an API key.

Opening the tutor only checks local account status. Opening the model picker or starting a conversation can request the available models. **Start conversation** shares the scenario, goal, skill, help level and selected review phrase with OpenAI. **Send** also shares your confirmed reply and recent lines in this conversation. Use fictional details. The tutor has no game tools and receives no microphone audio, Minecraft chat, server address or player inventory. The mod sends these text requests with `store: false`. Review [OpenAI's data controls](https://developers.openai.com/api/docs/guides/your-data) for service-side policies.

The mod keeps tutor progress in `config/everyday-mandarin-tutor.json` for the whole instance. It stores practice targets from a fixed phrase list, skill levels, mistake counts, schedules and the daily count. It does not save raw replies, recordings or conversation history. Different ChatGPT accounts in the same instance share the learner's progress. To start over, close Minecraft and move the tutor progress file elsewhere.

The Windows helper keeps credentials encrypted for your Windows user under `%LOCALAPPDATA%\EverydayMandarin`. Sign out in **Settings** before moving or deleting an installation. The helper attempts to revoke the session, clears the local tokens and keeps the account registration for future sign-in. If it cannot confirm revocation, disconnect the app in ChatGPT settings.

## Revisit difficult phrases

Choose **Review due** to work through the oldest due replies first. A missed first choice brings that turn back in ten minutes with all hints available. Correct first choices on new or due turns schedule the next review in 1, 3, 7, 14 and then 30 days. Immediate retries and early correct replays do not advance the schedule.

The next time you see a learned prompt, the English translation disappears. After another successful scheduled review, the pinyin disappears too. **Reveal hints** restores both for that turn. The goal stays in English and the feedback screen always shows both aids.

The instance stores the review schedule in `config/everyday-mandarin.json` across worlds and servers. To reset it, close Minecraft and move that file outside the config folder.

## Practice speaking

On a reply or example, click **Speak**, then **Start recording**. Wait for **Listening...**, say the line and click **Stop recording**. Recording stops after eight seconds. Leaving the page or switching away from Minecraft cancels the attempt.

Compare the local transcript with the target. Speech recognition can substitute similar-sounding characters. It cannot reliably judge tones or pronunciation and does not affect reviews.

The mod keeps audio in memory and passes it to a local process. Offline speaking practice never sends a transcript. In the AI tutor, you can edit the transcript before sending it as text. Other voice chat apps and mods have their own microphone settings. Mute them if you want to practice privately.

## Build and install

Use JDK 17 or 21. In this directory, run `gradlew.bat build` on Windows or `./gradlew build` on macOS and Linux. Close Minecraft and put `build/libs/everyday-mandarin-1.2.0.jar` in the instance's `mods` directory. Move any older Everyday Mandarin JAR out of that directory first. Servers need no changes.

Offline lessons, reviews and both playback speeds work with the JAR alone. To install or update the tutor, local transcription and local speech synthesis, use 64-bit Python 3.11 on Windows. Run this command from this directory, using the Minecraft folder that contains `mods`.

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

The bundled audio uses [Kokoro Mandarin](https://huggingface.co/hexgrad/Kokoro-82M-v1.1-zh). To add lines, unpack the [sherpa-onnx Kokoro model](https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-int8-multi-lang-v1_1.tar.bz2) outside the source tree. In a separate Python 3.11 environment, run

```powershell
python -m pip install numpy==2.4.6 sherpa-onnx==2.0.4 soundfile==0.14.0
python tools/generate_audio.py "C:\path\to\kokoro-int8-multi-lang-v1_1"
```

The generator creates missing normal and slow clips and rebuilds the sound list. Pass `--force` to replace existing clips after a pronunciation change. Listen to both speeds, remove unused recordings, update the answer checks in `LessonTest.java` and run the build again.

Everyday Mandarin is an independent client mod. It includes no Learn or Die code, recordings or lesson content.
