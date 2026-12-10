package ir.fusionir.dataset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SciFactDatasetLoaderTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsSortedCorpusSplitQueriesAndKeepsIdenticalIds() throws IOException {
        writeDataset(
                """
                {"_id": "2", "title": "", "text": "Second doc text"}
                {"_id": "10", "title": "Title Ten", "text": "Body Ten"}
                {"_id": "3", "title": "Title Three", "text": "Body Three"}
                """,
                """
                {"_id": "2", "text": "Query identical to doc id 2"}
                {"_id": "q_train", "text": "Train only query"}
                {"_id": "1", "text": "First test query"}
                """,
                "query-id\tcorpus-id\tscore\nq_train\t3\t1\n",
                "query-id\tcorpus-id\tscore\n2\t2\t1\n1\t10\t2\n"
        );

        DatasetLoader loader = new SciFactDatasetLoader();
        Dataset testSet = loader.load(tempDir, DatasetLoader.Split.TEST);

        assertEquals(List.of("10", "2", "3"), testSet.corpus().stream().map(Dataset.Document::id).toList());
        assertEquals("Title Ten\nBody Ten", testSet.corpus().get(0).fullText());
        assertEquals("Second doc text", testSet.corpus().get(1).fullText());

        // 只含 test.tsv 的 Query，並依字典序排序，且保留 queryId == documentId ("2")
        assertEquals(List.of("1", "2"), testSet.queries().stream().map(Dataset.Query::id).toList());
        assertEquals(2, testSet.judgments().size());
        assertTrue(testSet.judgments().stream().anyMatch(j -> j.queryId().equals("2") && j.documentId().equals("2")));
    }

    @Test
    void rejectsDuplicateCorpusId() throws IOException {
        writeDataset(
                """
                {"_id": "1", "title": "A", "text": "x"}
                {"_id": "1", "title": "B", "text": "y"}
                """,
                "{\"_id\": \"q1\", \"text\": \"query\"}\n",
                "",
                "query-id\tcorpus-id\tscore\nq1\t1\t1\n"
        );

        DatasetLoader loader = new SciFactDatasetLoader();
        assertThrows(IOException.class, () -> loader.load(tempDir, DatasetLoader.Split.TEST));
    }

    @Test
    void rejectsDuplicateQueryId() throws IOException {
        writeDataset(
                "{\"_id\": \"1\", \"title\": \"A\", \"text\": \"x\"}\n",
                """
                {"_id": "q1", "text": "query 1"}
                {"_id": "q1", "text": "query 2"}
                """,
                "",
                "query-id\tcorpus-id\tscore\nq1\t1\t1\n"
        );

        DatasetLoader loader = new SciFactDatasetLoader();
        assertThrows(IOException.class, () -> loader.load(tempDir, DatasetLoader.Split.TEST));
    }

    @Test
    void rejectsMissingQrelsReference() throws IOException {
        writeDataset(
                "{\"_id\": \"1\", \"title\": \"A\", \"text\": \"x\"}\n",
                "{\"_id\": \"q1\", \"text\": \"query 1\"}\n",
                "",
                "query-id\tcorpus-id\tscore\nq1\tmissing_doc\t1\n"
        );

        DatasetLoader loader = new SciFactDatasetLoader();
        assertThrows(IOException.class, () -> loader.load(tempDir, DatasetLoader.Split.TEST));
    }

    @Test
    void loadsMultiLabelQueryLabels() throws IOException {
        Path labelsFile = tempDir.resolve("query_labels.tsv");
        Files.writeString(labelsFile,
                "query_id\tlabels\nq1\t專有術語, 定量條件\nq2\t否定或比較方向\nq1\t否定或比較方向\n",
                StandardCharsets.UTF_8);

        Map<String, Set<String>> labels = SciFactDatasetLoader.loadQueryLabels(labelsFile);
        assertEquals(Set.of("專有術語", "定量條件", "否定或比較方向"), labels.get("q1"));
        assertEquals(Set.of("否定或比較方向"), labels.get("q2"));
    }

    private void writeDataset(String corpus, String queries, String trainQrels, String testQrels)
            throws IOException {
        Files.createDirectories(tempDir.resolve("qrels"));
        Files.writeString(tempDir.resolve("corpus.jsonl"), corpus, StandardCharsets.UTF_8);
        Files.writeString(tempDir.resolve("queries.jsonl"), queries, StandardCharsets.UTF_8);
        Files.writeString(tempDir.resolve("qrels/train.tsv"), trainQrels, StandardCharsets.UTF_8);
        Files.writeString(tempDir.resolve("qrels/test.tsv"), testQrels, StandardCharsets.UTF_8);
    }
}
