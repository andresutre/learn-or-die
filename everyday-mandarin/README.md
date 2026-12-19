# Everyday Mandarin

Practice everyday conversations in Minecraft Java 1.20.1. This standalone Fabric client mod works in singleplayer and multiplayer. It needs Fabric API. Homestead 2.0.2 already includes it.

## Play

1. Find a safe spot. The world keeps running while you practice.
2. Press **Home** to choose a conversation. To change the key, open **Options > Controls > Key Binds** and search for **Everyday Mandarin**.
3. Read the other person's line and your goal. Say your reply aloud, then click it. Hover over a reply for pinyin and English.
4. Check what your reply means. Try again if you picked the wrong phrase. There are no penalties.
5. After three turns, try a new situation aloud. Click **Show an example** to compare your answer. The mod does not listen to your microphone or grade pronunciation.

Press **Esc** to close the screen at any time. Reopening starts at the conversation menu. The mod keeps your answers on the client and sends nothing to chat.

The first time you open a trade, eat food, or ride a vehicle during a session, a short message suggests a conversation. You can choose any conversation without waiting for a suggestion.

- At the fruit stall, ask the price per apple, choose how many to buy, and pay the seller.
- At the lunch counter, order fried rice to go and ask the cook to leave out chili.
- On the way to the subway, ask for directions, confirm a turn, and ask how long the walk takes.

## Build and install

Use JDK 17 or 21. In this directory, run `gradlew.bat build` on Windows or `./gradlew build` on macOS and Linux. The build runs the lesson tests and produces `build/libs/everyday-mandarin-1.0.0.jar`.

Close Minecraft. In PolyMC, open the Homestead instance's Minecraft folder and put the JAR in `mods`. Launch Homestead and enter a world. Only the player needs to install the mod. To uninstall, close Minecraft and remove that JAR.

This project uses original dialogue in [lessons.json](src/main/resources/assets/everyday_mandarin/lessons.json). It runs independently of Learn or Die and includes none of its code, recordings, or lesson content.
