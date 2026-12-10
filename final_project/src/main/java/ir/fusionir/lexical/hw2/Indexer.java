package ir.fusionir.lexical.hw2;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * 建立 positional inverted index。
 */
public interface Indexer {

    /**
     * 加入一篇文件的所有 token。
     *
     * @param docId  正整數文件編號，呼叫順序保證嚴格遞增，可有間隔
     * @param tokens 依 position 嚴格遞增排序的 token，可能為空列表
     */
    void addDocument(int docId, List<Token> tokens) throws IOException;

    /**
     * 所有文件加入完畢後呼叫，將索引寫到 outputDir。
     */
    void finish(Path outputDir) throws IOException;
}
