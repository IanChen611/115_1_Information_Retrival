package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.util.Hashing;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * 管理全語料密集向量的批次編碼、雜湊驗證與磁碟快取。
 */
public final class EmbeddingStore {

    private static final int MAGIC = 0x46555345; // FUSE
    private static final int VERSION = 1;
    private static final String EMBEDDINGS_FILE = "embeddings.bin";
    private static final String DOC_IDS_FILE = "doc_ids.txt";
    private static final String META_FILE = "meta.properties";
    private static final String FINGERPRINT_FILE = "fingerprint.sha256";

    public record LoadedEmbeddings(
            String[] docIds,
            float[] matrix,
            int dimension,
            RetrievalMethod.PreparationStats stats) {
    }

    public LoadedEmbeddings open(
            List<Dataset.Document> corpus,
            TextEncoder encoder,
            RetrievalMethod.PreparationContext context) throws IOException {
        String corpusHash = Hashing.corpusFingerprint(corpus);
        String encoderFp = encoder.fingerprint();
        String fingerprint = Hashing.sha256Hex(corpusHash + "|" + encoderFp);

        Path cacheRoot = context.assetCacheDir();
        Files.createDirectories(cacheRoot);
        Path storeDir = cacheRoot.resolve("semantic-" + fingerprint.substring(0, 16));

        boolean cacheHit = isValidCache(storeDir, fingerprint);
        // 僅量測文件向量資產的讀取或編碼及寫檔，模型初始化由 SemanticRetrieval 記錄。
        long startNanos = System.nanoTime();
        long docTruncatedCount;
        long savedBuildTimeNanos = -1L;
        String[] docIds;
        float[] matrix;
        int dimension;

        if (cacheHit) {
            Properties meta = loadMeta(storeDir.resolve(META_FILE));
            docTruncatedCount = Long.parseLong(meta.getProperty("docTruncatedCount", "0"));
            String savedBuild = meta.getProperty("buildTimeNanos");
            if (savedBuild != null && !savedBuild.isBlank()) {
                try {
                    savedBuildTimeNanos = Long.parseLong(savedBuild.strip());
                } catch (NumberFormatException ignored) {
                    savedBuildTimeNanos = -1L;
                }
            }
            docIds = loadDocIds(storeDir.resolve(DOC_IDS_FILE));
            LoadedMatrix loaded = loadMatrix(storeDir.resolve(EMBEDDINGS_FILE));
            matrix = loaded.matrix;
            dimension = loaded.dimension;
            if (loaded.docCount != docIds.length) {
                throw new IOException("embeddings.bin 與 doc_ids.txt 筆數不一致："
                        + loaded.docCount + " vs " + docIds.length);
            }
        } else {
            BuiltEmbeddings built = buildAndSave(corpus, encoder, context.config().embeddingBatchSize(),
                    storeDir, fingerprint);
            docIds = built.docIds;
            matrix = built.matrix;
            dimension = built.dimension;
            docTruncatedCount = built.docTruncatedCount;
            savedBuildTimeNanos = built.buildTimeNanos;
        }
        long elapsedNanos = System.nanoTime() - startNanos;

        Map<String, Long> sizes = new LinkedHashMap<>();
        sizes.put("corpus_embeddings", Files.size(storeDir.resolve(EMBEDDINGS_FILE)));
        sizes.putAll(encoder.modelArtifactSizesBytes());

        Map<String, Long> buildTimes = new LinkedHashMap<>();
        if (cacheHit) {
            buildTimes.put("semantic_embeddings_load", elapsedNanos);
            if (savedBuildTimeNanos >= 0) {
                buildTimes.put("semantic_embeddings_build", savedBuildTimeNanos);
            }
        } else {
            buildTimes.put("semantic_embeddings_build", savedBuildTimeNanos >= 0 ? savedBuildTimeNanos : elapsedNanos);
        }

        RetrievalMethod.PreparationStats stats = new RetrievalMethod.PreparationStats(
                buildTimes,
                sizes,
                Map.of(
                        "semantic_cache_hit", Boolean.toString(cacheHit),
                        "semantic_fingerprint", fingerprint,
                        "semantic_store_dir", storeDir.toString(),
                        "doc_truncated_count", Long.toString(docTruncatedCount),
                        "embedding_dimension", Integer.toString(dimension)
                )
        );
        return new LoadedEmbeddings(docIds, matrix, dimension, stats);
    }

    private static BuiltEmbeddings buildAndSave(
            List<Dataset.Document> corpus,
            TextEncoder encoder,
            int batchSize,
            Path storeDir,
            String fingerprint) throws IOException {
        long buildStartNanos = System.nanoTime();
        List<Dataset.Document> sorted = new ArrayList<>(corpus);
        sorted.sort(Comparator.comparing(Dataset.Document::id));

        int n = sorted.size();
        String[] docIds = new String[n];
        for (int i = 0; i < n; i++) {
            docIds[i] = sorted.get(i).id();
        }

        encoder.resetTruncatedCount();
        int dim = encoder.dimension();
        float[] matrix = null;
        int nextLogThreshold = Math.min(n, Math.max(batchSize * 16, 256));

        if (n >= 100) {
            System.err.printf(Locale.ROOT, "[FusionIR] Encoding %d corpus documents (batchSize=%d)...%n", n, batchSize);
        }
        for (int start = 0; start < n; start += batchSize) {
            int end = Math.min(start + batchSize, n);
            List<String> texts = new ArrayList<>(end - start);
            for (int i = start; i < end; i++) {
                texts.add(sorted.get(i).fullText());
            }
            float[][] batch = encoder.encodeBatch(texts);
            if (batch.length != end - start) {
                throw new IOException("編碼回傳筆數錯誤：" + batch.length);
            }
            if (dim <= 0 && batch.length > 0) {
                dim = batch[0].length;
            }
            if (matrix == null) {
                matrix = new float[n * dim];
            }
            for (int i = 0; i < batch.length; i++) {
                if (batch[i].length != dim) {
                    throw new IOException("文件向量維度不一致：預期 " + dim + "，實際 " + batch[i].length);
                }
                System.arraycopy(batch[i], 0, matrix, (start + i) * dim, dim);
            }
            if (n >= 100 && (end >= nextLogThreshold || end == n)) {
                double elapsedSec = (System.nanoTime() - buildStartNanos) / 1_000_000_000.0;
                System.err.printf(Locale.ROOT, "[FusionIR] Encoded %d/%d documents (%.1f%%, %.1fs)%n",
                        end, n, 100.0 * end / n, elapsedSec);
                nextLogThreshold = Math.min(n, end + Math.max(batchSize * 16, 256));
            }
        }
        if (n == 0) {
            dim = Math.max(0, dim);
            matrix = new float[0];
        }
        long docTruncatedCount = encoder.truncatedCount();
        encoder.resetTruncatedCount();

        Path stagingDir = Files.createTempDirectory(storeDir.getParent(), storeDir.getFileName() + ".staging-");
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                    Files.newOutputStream(stagingDir.resolve(EMBEDDINGS_FILE)), 1 << 16))) {
                out.writeInt(MAGIC);
                out.writeInt(VERSION);
                out.writeInt(n);
                out.writeInt(dim);
                for (float v : matrix) {
                    out.writeFloat(v);
                }
            }

            try (BufferedWriter out = Files.newBufferedWriter(
                    stagingDir.resolve(DOC_IDS_FILE), StandardCharsets.UTF_8)) {
                for (String docId : docIds) {
                    out.write(docId);
                    out.newLine();
                }
            }

            long buildTimeNanos = System.nanoTime() - buildStartNanos;
            Properties meta = new Properties();
            meta.setProperty("docCount", Integer.toString(n));
            meta.setProperty("dimension", Integer.toString(dim));
            meta.setProperty("docTruncatedCount", Long.toString(docTruncatedCount));
            meta.setProperty("buildTimeNanos", Long.toString(buildTimeNanos));
            try (BufferedWriter out = Files.newBufferedWriter(
                    stagingDir.resolve(META_FILE), StandardCharsets.UTF_8)) {
                meta.store(out, "FusionIR corpus embeddings");
            }

            Files.writeString(stagingDir.resolve(FINGERPRINT_FILE), fingerprint + System.lineSeparator(),
                    StandardCharsets.UTF_8);

            deleteRecursively(storeDir);
            Files.move(stagingDir, storeDir, StandardCopyOption.REPLACE_EXISTING);
            return new BuiltEmbeddings(docIds, matrix, dim, docTruncatedCount, buildTimeNanos);
        } finally {
            deleteRecursively(stagingDir);
        }
    }

    private static boolean isValidCache(Path storeDir, String expectedFingerprint) throws IOException {
        Path fpFile = storeDir.resolve(FINGERPRINT_FILE);
        if (!Files.isRegularFile(fpFile)) {
            return false;
        }
        String saved = Files.readString(fpFile, StandardCharsets.UTF_8).strip();
        return expectedFingerprint.equals(saved)
                && Files.isRegularFile(storeDir.resolve(EMBEDDINGS_FILE))
                && Files.isRegularFile(storeDir.resolve(DOC_IDS_FILE))
                && Files.isRegularFile(storeDir.resolve(META_FILE));
    }

    private static Properties loadMeta(Path metaFile) throws IOException {
        Properties meta = new Properties();
        try (BufferedReader reader = Files.newBufferedReader(metaFile, StandardCharsets.UTF_8)) {
            meta.load(reader);
        }
        return meta;
    }

    private static String[] loadDocIds(Path docIdsFile) throws IOException {
        List<String> ids = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(docIdsFile, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isEmpty()) {
                    ids.add(line);
                }
            }
        }
        return ids.toArray(String[]::new);
    }

    private static LoadedMatrix loadMatrix(Path embeddingsFile) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                Files.newInputStream(embeddingsFile), 1 << 16))) {
            int magic = in.readInt();
            int version = in.readInt();
            if (magic != MAGIC || version != VERSION) {
                throw new IOException("不支援的 embeddings.bin 格式：" + embeddingsFile);
            }
            int docCount = in.readInt();
            int dim = in.readInt();
            float[] matrix = new float[docCount * dim];
            for (int i = 0; i < matrix.length; i++) {
                matrix[i] = in.readFloat();
            }
            return new LoadedMatrix(docCount, dim, matrix);
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (var stream = Files.walk(path)) {
            List<Path> entries = stream.sorted(Comparator.reverseOrder()).toList();
            for (Path entry : entries) {
                Files.deleteIfExists(entry);
            }
        }
    }

    private record LoadedMatrix(int docCount, int dimension, float[] matrix) {
    }

    private record BuiltEmbeddings(
            String[] docIds, float[] matrix, int dimension, long docTruncatedCount, long buildTimeNanos) {
    }
}
