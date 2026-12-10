package ir.fusionir.lexical.hw2;

/**
 * 一個詞的 postings：遞增的 docId、對應的 tf，以及每篇文件中的位置。
 */
public final class PostingList {

    private static final int[][] NO_POSITIONS = new int[0][];

    private final String term;
    private final int[] docIds;
    private final int[] tfs;

    private final byte[] raw;
    private final int[] positionStarts;
    private int[][] positions;

    private PostingList(String term, int[] docIds, int[] tfs, byte[] raw, int[] positionStarts,
                        int[][] positions) {
        this.term = term;
        this.docIds = docIds;
        this.tfs = tfs;
        this.raw = raw;
        this.positionStarts = positionStarts;
        this.positions = positions;
    }

    /** 不在詞典中的詞：df = 0。 */
    public static PostingList empty(String term) {
        return new PostingList(term, new int[0], new int[0], null, null, NO_POSITIONS);
    }

    /** 只有 docId 與 tf 的 postings（champion list 使用）。 */
    static PostingList withoutPositions(String term, int[] docIds, int[] tfs) {
        return new PostingList(term, docIds, tfs, null, null, null);
    }

    /**
     * 解析 {@code postings.txt} 的一行：
     * {@code term, df: <docId, tf: <pos1, pos2, ...>; docId, tf: <...>>}
     */
    static PostingList parse(String term, byte[] line, int length, int df) {
        int pos = headerEnd(line, length);
        int[] docIds = new int[df];
        int[] tfs = new int[df];
        int[] starts = new int[df];
        for (int i = 0; i < df; i++) {
            while (pos < length && !isDigit(line[pos])) {
                pos++;
            }
            int docId = 0;
            while (pos < length && isDigit(line[pos])) {
                docId = docId * 10 + (line[pos++] - '0');
            }
            while (pos < length && !isDigit(line[pos])) {
                pos++;
            }
            int tf = 0;
            while (pos < length && isDigit(line[pos])) {
                tf = tf * 10 + (line[pos++] - '0');
            }
            while (pos < length && line[pos] != '<') {
                pos++;
            }
            starts[i] = ++pos;
            while (pos < length && line[pos] != '>') {
                pos++;
            }
            if (pos >= length) {
                throw new IllegalStateException("postings 格式錯誤：" + term + " 第 " + (i + 1) + " 筆");
            }
            pos++;
            docIds[i] = docId;
            tfs[i] = tf;
        }
        return new PostingList(term, docIds, tfs, line, starts, null);
    }

    private static int headerEnd(byte[] line, int length) {
        for (int i = 0; i + 2 < length; i++) {
            if (line[i] == ':' && line[i + 1] == ' ' && line[i + 2] == '<') {
                return i + 3;
            }
        }
        throw new IllegalStateException("postings 格式錯誤：找不到 \": <\"");
    }

    private static boolean isDigit(byte b) {
        return b >= '0' && b <= '9';
    }

    public String term() {
        return term;
    }

    public int df() {
        return docIds.length;
    }

    public int[] docIds() {
        return docIds;
    }

    public int[] tfs() {
        return tfs;
    }

    public int[][] positions() {
        if (positions == null) {
            if (raw == null) {
                throw new IllegalStateException("champion list 不含位置資訊：" + term);
            }
            int[][] parsed = new int[docIds.length][];
            for (int i = 0; i < docIds.length; i++) {
                int[] list = new int[tfs[i]];
                int pos = positionStarts[i];
                for (int k = 0; k < list.length; k++) {
                    while (!isDigit(raw[pos])) {
                        pos++;
                    }
                    int value = 0;
                    while (isDigit(raw[pos])) {
                        value = value * 10 + (raw[pos++] - '0');
                    }
                    list[k] = value;
                }
                parsed[i] = list;
            }
            positions = parsed;
        }
        return positions;
    }
}
