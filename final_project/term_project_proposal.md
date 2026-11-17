# Term Project Proposal — IR Search

**中文名稱：** 基於傳統關鍵字與語意向量之混合式資訊檢索系統  
**英文名稱：** A Hybrid Information Retrieval System: Comparing Lexical and Semantic Search Models  
**專案類型：** Option 1: Team-based System Project — Extension to Homework Exercises

## 1. Introduction（問題背景與研究動機）

傳統關鍵字檢索（Lexical Retrieval）如 TF-IDF 與 BM25，主要依據查詢詞彙與文件內容的匹配程度進行排序，可能因同義詞或不同表達方式而產生詞彙不匹配問題（Vocabulary Mismatch）。語意檢索（Semantic Retrieval）則利用文字向量捕捉語意關聯，但在處理特定專有名詞、數字或識別碼時，可能無法充分保留精確詞彙匹配的優勢。

本專題延伸 HW1 的倒排索引與 HW2 的向量空間計分機制，開發支援多種檢索模型的 Web 系統 IR Search Lab，比較傳統關鍵字檢索與語意檢索在不同查詢類型下的表現，探討混合式檢索能否在合理的計算成本下改善搜尋品質。

## 2. Methods（系統設計與實作方法）

### 系統架構與核心功能

| 模組 | 實作方法 |
| :--- | :--- |
| Lexical Retrieval | 延伸課堂作業的倒排索引與向量空間模型，實作 TF-IDF 與 BM25 排序。 |
| Semantic Retrieval | 使用預訓練模型 `BAAI/bge-small-en-v1.5` 將文件與查詢編碼為密集向量，利用 NumPy 計算餘弦相似度並進行精確最近鄰檢索。 |
| Hybrid Retrieval | 分別取得 BM25 與語意檢索的前 100 筆候選文件，使用倒數排名融合（Reciprocal Rank Fusion, RRF）產生最終排序。 |
| Evaluation & Web UI | 使用 Python、FastAPI 與 Web 前端建立搜尋系統，提供四種模型的結果並列比較、模型分數、查詢延遲與評估指標視覺化。 |

### 資料集與實驗設計

採用 [BEIR SciFact](https://github.com/beir-cellar/beir/wiki/Datasets-available) 資料集，包含 5,183 篇科學論文標題與摘要、300 筆測試查詢及人工相關性標註（Qrels）。在相同文件集合、測試查詢及硬體環境下，以 Precision@10、Recall@10、MAP@10、NDCG@10 與平均查詢延遲比較四種模型，分析不同查詢類型的優缺點與搜尋品質、效率之間的取捨。

### 可能面臨的挑戰與解決方案

- **模型分數尺度不一致：** BM25 與語意相似度分數無法直接比較，因此採用 RRF 依候選文件的排名進行融合，未出現在某一候選清單中的文件不計入該模型的分數。
- **語意檢索的計算成本：** 離線預先計算並儲存文件 Embedding 及其文件 ID 對應關係；線上查詢僅需編碼 Query，再透過正規化向量的矩陣點積計算餘弦相似度，避免重複編碼所有文件。

## 3. Team Members & Responsibilities（組員名單與分工）

| 組員姓名 | 學號 | 負責職責與主要模組 |
| :--- | :--- | :--- |
| 辛政隆 | 112820003 | Lexical Retrieval：資料前處理、倒排索引、TF-IDF、BM25。 |
| 陳翊揚 | 112820025 | Semantic Retrieval：Embedding 模型、文件向量建立與儲存、語意檢索。 |
| 陳昱霖 | 112820030 | Evaluation：SciFact 資料集、Qrels、評估指標、效能測試及實驗圖表。 |
| 杜詠霖 | 112820042 | Hybrid Retrieval & System Integration：RRF、FastAPI、Web UI 與系統整合。 |

全體組員共同負責系統測試、實驗結果分析、期末文件及 Demo。

## 4. Preferred Time Slots（期末發表時段志願）

- 第一志願：[12/16]
- 第二志願：[12/23]
