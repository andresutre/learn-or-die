package dev.everyday.mandarin;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

final class MandarinItems {
    private static final int JADE = 0x8adfb9;
    private static final Map<Identifier, Vocabulary> WORDS = load();

    record Vocabulary(String id, String zh, String py, String phrase, String phrasePy) {
        Vocabulary {
            if (blank(zh) || blank(py) || blank(phrase) || blank(phrasePy)) {
                throw new IllegalArgumentException("Incomplete Mandarin item vocabulary for " + id);
            }
        }

        private static boolean blank(String text) {
            return text == null || text.isBlank();
        }
    }

    private MandarinItems() {}

    static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, tooltip) -> {
            if (!Immersion.labels()) {
                return;
            }
            Vocabulary word = WORDS.get(Registries.ITEM.getId(stack.getItem()));
            if (word == null) {
                return;
            }

            boolean showPinyin = Immersion.pinyin() || Screen.hasShiftDown();
            tooltip.add(Text.literal(word.zh()).styled(style -> style.withColor(JADE)));
            if (showPinyin) {
                tooltip.add(Text.literal(word.py()).formatted(Formatting.GRAY));
            }
            tooltip.add(Text.literal(word.phrase()).formatted(Formatting.WHITE));
            if (showPinyin) {
                tooltip.add(Text.literal(word.phrasePy()).formatted(Formatting.GRAY));
            }
        });
    }

    static Vocabulary lookup(String id) {
        Identifier key = id == null ? null : Identifier.tryParse(id);
        return key == null ? null : WORDS.get(key);
    }

    private static Map<Identifier, Vocabulary> load() {
        Vocabulary[] words = Lesson.read("items", Vocabulary[].class);
        Map<Identifier, Vocabulary> byId = new HashMap<>();
        for (Vocabulary word : words) {
            Identifier key = Identifier.tryParse(word.id());
            if (key == null || key.getPath().isEmpty() || !key.toString().equals(word.id())) {
                throw new IllegalStateException("Invalid item ID " + word.id());
            }
            if (byId.putIfAbsent(key, word) != null) {
                throw new IllegalStateException("Duplicate Mandarin item vocabulary for " + key);
            }
        }
        return Map.copyOf(byId);
    }
}
