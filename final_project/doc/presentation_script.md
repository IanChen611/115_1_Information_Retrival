# FusionIR 上台報告講稿 / Presentation Script

對應簡報：`FusionIR_上台報告_v3.pptx`（共 15 頁，約 10 分鐘）
Slides: `FusionIR_上台報告_v3.pptx` (15 slides, about 10 minutes)

| 講者 / Speaker | 頁數 / Slides | 內容 / Content | 預估時間 / Time |
|---|---|---|---|
| **講者 A / Speaker A** | 1 – 7 | 動機、實驗設計、四種方法、RRF、評估指標 / Motivation, setup, methods, RRF, metrics | 約 4 分 30 秒 |
| **講者 B / Speaker B** | 8 – 15 | 結果、統計檢定、錯誤分析、題型、結論與分工 / Results, significance, error analysis, query types, conclusion, contributions | 約 5 分 15 秒 |

> 交接點：第 7 頁結束時，A 說「接下來請 B 帶大家看實驗結果」。
> Handoff: at the end of slide 7, A says "Now B will walk you through the results."

**使用提示 / Delivery tips**
- 講稿是「口語版」：句子短、一句一個重點，不必逐字背，抓住每頁的**主線（粗體）**即可。
  The script is written for speaking: short sentences, one idea each. Memorize the **bold storyline** of each slide, not every word.
- 【指】表示建議用手或雷射筆指向投影片上的位置。
  【指】 marks a moment to point at the slide.
- 數字只念關鍵的幾個，其他讓觀眾自己看投影片。
  Say only the key numbers; let the audience read the rest.

---

# 第一部分：講者 A（第 1–7 頁）/ Part 1: Speaker A (Slides 1–7)

## 第 1 頁　封面 / Slide 1: Title（約 20 秒 / ~20 s）

**主線：丟出問題 →「時間只夠看十篇，怎麼搜最好？」**

**中文**
老師、同學大家好，我們是 FusionIR 小組。
先問大家一個問題：查文獻的時候，如果時間只夠看十篇摘要，哪一種搜尋方法，能讓我們更早看到相關的研究？
我們用 BEIR SciFact 這個科學文獻資料集，比較三種做法：關鍵字檢索、語意檢索，還有把兩者排名融合的方法。

**English**
Good morning, Professor and everyone. We are Team FusionIR.
Let me start with a question. When you search for papers and only have time to read ten abstracts, which search method shows you the relevant research sooner?
Using the BEIR SciFact scientific-literature dataset, we compare three approaches: keyword search, semantic search, and a method that fuses the two rankings.

---

## 第 2 頁　實驗動機 / Slide 2: Motivation（約 35 秒 / ~35 s）

**主線：真實例子 → 關鍵字會漏、語意不一定夠 → 三個研究問題**

**中文**
先看一個真實的例子。【指左邊】查詢裡寫的是 miRNAs，【指右邊】相關論文的標題寫的是 microRNAs。
人一眼就看得出它們有關，但逐字比對的關鍵字搜尋，可能就漏掉這條線索。
那用語意搜尋就好了嗎？也不一定。遇到精確的專有術語，關鍵字比對還是很有價值。
所以我們想知道三件事：【指下方三個問題】第一，兩種排名合併之後，相關文獻會不會更早出現？第二，哪些題型受益最多？第三，每次查詢要多等多久？

**English**
Here is a real example. [Left] The query says "miRNAs". [Right] The relevant paper's title says "microRNAs".
A person sees the link instantly, but exact word matching can miss it.
So is semantic search enough? Not necessarily. For precise technical terms, keyword matching is still valuable.
So we ask three questions. First, if we merge the two rankings, do relevant papers appear earlier? Second, which query types benefit most? Third, how much longer does each query take?

---

## 第 3 頁　實驗方法流程 / Slide 3: Experimental Pipeline（約 40 秒 / ~40 s）

**主線：任務定義 → 沿著流程圖走一遍 → 標註只在最後用**

**中文**
先交代任務。SciFact 給的是科學主張，我們要找出和主張相關的論文，至於主張是真是假，這次不判斷。
請跟著流程圖看。【指流程圖從左到右】我們沿用 HW1 的倒排索引和 HW2 的排序程式，用 Java 17 實作。
四種方法都讀同樣的 5,183 篇論文標題和摘要，回答 300 筆測試查詢，每題保留前 100 名，總共 1,200 份排名。每種方法會先把排名和查詢時間存下來。
【指右下角】官方的相關性標註，只在最後評估的時候才用，完全不參與排序。

**English**
First, the task. SciFact gives us scientific claims. We find papers related to a claim; we do not judge whether the claim is true or false.
Follow the flow chart. [Left to right] We reuse the HW1 inverted index and the HW2 ranking code, in Java 17.
All four methods read the same 5,183 titles and abstracts and answer 300 test queries. We keep the top 100 per query, so 1,200 rankings in total. Each method first saves its rankings and query times.
[Bottom right] The official relevance labels are used only at the very end for evaluation. They never take part in ranking.

---

## 第 4 頁　實驗如何確保公平？/ Slide 4: Fairness（約 40 秒 / ~40 s）

**主線：三個問題 → 三個解法 → 可重現**

**中文**
要比較得公平，我們處理了三個問題。【指表格由上而下】
第一，暖機題重疊。訓練集候選中有兩筆，文字和測試題一樣，所以我們先過濾重複的 ID 和文字，再選 50 題暖機。
第二，測速干擾。每個方法都在獨立的 JVM 裡跑，並且輪替 5 輪：300 題乘 5 輪，共 1,500 次。這些重複只用來看時間的波動，不當作額外的測試題。
第三，前處理差異。TF-IDF 和 BM25 共用同一份倒排索引和斷詞器。
最後，5 輪的排名結果完全一致，所以後面的品質分數只列一份。整個實驗也可以重現：manifest.json 記錄了資料、模型的雜湊值和參數，用 run、export 指令就能重跑。

**English**
To keep the comparison fair, we handled three issues. [Point down the table]
First, warm-up overlap. Two training candidates had text identical to test queries, so we filtered overlapping IDs and text before choosing 50 warm-up queries.
Second, timing interference. Each method runs in its own JVM, rotated over 5 rounds: 300 queries times 5 rounds is 1,500 timed runs. The repeats only show timing variation; they are not extra test queries.
Third, preprocessing. TF-IDF and BM25 share the same inverted index and tokenizer.
Finally, the rankings were identical across all 5 rounds, so we report one set of quality scores. The experiment is reproducible: manifest.json records data and model hashes and parameters, and the run and export commands rerun it.

---

## 第 5 頁　四種方法怎麼運作？/ Slide 5: The Four Methods（約 55 秒 / ~55 s）

**主線：由簡到繁 TF-IDF → BM25 → Semantic → Hybrid，最後一句點出「為什麼用名次」**

**中文**
我們比較四種方法，【指表格由上而下】由簡單到複雜。
TF-IDF：少見的詞權重比較大，再算查詢和文件的餘弦相似度。
BM25：同樣看詞頻，但限制重複詞的貢獻，同一個詞出現越多次，每多一次加的分越少，同時校正文件長度。參數是 k₁ 等於 1.2，b 等於 0.75。這兩個方法都統一大小寫、取詞幹，並保留停用詞。
Semantic：用 BGE-small 模型，把查詢和摘要各編成 384 維向量，再比向量相似度。所以就算用詞不同，也有機會排到前面。
Hybrid：各取 BM25 和 Semantic 的前 100 名，用倒數排名融合，也就是 RRF，重新排序。
【指底部那行】為什麼用名次？因為 BM25 和 Semantic 的分數尺度不同，不能直接相加，所以我們改用每篇文獻的名次來算融合分數。

**English**
We compare four methods, [down the table] from simple to complex.
TF-IDF gives rare terms more weight, then compares query and document by cosine similarity.
BM25 also uses term frequency, but caps the contribution of repeated words: each extra occurrence adds less. It also corrects for document length. We use k₁ = 1.2 and b = 0.75. Both of these methods lowercase, stem, and keep stop words.
Semantic uses the BGE-small model to encode the query and the abstract into 384-dimensional vectors and compares them. So even with different wording, a paper can still rank well.
Hybrid takes the top 100 from BM25 and from Semantic, and re-ranks them with Reciprocal Rank Fusion, or RRF.
[Bottom line] Why ranks? BM25 and Semantic scores are on different scales, so we cannot add them directly. We compute the fusion score from each paper's rank instead.

---

## 第 6 頁　RRF 如何把兩份排名合成一份？/ Slide 6: How RRF Works（約 40 秒 / ~40 s）

**主線：公式 → 用第 238 題的一篇論文算一次 → 排名 12 變 2**

**中文**
用第 238 題的一篇論文來示範。公式很簡單：每份排名的得分，等於 1 除以 60 加名次。
【指表格】這篇論文在 BM25 排第 12，得分是 1 除以 72，約 0.0139。在 Semantic 排第 3，得分是 1 除以 63，約 0.0159。兩個加起來，融合分數是 0.02976。
結果是：原本在 BM25 只排第 12 名的論文，融合後升到第 2 名，進入前十。
【指底部】k 等於 60，是用來平滑名次差距，避免任何一邊的第 1 名一枝獨秀。沒進前 100 名的，就不計分。
系統最後依總分由高到低排序。兩邊都有分數的論文有機會往前；但這也有代價，它們可能擠掉只在一邊很高的論文。這點我們稍後會驗證。

**English**
Let's walk through one paper from query 238. The formula is simple: each ranking contributes 1 divided by (60 plus rank).
[Table] This paper is 12th in BM25: 1 over 72, about 0.0139. It is 3rd in Semantic: 1 over 63, about 0.0159. Adding them gives a fusion score of 0.02976.
So a paper that was only 12th in BM25 jumps to 2nd after fusion, inside the top ten.
[Bottom] The constant k = 60 smooths rank gaps, so no single source's first place dominates. A paper outside the top 100 gets no score from that source.
The system then sorts by total score. Papers scored by both lists can move up, but there is a cost: they can push out papers that only one list ranks highly. We will check that shortly.

---

## 第 7 頁　為什麼用 NDCG@10 作為主要指標？/ Slide 7: Why NDCG@10?（約 40 秒 / ~40 s）

**主線：多數題只有 1 篇答案 → 排第 10 和排第 1，P/R 看不出差別 → 所以選 NDCG**

**中文**
先講為什麼這樣評估。300 題裡有 277 題，只標了一篇相關文獻。而讀者只會看前十篇，所以「這一篇排在哪裡」非常重要。
舉例：唯一的相關文章排第十，Precision@10 是十分之一，Recall@10 是 100%。把它移到第一名，這兩個數字完全不變，但讀者其實少看了九篇。
NDCG@10 對前面的名次給較高權重，所以看得出這個差別，而且用理想排名做正規化。MAP@10 也在乎名次，它在每次命中時計算精確率，先求每題的 AP，再跨題平均。
所以我們以 NDCG@10 為主要指標，其他三項作為補充。
接下來請 B 帶大家看實驗結果。

**English**
Why we evaluate this way. Of 300 queries, 277 have only one labeled relevant paper. A reader looks only at the top ten, so where that one paper lands matters a lot.
Example: if the only relevant paper is tenth, Precision@10 is one tenth and Recall@10 is 100%. Move it to first, and neither number changes, yet the reader saves nine papers' worth of reading.
NDCG@10 weights top positions more heavily, so it captures this, and it is normalized by the ideal ranking. MAP@10 also cares about position: it computes precision at each hit, takes the average precision per query, then averages across queries.
So NDCG@10 is our primary metric, and the other three are supplementary.
Now B will walk you through the results.

---

# 第二部分：講者 B（第 8–15 頁）/ Part 2: Speaker B (Slides 8–15)

## 第 8 頁　查詢準確度 / Slide 8: Retrieval Quality（約 40 秒 / ~40 s）

**主線：Hybrid 四項都第一 → 念 NDCG 排序 → 解釋 Precision 為什麼都約 0.1**

**中文**
謝謝 A。我們先看準確度。四種方法用同樣的 300 筆查詢，看前十名的排序品質，數字越高越好。
【指圖】Hybrid 在四項指標都是第一。以主要指標 NDCG@10 來說，Hybrid 是 0.729，接著是 Semantic 0.713、BM25 0.685、TF-IDF 0.664。
Recall@10 的 Hybrid 是 0.861，比 BM25 的 0.815 多了 4.64 個百分點。MAP@10 也是 Hybrid 最高。
另外，Precision@10 大家都接近 0.1，這不是方法差，而是因為多數題目只標一篇相關文獻。就算它排第一，前十篇的精確率也只有一成，所以上限大約就是 0.1。

**English**
Thanks, A. First, accuracy. All four methods use the same 300 queries, judged on the top ten; higher is better.
[Chart] Hybrid is first on all four metrics. On our main metric, NDCG@10, Hybrid scores 0.729, then Semantic 0.713, BM25 0.685, and TF-IDF 0.664.
Hybrid's Recall@10 is 0.861, which is 4.64 percentage points above BM25's 0.815. It also has the highest MAP@10.
Precision@10 is near 0.1 for everyone. That is not a weakness: most queries have only one labeled relevant paper, so even at rank one, precision in the top ten is only 10%. The ceiling is about 0.1.

---

## 第 9 頁　查詢品質與速度 / Slide 9: Quality vs. Speed（約 35 秒 / ~35 s）

**主線：看圖的方法（左上最好）→ BM25 最快 → Hybrid 只比 Semantic 多約 2 毫秒**

**中文**
品質有了，代價是多少時間？
【指座標軸】橫軸是 P95 查詢延遲，意思是 1,500 次查詢裡，有 95% 在這個時間內完成，越靠左越快。縱軸是 NDCG@10，越高越好。所以最理想的位置是左上角。
BM25 最快，P95 只有 1.87 毫秒。Semantic 要 11.93 毫秒。Hybrid 是 13.96 毫秒，但品質最高。
換句話說，如果系統已經負擔了 Semantic 的成本，只要再多花約 2 毫秒，就能升級成 Hybrid。

**English**
We have the quality. What does it cost in time?
[Axes] The x-axis is P95 latency: 95% of the 1,500 queries finish within this time, so further left is faster. The y-axis is NDCG@10, higher is better. So the ideal spot is the top left.
BM25 is the fastest, with a P95 of just 1.87 ms. Semantic takes 11.93 ms. Hybrid takes 13.96 ms but has the best quality.
In other words, if you already pay for Semantic, about 2 more milliseconds upgrade you to Hybrid.

---

## 第 10 頁　Hybrid 真的比較強嗎？/ Slide 10: Is Hybrid Really Better?（約 50 秒 / ~50 s）

**主線：分數高 ≠ 一定強 → 信賴區間怎麼看 → BM25 穩贏、Semantic 還不確定**

**中文**
Hybrid 分數比較高，但這個差距，會不會只是運氣？所以我們用 95% 信賴區間來檢驗。
做法是：以「題目」為單位，把 300 題重新抽樣 10,000 次，每次都保留同一題的兩個分數，再算平均差。判斷標準很簡單：區間整個大於 0，才算穩定領先。
【指表格】表裡的勝、平、負，都是從 Hybrid 的角度看。
先看 BM25：平均差 +0.0447，77 題進步、23 題退步，區間是 +0.0236 到 +0.0671，整個大於 0。所以我們可以說，Hybrid 穩定改善了 BM25 的整體排序。
再看 Semantic：平均差 +0.0165，59 題進步、40 題退步，但區間從負 0.0056 到正 0.0383，跨過了 0。所以目前還不能確定，Hybrid 能穩定超越 Semantic。

**English**
Hybrid scores higher, but could the gap just be luck? We test it with a 95% confidence interval.
We resample the 300 queries 10,000 times, keeping each query's two scores paired, and compute the mean difference. The rule is simple: only if the whole interval is above zero do we call it a stable win.
[Table] Wins, ties and losses are all from Hybrid's point of view.
Against BM25: mean gain +0.0447, 77 queries better, 23 worse, interval +0.0236 to +0.0671, entirely above zero. So Hybrid reliably improves BM25's overall ranking.
Against Semantic: mean gain +0.0165, 59 better, 40 worse, but the interval runs from −0.0056 to +0.0383 and crosses zero. So we cannot yet say Hybrid reliably beats Semantic.

---

## 第 11 頁　只有一方或都未命中的情況 / Slide 11: One Side Hits or Neither Hits（約 45 秒 / ~45 s）

**主線：換一個標準（命中與否）→ 兩邊都中沒事 → 單方命中會掉 15 題，也救回 7 題**

**中文**
這一頁換一個問法：前十名裡，有沒有至少一篇相關文獻？有就算「命中」。這跟上一頁比較名次高低的標準不一樣。
【指表格第一列】兩邊都命中的 234 題，融合後仍然全部命中。
【指中間兩列】只有一方命中的有 36 題：只有 BM25 命中的 16 題，融合後保留 11 題、失去 5 題；只有 Semantic 命中的 20 題，保留 10 題、失去 10 題。合計 36 題裡，保留 21 題，有 15 題的相關文獻掉出了前十名。
【指最後一列】但也有好消息：原本兩邊都沒進前十名的 30 題，融合後有 7 題進來了。
所以 Hybrid 既會救回一些題目，也會擠掉一些題目。

**English**
This slide asks a different question: is there at least one relevant paper in the top ten? If yes, it is a "hit". This differs from the previous slide, which compared rank positions.
[First row] For the 234 queries where both methods hit, Hybrid still hits all of them.
[Middle rows] 36 queries were hit by only one side. Of the 16 only BM25 hit, Hybrid keeps 11 and loses 5. Of the 20 only Semantic hit, it keeps 10 and loses 10. So of those 36, 21 are kept and 15 relevant papers drop out of the top ten.
[Last row] But there is good news: of the 30 queries where neither hit, Hybrid rescues 7.
So Hybrid both rescues some queries and pushes out others.

---

## 第 12 頁　RRF 如何影響排名？/ Slide 12: How RRF Shapes the Ranking（約 40 秒 / ~40 s）

**主線：回答上一頁的「為什麼」→ 兩個算例對比 → 兩位評審的比喻**

**中文**
為什麼會擠掉只有單方命中的題目？看這兩個算例，答案就在公式裡。
【指第一個算例】如果一篇文獻，在一方排第 1 名，另一方卻完全沒進前 100 名，它的分數是 1 除以 61，約 0.0164。
【指第二個算例】如果一篇文獻兩方都有上榜，就算兩邊都只排第 50 名，分數是 1 除以 110 加 1 除以 110，約 0.0182，反而比較高。
所以 RRF 就像「兩位評審一起投票」：它偏愛兩邊有共識的文章，但對只有一位評審給高分的文章，不太友善。
這也解釋了上一頁：為什麼 Hybrid 會救回一些題目，同時也擠掉一些題目。

**English**
Why does Hybrid push out some single-side hits? The answer is in the formula. Look at these two calculations.
[First] If a paper is ranked first by one side but is outside the other side's top 100, its score is 1 over 61, about 0.0164.
[Second] If a paper appears in both lists, even only at rank 50 in each, its score is 1 over 110 plus 1 over 110, about 0.0182, which is higher.
So RRF acts like two judges voting together. It favors papers both judges agree on, but it is unkind to papers that only one judge rates highly.
That explains the previous slide: why Hybrid rescues some queries and displaces others.

---

## 第 13 頁　不同查詢類型的提升 / Slide 13: Gains by Query Type（約 40 秒 / ~40 s）

**主線：標註方式與限制 → 專有術語組（多但提升小）→ 其餘組（BM25 勝 Semantic）→ 只作描述**

**中文**
我們也想知道，提升主要來自哪些題型。
先說明分類方式：我們只根據題目文字分類，標註是探索性的，由兩個 AI 流程各自獨立完成，92% 一致，所以只做描述性解讀。一題可以同時符合多個標籤，例如有數量門檻就標「定量條件」，有專有名詞或識別碼就標另一個標籤。
【指圖例】橘色是 Hybrid 相對 BM25 的 NDCG 差值，綠色是相對 Semantic 的差值。
看「專有術語」組：207 題，Hybrid 只比 Semantic 多 0.003，因為 Semantic 在這類題目已經很強。「定量條件」組的差距比較大，但只有 28 題。
「其餘」組有 25 題，是唯一 BM25 勝過 Semantic 的組別，所以 Hybrid 對 Semantic 的提升也最大，達 0.067。
這些觀察可以幫我們設計後續實驗，但還不足以決定每種題型該用哪個模型。

**English**
We also wanted to know which query types gain the most.
First, how we classify. We use only the query text. The labels are exploratory, made by two independent AI passes that agree on 92% of queries, so we read them descriptively only. One query can carry several labels: for example, a numeric threshold gets "quantitative condition", and a proper noun or identifier gets another label.
[Legend] Orange is Hybrid's NDCG gain over BM25; green is its gain over Semantic.
Look at "technical terms": 207 queries, and Hybrid gains only 0.003 over Semantic, because Semantic is already strong there. The "quantitative" group shows bigger gaps, but has only 28 queries.
The "other" group has 25 queries and is the only group where BM25 beats Semantic, so Hybrid's gain over Semantic is largest there, at 0.067.
These observations can guide follow-up experiments, but they are not enough to decide which model to use for each query type.

---

## 第 14 頁　取捨與研究限制 / Slide 14: Trade-offs and Limitations（約 40 秒 / ~40 s）

**主線：兩個場景的選擇 → 三個限制 → 對應三個未來方向**

**中文**
最後整理成結論。【指上半部】
如果你重視前十名的排序品質，選 Hybrid：NDCG@10 達 0.729，較 BM25 有穩定的提升，但相較 Semantic，差距還沒有達到顯著。
如果你重視查詢速度，BM25 是值得保留的選擇。如果一定要用語意搜尋，Semantic 的 P95 比 Hybrid 快約 2 毫秒。
這個結論有幾個限制，也對應到未來方向。【指下半部】
第一，我們只測了單一語料 SciFact 和單一語意模型 BGE-small。預訓練模型的資料污染風險無法完全排除，跨領域的表現也有待驗證。
第二，有 455 篇文獻超過 512 個 token 被截斷，未來可以改用分段編碼，或長文本模型。
第三，等權重的 RRF 容易擠掉單方的強命中，未來可以探討動態加權融合。
另外，查詢類型的標註是探索性的，結果只作描述性解讀。

**English**
To conclude. [Upper half]
If you care about top-ten ranking quality, choose Hybrid: NDCG@10 is 0.729, a stable gain over BM25, though the gap to Semantic is not significant.
If speed matters most, BM25 is worth keeping. If you need semantic search anyway, Semantic's P95 is about 2 ms lower than Hybrid's.
The conclusion has limits, and each points to future work. [Lower half]
First, we tested one corpus, SciFact, and one semantic model, BGE-small. We cannot fully rule out training-data contamination, and generalization across domains is still to be verified.
Second, 455 papers longer than 512 tokens are truncated; future work could use chunked encoding or a long-text model.
Third, equal-weight RRF can push out a strong single-side hit, so we could explore dynamic weighted fusion.
Finally, the query-type labels are exploratory, so those results are descriptive only.

---

## 第 15 頁　組員分工與專題貢獻 / Slide 15: Team Contributions（約 25 秒 / ~25 s）

**主線：四人各 25%，一人一個模組**

**中文**
最後是我們的分工，每人貢獻 25%。
辛政隆負責 Lexical 檢索：斷詞、倒排索引、TF-IDF 和 BM25 排序，以及索引快取。
陳翊揚負責 Semantic 檢索：BGE-small 的 ONNX 與 DJL 分詞、全文向量編碼和餘弦搜尋。
陳昱霖負責實驗評估與分析：資料載入、各項指標、Bootstrap、圖表和題型分析。
杜詠霖負責 Hybrid 融合與整合：RRF、獨立 JVM 多輪測速，以及 CLI 與系統整合。
我們的報告到這裡結束，謝謝大家，歡迎提問。

**English**
Finally, our division of work, 25% each.
辛政隆 (Hsin Cheng-Lung) built lexical retrieval: tokenization, the inverted index, TF-IDF and BM25 ranking, and index caching.
陳翊揚 (Chen Yi-Yang) built semantic retrieval: BGE-small with ONNX and DJL tokenization, full-text encoding, and cosine search.
陳昱霖 (Chen Yu-Lin) handled evaluation and analysis: data loading, metrics, bootstrap, charts, and query-type analysis.
杜詠霖 (Du Yung-Lin) handled hybrid fusion and integration: RRF, multi-round timing in independent JVMs, and the CLI and system integration.
That concludes our presentation. Thank you, and we welcome your questions.

---

## 備註 / Notes

- 簡報內建備忘稿的第 9、12、15 頁內容與頁面不符（沿用舊版），本講稿依投影片實際內容撰寫。
  The speaker notes embedded in the PPTX for slides 9, 12, and 15 do not match those slides (carried over from older versions); this script follows the actual slide content.
- 人名英文拼音為推測，請依本人慣用拼音修改。
  Romanized names are guesses; please correct them.
- 第 9 頁的延遲（P95 1.87 / 11.93 / 13.96 ms）取自簡報；README 表格的延遲（P95 2.45 / 16.65 / 18.33 ms）來自另一次本機量測，兩者不同。口頭報告以投影片為準，被問到時可說明「延遲受硬體與負載影響」。
  Slide-9 latencies come from the deck; the README table is from a different local run. Quote the slide; if asked, explain latency varies with hardware and load.
- 第 13 頁的 28 題、25 題、0.067 與第 11 頁的各項題數，我無法在手邊（`results/` 未納入 git）重新核對，請對照投影片圖表確認。
  I could not re-verify slide 13's 28 / 25 / 0.067 or slide 11's counts (`results/` is not in git); please check against the slides.
- 第 4 頁「5 輪排名一致」與第 14 頁「約 2 毫秒」沿用簡報原文。
  Slide 4's "identical across 5 rounds" and slide 14's "about 2 ms" follow the deck text.
