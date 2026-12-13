package ir.hw3.index;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 埋進文件集的特殊 token（例如學號）。
 *
 * <p>設定檔每行一筆：{@code <TREC-ID> TAB <要插入的句子>}，{@code #} 開頭為註解。
 * 建索引時，TREC-ID 相符的文件會在本文中段插入該句，再進行切詞與存檔；
 * 原始的 WARC 檔不會被修改。
 */
public final class SpecialTokens {

    private final Map<String, String> sentences;

    public SpecialTokens(Map<String, String> sentences) {
        this.sentences = Collections.unmodifiableMap(new LinkedHashMap<>(sentences));
    }

    public static SpecialTokens none() {
        return new SpecialTokens(Map.of());
    }

    public static SpecialTokens load(Path file) throws IOException {
        Map<String, String> map = new LinkedHashMap<>();
        int lineNo = 0;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            lineNo++;
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int tab = trimmed.indexOf('\t');
            if (tab <= 0 || tab == trimmed.length() - 1) {
                throw new IOException(file + " 第 " + lineNo + " 行格式錯誤，應為 <TREC-ID> TAB <句子>");
            }
            map.put(trimmed.substring(0, tab).strip(), trimmed.substring(tab + 1).strip());
        }
        return new SpecialTokens(map);
    }

    public Set<String> trecIds() {
        return sentences.keySet();
    }

    /** @return 插入特殊句子後的本文；該文件沒有設定時原樣回傳 */
    public String apply(String trecId, String text) {
        String sentence = sentences.get(trecId);
        return sentence == null ? text : insertInMiddle(text, sentence);
    }

    /** 在本文中段、句子或字詞的邊界插入，不切斷原本的單字。 */
    static String insertInMiddle(String text, String sentence) {
        if (text.isBlank()) {
            return sentence;
        }
        int middle = text.length() / 2;
        int cut = text.indexOf(". ", middle);
        if (cut >= 0 && cut - middle < 500) {
            cut += 1;                           // 插在句點之後
        } else {
            cut = text.indexOf(' ', middle);
            if (cut < 0) {
                cut = text.length();
            }
        }
        return text.substring(0, cut) + " " + sentence + " " + text.substring(cut).stripLeading();
    }
}
