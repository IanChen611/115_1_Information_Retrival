package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.experiment.ExperimentConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;

/** 本地 Embedding 推論與精確向量檢索的接入點。 */
public final class SemanticRetrieval implements RetrievalMethod {

    @FunctionalInterface
    public interface EncoderFactory {
        TextEncoder create(ExperimentConfig config) throws IOException;
    }

    private static final Comparator<Hit> BEST_FIRST =
            Comparator.comparingDouble(Hit::score).reversed().thenComparing(Hit::documentId);

    private final EncoderFactory encoderFactory;
    private final EmbeddingStore embeddingStore = new EmbeddingStore();

    private TextEncoder encoder;
    private String[] docIds = new String[0];
    private float[] matrix = new float[0];
    private int dimension;
    private String queryPrefix = ExperimentConfig.DEFAULT_QUERY_PREFIX;

    public SemanticRetrieval() {
        this(OnnxBgeTextEncoder::new);
    }

    public SemanticRetrieval(EncoderFactory encoderFactory) {
        this.encoderFactory = Objects.requireNonNull(encoderFactory, "encoderFactory");
    }

    @Override
    public Id id() {
        return Id.SEMANTIC;
    }

    @Override
    public PreparationStats prepare(List<Dataset.Document> corpus, PreparationContext context) throws IOException {
        close();
        Objects.requireNonNull(corpus, "corpus");
        Objects.requireNonNull(context, "context");

        long initStartNanos = System.nanoTime();
        this.encoder = encoderFactory.create(context.config());
        long initNanos = System.nanoTime() - initStartNanos;
        this.queryPrefix = context.config().queryPrefix();
        EmbeddingStore.LoadedEmbeddings loaded = embeddingStore.open(corpus, encoder, context);
        this.docIds = loaded.docIds();
        this.matrix = loaded.matrix();
        this.dimension = loaded.dimension();
        this.encoder.resetTruncatedCount();

        PreparationStats embeddingStats = loaded.stats();
        Map<String, Long> times = new LinkedHashMap<>(embeddingStats.buildTimesNanos());
        times.put("semantic_encoder_init", initNanos);
        return new PreparationStats(times, embeddingStats.artifactSizesBytes(), embeddingStats.metadata());
    }

    @Override
    public Ranking retrieve(String queryText, int topK) throws IOException {
        if (encoder == null) {
            throw new IllegalStateException("SemanticRetrieval 尚未呼叫 prepare()");
        }
        if (topK <= 0 || docIds.length == 0) {
            return new Ranking(List.of(), List.of());
        }

        String text = queryPrefix + (queryText == null ? "" : queryText);
        float[] queryVector = encoder.encode(text);
        if (queryVector.length != dimension) {
            throw new IOException("查詢向量維度與語料不一致：" + queryVector.length + " vs " + dimension);
        }

        PriorityQueue<Hit> heap = new PriorityQueue<>(topK, BEST_FIRST.reversed());
        for (int i = 0; i < docIds.length; i++) {
            int offset = i * dimension;
            double dot = 0.0;
            for (int d = 0; d < dimension; d++) {
                dot += (double) queryVector[d] * matrix[offset + d];
            }
            Hit candidate = new Hit(docIds[i], dot);
            if (heap.size() < topK) {
                heap.add(candidate);
            } else if (BEST_FIRST.compare(candidate, heap.peek()) < 0) {
                heap.poll();
                heap.add(candidate);
            }
        }

        List<Hit> hits = new ArrayList<>(heap);
        hits.sort(BEST_FIRST);
        return new Ranking(hits, List.of());
    }

    public long queryTruncatedCount() {
        return encoder == null ? 0L : encoder.truncatedCount();
    }

    public void resetQueryTruncatedCount() {
        if (encoder != null) {
            encoder.resetTruncatedCount();
        }
    }

    @Override
    public void close() throws IOException {
        if (encoder != null) {
            try {
                encoder.close();
            } finally {
                encoder = null;
            }
        }
    }
}
