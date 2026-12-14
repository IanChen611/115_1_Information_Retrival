package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.lexical.hw2.DefaultTokenizer;
import ir.fusionir.lexical.hw2.IndexReader;
import ir.fusionir.lexical.hw2.PositionalIndexer;
import ir.fusionir.lexical.hw2.SearchIndexBuilder;
import ir.fusionir.lexical.hw2.StopwordList;
import ir.fusionir.lexical.hw2.TokenizerOptions;
import ir.fusionir.util.Hashing;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理 TF-IDF 與 BM25 共用的倒排索引建置、指紋核對與快取重用。
 */
public final class LexicalIndexStore {

    private static final String FINGERPRINT_FILE = "fingerprint.sha256";
    private static final String BUILD_TIME_FILE = "build_time_nanos.txt";
    private static final List<String> INDEX_FILES = List.of(
            SearchIndexBuilder.DICTIONARY,
            SearchIndexBuilder.POSTINGS,
            SearchIndexBuilder.DOCS,
            SearchIndexBuilder.LEXICON,
            SearchIndexBuilder.NORMS,
            SearchIndexBuilder.CHAMPIONS,
            SearchIndexBuilder.META
    );

    public record LoadedLexicalIndex(
            IndexReader reader,
            TokenizerOptions options,
            RetrievalMethod.PreparationStats stats) {
    }

    public LoadedLexicalIndex open(
            List<Dataset.Document> corpus, RetrievalMethod.PreparationContext context) throws IOException {
        TokenizerOptions options = context.config().tokenizerOptions();
        String corpusHash = Hashing.corpusFingerprint(corpus);
        String fingerprint = Hashing.sha256Hex(corpusHash + "|case=" + options.caseFolding()
                + "|stop=" + options.removeStopwords()
                + "|stem=" + options.stemming());

        Path cacheRoot = context.assetCacheDir();
        Files.createDirectories(cacheRoot);
        Path indexDir = cacheRoot.resolve("lexical-" + fingerprint.substring(0, 16));

        boolean cacheHit = isValidCache(indexDir, fingerprint);
        long startNanos = System.nanoTime();
        long originalBuildNanos = -1L;
        if (!cacheHit) {
            originalBuildNanos = buildIndex(corpus, options, indexDir, fingerprint);
        }
        IndexReader reader = new IndexReader(indexDir);
        long elapsedNanos = System.nanoTime() - startNanos;

        long totalSizeBytes = totalIndexSize(indexDir);
        Map<String, Long> buildTimes = new LinkedHashMap<>();
        if (cacheHit) {
            buildTimes.put("lexical_index_load", elapsedNanos);
            Path buildTimeFile = indexDir.resolve(BUILD_TIME_FILE);
            if (Files.isRegularFile(buildTimeFile)) {
                try {
                    buildTimes.put("lexical_index_build",
                            Long.parseLong(Files.readString(buildTimeFile, StandardCharsets.UTF_8).strip()));
                } catch (NumberFormatException ignored) {
                    // 相容舊快取
                }
            }
        } else {
            buildTimes.put("lexical_index_build", originalBuildNanos);
        }

        RetrievalMethod.PreparationStats stats = new RetrievalMethod.PreparationStats(
                buildTimes,
                Map.of("lexical_index", totalSizeBytes),
                Map.of(
                        "lexical_cache_hit", Boolean.toString(cacheHit),
                        "lexical_fingerprint", fingerprint,
                        "lexical_index_dir", indexDir.toString()
                )
        );
        return new LoadedLexicalIndex(reader, options, stats);
    }

    private static boolean isValidCache(Path indexDir, String expectedFingerprint) throws IOException {
        Path fpFile = indexDir.resolve(FINGERPRINT_FILE);
        if (!Files.isRegularFile(fpFile)) {
            return false;
        }
        String saved = Files.readString(fpFile, StandardCharsets.UTF_8).strip();
        if (!expectedFingerprint.equals(saved)) {
            return false;
        }
        for (String name : INDEX_FILES) {
            if (!Files.isRegularFile(indexDir.resolve(name))) {
                return false;
            }
        }
        return true;
    }

    private static long buildIndex(
            List<Dataset.Document> corpus,
            TokenizerOptions options,
            Path indexDir,
            String fingerprint) throws IOException {
        long buildStart = System.nanoTime();
        List<Dataset.Document> sorted = new ArrayList<>(corpus);
        sorted.sort(Comparator.comparing(Dataset.Document::id));

        Path stagingDir = Files.createTempDirectory(indexDir.getParent(), indexDir.getFileName() + ".staging-");
        Path workBlocksDir = stagingDir.resolve("_blocks");
        try {
            StopwordList stopwords = options.removeStopwords() ? StopwordList.loadDefault() : null;
            DefaultTokenizer tokenizer = new DefaultTokenizer(options, stopwords);

            PositionalIndexer indexer = new PositionalIndexer(workBlocksDir, 128L * 1024 * 1024);
            try (BufferedWriter docsWriter = Files.newBufferedWriter(
                    stagingDir.resolve(SearchIndexBuilder.DOCS), StandardCharsets.UTF_8)) {
                int docId = 1;
                for (Dataset.Document doc : sorted) {
                    docsWriter.write(Integer.toString(docId));
                    docsWriter.write('\t');
                    docsWriter.write(doc.id());
                    docsWriter.write('\t');
                    docsWriter.newLine();

                    indexer.addDocument(docId, tokenizer.tokenize(doc.fullText()));
                    docId++;
                }
            }
            indexer.finish(stagingDir);
            deleteRecursively(workBlocksDir);

            SearchIndexBuilder.build(stagingDir, options, SearchIndexBuilder.DEFAULT_CHAMPION_SIZE);
            long buildNanos = System.nanoTime() - buildStart;
            Files.writeString(stagingDir.resolve(BUILD_TIME_FILE), buildNanos + System.lineSeparator(),
                    StandardCharsets.UTF_8);
            Files.writeString(stagingDir.resolve(FINGERPRINT_FILE), fingerprint + System.lineSeparator(),
                    StandardCharsets.UTF_8);

            deleteRecursively(indexDir);
            Files.move(stagingDir, indexDir, StandardCopyOption.REPLACE_EXISTING);
            return buildNanos;
        } finally {
            deleteRecursively(stagingDir);
        }
    }

    private static long totalIndexSize(Path indexDir) throws IOException {
        long total = 0L;
        for (String name : INDEX_FILES) {
            total += Files.size(indexDir.resolve(name));
        }
        return total;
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
}
