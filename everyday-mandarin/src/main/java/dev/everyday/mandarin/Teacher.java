package dev.everyday.mandarin;

import net.minecraft.util.Identifier;

enum Teacher {
    MEI("Mei", "梅老师", "Everyday phrases", "mei.png"),
    LIN("Lin", "林老师", "Word meanings", "teacher.png");

    final String name;
    final String title;
    final String focus;
    final Identifier texture;

    Teacher(String name, String title, String focus, String file) {
        this.name = name;
        this.title = title;
        this.focus = focus;
        texture = new Identifier("everyday_mandarin", "textures/gui/" + file);
    }

    String hint(ActionLesson action) {
        if (this == LIN) return action.tip();
        var word = action.example();
        return word.zh() + "  " + word.py() + "  ·  " + word.en();
    }
}
