package dev.everyday.mandarin;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class Recovery {
    enum Action { REPEAT, SLOW, EXPLAIN, NONE }
    static final List<String> PHRASES = List.of("repeat", "slow", "explain", "missed", "name");
    private static final Pattern POLITE = Pattern.compile("^(?:不好意思|对不起|麻烦|请问|请|你|您|能不能|可不可以|能|可以)+");
    private static final Pattern PUNCTUATION = Pattern.compile("[\\p{P}\\p{Z}\\s]");
    private static final Pattern ENDING = Pattern.compile("(?:吗|吧|呢|好吗|好不好|可以吗)?(?:谢谢)?$");
    private static final Map<Action, Pattern> REQUESTS = Map.of(
            Action.SLOW, Pattern.compile("(?:说慢(?:一)?点儿?|慢(?:一)?点儿?说|说得慢(?:一)?点儿?|慢一点)"),
            Action.REPEAT, Pattern.compile("(?:再说一[遍次]|重复一[下遍次]|再来一遍|我?没听清(?:楚)?)"),
            Action.EXPLAIN, Pattern.compile("(?:这(?:个)?是什么意思|什么意思|我?没听懂|我?听不懂|解释一下)")
    );

    static Action action(String text) {
        if (text.isEmpty() || text.length() > 80) return Action.NONE;
        String line = PUNCTUATION.matcher(text).replaceAll("");
        line = ENDING.matcher(POLITE.matcher(line).replaceFirst("")).replaceFirst("");
        for (var entry : REQUESTS.entrySet()) {
            if (entry.getValue().matcher(line).matches()) {
                return entry.getKey();
            }
        }
        return Action.NONE;
    }
}
