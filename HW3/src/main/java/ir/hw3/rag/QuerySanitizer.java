package ir.hw3.rag;

import java.util.regex.Pattern;

/**
 * 把使用者的自然語言 prompt 轉成 HW2 搜尋引擎的「自由文字查詢」。
 *
 * <p>HW2 的查詢語法中，{@code " ( ) * /} 與大寫的 {@code AND OR NOT} 有特殊意義；
 * 一般問句裡出現這些符號時不應被當成布林運算或片語，所以先移除或改成小寫。
 */
public final class QuerySanitizer {

    private static final Pattern SPECIAL = Pattern.compile("[\"()*/]");
    private static final Pattern OPERATOR = Pattern.compile("\\b(AND|OR|NOT)\\b");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private QuerySanitizer() {
    }

    public static String toFreeText(String prompt) {
        String text = SPECIAL.matcher(prompt).replaceAll(" ");
        text = OPERATOR.matcher(text).replaceAll(m -> m.group(1).toLowerCase());
        return SPACES.matcher(text).replaceAll(" ").strip();
    }
}
