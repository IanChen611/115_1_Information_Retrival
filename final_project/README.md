# FusionIR

FusionIR 是 Java 資訊檢索實驗。四種方法使用相同的 BEIR SciFact 語料與測試查詢，比較 TF-IDF、BM25、Semantic Search、Hybrid Search（BM25 + Semantic，以 RRF 融合）的排序品質和查詢延遲。

## 執行環境

- JDK 17 以上、Apache Maven，或支援 Maven 的 IntelliJ IDEA。
- Windows 已驗證 **Eclipse Temurin 17**。如果遇到 `onnxruntime.dll` 初始化失敗，先確認 IntelliJ 的 **JRE** 或終端機的 `java -version` 使用哪一個 Java。
- 下方相對路徑都以 `final_project/` 為起點。

## 準備資料與模型

1. 下載 [BEIR SciFact ZIP](https://public.ukp.informatik.tu-darmstadt.de/thakur/BEIR/datasets/scifact.zip)，解壓至 `data/`，保留壓縮檔中的 `scifact/` 目錄。`train.tsv` 供暖機，`test.tsv` 提供正式評估的相關性標註。[BEIR 資料集說明](https://github.com/beir-cellar/beir/wiki/Datasets-available)
2. 下載 `BAAI/bge-small-en-v1.5` 的 [ONNX 模型](https://huggingface.co/BAAI/bge-small-en-v1.5/resolve/main/onnx/model.onnx?download=true) 和 [tokenizer.json](https://huggingface.co/BAAI/bge-small-en-v1.5/resolve/main/tokenizer.json?download=true)，放到以下位置。

```text
final_project/
├── experiment.properties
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

[`experiment.properties`](experiment.properties) 預設使用 300 筆 test 查詢、50 筆 train 暖機查詢、5 輪量測及 Top-100 排名。第一次執行會將索引與全文向量存入 `data/cache/`，其中向量建置可能需要十多分鐘。後續使用相同資料、模型和前處理設定時可重用快取。

## 在 IntelliJ IDEA 執行

開啟 `final_project/pom.xml` 並匯入 Maven 專案。進入 **Run → Edit Configurations**，新增或編輯 **Application** 設定。[IntelliJ Application 設定說明](https://www.jetbrains.com/help/idea/run-debug-configuration-java-application.html)

| 欄位 | 設定 |
| --- | --- |
| Main class | `ir.fusionir.cli.Main` |
| Use classpath of module | 選擇 `final_project/pom.xml` 對應的 `fusionir` 模組。 |
| JRE | Eclipse Temurin 17。 |
| Working directory | 指到 `final_project`。若直接以 `final_project` 開啟專案，可使用 `$PROJECT_DIR$`。 |
| Program arguments | 貼上下方指令。 |

```text
run --config experiment.properties --out results/ij-run-01
```

按 **Run**。跑完後，把 **Program arguments** 換成下面這行再執行一次，即可匯出總表和圖表。後續要保留不同次實驗時，使用不同的 `--out`，並讓 `--run-dir` 指向同一次實驗。

```text
export --run-dir results/ij-run-01
```

若要在 Run 視窗比較單筆查詢，把參數換成 `compare --run-dir results/ij-run-01 --query-id 1363`。直接執行 `Main` 且參數留空時會顯示使用說明。

## 在 PowerShell 執行

從 repo 根目錄執行以下指令。`mvn package` 會建立 `target/fusionir.jar` 與 `target/lib/`，執行時將兩者放在一起。

```powershell
Set-Location final_project
mvn '-DskipTests' package
$runDir = 'results/scifact-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
java -jar target/fusionir.jar run --config experiment.properties --out $runDir
java -jar target/fusionir.jar export --run-dir $runDir
Get-Content -LiteralPath "$runDir/summary.tsv" -Encoding utf8
```

要比較指定查詢，可在同一個 PowerShell 視窗執行以下指令。

```powershell
java -jar target/fusionir.jar compare --run-dir $runDir --query-id 1363
```

## 結果檔案

| 檔案 | 內容 |
| --- | --- |
| `manifest.json` | 資料雜湊、模型、參數和執行環境。 |
| `rankings.jsonl` | 每種方法、每筆查詢的 Top-100 排名及 Hybrid 來源排名。 |
| `latency.tsv`、`costs.tsv` | 逐查詢、逐輪延遲，以及索引、模型和向量相關成本。 |
| `summary.tsv`、`per_query.tsv` | Precision@10、Recall@10、MAP@10、NDCG@10 和延遲摘要。逐查詢檔中的 `AP@10` 平均後得到 MAP@10。 |
| `by_query_type.tsv` | 若設定 `analysis.query.labels`，依 `query_id`／`labels` 兩欄 TSV 匯出分組指標。 |
| `cases.md`、`charts/` | 改善與退步案例、排序品質及延遲圖。 |

`results/` 是本機產物，切換 Git 分支後仍可看見。實驗設計與指標定義見 [FusionIR 系統設計](fusionir_system_design.md)。
