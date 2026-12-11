package ir.hw3.rag;

import ir.hw1.text.Token;
import ir.hw1.text.Tokenizer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 從一篇（通常很長的）網頁全文中，挑出與查詢最相關的一段文字放進 prompt。
 *
 * <p>做法：把全文切成約 {@code blockChars} 字元的小區塊（在空白處切，不切斷單字），
 * 每個區塊用與索引相同的 tokenizer 切詞一次，再以連續 {@code blocksPerWindow} 個區塊為一個視窗滑動，
 * 視窗分數 = Σ<sub>查詢詞 t</sub> idf(t) × (1 + log(視窗內 t 出現次數))，取最高分的視窗。
 * 每個區塊只切詞一次，長文件也不會太慢。
 */
public final class PassageExtractor {

    /** 超過這個長度的文件只看前面這一段，避免極端的大網頁拖慢回應。 */
    private static final int MAX_SCAN_CHARS = 400_000;

    private final Tokenizer tokenizer;
    private final int blockChars;
    private final int blocksPerWindow;

    public PassageExtractor(Tokenizer tokenizer, int passageChars) {
        this.tokenizer = tokenizer;
        this.blocksPerWindow = 4;
        this.blockChars = Math.max(50, passageChars / blocksPerWindow);
    }

    /**
     * @param queryWeights 正規化後的查詢詞 → 權重（通常是 idf）
     * @return 最相關的片段（空白已壓成單一空格）；文件為空時回傳空字串
     */
    public String extract(String text, Map<String, Double> queryWeights) {
        if (text.length() > MAX_SCAN_CHARS) {
            text = text.substring(0, MAX_SCAN_CHARS);
        }
        List<int[]> blocks = split(text);
        if (blocks.isEmpty()) {
            return "";
        }
        List<Map<String, Integer>> counts = new ArrayList<>(blocks.size());
        for (int[] block : blocks) {
            Map<String, Integer> hits = new HashMap<>();
            if (!queryWeights.isEmpty()) {
                for (Token token : tokenizer.tokenize(text.substring(block[0], block[1]))) {
                    if (queryWeights.containsKey(token.term())) {
                        hits.merge(token.term(), 1, Integer::sum);
                    }
                }
            }
            counts.add(hits);
        }

        int windows = Math.max(1, blocks.size() - blocksPerWindow + 1);
        int best = 0;
        double bestScore = -1;
        for (int w = 0; w < windows; w++) {
            Map<String, Integer> total = new HashMap<>();
            for (int b = w; b < Math.min(blocks.size(), w + blocksPerWindow); b++) {
                counts.get(b).forEach((term, n) -> total.merge(term, n, Integer::sum));
            }
            double score = 0;
            for (Map.Entry<String, Integer> e : total.entrySet()) {
                score += queryWeights.get(e.getKey()) * (1 + Math.log(e.getValue()));
            }
            if (score > bestScore) {                 // 同分取較前面的視窗
                bestScore = score;
                best = w;
            }
        }
        int from = blocks.get(best)[0];
        int to = blocks.get(Math.min(blocks.size(), best + blocksPerWindow) - 1)[1];
        String passage = text.substring(from, to).replaceAll("\\s+", " ").strip();
        return (from > 0 ? "… " : "") + passage + (to < text.length() ? " …" : "");
    }

    /** 以空白為界切成約 blockChars 長的區塊，回傳 [start, end) 位移。 */
    private List<int[]> split(String text) {
        List<int[]> blocks = new ArrayList<>();
        int start = 0;
        int n = text.length();
        while (start < n) {
            while (start < n && Character.isWhitespace(text.charAt(start))) {
                start++;
            }
            if (start >= n) {
                break;
            }
            int end = Math.min(n, start + blockChars);
            if (end < n) {
                int space = end;
                while (space > start && !Character.isWhitespace(text.charAt(space))) {
                    space--;
                }
                if (space > start) {
                    end = space;
                }
            }
            blocks.add(new int[]{start, end});
            start = end;
        }
        return blocks;
    }
}
