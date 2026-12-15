# FusionIR

如果讀者只看前十篇論文，合併關鍵字與語意搜尋的排名，能讓相關文獻更早出現嗎？FusionIR 用 Java 比較四種檢索方法，並量測每次查詢需要多少時間。

實驗採用 **BEIR SciFact 的 5,183 篇論文與 300 筆測試查詢**。每筆查詢是一段科學主張，任務是找出官方標註為相關的論文。評估只看文獻排名，不判定主張真假。

- **第一次執行**　請先從 [Google Drive 下載專案資料](https://drive.google.com/drive/folders/16wDsj-WwjpTC-BbD_5Zee-WmF-3ffpgJ)，依照[資料夾結構](#準備資料與模型)放好檔案，再選擇 [IntelliJ IDEA](#在-intellij-idea-執行) 或 [PowerShell](#在-powershell-執行)。
- **已有實驗結果**　可以[直接匯出或比較查詢](#使用既有實驗結果)，不必重新建立向量。
- **準備報告**　參考[實驗結果與解讀](#實驗結果與解讀)與[系統設計](fusionir_system_design.md)。簡報與講稿另附，不包含在原始碼 ZIP 中。

## 實驗結果與解讀

下表是 2026-12-12 修訂版實驗的 `summary.tsv`，四種方法都使用同一批 300 題。品質指標取前 10 名，分數越高越好。延遲單位為毫秒，越低越好。

| 方法 | NDCG@10 | Precision@10 | Recall@10 | MAP@10 | 平均延遲 | P95 延遲 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| TF-IDF | 0.6642 | 0.0917 | 0.8378 | 0.6030 | 1.26 | 2.38 |
| BM25 | 0.6845 | 0.0893 | 0.8148 | 0.6373 | **1.25** | 2.45 |
| Semantic | 0.7127 | 0.0943 | 0.8362 | 0.6681 | 12.09 | 16.65 |
| Hybrid | **0.7293** | **0.0963** | **0.8612** | **0.6813** | 14.16 | 18.33 |

**為什麼主要看 NDCG@10？** 300 題中有 277 題只標註一篇相關論文。若這篇論文從第 10 名升到第 1 名，Precision@10 仍為 0.1，Recall@10 仍為 1，但 NDCG@10 會提高。MAP@10 則是逐題 AP@10 的平均。

**融合的改善有多穩定？** 以每題的 NDCG@10 做 10,000 次配對重抽樣，估計 Hybrid 相對各方法的平均差。勝、平、負皆從 Hybrid 的角度計算。

| 比較基準 | 平均差 | 95% 信賴區間 | 勝 / 平 / 負 |
| --- | ---: | --- | ---: |
| BM25 | +0.0447 | [+0.0236, +0.0671] | 77 / 200 / 23 |
| Semantic | +0.0165 | [−0.0056, +0.0383] | 59 / 201 / 40 |

這批資料支持 Hybrid 改善 BM25 的整體排名。相較 Semantic，信賴區間涵蓋 0，還無法確認融合能穩定提升品質。延遲會受硬體、執行環境與系統負載影響。上表採用本機 `results/scifact-benchmark-improvements/` 的量測值，與 V3 簡報第 9 頁的延遲數字不同，引用時請使用同一次實驗的整份摘要。

## 執行環境

- JDK 17 以上。Windows 建議使用 Eclipse Temurin 17。命令列建置需 Apache Maven，也可用 IntelliJ IDEA 的 Maven 支援。
- 語意模型透過 ONNX Runtime 在本機 CPU 執行。資料和模型備妥後，檢索、評估與圖表匯出都由 Java 完成，不需要 Python、GPU 或 API 金鑰。
- Git 不追蹤 `data/`、`target/` 和 `results/`。剛 clone 的專案包含程式、設定及查詢標籤，資料集與模型需另行下載。
- 以下相對路徑都從含有 `pom.xml` 的專案根目錄起算。解壓原始碼 ZIP 後是 `FusionIR/`，從 Git 取得則是 `final_project/`。

## 準備資料與模型

**原始碼 ZIP 不含 `data/`。** 請從 [FusionIR 專案資料夾（Google Drive）](https://drive.google.com/drive/folders/16wDsj-WwjpTC-BbD_5Zee-WmF-3ffpgJ) 取得資料。若下載的是壓縮檔，請先解壓縮，再將 `data/` 放在 `pom.xml` 旁邊。確認 `data/scifact/` 和 `data/models/` 直接位於 `data/` 下，避免多一層 `data/data/`。

若已備齊下列檔案，可直接執行模型驗證。缺少檔案時，也可從官方來源個別下載。

1. 下載 [BEIR SciFact ZIP](https://public.ukp.informatik.tu-darmstadt.de/thakur/BEIR/datasets/scifact.zip)，解壓至 `data/`，保留壓縮檔中的 `scifact/` 目錄。`train.tsv` 供暖機，`test.tsv` 提供正式評估的相關性標註。[BEIR 資料集說明](https://github.com/beir-cellar/beir/wiki/Datasets-available)
2. 下載 `BAAI/bge-small-en-v1.5` 的 [ONNX 模型](https://huggingface.co/BAAI/bge-small-en-v1.5/resolve/main/onnx/model.onnx?download=true) 和 [tokenizer.json](https://huggingface.co/BAAI/bge-small-en-v1.5/resolve/main/tokenizer.json?download=true)，放到以下位置。

```text
FusionIR/
├── pom.xml
├── experiment.properties
├── query_labels.tsv
└── data/
    ├── scifact/
    │   ├── corpus.jsonl
    │   ├── queries.jsonl
    │   └── qrels/
    │       ├── train.tsv
    │       └── test.tsv
    └── models/
        └── bge-small-en-v1.5/
            ├── tokenizer.json
            └── onnx/
                └── model.onnx
```

第一次執行 `run` 會把倒排索引與文件向量存入 `data/cache/`。修訂版實驗建立文件向量花了約 817 秒，後續執行可重用相同設定的快取。若要量測從零建置的時間，請在設定檔將 `cache.dir` 指向新的空目錄。

<details>
<summary>核對修訂版使用的模型檔案（SHA-256）</summary>

官方下載連結指向模型庫的 `main`。若要比對模型版本，在專案根目錄執行以下指令。

```powershell
Get-FileHash data/models/bge-small-en-v1.5/onnx/model.onnx, data/models/bge-small-en-v1.5/tokenizer.json -Algorithm SHA256 |
    Format-List Path, Hash
```

| 檔案 | SHA-256 |
| --- | --- |
| `model.onnx` | `828e1496d7fabb79cfa4dcd84fa38625c0d3d21da474a00f08db0f559940cf35` |
| `tokenizer.json` | `d241a60d5e8f04cc1b2b3e9ef7a4921b27bf526d9f6050ab90f9267a1f9e5c66` |

</details>

## 在 IntelliJ IDEA 執行

開啟專案根目錄的 `pom.xml` 並匯入 Maven 專案。進入 **Run → Edit Configurations**，新增或編輯 **Application** 設定。[IntelliJ Application 設定說明](https://www.jetbrains.com/help/idea/run-debug-configuration-java-application.html)

| 欄位 | 設定 |
| --- | --- |
| Main class | `ir.fusionir.cli.Main` |
| Use classpath of module | 選擇 `pom.xml` 對應的 `fusionir` 模組。 |
| JRE | Eclipse Temurin 17。 |
| Working directory | 指向含有 `pom.xml` 的目錄。若直接開啟此目錄，可使用 `$PROJECT_DIR$`。 |
| Program arguments | 每次貼入下表的一行。只填參數，不加 `java -jar`。 |

| 順序 | Program arguments | 如何確認成功 |
| --- | --- | --- |
| 1. 驗證模型 | `verify-model --config experiment.properties` | 出現 `FusionIR Model Verification PASSED`，向量維度為 384。 |
| 2. 執行實驗 | `run --config experiment.properties --out results/ij-run-01` | 完成 5 輪，輸出目錄含 `rankings.jsonl`。 |
| 3. 匯出報告 | `export --run-dir results/ij-run-01` | 產生 `summary.tsv`、`cases.md` 與 `charts/`。 |
| 4. 查看單題 | `compare --run-dir results/ij-run-01 --query-id 1363` | Run 視窗列出官方標註、四種排名與 RRF 分數。 |

每換一行參數按一次 **Run**。直接執行 `Main` 且參數留空只會顯示說明。再次做實驗時，請換新的 `--out` 目錄以免覆寫舊結果，並同步更新後兩步的 `--run-dir`。

## 在 PowerShell 執行

在含有 `pom.xml` 的目錄開啟 PowerShell。若從 Git 儲存庫根目錄開始，請先執行 `Set-Location final_project`。`mvn package` 會執行測試並建立 `target/fusionir.jar` 與 `target/lib/`，執行時請將兩者放在一起。

```powershell
java -version
mvn -version
mvn package
java -jar target/fusionir.jar verify-model --config experiment.properties
```

若只想檢查程式和小型測試資料，可單獨執行 `mvn test`。要跑完整實驗，請確認上一步出現 `BUILD SUCCESS` 和 `FusionIR Model Verification PASSED`，再於同一個視窗依序執行下列指令。

```powershell
$runDir = 'results/scifact-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
java -jar target/fusionir.jar run --config experiment.properties --out $runDir
java -jar target/fusionir.jar export --run-dir $runDir
Import-Csv -LiteralPath "$runDir/summary.tsv" -Delimiter "`t" -Encoding utf8 |
    Format-Table method, mean_ndcg, mean_precision, mean_recall, mean_ap, mean_latency_ms, p95_latency_ms
java -jar target/fusionir.jar compare --run-dir $runDir --query-id 1363
```

## 使用既有實驗結果

若已有完整的實驗目錄，只需準備好 JAR、`target/lib/` 和相同版本的 SciFact。`export` 和 `compare` 直接讀取已保存的排名，不會呼叫語意模型。換電腦時，請連同 `manifest.json`、`rankings.jsonl`、`latency.tsv`、`costs.tsv` 和該次的 `query_labels.tsv` 一起複製。

```powershell
# 將這個範例路徑換成你手上的實驗目錄
$runDir = 'results/ij-run-01'
java -jar target/fusionir.jar export --run-dir $runDir --dataset-dir data/scifact
java -jar target/fusionir.jar compare --run-dir $runDir --query-id 238 --dataset-dir data/scifact
```

`--dataset-dir` 可覆寫原電腦記錄的資料集位置。`--query-id` 使用 `queries.jsonl` 的 `_id`，可從 `qrels/test.tsv` 找到測試集的合法 ID。它和檔案行號不同。

讀取 `compare` 時，先從 `Official Qrels` 找到相關文件 ID，再看四種方法的前十名，最後對照 `Hybrid RRF Source Breakdown`。例如修訂版的查詢 238 中，文件 2251426 在 BM25 排第 12、Semantic 排第 3，融合後排第 2。查詢 1363 則相反，文件 8290953 從 BM25 第 1 名降到 Hybrid 第 16 名。前十名以外的名次可查 `rankings.jsonl` 或 `cases.md`。

## 實驗設定與評估流程

預設值見 [experiment.properties](experiment.properties)。設定檔內的相對路徑以**設定檔所在目錄**為準。命令列的 `--out`、`--run-dir` 和 `--dataset-dir` 則以**目前工作目錄**為準。

| 方法 | 排序方式與預設參數 |
| --- | --- |
| TF-IDF | 依詞頻與逆文件頻率加權，再算餘弦相似度。與 BM25 共用倒排索引，統一大小寫、取詞幹、保留停用詞。 |
| BM25 | 考慮詞頻飽和與文件長度，`k1=1.2`、`b=0.75`。 |
| Semantic | BGE-small-en-v1.5 產生 384 維向量，查詢加上模型前綴，長度上限 512 tokens，批次大小 32。 |
| Hybrid | BM25 與 Semantic 各取前 100 名。文件在每份排名的貢獻為 `1 / (60 + rank)`，名次從 1 開始，未入榜貢獻為 0。加總後由高至低排序。 |

1. **選取查詢**　預設使用 `TEST`。從訓練集排除與測試集 ID 或正規化文字重疊的查詢後，取 50 題暖機。官方 Qrels 提供評估依據，不參與文件排序。
2. **量測延遲**　隨機種子為 42。每輪每種方法使用獨立 JVM，暖機後才計時。5 輪共取得每種方法 1,500 筆延遲，不含索引建置或模型初始化。
3. **評估排名**　每題每種方法最多保存 100 筆結果。程式會檢查各輪排名是否一致。品質以 300 題的前 10 名計算，重複量測不會增加題數。
4. **分析題型**　[query_labels.tsv](query_labels.tsv) 是專題以 AI 輔助標註的 300 題分類，與官方相關性標註分開。每列為 `query_id` 和 `labels`，以 Tab 分欄，逗號分隔多個標籤。同一題可屬於多組，各組題數不能直接相加。分組結果供探索性分析。

## 結果檔案

**執行 `run` 後**，先保留以下原始紀錄。

| 檔案 | 內容 |
| --- | --- |
| `manifest.json` | 資料、模型與設定的 SHA-256、執行環境、暖機 ID 和截斷統計。 |
| `query_labels.tsv` | 本次使用的標籤快照。預設啟用 `analysis.query.labels`。 |
| `rankings.jsonl` | 每題每種方法一行，預設共 1,200 行，含 Hybrid 的來源排名。 |
| `latency.tsv` | 每輪每題的耗時，單位為奈秒。預設共 6,000 筆，不含表頭。 |
| `costs.tsv` | 索引與向量的建置、載入時間，模型初始化、檔案大小及記憶體紀錄。 |

**執行 `export` 後**，從總表開始，再依問題查看明細。

| 檔案 | 內容 |
| --- | --- |
| `summary.tsv` | 四種方法的平均品質、平均與 P50／P95 延遲、Hybrid 勝平負和信賴區間。 |
| `per_query.tsv` | 逐題品質與延遲中位數，可依 `query_id` 對照不同方法。 |
| `by_query_type.tsv` | 全部查詢與各標籤的分組結果。 |
| `cases.md` | 改善與退步案例、相關文件名次與 RRF 融合前後的變化。 |
| `charts/` | 四項品質比較 `quality_comparison.png`、品質與延遲 `ndcg_vs_p95_latency.png`、題型差異 `query_type_delta.png`。 |

## 常見問題

| 現象 | 處理方式 |
| --- | --- |
| IntelliJ 只印出使用說明 | 確認已在 **Program arguments** 填入完整子命令，並將 Working directory 指向含有 `pom.xml` 的目錄。 |
| `onnxruntime.dll` 初始化失敗 | 對照 `java -version`、`mvn -version` 與 IntelliJ 的 JRE，切換至 Temurin 後先跑 `verify-model`。 |
| `run` 完成卻沒有總表或圖表 | 對同一個結果目錄執行 `export --run-dir ...`。 |
| `export` 顯示 SHA-256 核對失敗 | 對照該次 `manifest.json`，使用原始資料與原本的標籤快照。換路徑可用 `--dataset-dir`，換資料版本則需另跑一次實驗。 |
| 改用 `TRAIN` 時出現暖機或標籤錯誤 | 將 `benchmark.warmup.queries` 設為 `0`，並清空 `analysis.query.labels` 或改用對應訓練集的標籤檔。 |

## 程式入口

程式位於 [src/main/java/ir/fusionir](src/main/java/ir/fusionir)。從 [Main](src/main/java/ir/fusionir/cli/Main.java) 可追蹤各指令的執行流程。

| 元件 | 負責工作 |
| --- | --- |
| [SciFactDatasetLoader](src/main/java/ir/fusionir/dataset/SciFactDatasetLoader.java) | 讀取語料、查詢、Qrels 與題型標籤。 |
| [RetrievalMethod](src/main/java/ir/fusionir/retrieval/RetrievalMethod.java) | 定義四種方法共用的準備與檢索介面。 |
| [ExperimentRunner](src/main/java/ir/fusionir/experiment/ExperimentRunner.java) | 安排暖機、執行順序、獨立 JVM 與計時。 |
| [TopKEvaluator](src/main/java/ir/fusionir/evaluation/TopKEvaluator.java) 與 [PairedBootstrap](src/main/java/ir/fusionir/evaluation/PairedBootstrap.java) | 計算品質指標和配對信賴區間。 |
| [ResultAnalysis](src/main/java/ir/fusionir/analysis/ResultAnalysis.java) | 保存排名、比較指定查詢、匯出報表和圖表。 |

完整研究設計與指標定義見 [FusionIR 系統設計](fusionir_system_design.md)，測試案例見 [src/test/java/ir/fusionir](src/test/java/ir/fusionir)。
