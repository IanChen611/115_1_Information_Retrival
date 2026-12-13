package ir.hw3.rag;

import ir.hw1.text.DefaultTokenizer;
import ir.hw1.text.StopwordList;
import ir.hw1.text.Token;
import ir.hw1.text.Tokenizer;
import ir.hw2.SearchEngine;
import ir.hw2.index.IndexReader;
import ir.hw2.query.QuerySyntaxException;
import ir.hw2.rank.Ranker;
import ir.hw2.rank.Weighting;
import ir.hw3.store.DocumentStore;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RAG 的 Retriever：呼叫 HW2 的搜尋引擎取得 top-k 文件，再從每篇全文中取出最相關的片段。
 */
public final class Retriever implements Closeable {

    /** 一篇檢索結果。 */
    public record Doc(int rank, int docId, String trecId, String url, double score, String passage) {
    }

    /**
     * @param query 實際送進搜尋引擎的查詢（prompt 經過 {@link QuerySanitizer} 之後）
     * @param notes 搜尋引擎的提示（拼字校正等）
     */
    public record Result(String query, List<Doc> docs, int matched, List<String> notes) {
    }

    private final SearchEngine engine;
    private final DocumentStore store;
    private final Tokenizer tokenizer;
    private final PassageExtractor passages;
    private final Weighting weighting;

    public Retriever(Path indexDir, Weighting weighting, int passageChars) throws IOException {
        engine = new SearchEngine(indexDir);
        store = new DocumentStore(indexDir);
        IndexReader index = engine.index();
        tokenizer = new DefaultTokenizer(index.options(),
                index.options().removeStopwords() ? StopwordList.loadDefault() : null);
        passages = new PassageExtractor(tokenizer, passageChars);
        this.weighting = weighting;
    }

    public int documentCount() {
        return engine.index().documentCount();
    }

    public Result retrieve(String prompt, int topK) {
        String query = QuerySanitizer.toFreeText(prompt);
        if (query.isEmpty() || topK <= 0) {
            return new Result(query, List.of(), 0, List.of());
        }
        SearchEngine.Result result;
        try {
            result = engine.search(query, weighting, topK, false);
        } catch (QuerySyntaxException e) {
            return new Result(query, List.of(), 0, List.of("查詢語法錯誤：" + e.getMessage()));
        }

        Map<String, Double> weights = queryWeights(query);
        List<Doc> docs = new ArrayList<>();
        int rank = 0;
        for (Ranker.Hit hit : result.hits()) {
            String[] meta = engine.index().document(hit.docId());
            String passage = passages.extract(store.text(hit.docId()), weights);
            docs.add(new Doc(++rank, hit.docId(), meta[0], meta[1], hit.score(), passage));
        }
        return new Result(query, docs, result.matched(), result.notes());
    }

    /** 查詢詞 → idf，作為挑選片段時的權重；索引裡沒有的詞不列入。 */
    private Map<String, Double> queryWeights(String query) {
        IndexReader index = engine.index();
        Map<String, Double> weights = new LinkedHashMap<>();
        for (Token token : tokenizer.tokenize(query)) {
            int df = index.df(token.term());
            if (df > 0) {
                weights.put(token.term(), Math.log10((double) index.documentCount() / df) + 0.01);
            }
        }
        return weights;
    }

    @Override
    public void close() throws IOException {
        try {
            store.close();
        } finally {
            engine.close();
        }
    }
}
