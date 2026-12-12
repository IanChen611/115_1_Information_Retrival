# FusionIR — 資訊檢索比較實驗與系統設計

**中文名稱**　FusionIR：傳統、語意與混合式資訊檢索比較

**英文名稱**　FusionIR: Comparing Lexical, Semantic, and Hybrid Retrieval on BEIR SciFact

**文件狀態**　研究設計與 Java Benchmark 執行規格

## 1. 研究目標與範圍

FusionIR 是以 Java 執行的資訊檢索比較實驗。針對同一批科學主張查詢，以相同語料與官方相關性標註（Qrels）評估 TF-IDF、BM25、Semantic Search、Hybrid Search 四種方法。期末報告以整體量化指標、查詢類型與失敗案例支持結論。

| 研究問題 | 實驗與判讀 |
| --- | --- |
| 四種方法的檢索品質有何差異？ | 在相同測試查詢比較 NDCG@10（主要品質指標）、Precision@10、Recall@10 與 MAP@10。 |
| 查詢文字的哪些特徵與方法表現有關？ | 依預先定義的查詢標籤分組，報告各組樣本數、平均品質及相同查詢上的方法差值。 |
| RRF 是否改善原本兩路檢索的排名？ | 分別比較 Hybrid 對 BM25、Hybrid 對 Semantic 的逐查詢 NDCG@10 差值與信賴區間，並追查相關文件如何移動。 |
| 品質差異伴隨多少檢索時間與計算成本？ | 在同一台電腦比較暖機後查詢延遲、離線建置時間、資產大小與尖峰記憶體。 |

結論依據實測結果，允許 Hybrid 改善、持平或退步。研究範圍限於 SciFact 的證據文件排序，系統介面限於本地 CLI。

## 2. 資料與實驗控制

- **官方資料。** 使用 BEIR SciFact 發布包，以 UTF-8 讀取 `corpus.jsonl` 的 `_id`、`title`、`text`，`queries.jsonl` 的 `_id`、`text`，以及 `qrels/test.tsv` 的 `query-id`、`corpus-id`、`score`。官方測試查詢集合由 test Qrels 的 Query ID 決定，預期共 300 筆，四種方法皆可搜尋完整的 5,183 篇標題與摘要。[BEIR 資料集清單與下載](https://github.com/beir-cellar/beir/wiki/Datasets-available#-available-datasets)、[BEIR 資料集統計](https://storage.googleapis.com/lacuna-pdfs-lunar-airport-385023/pdfs/62/68/62682b8c43b8649e49914b9bae3c0105f2f59a9fd014b5b57e5b0396df868de7.pdf)
- **共同輸入與排序深度。** 文件使用標題接摘要，以換行分隔，空標題只用摘要。查詢使用官方原文。主要實驗統一輸出完整 Top-100；有較少命中時保留實際筆數，包含空排名。Lexical 方法評分所有命中至少一個索引詞的文件，不補入未命中文件。所有方法按分數降序，同分按原始 Corpus ID 的 Java 字典序升序。查詢與文件 ID 各自獨立，即使字串碰巧相同也保留合法文件，對應 BEIR 的 `ignore_identical_ids=false` 設定。品質指標一律截斷於第 10 名。[BEIR 評估程式](https://github.com/beir-cellar/beir/blob/main/beir/retrieval/evaluation.py)
- **切分與防止洩漏。** 鎖定資料版本、模型、前處理與參數後才執行 test。工程驗證用手算語料或 `qrels/train.tsv` 所對應的查詢，測試 Query 與 Qrels 不參與模型選擇、調參或索引建置。IDF 與文件 Embedding 只由完整 Corpus 建立。檢索方法只收 Corpus 與當次 Query 文字，Evaluator 才取得相關性。正式測試前核對 train/test Query ID 與正規化查詢文字是否重疊並記錄處理方式。查核預訓練模型公開訓練資料對 SciFact 的涵蓋情形，報告無法確認的污染風險。測試後發現的失敗案例用於解讀結果。
- **控制與變因。** 比較的變因是檢索方法，包括各自必要的 Tokenizer 與計分。TF-IDF、BM25 共用同一份倒排索引與前處理；Semantic 與 Hybrid 共用同一份模型和文件向量；Hybrid 使用與兩個單獨基線相同的候選生成。Corpus、測試 Query、Qrels、輸出深度、指標、硬體及計時邊界一致。結果反映各方法整體方案在這個設定下的表現。

## 3. Java 系統設計

以 JDK 17 和 Maven 建立單一 Java 專案。CLI 直接組裝下列五個元件，透過資料物件與 UTF-8 檔案交換資料。程式碼位於 `src/main/java/ir/fusionir/`。`RetrievalMethod` 定義 Corpus 初始化與排序介面，四個方法可獨立註冊，Hybrid 取用 BM25 與 Semantic 兩路。`ExperimentRunner` 組裝 Loader、Retrieval Methods 與 Evaluator，`ResultAnalysis` 提供結果保存、指定查詢比較與匯出接點。

| 元件 | 職責 |
| --- | --- |
| Dataset Loader | 解析 SciFact 檔案，保留官方字串 ID，檢查重複 ID、Qrels 引用完整性與資料筆數。以原始 Corpus ID 字典序映射到自 1 開始的連續整數 ID，供既有索引使用。 |
| Retrieval Methods | 以 `retrieve(queryText, topK)` 為共用介面，回傳排序後的文件 ID 和分數。Corpus 資產在測試前建置或載入，四種方法可由 Runner 個別替換與執行。Hybrid 額外保留兩路候選和融合資訊供分析。 |
| Experiment Runner | 讀取固定實驗設定，準備索引和向量，依相同 Query 順序執行各方法，記錄排名、查詢延遲、建置成本及版本資訊。 |
| Evaluation Framework | 用官方 Qrels 對已輸出的排名算逐 Query 與整體指標。重評時讀取原始排名和已核對雜湊的官方 Qrels。 |
| Result Analysis & Export | 計算配對差值、分組指標、案例清單，匯出表格並用 Java 產生報告圖表。 |

### 3.1 Lexical Retrieval 與既有程式重用

- **索引。** 沿用 HW2 內承接 HW1 的 `DefaultTokenizer`、`TokenizerOptions` 與 `PositionalIndexer`，以 SciFact Loader 取代 WARC 讀取。沿用 HW2 的 `SearchIndexBuilder`、`IndexReader`、`PostingList`、`Ranker` 與 `Weighting`。將官方 Corpus ID 寫入 HW2 文件對照欄位，回傳時轉回字串 ID。字典序配置內部 ID 可沿用 HW2 的同分排序。
- **前處理。** 兩路 Lexical 的文件與查詢採同一份 HW2 Tokenizer。主要設定開啟大小寫摺疊與 Porter stemming、關閉停用詞過濾，以保留否定等高頻字詞。固定查詢詞的累加順序。SciFact 主張一律當成自由文字，直接將詞頻交給 Ranker，關閉 champion list，跳過 HW2 的查詢語法與拼字校正。
- **TF-IDF。** 文件與查詢皆用 `(1 + log10(tf)) × log10(N / df)`，以餘弦相似度排序。文件 norm 由全部索引詞的權重計算。跳過未知詞，無索引詞命中時回傳空排名，任一 norm 為零時相關分數記為零。
- **BM25。** 沿用 HW2 的 `k1 = 1.2`、`b = 0.75` 與 `ln(1 + (N − df + 0.5) / (df + 0.5))`。依目前 Ranker 的公式，每個詞項的貢獻乘以查詢詞頻。文件長度為前處理後的 token 數，平均長度涵蓋全部 Corpus 文件。兩個基線的 `N` 和 `df` 都由相同 Corpus 索引取得。

### 3.2 Semantic Search

首選 `BAAI/bge-small-en-v1.5` 的官方 ONNX 模型。以 ONNX Runtime Java 在 CPU 執行本地推論，由 DJL Hugging Face Tokenizers 載入同版本的 `tokenizer.json`。模型檔、Tokenizer、Java 相依套件和平台版本在正式執行前固定。下載既有模型檔後，推論、實驗與評估均由 Java 完成。[BGE 模型卡](https://huggingface.co/BAAI/bge-small-en-v1.5)、[官方 ONNX 檔案](https://huggingface.co/BAAI/bge-small-en-v1.5/tree/main/onnx)、[ONNX Runtime Java](https://onnxruntime.ai/docs/get-started/with-java.html)、[DJL Tokenizers](https://docs.djl.ai/master/extensions/tokenizers/index.html)

- **編碼。** 查詢使用模型卡的英文檢索指令 `Represent this sentence for searching relevant passages: ` 作為前綴。文件直接編碼標題與摘要。序列上限 512 tokens，包含特殊 token，採尾端截斷，記錄文件與查詢的截斷筆數。依 ONNX 圖形的輸入規格傳送 token IDs、attention mask 等張量，從最後隱藏層取 CLS 向量並做 L2 正規化，預期輸出 384 維。拒絕零向量與非有限值。
- **精確搜尋。** 離線以固定批次大小建立 float32 文件向量並保存 ID 對應。每次查詢都重新編碼 query，再用正規化後的點積對全 Corpus 精確排序。單份向量矩陣約 7.6 MiB，另計模型、ID、索引及推論暫存。
- **正式實驗前驗證。** 在目標機器測試本地載入、Tokenizer 輸入、批次與單筆輸出一致性、維度、norm、長文本截斷及人工小樣本排序。若首選方案無法在目標環境穩定執行，先用相同 Java 介面驗證有現成 ONNX 的替代模型，再於檢視 test 結果前固定使用的版本與編碼設定。

### 3.3 Hybrid Search

以相同 BM25 與 Semantic 實作各取前 `L = 100` 名，對候選聯集執行 Reciprocal Rank Fusion（RRF），回傳前 100 名。每個來源的排名從 1 開始，文件在該來源的貢獻為 `1 / (60 + rank)`，缺席的來源貢獻為零。以累加後的分數排序，同分規則與其他方法一致。來源排名與分數須可從輸出追查。[Cormack 等人的 RRF 論文](https://cormack.uwaterloo.ca/cormacksigir09-rrf.pdf)

## 4. 評估與計時規格

### 4.1 排名品質

每一對「方法 × 測試 Query」保留一份排名與一組指標。先檢查 rank 從 1 遞增、文件不重複、ID 存在、分數有限，才以原始文件 ID 對 Qrels。Qrels 分數大於 0 視為相關，未標註與非正分文件在計分時貢獻 0，案例匯出保留未標註狀態。少於 10 筆的排名按剩餘位置無命中計分。

| 指標 | 逐 Query 計算 |
| --- | --- |
| Precision@10 | 前 10 名的相關文件數除以 10。 |
| Recall@10 | 前 10 名的相關文件數除以該 Query 在完整 Qrels 的相關文件總數。 |
| AP@10 / MAP@10 | 對每個前 10 名的相關文件累加該位置的 Precision，再除以該 Query 在完整 Qrels 的相關文件總數。所有 Query 的 AP@10 平均為 MAP@10，採 `trec_eval map_cut` 分母定義。 |
| NDCG@10 | DCG 為各排名位置 `max(0, qrelsScore) / log2(rank + 1)` 的總和。IDCG 由該 Query 的全部 Qrels 依理想順序取前 10 名計算。NDCG 為 DCG 除以 IDCG，採 `trec_eval ndcg_cut` 的 gain 定義。 |

空排名各項計 0。若有 Qrels Query 的相關文件數或 IDCG 為零，對應指標計 0 並記錄。整體以全體 300 筆測試 Query 做等權平均。品質比較以 NDCG@10 為主，列出 Hybrid 相對兩路基線的平均配對差值、提升／持平／退步筆數和 95% 配對 bootstrap 區間（固定種子，按 Query 重抽 10,000 次）。同一筆 Query 的四種結果一起重抽，區間跨過 0 時，結論保留效果方向的不確定性。[BEIR 指標選擇](https://github.com/beir-cellar/beir/blob/main/beir/retrieval/evaluation.py)、[trec_eval MAP](https://github.com/usnistgov/trec_eval/blob/main/m_map_cut.c)、[trec_eval NDCG](https://github.com/usnistgov/trec_eval/blob/main/m_ndcg_cut.c)

### 4.2 效率與成本

- **暖機查詢。** 單機、CPU、單查詢依序執行。固定 JDK、JVM heap、ONNX 執行緒與相同程式版本。執行 5 輪，每輪輪替四種方法的執行順序。每個方法在獨立 JVM 預載其資產，以同一份固定的 train 查詢列表暖機，之後以 `System.nanoTime()` 量測全部 test Query。各方法各輪均使用同一份固定種子生成的 Query 順序。品質以第一輪的排名計算，其他輪次核對同一設定下排名一致。
- **暖機資料檢查。** 先排除 ID 或正規化文字與評估查詢重疊的 train 查詢，再按 ID 字典序取指定筆數。啟用暖機時，缺少 `train.tsv` 或可用查詢數不足會停止實驗。以 `TRAIN` split 診斷時，將 `benchmark.warmup.queries` 設為 `0`，並將 `analysis.query.labels` 設空以停用 test split 的標籤。Manifest 保存 train Qrels 雜湊、被排除筆數與實際暖機 ID。
- **計時邊界。** 從原始 Query 交給方法起，到取得完整 Top-100 排名為止。包含斷詞或 query embedding、候選評分與排序。Hybrid 每次循序執行 BM25、Semantic、RRF，三段均計入總延遲，禁用跨方法結果重用與查詢結果快取。資料與模型初始化、索引建置、Qrels 評估、分析、檔案匯出均在計時區間外。
- **彙整。** 每筆記錄方法、Query ID、輪次與原始納秒；以毫秒輸出 pooled mean、p50、p95，另存逐 Query 五輪中位數。離線另記倒排索引建置、文件向量編碼與寫檔時間、模型／索引／向量檔案大小。以一致的 OS 量測方式記錄各方法暖機與測試期間的程序尖峰記憶體，涵蓋 native runtime，並標註取樣方式。Hybrid 的離線資產成本按 BM25 與 Semantic 所需資產各計一次。
- **建置與載入。** `costs.tsv` 分列實際觀察到的首筆建置、資產載入及模型初始化耗時。讀取現成倒排索引的計時涵蓋開啟 IndexReader，語意模型的初始化另列。以全新的 `cache.dir` 執行時，額外保存各方法所需共用資產的實測建置成本，Hybrid 加總索引與文件向量各一次。若本次使用既有快取，未觀察到的建置項目與不完整的合計省略。程序尖峰記憶體涵蓋該程序實際進行的準備與查詢。

## 5. 查詢類型與案例分析

查詢類型採**多標籤**。先用 train 查詢校正定義，再依 test 查詢原文標記；標記人員不讀取該查詢的 Qrels、排名與分數。兩人獨立標記，有分歧時確認判定依據，凍結 `query_labels.tsv` 後才與實驗結果連接。

| 標籤 | 判定規則 |
| --- | --- |
| 專有術語或識別名 | 主張含明確的基因或蛋白名稱、藥名、物種、疾病專名或正式識別碼。 |
| 定量條件 | 主張明示數值、比例、劑量、期間或數值門檻。 |
| 否定或比較方向 | 主張明示無效、不增加、較高、降低等極性或比較方向。 |
| 其餘 | 查詢不符合以上三項時才標記。 |

每組列出 Query 數、四種方法的品質平均與查詢延遲，以及 Hybrid 相對兩個基線的 NDCG@10 平均差值。多標籤組可重疊，樣本少的組別以描述性結果呈現。詞彙重疊不足或同義改寫依查詢與 Qrels 文件對照解讀，作為後續失敗原因的判定依據。

專案附帶的 `query_labels.tsv` 為探索性標註。兩個獨立 AI 標註流程只讀取 300 筆 test 查詢文字，完整標籤組合有 276 筆一致（92%）。對其餘 24 筆依表中規則覆核後固定標籤。標籤分布為專有術語或識別名 207 筆、定量條件 28 筆、否定或比較方向 213 筆、其餘 25 筆。分組效果應作描述性解讀，正式的人類標註一致性仍待驗證。數值屬於分子編號或疾病型別時依命名處理，只有明示數值條件才標記定量。

每一組 Hybrid 對基線的比較，依逐 Query 的 NDCG@10 差值挑出最多 3 筆提升及 3 筆退步，同分依 Query ID。另挑出最多 3 筆四種方法均未命中 Top-10 的 Query。對每個案例並列前 10 筆結果及相關文件在四種方法的名次，追查相關文件是被融合移入／移出 Top-10、落在第 11–100 名，或兩路候選皆未涵蓋。檢視全文證據，記錄可觀察的失敗原因，例如詞彙不匹配、專名或數字錯配、語意方向混淆、截斷或融合降權。未標註文件若疑似相關，可記為 Qrels 覆蓋限制，原始評分依官方標註。

## 6. CLI、重現資料與報告產出

在 `final_project/` 執行 `mvn package` 可產生 `target/fusionir.jar`。Windows 上完整實驗使用 Eclipse Temurin 17 驗證，舊版 Oracle JDK 隨附的 MSVC 函式庫可能使 ONNX Runtime 1.21.1 無法初始化。使用與 `JAVA_HOME` 一致的 `java` 執行下列命令。需要記錄實際程式版本時，在 `-jar` 前加上 `-Dfusionir.revision=<commit>`。

```text
java -jar target/fusionir.jar run --config experiment.properties --out results/<run-id>
java -jar target/fusionir.jar compare --run-dir results/<run-id> --query-id <official-query-id>
java -jar target/fusionir.jar export --run-dir results/<run-id>
```

`run` 執行四種方法並儲存原始資料；`compare` 讀取既有實驗，比較指定 Query 的排名、指標與 RRF 來源；`export` 從既有資料重算指標，產生可供報告使用的表格、案例與圖表。

| 檔案 | 內容 |
| --- | --- |
| `manifest.json` | 程式版本、設定檔與資料 SHA-256、模型與 Tokenizer 參數、Top-K、RRF、JDK 發行版、OS、JVM／推論執行緒、暖機 ID、種子及執行命令。設定標籤時保存其 SHA-256 並複製到執行目錄，重匯出時核對雜湊。 |
| `rankings.jsonl` | 每方法每 Query 一筆記錄，含完整有序 Top-100 或可用結果（含空清單），每份結果包含 rank、Corpus ID、原始分數；Hybrid 另存兩路來源 rank 與分數。 |
| `latency.tsv`、`costs.tsv` | 各輪各 Query 原始耗時，及離線建置、資產大小與尖峰記憶體。 |
| `per_query.tsv`、`summary.tsv`、`by_query_type.tsv` | 逐 Query 品質與延遲、整體四方法比較與配對差值，以及含樣本數的分類比較。 |
| `query_labels.tsv`、`cases.md`、`charts/` | 凍結的標籤、改善與失敗案例、四方法品質比較圖、NDCG@10 與 p95 延遲比較圖，以及各查詢類型的品質差值圖。 |

向量與索引的重用以 Corpus、模型和前處理設定的雜湊核對。用 Java 產生圖表，表格和圖表的數字均可追溯至原始結果。相同固定設定重跑時，驗收排序與品質指標一致；延遲報告附機器與量測條件。

## 7. 實作驗收順序與預期成果

1. 先以 Java 手算測試資料核對資料載入、ID 對映、索引 df／文件長度、TF-IDF、BM25 及排名同分處理，再完成正式語料的兩種 Lexical 基線。
2. 驗證本地 Embedding、全量餘弦檢索與 RRF。小語料分別驗證兩路重疊、只命中一路、零命中與截斷邊界。
3. 為 Java 評估器建立已知答案的案例，涵蓋相關文件在第 10／11 名、少於 10 筆、零結果、相關文件總數超過 10 及多級相關性。比對手算與參考公式，確認每種方法在每個測試 Query 都有評估記錄。
4. 鎖定設定並執行正式 Benchmark，驗證每種方法的 300 筆排名、逐 Query 指標、五輪原始延遲，以及四種方法的彙總、分組和案例產物。
5. 以可重複執行的 Java 專案、重現設定與實測輸出支援期末報告。報告聚焦四方法的優缺點、品質與成本差異、RRF 改善或退步的案例，以及結果適用於 SciFact 的限制。
