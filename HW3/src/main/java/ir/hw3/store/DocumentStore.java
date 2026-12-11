package ir.hw3.store;

import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * 文件全文庫：RAG 要把檢索到的文件內容放進 prompt，但 HW2 的索引只存詞與 postings，
 * 所以建索引時另外把每篇的純文字存起來，查詢時依 docId 隨機讀取。
 *
 * <pre>
 * doctext.bin  所有文件的 UTF-8 純文字，依 docId 順序串接
 * doctext.idx  long[N + 1]：第 i 篇（docId = i + 1）位於 [offset[i], offset[i + 1])
 * </pre>
 */
public final class DocumentStore implements Closeable {

    public static final String TEXT_FILE = "doctext.bin";
    public static final String OFFSET_FILE = "doctext.idx";

    private final FileChannel text;
    private final long[] offsets;

    public DocumentStore(Path indexDir) throws IOException {
        Path idx = indexDir.resolve(OFFSET_FILE);
        if (!Files.exists(idx)) {
            throw new IOException("找不到 " + idx + "：請用 hw3.jar index 重新建立索引（HW2 的索引沒有文件全文）");
        }
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(idx)))) {
            int count = in.readInt();
            offsets = new long[count + 1];
            for (int i = 0; i <= count; i++) {
                offsets[i] = in.readLong();
            }
        }
        text = FileChannel.open(indexDir.resolve(TEXT_FILE), StandardOpenOption.READ);
    }

    public int documentCount() {
        return offsets.length - 1;
    }

    /** @return 文件全文；docId 從 1 起算 */
    public String text(int docId) {
        if (docId < 1 || docId > documentCount()) {
            throw new IllegalArgumentException("docId out of range: " + docId);
        }
        long start = offsets[docId - 1];
        int length = (int) (offsets[docId] - start);
        byte[] bytes = new byte[length];
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        try {
            while (buffer.hasRemaining()) {
                if (text.read(buffer, start + buffer.position()) < 0) {
                    throw new IOException("doctext.bin 在位移 " + start + " 處提早結束");
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void close() throws IOException {
        text.close();
    }

    /** 建索引時使用：文件必須依 docId 1, 2, 3, ... 的順序加入。 */
    public static final class Writer implements Closeable {

        private final Path indexDir;
        private final OutputStream out;
        private long[] offsets = new long[1 << 16];
        private int count;
        private long position;

        public Writer(Path indexDir) throws IOException {
            this.indexDir = indexDir;
            out = new BufferedOutputStream(Files.newOutputStream(indexDir.resolve(TEXT_FILE)), 1 << 20);
        }

        public void add(int docId, String content) throws IOException {
            if (docId != count + 1) {
                throw new IllegalArgumentException("documents must be added in docId order, expected "
                        + (count + 1) + " but got " + docId);
            }
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            out.write(bytes);
            if (count + 1 >= offsets.length) {
                offsets = java.util.Arrays.copyOf(offsets, offsets.length * 2);
            }
            offsets[count] = position;
            position += bytes.length;
            count++;
        }

        @Override
        public void close() throws IOException {
            out.close();
            offsets[count] = position;
            try (DataOutputStream idx = new DataOutputStream(new BufferedOutputStream(
                    Files.newOutputStream(indexDir.resolve(OFFSET_FILE))))) {
                idx.writeInt(count);
                for (int i = 0; i <= count; i++) {
                    idx.writeLong(offsets[i]);
                }
            }
        }
    }
}
