# IR HW3 — LLM and RAG 一頁說明文件

## 一、 組員與分工

| 姓名 | 學號 | 負責部分 | 主要職責與模組 | 分工比重 |
|:---|:---|:---|:---|:---|
| 杜詠霖 | 112820042 | **工作一** 文件全文庫與建索引 | `DocumentStore`（`doctext.bin` / `doctext.idx` 隨機讀取）、`RagIndexBuilder`（延續 HW1 位置索引與 HW2 搜尋檔，另存文件全文） | 25% |
| 陳翊揚 | 112820025 | **工作二** 特殊 token 與檢索器 | `SpecialTokens`（學號埋入）、`QuerySanitizer`、`Retriever`（呼叫 HW2 `SearchEngine`）、`PassageExtractor`（挑選最相關片段） | 25% |
| 辛政隆 | 112820003 | **工作三** LLM 串接與 prompt 設計 | `OllamaClient`（Ollama REST API、串流輸出、錯誤處理）、`PromptBuilder`（有／無 RAG 的 prompt） | 25% |
| 陳昱霖 | 112820030 | **工作四** 命令列、測試與文件 | `Main`（`index` / `search` / `rag` 子命令、互動與批次模式）、JUnit 測試、`results/` 輸出、截圖、說明文件與打包 | 25% |

---

## 二、 系統架構（作業投影片的方法 2：Retriever function）

```
使用者 prompt ──► QuerySanitizer ──► HW2 SearchEngine（BM25，HW1 的倒排索引）──► top-k 文件
                                                                                  │
                   DocumentStore（文件全文）──► PassageExtractor（每篇取最相關的 1,200 字元）
                                                                                  │
   最終 prompt = system 指示 + [Document 1..k]（TREC-ID、URL、片段）+ 問題 ──► Ollama（qwen2.5:7b）──► 回答
```

- **無 RAG**：只把使用者原本的 prompt 交給 LLM。
- **有 RAG**：先檢索，再把文件片段與「只能根據文件回答、須註明 Document ID」的指示一起交給 LLM。
- `--compare` 會對同一個 prompt 先後執行兩種模式，方便呈現差異。

## 三、 主要系統特色與功能

1. **直接沿用 HW1／HW2**：檢索就是 HW2 的向量空間搜尋引擎（預設 BM25，也可用 `--weighting tfidf`），索引仍是 HW1 的位置索引，不另外建向量資料庫。
2. **完全在本機執行**：LLM 使用 Ollama 架設的開源模型 `qwen2.5:7b`，以 Java 內建的 `HttpClient` 呼叫 REST API，回答會逐字串流輸出。
3. **特殊 token 埋入**：`config/special_tokens.tsv` 指定要埋入學號的文件，建索引時把句子插入該文件本文的中段，**原始 WARC 檔不修改**。
4. **相關片段擷取**：網頁全文常有數萬字，`PassageExtractor` 以 idf 加權的查詢詞命中數，從全文中挑出最相關的視窗，控制 prompt 長度，也確保埋入的學號會被放進 prompt。
5. **可附出處的回答**：每篇文件都標上 TREC-ID 與 URL，system prompt 要求 LLM 註明出處；文件中沒有答案時要說不知道，不可猜測。
6. **高效率**：39,726 篇文件建索引（含全文庫）約 24 秒；檢索 1–25 ms；模型載入後，每次回答約 1 秒（RTX 5070）。
7. **加分功能**：互動模式（`prompt>`，可用 `:rag` `:norag` `:compare` 切換）、批次執行並輸出 Markdown 報告、可調整 top-k／片段長度／模型／context 長度，以及 JUnit 測試（以假的 Ollama server 測試，不需要真的 LLM）。

## 四、 執行結果（摘要；完整內容見 `results/rag_results.md` 與 `screenshots/`）

| Prompt | 無 RAG | 有 RAG |
|:---|:---|:---|
| `112820042` | 「看起來像一串數字，沒有上下文無法判斷」 | Document ID: clueweb09-en0000-10-10544 contains "… student ID 112820042 belongs to team member 杜詠霖 …" |
| Who is the Director of Building Management at the Palais des congres de Montreal …? | 表示沒有相關資訊，只給出籠統的猜測 | **Mario Poirier**；因能源效率卓越獲選加入 Hydro-Québec 的 Energy Savers' Circle（clueweb09-en0000-10-25591） |
| What is the address of the Cambodian Dhammaram Temple …? | 捏造地址「11000 Kamehameha Highway, Kane'ohe」 | **67067A Kaelohanui St., Waialua, HI 96791**（clueweb09-en0000-10-25597） |
| When was the University of Chicago Arts Council mission statement last updated? | 猜測「2019 年」 | **September 21, 2007**（clueweb09-en0000-10-15562） |

## 五、 遇到的主要困難與解決方案

1. **HW2 的索引沒有文件內容**：倒排索引只能回傳 docId，RAG 卻需要原文。→ 建索引時同步寫出 `doctext.bin`（全文串接）與 `doctext.idx`（位移），查詢時依 docId 直接跳讀。
2. **網頁太長，放不進 prompt**：整篇網頁常有數萬字，而且多半是選單或廣告。→ 以查詢詞的 idf 加權命中數，滑動視窗挑出最相關的片段。
3. **自然語言問句會觸發 HW2 的查詢語法**：問句裡的引號、括號、大寫 `AND/OR/NOT` 會被當成片語或布林運算。→ 先用 `QuerySanitizer` 把 prompt 轉成純自由文字查詢。
4. **LLM 只說「找到了」，不交代內容**：剛開始只輸入學號時，模型只回答「文件中有這個學號」。→ 在 system prompt 規定回答格式，要求引用包含該 token 的完整句子並註明 Document ID。
5. **Windows 主控台中文亂碼**：模型常以簡體中文回答，Big5（cp950）主控台無法顯示。→ 執行前先 `chcp 65001` 切換成 UTF-8；批次結果一律以 UTF-8 寫入檔案。

## 六、 執行環境與安裝

- **JDK 17 以上**（已在 JDK 27 測試）；**Maven** 使用專案內附的 Maven Wrapper，不需另外安裝。
- **Ollama**（<https://ollama.com> 下載安裝，已在 0.40.x 測試），安裝後下載模型：`ollama pull qwen2.5:7b`（約 4.7 GB，建議有 8 GB 以上 VRAM 的 GPU；只用 CPU 也能執行，但較慢）。Ollama 預設在 `http://localhost:11434` 提供服務。
- **外部函式庫**（由 Maven 自動下載，見 `pom.xml`）：`jsoup 1.23.2`（HTML 解析）、`lucene-analysis-common 9.12.3`（切詞與 Porter stemmer）、`jackson-databind 2.18.2`（Ollama API 的 JSON）、`junit-jupiter 5.14.4`（測試）。
- 套件：`ir.hw1` 是 HW1 的程式碼，`ir.hw2` 是 HW2 的搜尋引擎（兩者皆未修改），HW3 新增的程式在 `ir.hw3`。

## 七、 編譯與執行指引（在 `HW3/` 目錄執行，Windows 用 `mvnw.cmd`）

```bash
mvnw.cmd clean package                       # 編譯並執行測試，產生 target/hw3.jar
chcp 65001                                   # Windows 主控台改用 UTF-8 顯示中文
```

建立索引（埋入學號，約 24 秒，輸出到 `index/`，約 440 MB）：

```bash
java -Xmx4g -jar target/hw3.jar index --input ../HW1/data/10.warc.gz --inject config/special_tokens.tsv --output index
```

提問：

```bash
java -jar target/hw3.jar rag 112820042                      # 有 RAG
java -jar target/hw3.jar rag --no-rag 112820042             # 無 RAG
java -jar target/hw3.jar rag --compare --show-context 112820042   # 兩者對照，並顯示放進 prompt 的片段
java -jar target/hw3.jar rag                                # 互動模式：prompt> ，exit 離開
java -jar target/hw3.jar rag --prompts results/prompts.txt --output results/rag_results.md   # 批次
java -jar target/hw3.jar search --verbose 112820042         # 只用 HW2 的搜尋功能
```

| 選項 | 說明 |
|:---|:---|
| `--index-dir <dir>` | 索引目錄，預設 `index` |
| `--model <name>` | Ollama 模型，預設 `qwen2.5:7b` |
| `--ollama-url <url>` | 預設 `http://localhost:11434` |
| `--top-k <N>` | 放進 prompt 的文件數，預設 3 |
| `--weighting tfidf\|lnc.ltc\|bm25` | 檢索排序方式，預設 `bm25` |
| `--passage-chars <N>` | 每篇文件取的片段長度，預設 1200 |
| `--num-ctx <N>` | LLM 的 context 長度，預設 8192 |
| `--no-rag` / `--compare` | 只問 LLM／有無 RAG 對照（批次模式預設為對照） |
| `--show-context` | 印出放進 prompt 的文件片段 |

## 八、 繳交內容

- `src/`、`pom.xml`、`mvnw*`、`.mvn/`：原始碼與函式庫設定（含呼叫 Ollama API 的 `ir/hw3/rag/OllamaClient.java`）
- `config/special_tokens.tsv`：埋入學號的文件與句子
- `results/prompts.txt`、`results/rag_results.md`：範例 prompt 與有／無 RAG 的完整回答
- `screenshots/`：執行畫面截圖（`01_student_id.png`：學號 token 的有／無 RAG 對照；`02_palais.png`：ClueWeb09 事實問題對照）
- 完整索引（`index/`，約 440 MB）超過繳交大小限制，放在雲端硬碟：<https://drive.google.com/drive/folders/12tfJGWAMfDJuxyyeitlfXZAALUTuoubE?usp=sharing>。也可以用上面的指令自行重建，約需 24 秒。
