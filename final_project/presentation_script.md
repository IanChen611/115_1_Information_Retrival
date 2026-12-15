# FusionIR 上台報告講稿 / Presentation Script

對應簡報：`FusionIR_上台報告_v3.pptx`（共 15 頁，約 10 分鐘）
Slides: `FusionIR_上台報告_v3.pptx` (15 slides, about 10 minutes)

| 講者 / Speaker | 頁數 / Slides | 內容 / Content | 預估時間 / Time |
|---|---|---|---|
| **講者 A / Speaker A** | 1 – 7 | 動機、實驗設計、四種方法、RRF、評估指標 / Motivation, setup, methods, RRF, metrics | 約 4 分 30 秒 |
| **講者 B / Speaker B** | 8 – 15 | 結果、統計檢定、錯誤分析、題型、結論與分工 / Results, significance, error analysis, query types, conclusion, contributions | 約 5 分 30 秒 |

> 交接點：第 7 頁結束時，A 說「接下來由 B 帶大家看實驗結果」。
> Handoff: at the end of slide 7, A says "Now B will walk you through the results."

---

# 第一部分：講者 A（第 1–7 頁）/ Part 1: Speaker A (Slides 1–7)

## 第 1 頁　封面 / Slide 1: Title（約 20 秒 / ~20 s）

**中文**
老師、同學大家好，我們是 FusionIR 小組。今天想回答一個和查文獻有關的問題：如果時間只夠看十篇摘要，哪一種搜尋方法，能讓我們更早看到相關研究？我們以 BEIR SciFact 科學文獻為例，比較關鍵字檢索、語意檢索，以及把兩者排名融合的做法。

**English**
Good morning, Professor and everyone. We are Team FusionIR. Today we want to answer a question about finding papers: if you only have time to read ten abstracts, which search method shows you relevant research sooner? Using the BEIR SciFact scientific-literature dataset, we compare keyword search, semantic search, and a method that fuses the two rankings.

---

## 第 2 頁　實驗動機 / Slide 2: Motivation（約 35 秒 / ~35 s）

**中文**
先看一個真實例子。左邊是查詢裡的 miRNAs，右邊是相關論文標題裡的 microRNAs。人一眼就看得出這兩個詞有關，但逐字比對的關鍵字搜尋，可能就錯過這條線索。
語意搜尋可以利用上下文，但遇到精確的專有術語，關鍵字比對仍然有價值。所以我們想問三個問題：第一，把關鍵字和語意搜尋的排名合併，能讓相關文獻更早出現嗎？第二，哪些查詢類型會受益？第三，每次查詢要多等多久？

**English**
Let's start with a real example. On the left, the query says "miRNAs". On the right, the relevant paper's title says "microRNAs". A person sees the link immediately, but exact word matching can miss it.
Semantic search can use context, yet for precise technical terms, keyword matching is still valuable. So we ask three questions. First, can merging the keyword and semantic rankings bring relevant papers up earlier? Second, which query types benefit? Third, how much longer does each query take?

---

## 第 3 頁　實驗方法流程 / Slide 3: Experimental Pipeline（約 40 秒 / ~40 s）

**中文**
SciFact 提供的是科學主張。我們的任務是找出與主張相關的論文，至於主張本身是真是假，這次不做判定。
請沿著流程圖看：我們沿用 HW1 的倒排索引和 HW2 的排序程式，用 Java 17 實作。四種方法都讀取 5,183 篇論文的標題和摘要，對 300 筆測試查詢，每題各保留前 100 名，總共 1,200 份排名。每種方法會先保存排名和查詢時間。右下角的官方相關性標註，只在最後評估時才使用，完全不參與排序。

**English**
SciFact gives us scientific claims. Our task is to find papers related to a claim; we do not judge whether the claim is true or false.
Follow the flow chart: we reuse the inverted index from HW1 and the ranking code from HW2, implemented in Java 17. All four methods read the titles and abstracts of 5,183 papers, and answer 300 test queries. For each query we keep the top 100, which gives 1,200 rankings in total. Each method first saves its rankings and query times. The official relevance labels at the bottom right are used only for evaluation and never take part in ranking.

---

## 第 4 頁　實驗如何確保公平？/ Slide 4: Fairness（約 40 秒 / ~40 s）

**中文**
要比較得公平，我們處理了三個問題。
第一是暖機題重疊：訓練集候選中有兩筆文字和測試集重複，所以我們先過濾 ID 與文字重疊，再取 50 題暖機。
第二是測速干擾：每個方法都在獨立的 JVM 中執行，並且輪替 5 輪，300 題乘上 5 輪，總共測了 1,500 次。重複量測只用來觀察時間波動，不當成額外的測試題。
第三是前處理差異：TF-IDF 和 BM25 共用同一份倒排索引與斷詞器。
最後，我們驗證了 5 輪排名結果一致，所以後面品質分數只列一份。整個實驗可以重現：manifest.json 記錄資料與模型雜湊和參數，用 run、export 指令就能重跑。

**English**
To keep the comparison fair, we handled three issues.
First, warm-up overlap. Two training candidates had text identical to test queries, so we filtered out overlapping IDs and text before choosing 50 warm-up queries.
Second, timing interference. Each method runs in its own JVM, rotated over 5 rounds: 300 queries times 5 rounds gives 1,500 timed runs. Repeated runs only show timing variation; they are not extra test queries.
Third, preprocessing differences. TF-IDF and BM25 share the same inverted index and tokenizer.
Finally, the rankings were identical across the 5 rounds, so we report only one set of quality scores. The whole experiment is reproducible: manifest.json records data and model hashes and parameters, and the run and export commands rerun it.

---

## 第 5 頁　四種方法怎麼運作？/ Slide 5: The Four Methods（約 55 秒 / ~55 s）

**中文**
我們比較四種方法。
TF-IDF 讓少見的詞取得較大的權重，再比較查詢和文件的餘弦相似度。
BM25 同樣考慮詞頻，但限制重複詞的貢獻：同一個詞出現越多次，每多出現一次的加分越少，並且校正文件長度。參數是 k₁ 等於 1.2，b 等於 0.75。兩者都統一大小寫、取詞幹，並保留停用詞。
Semantic 使用 BGE-small-en-v1.5，把查詢和摘要編成 384 維向量，即使用詞不同，也能依向量相似度排序。
Hybrid 則各取 BM25 與 Semantic 的前 100 名，用倒數排名融合，也就是 RRF 重排。因為 BM25 和 Semantic 的分數尺度不同，不能直接相加，所以我們用每篇文獻的名次來計算融合分數。

**English**
We compare four methods.
TF-IDF gives rare terms higher weight, then compares queries and documents by cosine similarity.
BM25 also uses term frequency, but caps the contribution of repeated words: each extra occurrence adds less, and it corrects for document length. We use k₁ = 1.2 and b = 0.75. Both methods lowercase, stem, and keep stop words.
Semantic uses BGE-small-en-v1.5 to encode the query and abstract into 384-dimensional vectors, so it can rank by vector similarity even when the wording differs.
Hybrid takes the top 100 from BM25 and from Semantic and re-ranks them with Reciprocal Rank Fusion, or RRF. Because BM25 and Semantic scores are on different scales, we cannot add them directly, so we compute the fusion score from each paper's rank.

---

## 第 6 頁　RRF 如何把兩份排名合成一份？/ Slide 6: How RRF Works（約 40 秒 / ~40 s）

**中文**
我們用第 238 題的一篇論文來示範。這篇論文在 BM25 排第 12 名，在 Semantic 排第 3 名。公式是：每份排名的得分等於 1 除以（60 加名次）。BM25 這邊是 1 除以 72，等於 0.01389；Semantic 這邊是 1 除以 63，等於 0.01587。相加得到融合分數 0.02976。
其中 k 等於 60 用來平滑名次差距，避免單一來源的第 1 名獨大；沒進前 100 名就不計分。這篇論文原本在 BM25 排第 12 名，融合後躍升到第 2 名，進入前十。
系統按總分由高到低重排。兩邊都有分數的論文有機會往前，但也可能超過只在一邊排名很高的文獻，這點我們稍後會再看。

**English**
Let's walk through one paper from query 238. It ranks 12th in BM25 and 3rd in Semantic. Each ranking contributes 1 divided by (60 plus rank). From BM25: 1 over 72, which is 0.01389. From Semantic: 1 over 63, which is 0.01587. Adding them gives a fusion score of 0.02976.
The constant k = 60 smooths the gaps between ranks, so a single source's first place does not dominate. A paper outside the top 100 gets no score from that source. This paper was 12th in BM25, and after fusion it jumps to 2nd, inside the top ten.
The system then re-sorts by total score. Papers scored by both lists can move up, but they can also outrank papers that one list ranks very high. We will check how often that happens later.

---

## 第 7 頁　為什麼用 NDCG@10 作為主要指標？/ Slide 7: Why NDCG@10?（約 40 秒 / ~40 s）

**中文**
在 300 題中，有 277 題只標出一篇相關文獻，而讀者只看前十篇，所以這篇文獻出現在哪個位置很重要。
假設唯一相關的文章排第十：Precision@10 是十分之一，Recall@10 是百分之百。把它移到第一名，這兩個數字都不會動，但讀者卻少看了九篇。NDCG@10 對前幾名給較高權重，能反映這個差別，並以理想排名正規化。
MAP@10 同樣關心命中的位置，它在每次命中時計算精確率，先求每題的 AP，再跨題平均。所以我們以 NDCG@10 作為主要指標，其他三項作為補充。
接下來請 B 帶大家看實驗結果。

**English**
Of the 300 queries, 277 have only one labeled relevant paper, and a reader only looks at the top ten, so the position of that paper matters.
Suppose the only relevant paper is ranked tenth: Precision@10 is one tenth and Recall@10 is 100%. Move it to first place, and neither number changes, yet the reader saves nine papers' worth of reading. NDCG@10 weights top positions more heavily, so it captures this difference, and it is normalized by the ideal ranking.
MAP@10 also cares about position: it computes precision at each hit, gets the average precision per query, then averages across queries. So NDCG@10 is our primary metric, and the others are supplementary.
Now B will walk you through the results.

---

# 第二部分：講者 B（第 8–15 頁）/ Part 2: Speaker B (Slides 8–15)

## 第 8 頁　查詢準確度 / Slide 8: Retrieval Quality（約 40 秒 / ~40 s）

**中文**
謝謝 A。先看準確度：四種方法用相同的 300 筆測試查詢，評估前十名的排序品質，數字越高越好。
Hybrid 在四項指標都是第一。看 NDCG@10，Hybrid 是 0.729，其次是 Semantic 的 0.713、BM25 的 0.685 和 TF-IDF 的 0.664。看 Recall@10，Hybrid 是 0.861，比 BM25 的 0.815 多了 4.64 個百分點。MAP@10 也是 Hybrid 最高，0.681。
這裡的 Precision@10 都接近 0.1，這是因為多數題目只標一篇相關文獻，即使那一篇排第一，前十篇的精確率也只有一成，所以上限大約是 0.1。

**English**
Thanks, A. First, accuracy. All four methods are evaluated on the same 300 test queries, looking at the top ten; higher is better.
Hybrid is first on all four metrics. On NDCG@10, Hybrid scores 0.729, followed by Semantic at 0.713, BM25 at 0.685, and TF-IDF at 0.664. On Recall@10, Hybrid reaches 0.861, which is 4.64 percentage points above BM25's 0.815. Hybrid also has the highest MAP@10, at 0.681.
Precision@10 is close to 0.1 for every method. That is because most queries have only one labeled relevant paper: even if it ranks first, precision in the top ten is only 10%. So the ceiling is about 0.1.

---

## 第 9 頁　查詢品質與速度 / Slide 9: Quality vs. Speed（約 35 秒 / ~35 s）

**中文**
接著看取得這些分數需要多少時間。橫軸是 P95 查詢延遲，意思是 1,500 次查詢中有 95% 在這個時間內完成，越靠左越快；縱軸是 NDCG@10，越高越好。
BM25 最快，P95 只有 1.87 毫秒。Semantic 需要 11.93 毫秒。Hybrid 是 13.96 毫秒，品質最高。換句話說，如果系統已經負擔了 Semantic 的成本，只要多花約 2 毫秒，就能升級成 Hybrid。

**English**
Next, how much time do those scores cost? The x-axis is P95 query latency: 95% of the 1,500 queries finish within this time, so further left is faster. The y-axis is NDCG@10, where higher is better.
BM25 is the fastest, with a P95 of only 1.87 ms. Semantic takes 11.93 ms. Hybrid takes 13.96 ms and has the best quality. In other words, if you already pay for Semantic, about 2 more milliseconds upgrade you to Hybrid.

---

## 第 10 頁　Hybrid 真的比較強嗎？/ Slide 10: Is Hybrid Really Better?（約 50 秒 / ~50 s）

**中文**
Hybrid 分數比較高，但差距會不會只是運氣？所以我們用 95% 信賴區間檢驗。做法是以題目為單位，把 300 題重抽 10,000 次，每次都保留同一題的兩個分數，再算平均差；區間整個大於 0，才算穩定領先。
表裡的勝、平、負都從 Hybrid 的角度看。和 BM25 比，平均差 +0.0447，77 題進步、23 題退步，區間是 +0.0236 到 +0.0671，整個大於 0，支持 Hybrid 能穩定改善 BM25 的整體排序。
和 Semantic 比，平均差 +0.0165，59 題進步、40 題退步，但區間從 −0.0056 到 +0.0383，跨過了 0，所以目前還不能確定 Hybrid 能穩定超越 Semantic。

**English**
Hybrid scores higher, but could the gap be luck? We test it with a 95% confidence interval. We resample the 300 queries 10,000 times, keeping each query's two scores paired, and compute the mean difference. Only if the whole interval is above zero do we call it a stable win.
Wins, ties, and losses are all from Hybrid's point of view. Against BM25, the mean gain is +0.0447, with 77 queries improved and 23 worse. The interval is +0.0236 to +0.0671, entirely above zero, so the evidence supports that Hybrid reliably improves on BM25's overall ranking.
Against Semantic, the mean gain is +0.0165, with 59 queries improved and 40 worse. But the interval runs from −0.0056 to +0.0383, which crosses zero, so we cannot yet say Hybrid reliably beats Semantic.

---

## 第 11 頁　只有一方或都未命中的情況 / Slide 11: One Side Hits or Neither Hits（約 45 秒 / ~45 s）

**中文**
這一頁只問一件事：前十名裡有沒有相關文獻，有就算命中。這和前一頁比較名次高低的標準不同。
兩邊都命中的 234 題，融合後仍然全部命中。只有 BM25 命中的 16 題，融合後保留 11 題、失去 5 題；只有 Semantic 命中的 20 題，保留 10 題、失去 10 題。也就是中間這 36 題單方命中的，融合後保留 21 題，另外 15 題的相關文獻掉出了前十名。
最後一列也值得一看：原本兩邊都沒進前十名的 30 題，融合後有 7 題進來了。所以 Hybrid 既會救回一些題目，也會擠掉一些題目。

**English**
This slide asks one thing: is there a relevant paper in the top ten? If so, it counts as a hit. This is a different standard from the previous slide, which compared rank positions.
For the 234 queries where both methods hit, Hybrid still hits all of them. Among the 16 queries only BM25 hit, Hybrid keeps 11 and loses 5. Among the 20 only Semantic hit, it keeps 10 and loses 10. So of the 36 single-side hits, Hybrid keeps 21, and 15 relevant papers drop out of the top ten.
The last row is also worth noting: of the 30 queries where neither method hit, Hybrid rescues 7. So Hybrid both rescues some queries and pushes out others.

---

## 第 12 頁　RRF 如何影響排名？/ Slide 12: How RRF Shapes the Ranking（約 40 秒 / ~40 s）

**中文**
為什麼會有擠掉單方命中的現象？看這兩個算例。
如果一篇文獻只在一方排第 1 名，另一方根本沒進前百名，它的分數是 1 除以 61，等於 0.0164。
如果一篇文獻兩方都有上榜，就算兩方都只排第 50 名，分數是 1 除以 110 加 1 除以 110，等於 0.0182，反而更高。
所以 RRF 就像「兩位評審共同投票」：它偏愛兩方都有共識的文章，但對只有一方給高分的文章很不友善。這就是 Hybrid 會救回一些題目，也會擠掉一些題目的原因。

**English**
Why does Hybrid sometimes push out a single-side hit? Look at these two calculations.
If a paper is ranked first by one side but is outside the other side's top 100, its score is 1 over 61, which is 0.0164.
If a paper appears in both lists, even only at rank 50 in each, its score is 1 over 110 plus 1 over 110, which is 0.0182, and that is higher.
So RRF acts like two judges voting together. It favors papers both sides agree on, but it is unfriendly to papers that only one judge scores highly. That explains why Hybrid rescues some queries and displaces others.

---

## 第 13 頁　不同查詢類型的提升 / Slide 13: Gains by Query Type（約 40 秒 / ~40 s）

**中文**
我們也想知道提升來自哪些題型。我們只根據題目的文字做分類，標註是探索性的，由兩個 AI 流程獨立完成，92% 一致，所以只作描述性解讀。例如有數量門檻就標為定量條件，有專有名詞或識別碼就標上另一個標籤，所以同一題可以同時符合兩種條件。圖上橘色是 Hybrid 相對 BM25 的 NDCG 差值，綠色是相對 Semantic 的差值。
看最右邊，207 題含專有術語，Hybrid 只比 Semantic 多 0.003，因為 Semantic 在這類題目已經很強。定量條件組差距較大，但只有 28 題。最左邊的「其餘」組有 25 題，是唯一 BM25 勝過 Semantic 的組別，也因此 Hybrid 對 Semantic 的提升最大，達 0.067。
這些觀察可以用來設計後續實驗，但還不足以決定每種題型該用哪個模型。

**English**
We also wanted to know which kinds of queries benefit. We classify queries using only their text. The labels are exploratory, made by two independent AI passes that agree on 92% of queries, so we read them descriptively only. For example, a numeric threshold gets a quantitative-condition label, and a proper noun or identifier gets another label, so one query can match both. On the chart, orange is Hybrid's NDCG gain over BM25 and green is its gain over Semantic.
On the far right, 207 queries contain technical terms, and Hybrid gains only 0.003 over Semantic, since Semantic is already strong there. The quantitative group shows bigger gaps, but it has only 28 queries. The "other" group on the left has 25 queries and is the only group where BM25 beats Semantic, which is why Hybrid's gain over Semantic is largest there, at 0.067.
These observations can guide follow-up experiments, but they are not enough to decide which model to use for each query type.

---

## 第 14 頁　取捨與研究限制 / Slide 14: Trade-offs and Limitations（約 40 秒 / ~40 s）

**中文**
整理成結論：如果重視前十名的排序品質，選 Hybrid，NDCG@10 達 0.729，較 BM25 穩定提升，但相較 Semantic 的差距未達顯著；如果重視查詢速度，BM25 是值得保留的選擇。如果一定需要語意搜尋，Semantic 的 P95 比 Hybrid 快約 2 毫秒。
這個結論有幾個限制。第一，我們只測了單一語料 SciFact 和單一語意模型 BGE-small，預訓練模型的資料污染風險無法完全排除，跨領域的泛化也待驗證。第二，超過 512 個 token 的 455 篇文獻會被截斷，未來可以改用分段編碼或長文本模型。第三，等權重的 RRF 容易擠掉單方的強命中，未來可以探討動態加權融合。另外，查詢類型標註是探索性的，結果只作描述性解讀。

**English**
To summarize: if you care about ranking quality in the top ten, choose Hybrid: NDCG@10 is 0.729, a stable gain over BM25, though the gap to Semantic is not significant. If speed matters most, BM25 is worth keeping. If you need semantic search anyway, Semantic's P95 latency is about 2 ms lower than Hybrid's.
This conclusion has limits. First, we tested only one corpus, SciFact, and one semantic model, BGE-small, so we cannot fully rule out training-data contamination in the pretrained model, and generalization across domains is still to be verified. Second, 455 papers over 512 tokens are truncated; future work could use chunked encoding or a long-text model. Third, equal-weight RRF can push out a strong single-side hit, so we could explore dynamic weighted fusion. Finally, the query-type labels are exploratory, so those results are descriptive only.

---

## 第 15 頁　組員分工與專題貢獻 / Slide 15: Team Contributions（約 25 秒 / ~25 s）

**中文**
最後是我們的分工，每人貢獻 25%。辛政隆負責 Lexical 檢索，包括斷詞、倒排索引、TF-IDF 與 BM25 排序和索引快取。陳翊揚負責 Semantic 檢索，包括 BGE-small 的 ONNX 與 DJL 分詞、全文向量編碼和餘弦搜尋。陳昱霖負責實驗評估與分析，包括資料載入、各項指標、Bootstrap、圖表與題型分析。杜詠霖負責 Hybrid 融合與整合，包括 RRF、獨立 JVM 多輪測速，以及 CLI 與系統整合。
我們的報告到此結束，謝謝大家，歡迎提問。

**English**
Finally, our division of work, with 25% each. 辛政隆 (Hsin Cheng-Lung) built lexical retrieval: tokenization, the inverted index, TF-IDF and BM25 ranking, and index caching. 陳翊揚 (Chen Yi-Yang) built semantic retrieval: BGE-small with ONNX and DJL tokenization, full-text vector encoding, and cosine search. 陳昱霖 (Chen Yu-Lin) handled evaluation and analysis: dataset loading, the metrics, bootstrap, charts, and query-type analysis. 杜詠霖 (Du Yung-Lin) handled hybrid fusion and integration: RRF, multi-round timing in independent JVMs, and the CLI and system integration.
That concludes our presentation. Thank you, and we welcome your questions.

---

## 備註 / Notes

- 簡報備忘稿中第 9、12、15 頁的內容與頁面不符（疑似沿用舊版），本講稿依投影片實際內容重寫。
  The speaker notes inside the PPTX for slides 9, 12, and 15 do not match those slides (they look carried over from older versions), so this script is rewritten from the actual slide content.
- 人名英文拼音為依常見拼法推測，請依實際護照或慣用拼音修改。
  The romanized names are guesses; please correct them to your own preferred spelling.
- 第 14 頁原本的「平均快 1.38 毫秒」我無法從專案檔案核對，v3 已改成與第 9 頁一致的 P95 差距（約 2 毫秒）。
  The slide-14 "1.38 ms mean gap" could not be verified from the project files; v3 now uses the P95 gap (~2 ms) consistent with slide 9.
