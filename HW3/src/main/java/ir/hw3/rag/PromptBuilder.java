package ir.hw3.rag;

import java.util.List;

/**
 * 組出送給 LLM 的訊息（Ollama /api/chat 的 messages）。
 *
 * <ul>
 *   <li>無 RAG：只有使用者原本的 prompt。</li>
 *   <li>有 RAG：system 指示只能根據文件回答並註明 Document ID；user 訊息先列出檢索到的文件片段，再接問題。</li>
 * </ul>
 */
public final class PromptBuilder {

    public record Message(String role, String content) {
    }

    static final String SYSTEM = """
            You are a question-answering assistant for a search engine over the ClueWeb09 web collection.
            Answer the user's question using ONLY the retrieved documents provided in the user message.
            - Cite the source of every fact with its Document ID, e.g. (Document ID: clueweb09-en0000-10-00000).
            - If the question is just a word, number or code, report which documents contain it, in the form:
              Document ID: <TREC-ID> contains "<the complete sentence that contains it>", then explain what it says.
            - If the documents do not contain the answer, say clearly that the retrieved documents do not contain it; do not guess.
            - Answer in the same language as the question.""";

    private PromptBuilder() {
    }

    public static List<Message> withoutRag(String prompt) {
        return List.of(new Message("user", prompt));
    }

    public static List<Message> withRag(String prompt, List<Retriever.Doc> docs) {
        return List.of(new Message("system", SYSTEM), new Message("user", context(prompt, docs)));
    }

    static String context(String prompt, List<Retriever.Doc> docs) {
        StringBuilder sb = new StringBuilder("Retrieved documents:\n\n");
        if (docs.isEmpty()) {
            sb.append("(The search engine found no matching documents.)\n\n");
        }
        for (Retriever.Doc doc : docs) {
            sb.append("[Document ").append(doc.rank()).append("]\n")
                    .append("Document ID: ").append(doc.trecId()).append(" (docId ").append(doc.docId()).append(")\n")
                    .append("URL: ").append(doc.url()).append('\n')
                    .append("Content: ").append(doc.passage()).append("\n\n");
        }
        return sb.append("---\nQuestion: ").append(prompt).toString();
    }
}
