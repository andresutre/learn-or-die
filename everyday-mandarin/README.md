# Everyday Mandarin

Press **Home** in a Minecraft world to practice Mandarin. In the fruit stall conversation, listen to 想买点什么？, ask 苹果多少钱一个？ and finish the purchase. Then try buying a different quantity without looking at an example.

The mod uses simplified Chinese, tone-marked pinyin and English learning aids. All speech is in Mandarin. It runs on the client with Fabric and Fabric API for Minecraft Java 1.20.1. Homestead 2.0.2 includes both dependencies.

## Practice in Homestead

1. Find a safe spot. The world keeps running while the screen is open. **Esc** closes it.
2. Press **Home** and choose a conversation. You can rebind the key under **Options > Controls > Key Binds > Everyday Mandarin**.
3. Listen with **Play** or **Slow**. Say your reply before choosing it. Hover over a reply for available hints or use **Reveal hints** for all three choices.
4. Check what your reply means. Replay it, practice speaking or try another reply. A short tip explains the useful wording when you get it right.
5. After three turns, open **Free practice**. Say the new request aloud before you click **Show an example**.

Trading, eating, riding, farming, cooking, animals, furniture and building materials can each suggest a conversation once per connection. All eight are always available. Practice buying fruit, ordering lunch, finding the subway, growing tomatoes, making dinner, feeding a cat, buying a table or booking a repair.

## Revisit difficult phrases

Choose **Review due** to work through the oldest due replies first. A missed first choice brings that turn back in ten minutes with all hints available. Correct first choices on new or due turns schedule the next review in 1, 3, 7, 14 and then 30 days. Immediate retries and early correct replays do not advance the schedule.

The next time you see a learned prompt, the English translation disappears. After another successful scheduled review, the pinyin disappears too. **Reveal hints** restores both for that turn. The goal stays in English and the feedback screen always shows both aids.

The instance stores the review schedule in `config/everyday-mandarin.json` across worlds and servers. To reset it, close Minecraft and move that file outside the config folder.

## Practice speaking

On a reply or example, click **Speak**, then **Start recording**. Wait for **Listening...**, say the line and click **Stop recording**. Recording stops after eight seconds. Leaving the page or switching away from Minecraft cancels the attempt.

Compare the local transcript with the target. Speech recognition can substitute similar-sounding characters. It cannot reliably judge tones or pronunciation and does not affect reviews.

The mod keeps audio in memory, passes it to a local process and clears the transcript when you leave the page. It sends nothing to chat or to a speech service. Other voice chat apps and mods have their own microphone settings. Mute them if you want to practice privately.

## Build and install

Use JDK 17 or 21. In this directory, run `gradlew.bat build` on Windows or `./gradlew build` on macOS and Linux. Close Minecraft and put `build/libs/everyday-mandarin-1.1.0.jar` in the instance's `mods` directory. Move any older Everyday Mandarin JAR out of that directory first. Servers need no changes.

Lessons, reviews and both playback speeds work with the JAR alone. To enable transcription on Windows, install 64-bit Python 3.11 and run this command from this directory. Use the Minecraft folder that contains `mods`.

```powershell
py -3.11 tools/install_voice.py "C:\path\to\minecraft"
```

Setup downloads and verifies the [Mandarin Paraformer model](https://huggingface.co/csukuangfj/sherpa-onnx-paraformer-zh-2024-03-09) and creates a Python environment under `minecraft/everyday-mandarin`. Keep Python installed. Once set up, speaking practice works offline. If you move the instance, recreate the helper in the new location.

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
