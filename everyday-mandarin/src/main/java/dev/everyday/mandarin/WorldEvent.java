package dev.everyday.mandarin;

enum WorldEvent {
    WAKE_CLEAR("directions", "早上"), WAKE_RAIN("directions", "早上"), RAIN("directions", "天气"),
    DUSK("directions", "傍晚"), HUNGRY("cafe", "肚子饿了"), HARVEST("farm", "收获"),
    VILLAGER("market", "村民"), TRADE("market", "买东西"), EAT("cafe", "吃饭"),
    RIDE("directions", "出发"), FARM("farm", "菜园"), KITCHEN("kitchen", "厨房"),
    ANIMALS("animals", "动物"), FURNITURE("furniture", "家具"), BUILDING("building", "动手做"),
    WALK("directions", "路上");

    private final String scene;
    private final String title;

    WorldEvent(String scene, String title) {
        this.scene = scene;
        this.title = title;
    }

    String scene() { return scene; }
    String title() { return title; }
}
