package ir.fusionir.dataset;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Entry point for the BEIR SciFact JSONL and TSV files. */
public final class SciFactDatasetLoader implements DatasetLoader {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public Dataset load(Path directory, Split split) throws IOException {
        Objects.requireNonNull(directory, "directory");
        Objects.requireNonNull(split, "split");

        Path corpusFile = requireFile(directory.resolve("corpus.jsonl"));
        Path queriesFile = requireFile(directory.resolve("queries.jsonl"));
        String qrelsName = split == Split.TRAIN ? "train.tsv" : "test.tsv";
        Path qrelsFile = requireFile(directory.resolve("qrels").resolve(qrelsName));

        List<Dataset.Document> corpus = loadCorpus(corpusFile);
        Set<String> corpusIds = new HashSet<>(corpus.size() * 2);
        for (Dataset.Document doc : corpus) {
            corpusIds.add(doc.id());
        }

        Map<String, Dataset.Query> allQueries = loadQueries(queriesFile);
        List<Dataset.Judgment> judgments = loadJudgments(qrelsFile, allQueries.keySet(), corpusIds);

        Set<String> splitQueryIds = new LinkedHashSet<>();
        for (Dataset.Judgment judgment : judgments) {
            splitQueryIds.add(judgment.queryId());
        }

        List<Dataset.Query> splitQueries = new ArrayList<>(splitQueryIds.size());
        for (String queryId : splitQueryIds) {
            splitQueries.add(allQueries.get(queryId));
        }
        splitQueries.sort(Comparator.comparing(Dataset.Query::id));

        return new Dataset(corpus, splitQueries, judgments);
    }

    /**
     * 讀取查詢類型多標籤檔案 {@code query_labels.tsv}。
     * 支援每行 {@code query_id<TAB>label1,label2} 或相同 query_id 多行標記。
     */
    public static Map<String, Set<String>> loadQueryLabels(Path labelsFile) throws IOException {
        Objects.requireNonNull(labelsFile, "labelsFile");
        requireFile(labelsFile);
        Map<String, Set<String>> labelsByQuery = new LinkedHashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(labelsFile, StandardCharsets.UTF_8)) {
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = line.split("\t", -1);
                if (firstLine) {
                    firstLine = false;
                    String header = fields[0].strip().toLowerCase();
                    if (header.equals("query-id") || header.equals("query_id") || header.equals("queryid")) {
                        continue;
                    }
                }
                if (fields.length < 2) {
                    throw new IOException("query_labels.tsv 格式錯誤（至少需要 2 欄）：" + line);
                }
                String queryId = fields[0].strip();
                if (queryId.isEmpty()) {
                    throw new IOException("query_labels.tsv 存在空的 query_id：" + line);
                }
                Set<String> labels = labelsByQuery.computeIfAbsent(queryId, ignored -> new LinkedHashSet<>());
                for (String token : fields[1].split("[,;|]")) {
                    String trimmed = token.strip();
                    if (!trimmed.isEmpty()) {
                        labels.add(trimmed);
                    }
                }
            }
        }
        return labelsByQuery;
    }

    public static Map<String, Set<String>> loadQueryLabels(Path labelsFile, List<Dataset.Query> queries)
            throws IOException {
        Map<String, Set<String>> labels = loadQueryLabels(labelsFile);
        Set<String> queryIds = new HashSet<>();
        for (Dataset.Query query : queries) {
            queryIds.add(query.id());
        }
        for (String labeledId : labels.keySet()) {
            if (!queryIds.contains(labeledId)) {
                throw new IOException("query_labels.tsv 的 ID 不屬於本次評估：" + labeledId);
            }
        }
        return labels;
    }

    private static List<Dataset.Document> loadCorpus(Path corpusFile) throws IOException {
        List<Dataset.Document> corpus = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        try (BufferedReader reader = Files.newBufferedReader(corpusFile, StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                JsonNode node = MAPPER.readTree(line);
                String id = requiredString(node, "_id", corpusFile, lineNumber);
                if (!seenIds.add(id)) {
                    throw new IOException("corpus.jsonl 出現重複的文件 ID：" + id);
                }
                String title = optionalString(node, "title");
                String text = optionalString(node, "text");
                corpus.add(new Dataset.Document(id, title, text));
            }
        }
        corpus.sort(Comparator.comparing(Dataset.Document::id));
        return corpus;
    }

    private static Map<String, Dataset.Query> loadQueries(Path queriesFile) throws IOException {
        Map<String, Dataset.Query> queries = new HashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(queriesFile, StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                JsonNode node = MAPPER.readTree(line);
                String id = requiredString(node, "_id", queriesFile, lineNumber);
                String text = requiredString(node, "text", queriesFile, lineNumber);
                if (queries.putIfAbsent(id, new Dataset.Query(id, text)) != null) {
                    throw new IOException("queries.jsonl 出現重複的查詢 ID：" + id);
                }
            }
        }
        return queries;
    }

    private static List<Dataset.Judgment> loadJudgments(
            Path qrelsFile, Set<String> validQueryIds, Set<String> validCorpusIds) throws IOException {
        List<Dataset.Judgment> judgments = new ArrayList<>();
        Map<String, Set<String>> seenPairs = new HashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(qrelsFile, StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = line.split("\t", -1);
                if (lineNumber == 1 && fields.length >= 1 && fields[0].strip().equalsIgnoreCase("query-id")) {
                    continue;
                }
                if (fields.length != 3) {
                    throw new IOException(qrelsFile + " 第 " + lineNumber + " 行欄位數不是 3：" + line);
                }
                String queryId = fields[0].strip();
                String corpusId = fields[1].strip();
                if (!validQueryIds.contains(queryId)) {
                    throw new IOException(qrelsFile + " 第 " + lineNumber + " 行引用不存在的 query-id：" + queryId);
                }
                if (!validCorpusIds.contains(corpusId)) {
                    throw new IOException(qrelsFile + " 第 " + lineNumber + " 行引用不存在的 corpus-id：" + corpusId);
                }
                int score;
                try {
                    score = Integer.parseInt(fields[2].strip());
                } catch (NumberFormatException e) {
                    throw new IOException(qrelsFile + " 第 " + lineNumber + " 行分數格式錯誤：" + fields[2], e);
                }
                Set<String> docsForQuery = seenPairs.computeIfAbsent(queryId, ignored -> new HashSet<>());
                if (!docsForQuery.add(corpusId)) {
                    throw new IOException(qrelsFile + " 出現重複的 (query-id, corpus-id) 配對："
                            + queryId + ", " + corpusId);
                }
                judgments.add(new Dataset.Judgment(queryId, corpusId, score));
            }
        }
        return judgments;
    }

    private static Path requireFile(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            throw new NoSuchFileException(path.toString(), null, "找不到資料檔案：" + path);
        }
        return path;
    }

    private static String requiredString(JsonNode node, String field, Path file, int lineNumber) throws IOException {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw new IOException(file + " 第 " + lineNumber + " 行缺少欄位 " + field);
        }
        String text = value.asText();
        if (text.isEmpty()) {
            throw new IOException(file + " 第 " + lineNumber + " 行欄位 " + field + " 為空");
        }
        return text;
    }

    private static String optionalString(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return (value == null || value.isNull()) ? "" : value.asText("");
    }
}
