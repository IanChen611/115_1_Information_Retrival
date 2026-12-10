package ir.fusionir.lexical.hw2;

import java.util.Locale;

/**
 * 詞權重與相似度的計算方式。
 */
public enum Weighting {

    TFIDF("tfidf"),
    LNC_LTC("lnc.ltc"),
    BM25("bm25");

    private final String label;

    Weighting(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Weighting parse(String text) {
        String wanted = text.toLowerCase(Locale.ROOT);
        for (Weighting weighting : values()) {
            if (weighting.label.equals(wanted)) {
                return weighting;
            }
        }
        throw new IllegalArgumentException("未知的權重方式：" + text + "（可用：tfidf、lnc.ltc、bm25）");
    }
}
