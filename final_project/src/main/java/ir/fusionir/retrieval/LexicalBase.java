package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.lexical.hw2.DefaultTokenizer;
import ir.fusionir.lexical.hw2.IndexReader;
import ir.fusionir.lexical.hw2.Ranker;
import ir.fusionir.lexical.hw2.StopwordList;
import ir.fusionir.lexical.hw2.Token;
import ir.fusionir.lexical.hw2.TokenizerOptions;
import ir.fusionir.lexical.hw2.Weighting;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * TF-IDF 與 BM25 共用的倒排索引準備與查詢執行基底。
 */
final class LexicalBase implements AutoCloseable {

    private final LexicalIndexStore indexStore = new LexicalIndexStore();
    private IndexReader reader;
    private Ranker ranker;
    private DefaultTokenizer tokenizer;

    RetrievalMethod.PreparationStats prepare(
            List<Dataset.Document> corpus, RetrievalMethod.PreparationContext context) throws IOException {
        close();
        LexicalIndexStore.LoadedLexicalIndex loaded = indexStore.open(corpus, context);
        this.reader = loaded.reader();
        this.ranker = new Ranker(reader);
        TokenizerOptions options = loaded.options();
        StopwordList stopwords = options.removeStopwords() ? StopwordList.loadDefault() : null;
        this.tokenizer = new DefaultTokenizer(options, stopwords);
        return loaded.stats();
    }

    RetrievalMethod.Ranking retrieve(String queryText, int topK, Weighting weighting) {
        if (ranker == null || reader == null || tokenizer == null) {
            throw new IllegalStateException("檢索方法尚未呼叫 prepare()");
        }
        if (topK <= 0 || queryText == null || queryText.isBlank()) {
            return new RetrievalMethod.Ranking(List.of(), List.of());
        }

        // 使用 TreeMap 固定查詢詞的累加順序
        Map<String, Integer> queryTerms = new TreeMap<>();
        for (Token token : tokenizer.tokenize(queryText)) {
            queryTerms.merge(token.term(), 1, Integer::sum);
        }
        if (queryTerms.isEmpty()) {
            return new RetrievalMethod.Ranking(List.of(), List.of());
        }

        Ranker.Ranking raw = ranker.rank(queryTerms, null, weighting, topK, false);
        List<RetrievalMethod.Hit> hits = new ArrayList<>(raw.hits().size());
        for (Ranker.Hit hit : raw.hits()) {
            String officialId = reader.document(hit.docId())[0];
            hits.add(new RetrievalMethod.Hit(officialId, hit.score()));
        }
        return new RetrievalMethod.Ranking(hits, List.of());
    }

    @Override
    public void close() throws IOException {
        if (reader != null) {
            try {
                reader.close();
            } finally {
                reader = null;
                ranker = null;
                tokenizer = null;
            }
        }
    }
}
