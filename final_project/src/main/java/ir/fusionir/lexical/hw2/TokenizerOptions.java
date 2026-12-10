package ir.fusionir.lexical.hw2;

/**
 * Tokenizer 的語言處理開關。
 *
 * @param caseFolding     轉小寫
 * @param removeStopwords 移除停用詞
 * @param stemming        Porter stemming
 */
public record TokenizerOptions(boolean caseFolding, boolean removeStopwords, boolean stemming) {

    /** 全部關閉：保留原始詞形。 */
    public static TokenizerOptions none() {
        return new TokenizerOptions(false, false, false);
    }

    /** 全部開啟。 */
    public static TokenizerOptions all() {
        return new TokenizerOptions(true, true, true);
    }
}
