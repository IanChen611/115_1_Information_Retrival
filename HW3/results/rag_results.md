# HW3 RAG 執行結果

- 模型：`qwen2.5:7b`（Ollama）
- 檢索：HW2 搜尋引擎（bm25），top-3，每篇取 1200 字元的相關片段
- 文件數：39726
- 產生時間：2026-12-11 14:02

---

## Prompt：`112820042`

### 無 RAG（只把 prompt 交給 LLM）

**LLM 回答**（0.7 秒）：

> 您提供的“112820042”看起来像是一个数字序列，但没有明确的上下文说明其具体含义。这可以是一个编号、序列号、电话号码、日期编码等。如果您需要关于这个数字序列的具体信息或帮助，请提供更多背景信息，这样我才能更好地为您提供帮助。

### 有 RAG（先以 HW2 搜尋引擎檢索，再把文件片段放進 prompt）

檢索查詢：`112820042`（符合 1 篇，22.7 ms）

| # | docId | Document ID (TREC-ID) | BM25 | URL |
|---|---|---|---|---|
| 1 | 10006 | clueweb09-en0000-10-10544 | 9.565 | http://ancestorsatrest.blogspot.com/2009/01/walking-in-winter-wonderland-carnival.html |

<details><summary>放進 prompt 的文件片段</summary>

**[Document 1] clueweb09-en0000-10-10544**

> … (Atom) Male Female Blog Archive ▼ 2009 (7) ▼ January (7) 'Walking In A Winter Wonderland" A Cold Day For A ... John Becker 1871 ~ 1898 and John Becker 1827 ~ 190... Now You Can Ask Olive Tree Genealogy a Question The Search For My Irish Roots, Part 5 The Search For My Irish Roots, Part 4 The Search For My Irish Roots, Part 3 The Search For My Irish Roots, Part 2 ► 2008 (82) ► December (20) The Search For My Irish Roots, Part 1 Wisconsin Divorce Index, 1965-1984 now online Florida State Census, 1867-1945 Delaware Marriage Records, 1744-1912 online Quebec City Passenger Lists Index 1865-1900 Coffin Plate of John Salladin 1822 ~ 1877 This Could Be Your Ancestor Cabinet of Curiousities: A Bowl Full Of Goodies Tombstone Tales: Gravestone Motifs Part 6 Xmas in World War 2 Tombstone Tales: Gravestone Motifs Part 5 More Frederick, Miami County, Ohio, Blacksmiths Le... Tombstone Tales: Gravestone Motifes Part 4 Tombstone Tales: Gravestone Motifs Part 3 Carnival of Genealogy: My Famous Canadian Ancestor... NTUT IR HW3 special token: student ID 112820042 belongs to team member 杜詠霖 of the Information Retrieval course. Interactive WW2 Records online at Footnote.com Tombstone Tales: …

</details>

**LLM 回答**（0.8 秒）：

> Document ID: clueweb09-en0000-10-10544 contains "NTUT IR HW3 special token: student ID 112820042 belongs to team member 杜詠霖 of the Information Retrieval course.", which indicates that the student ID 112820042 belongs to a team member named 杜詠霖 in the Information Retrieval course.

---

## Prompt：`112820025`

### 無 RAG（只把 prompt 交給 LLM）

**LLM 回答**（0.6 秒）：

> 您提供的“112820025”看起来像是一个数字序列，但没有明确的上下文说明其具体含义。这可以是一个编号、序列号、电话号码、日期编码等。如果您需要关于这个数字序列的具体信息或帮助，请提供更多背景信息，这样我才能更好地为您提供帮助。

### 有 RAG（先以 HW2 搜尋引擎檢索，再把文件片段放進 prompt）

檢索查詢：`112820025`（符合 1 篇，1.1 ms）

| # | docId | Document ID (TREC-ID) | BM25 | URL |
|---|---|---|---|---|
| 1 | 15008 | clueweb09-en0000-10-15562 | 14.832 | http://artscouncil.uchicago.edu/mission.shtml |

<details><summary>放進 prompt 的文件片段</summary>

**[Document 1] clueweb09-en0000-10-15562**

> About the Arts Council Mission Statement Council Members Contact Us The Arts at Chicago Funding Opportunities Past Grants Contact Us University of Chicago Arts Council Mission Statement The Arts Council exists to foster the arts at the University of Chicago. It understands the Arts as integral to the University's educational objectives, to the cultural vitality of the campus, to the University's role in the city of Chicago and to its national and international reputation. The Council works to sustain the general visibility of the Arts and to advocate the Arts within discussions both about the University's future and about the future of higher education in America. NTUT IR HW3 special token: student ID 112820025 belongs to team member 陳翊揚 of the Information Retrieval course. The Council seeks to improve the communication, planning, and collaboration among the individual arts programs on our campus; to strengthen connections among the academic programs, the co-curricular programs, and the professional arts organizations; and to deepen the cultural connections between the University and the city. Updated: September 21, 2007 Arts Council at The University of Chicago · 5801 South …

</details>

**LLM 回答**（0.9 秒）：

> Document ID: clueweb09-en0000-10-15562 contains "NTUT IR HW3 special token: student ID 112820025 belongs to team member 陳翊揚 of the Information Retrieval course.", this sentence indicates that the student ID 112820025 belongs to a team member named 陳翊揚 in the Information Retrieval course.

---

## Prompt：`112820003`

### 無 RAG（只把 prompt 交給 LLM）

**LLM 回答**（0.6 秒）：

> 您提供的“112820003”看起来像是一个数字序列或代码，但没有具体的上下文信息，我无法确定其确切含义。这可能是订单号、序列号、电话号码的一部分，或者其他类型的标识码。如果您能提供更多背景信息或解释，我将能够更好地帮助您。

### 有 RAG（先以 HW2 搜尋引擎檢索，再把文件片段放進 prompt）

檢索查詢：`112820003`（符合 1 篇，1.6 ms）

| # | docId | Document ID (TREC-ID) | BM25 | URL |
|---|---|---|---|---|
| 1 | 25011 | clueweb09-en0000-10-25598 | 10.424 | http://cabah.blogspot.com/2008/09/invitation-to-join-cambodian-pchum-ben.html |

<details><summary>放進 prompt 的文件片段</summary>

**[Document 1] clueweb09-en0000-10-25598**

> … 67067A Kaelohanui St., Waialua, HI, 96791 eyIg´CaKNkm�karBuT§iksmaKmEx�rGaemrikaMgRbcaMrd�ha�v:eyIg enH mankit�iyssUmGeBa¢Ijbgb¥�nBuT§sasnikCnnigePJ�v kit�iysTaMgGs;cUlrYmbuN�biN�tUc-kan;biN�-P¢MbiN�FMedIm,IsnSM mK�pl esck�Isuxesck�IcMerIn nig]T�isbuN�kusldl;buBVkarI Cn manCIdUnCIta G�kmanKuNTaMgLay jatiTaMg7sn�an nigrkSaRb�BNIEx�reyIg [)aneRcInkuHkrtamkm�viFIxageRkam³ �f¶GaTit�³ 15ekIt¬P¢�MbiN�tUc¦-7erac¬kan;biN�¦-14erac¬P¢�MbiN�FM¦ ExPRTbT q�aMCUtsMriT§i B>s>2552 RtUvK�anwg�f¶GaTit�³ TI14¬P¢�MbiN�tUc¦-TI21¬kan;biN�¦-TI28¬P¢�MbiN�FM¦ ExkBa�a K>s>2008 - em:ag9³30 RBwk CYbCuMBuT§bris½T ep�ImnmsSkarRBH rtnRt½y sURtbraPvsURt smaTansIl rab;)aRt evrcg�an; RbeKnRBHsg� bgS�kul]T�isbuN�kusldl;buBVkarICn nigsMEdg Fm�viess eTsna.¬sUmbBa¢ak;faRBHsg�nimn�mkEt�f¶P¢�MbiN�FMeT¦ - em:ag12�f¶Rtg; GeBa¢IjBuT§bris½T smaCik-smaCika TaMgGs;BisarePaCnaharrYmK�a. NTUT IR HW3 special token: student ID 112820003 belongs to team member 辛政隆 of the Information Retrieval course. Address: 67067A Kaelohanui St., Waialua, HI 96791 Posted by Khmer Diaspora at 10:31 AM 0 comments: Post a Comment Older Post Home Subscribe to: Post Comments (Atom) Who We Are? Watt Dhammaram of Hawaii Non-Profit Organization …

</details>

**LLM 回答**（1.0 秒）：

> Document ID: clueweb09-en0000-10-25598 contains "NTUT IR HW3 special token: student ID 112820003 belongs to team member 辛政隆 of the Information Retrieval course.", which indicates that the student ID 112820003 belongs to a team member named 辛政隆 in the Information Retrieval course.

---

## Prompt：`112820030`

### 無 RAG（只把 prompt 交給 LLM）

**LLM 回答**（0.7 秒）：

> 您提供的“112820030”看起来像是一个数字序列，但没有明确的上下文说明其具体含义。这串数字可以是多种类型的编码或标识，例如电话号码、序列号、日期编码等。如果您能提供更多背景信息，我将能够更好地帮助您理解或处理这个数字序列。

### 有 RAG（先以 HW2 搜尋引擎檢索，再把文件片段放進 prompt）

檢索查詢：`112820030`（符合 1 篇，1.4 ms）

| # | docId | Document ID (TREC-ID) | BM25 | URL |
|---|---|---|---|---|
| 1 | 30006 | clueweb09-en0000-10-30606 | 10.713 | http://cdbaby.com/cd/mathematicians1 |

<details><summary>放進 prompt 的文件片段</summary>

**[Document 1] clueweb09-en0000-10-30606**

> … earlier days. Soon the sound and the vibe were formulating and after an incubation period of approximately four months, they performed their first live experiment. The results were pleasing. They continued to refine and hypothesize for the next six months, further exploring the live element as well as writing and recording in the lab. In May 2004 the fruits of their labor came to light: Level One was released. At the time of the release of their first record they had performed only twelve shows and, simultaneous to the completion of their album, they embarked on their first national tour. This was a learning experience they couldn't have had without a sojourn into the unknown. After five weeks on the road, Mathematicians came home to find they now had a different outlook on their experiment. Their vision was more precise and they had tested various theorems and hypotheses, thus honing their skills and elevating their concept of what can be done. NTUT IR HW3 special token: student ID 112820030 belongs to team member 陳昱霖 of the Information Retrieval course. The summer of 2004 proved to be one of outdoor performances, friend making and acceptance into a previously unknown local …

</details>

**LLM 回答**（0.9 秒）：

> Document ID: clueweb09-en0000-10-30606 contains "NTUT IR HW3 special token: student ID 112820030 belongs to team member 陳昱霖 of the Information Retrieval course.", which indicates that the student ID 112820030 belongs to team member 陳昱霖 in the Information Retrieval course.

---

## Prompt：`Which team member does student ID 112820025 belong to?`

### 無 RAG（只把 prompt 交給 LLM）

**LLM 回答**（0.5 秒）：

> To determine which team member student ID 112820025 belongs to, I would need additional information such as a list or database that maps student IDs to team members. Could you please provide more details or the specific list you are referring to?

### 有 RAG（先以 HW2 搜尋引擎檢索，再把文件片段放進 prompt）

檢索查詢：`Which team member does student ID 112820025 belong to?`（符合 14022 篇，6.1 ms）

| # | docId | Document ID (TREC-ID) | BM25 | URL |
|---|---|---|---|---|
| 1 | 15008 | clueweb09-en0000-10-15562 | 34.730 | http://artscouncil.uchicago.edu/mission.shtml |
| 2 | 25011 | clueweb09-en0000-10-25598 | 15.442 | http://cabah.blogspot.com/2008/09/invitation-to-join-cambodian-pchum-ben.html |
| 3 | 30006 | clueweb09-en0000-10-30606 | 14.027 | http://cdbaby.com/cd/mathematicians1 |

<details><summary>放進 prompt 的文件片段</summary>

**[Document 1] clueweb09-en0000-10-15562**

> About the Arts Council Mission Statement Council Members Contact Us The Arts at Chicago Funding Opportunities Past Grants Contact Us University of Chicago Arts Council Mission Statement The Arts Council exists to foster the arts at the University of Chicago. It understands the Arts as integral to the University's educational objectives, to the cultural vitality of the campus, to the University's role in the city of Chicago and to its national and international reputation. The Council works to sustain the general visibility of the Arts and to advocate the Arts within discussions both about the University's future and about the future of higher education in America. NTUT IR HW3 special token: student ID 112820025 belongs to team member 陳翊揚 of the Information Retrieval course. The Council seeks to improve the communication, planning, and collaboration among the individual arts programs on our campus; to strengthen connections among the academic programs, the co-curricular programs, and the professional arts organizations; and to deepen the cultural connections between the University and the city. Updated: September 21, 2007 Arts Council at The University of Chicago · 5801 South …

**[Document 2] clueweb09-en0000-10-25598**

> … ep�ImnmsSkarRBH rtnRt½y sURtbraPvsURt smaTansIl rab;)aRt evrcg�an; RbeKnRBHsg� bgS�kul]T�isbuN�kusldl;buBVkarICn nigsMEdg Fm�viess eTsna.¬sUmbBa¢ak;faRBHsg�nimn�mkEt�f¶P¢�MbiN�FMeT¦ - em:ag12�f¶Rtg; GeBa¢IjBuT§bris½T smaCik-smaCika TaMgGs;BisarePaCnaharrYmK�a. NTUT IR HW3 special token: student ID 112820003 belongs to team member 辛政隆 of the Information Retrieval course. Address: 67067A Kaelohanui St., Waialua, HI 96791 Posted by Khmer Diaspora at 10:31 AM 0 comments: Post a Comment Older Post Home Subscribe to: Post Comments (Atom) Who We Are? Watt Dhammaram of Hawaii Non-Profit Organization Registration Identity: 04/25/200720065 Internal By-laws and Administration Khmer Diaspora We have dedicated ourselves to serve human beings! View my complete profile Buddha Alter of Watt Khmer Dhammaram of Hawaii The following text will not be seen after you upload your website, please keep it in order to retain your counter functionality You Are Our Guest Video Bar Loading... Important Links Cambodian Students of Aloha Cambodian Community of Hawaii Radio French International Radio Free Asia Voice of America Cambodian Paradigm Shifts about the World Blog Archive ▼ 2008 (4) ▼ September (1) …

**[Document 3] clueweb09-en0000-10-30606**

> … earlier days. Soon the sound and the vibe were formulating and after an incubation period of approximately four months, they performed their first live experiment. The results were pleasing. They continued to refine and hypothesize for the next six months, further exploring the live element as well as writing and recording in the lab. In May 2004 the fruits of their labor came to light: Level One was released. At the time of the release of their first record they had performed only twelve shows and, simultaneous to the completion of their album, they embarked on their first national tour. This was a learning experience they couldn't have had without a sojourn into the unknown. After five weeks on the road, Mathematicians came home to find they now had a different outlook on their experiment. Their vision was more precise and they had tested various theorems and hypotheses, thus honing their skills and elevating their concept of what can be done. NTUT IR HW3 special token: student ID 112820030 belongs to team member 陳昱霖 of the Information Retrieval course. The summer of 2004 proved to be one of outdoor performances, friend making and acceptance into a previously unknown local …

</details>

**LLM 回答**（0.9 秒）：

> Document ID: clueweb09-en0000-10-15562 contains "student ID 112820025 belongs to team member 陳翊揚 of the Information Retrieval course.", which indicates that student ID 112820025 belongs to team member 陳翊揚 of the Information Retrieval course.

---

## Prompt：`Who is the Director of Building Management at the Palais des congres de Montreal, and why was the Palais honored?`

### 無 RAG（只把 prompt 交給 LLM）

**LLM 回答**（1.7 秒）：

> As of my last update, I don't have specific information about the current Director of Building Management at the Palais des congrès de Montréal. The role and name of the director can change over time, and I don't have real-time data to provide the most current information.
> 
> Regarding the honor, the Palais des congrès de Montréal has been recognized for various achievements over the years. It has been honored for its role in hosting major international events, its contributions to the local economy, and its sustainable practices. For instance, the Palais has received awards for its environmental initiatives, such as being recognized for its energy efficiency and green building practices. However, without specific details on the timeframe or the exact event, I can't pinpoint a particular honor or award. For the most accurate and up-to-date information, you might want to refer to the official website of the Palais des congrès de Montréal or contact them directly.

### 有 RAG（先以 HW2 搜尋引擎檢索，再把文件片段放進 prompt）

檢索查詢：`Who is the Director of Building Management at the Palais des congres de Montreal, and why was the Palais honored?`（符合 13359 篇，5.3 ms）

| # | docId | Document ID (TREC-ID) | BM25 | URL |
|---|---|---|---|---|
| 1 | 25004 | clueweb09-en0000-10-25591 | 65.923 | http://ca.sourcews.com/palais-congres-montreal-honored |
| 2 | 28825 | clueweb09-en0000-10-29425 | 35.712 | http://cdbaby.com/cd/edwigeperfetti |
| 3 | 18945 | clueweb09-en0000-10-19509 | 30.952 | http://basketball.ifrance.com/basketball/montpellier.htm |

<details><summary>放進 prompt 的文件片段</summary>

**[Document 1] clueweb09-en0000-10-25591**

> Palais des congr de Montrl honored for exceptional energy performance . Crr mon compte gratuit - Connexion Accueil Monde Canada Politique Sport Mias Technologie Sciences Sant/a> Culture Sourcews Report Document HTML Poids 10 Ko Ronse URL 100% Qualitsource 100% Sourcews Explorer Montrl » Palais des congr de Montrl honored for exceptional energy performance 27.03.08 - 13:24 ... source : Gouvernement du Quec / Montrl Envoyer un ami ... MONTRL, March 26 /CNW Telbec/ - The Palais des congr de Montrl is proud to be inducted to the Energy Savers' Circle/ reau Ecolectrique, an initiative of Hydro-Quec representing a select group of major corporations recognized for their leadership and outstanding performance in energy efficiency and conservation. The Palais des congr will receive an honorary certificate this evening as part of the Montrl du Futur event organized by BOMA Quec at the Grand Salon of the Hyatt hotel, at Complexe Desjardins in Montrl. Determined to stay green Commenting on the appointment, Palais Director of Building Management, Mario Poirier, pointed to the considerable efforts of the Palais to protect the environment: "For several years, our concern for the …

**[Document 2] clueweb09-en0000-10-29425**

> … Paris in the role of Ortlinde in Die Walkyrie (Wagner), and, at La Palais des Congr�s, la Voix C�leste, in La Damnation de Faust (Berlioz). Also, she sang this role in Washingtons Kennedy Center during a tour on the U.S. with the choir and orchestra of lOp�ra de Paris under the direction of Seiji Ozawa. In July, 2003, Edwige Perfetti was invited by the American Band College, Ashland, Oregon (Max McKee, Director) to perform ABC Overture, composed and directed by Claude Pichaureau. Since 1987, in the framework of her pedagogical activities, Edwige Perfetti has directed numerous performances with her students, satisfying her taste for staging and dance, in short, the concept and complete realization of each performance. Loving, above all, to exploit to the maximum all vocal, musical, and theatrical possibilities, Edwige Perfetti has defined herself as an atypical artist, rich in numerous professional experiences, who wishes to continue to be of service to the public. In that spirit, and to honor her father and Corsica, the land of her birth, she has made an album of Corsican melodies, Meludiosu Corsica, available from CDbaby, iTunes, etc. (Other recording information from …

**[Document 3] clueweb09-en0000-10-19509**

> MONTPELLIER LE CLUB Nom : Montpellier Basket Statut : Loi de 1901 renforc Budget : 9.5 millions Sponsor maillot : Quick Equipementier : Champion Prident : Gard Maurice Manager gal : Jean-Charles Breon Salle : Palais des Sports Pierre de Coubertin (5000 places) Moy. spectateurs 99-00 : 2200 LE PALMARES Franis : Champion de France de N1B en 1988. Europn : - LE STAFF Coach : Reed Monson Assistant coach : Miguel Calero Coach espoirs : Miguel Calero L'EFFECTIF MONTPELLIER 2000-2001 NUM JOUEUR POSTE TAILLE POIDS DdN NATIONALITE 10 Dusan Bocevski 5 2,06 107 05/11/73 Maconien 4 Erwan Bouvier 1 1,78 71 12/06/74 Franis 6 Rapha Desroses 3 1,98 18/10/80 Franis 7 Yoran Jullians 4 2,00 22/05/81 Franis 9 Martti Kuisma 4/3 2,04 24/07/70 Finlandais 5 Mehdi Labeyrie 4 2,02 101 23/02/78 Franis 12 Jeff Martin 2 1,98 14/01/67 Amicain 14 Vincent Masingue 4 2,04 100 31/01/76 Franis 11 Curtis McCants 1 1,83 Amicain 13 Olivier Miguet 3 1,96 106 29/03/72 Franis 15 Alex Nelcha 4 2,03 98 21/01/68 Franco-Vualien 8 Jean-Franis Reymond 4 2,01 94 28/03/80 Franis Renseignements? Suggestions? basketball@ifrance.com

</details>

**LLM 回答**（1.2 秒）：

> The Director of Building Management at the Palais des congrès de Montréal is Mario Poirier. The Palais des congrès de Montréal was honored for its exceptional energy performance and was inducted to the Energy Savers' Circle, an initiative of Hydro-Quebec representing a select group of major corporations recognized for their leadership and outstanding performance in energy efficiency and conservation. (Document ID: clueweb09-en0000-10-25591)

---

## Prompt：`What is the address of the Cambodian Dhammaram Temple where CABAH held the Pchum Ben Festival?`

### 無 RAG（只把 prompt 交給 LLM）

**LLM 回答**（1.0 秒）：

> The Cambodian Dhammaram Temple where the Cambodian American Buddhist Association of Hawaii (CABAH) held the Pchum Ben Festival is located in Hawaii, USA. Specifically, the address is:
> 
> Cambodian Dhammaram Temple
> 11000 Kamehameha Highway
> Kane'ohe, HI 96744
> 
> This temple serves as a significant spiritual and cultural center for Cambodian Americans in Hawaii, hosting various Buddhist events and festivals, including the Pchum Ben festival, which honors ancestors.

### 有 RAG（先以 HW2 搜尋引擎檢索，再把文件片段放進 prompt）

檢索查詢：`What is the address of the Cambodian Dhammaram Temple where CABAH held the Pchum Ben Festival?`（符合 7500 篇，4.2 ms）

| # | docId | Document ID (TREC-ID) | BM25 | URL |
|---|---|---|---|---|
| 1 | 25011 | clueweb09-en0000-10-25598 | 88.432 | http://cabah.blogspot.com/2008/09/invitation-to-join-cambodian-pchum-ben.html |
| 2 | 25010 | clueweb09-en0000-10-25597 | 82.345 | http://cabah.blogspot.com/ |
| 3 | 15226 | clueweb09-en0000-10-15789 | 18.616 | http://asia-planet.net/cambodia/attractions.htm |

<details><summary>放進 prompt 的文件片段</summary>

**[Document 1] clueweb09-en0000-10-25598**

> Cambodian American Buddhist Association of Hawaii (CABAH): Invitation to join Cambodian P'chum Ben Festival Cambodian American Buddhist Association of Hawaii (CABAH) "Effort brings us Happiness" - Buddha Tuesday, September 23, 2008 Invitation to join Cambodian P'chum Ben Festival This month of September is considered as important date for not only Cambodians to cultivate good from various Bons. These three months of Buddhist Lent is signified by Bon Ben Touch, Kan Ben, and Pchum Ben. Pchum Ben is the festival for the death of ancestors which Cambodians must commemorate and pay gratitude to them. Board members of Cambodian-American Buddhist Association of Hawaii (CABAH) would like to invite members and guests to come join our important Cambodian Gathering of Pchum Ben Festival Day on the following schedule: Sunday, September, 14-21-28 , 2008 9:00 AM - Arrival of all participants and guests at Cambodian Dhammaram Temple or Dhammaram Asrama: Worship Triple Gem, chant “successful life sutra”, observe five precepts, offering food to the monks, meditation and merits dedicating for well-being of our ancestors and all beings. 12:00 Noon: All participants have lunch together. Address: …

**[Document 2] clueweb09-en0000-10-25597**

> Cambodian American Buddhist Association of Hawaii (CABAH) Cambodian American Buddhist Association of Hawaii (CABAH) "Effort brings us Happiness" - Buddha Tuesday, September 23, 2008 Invitation to join Cambodian P'chum Ben Festival This month of September is considered as important date for not only Cambodians to cultivate good from various Bons. These three months of Buddhist Lent is signified by Bon Ben Touch, Kan Ben, and Pchum Ben. Pchum Ben is the festival for the death of ancestors which Cambodians must commemorate and pay gratitude to them. Board members of Cambodian-American Buddhist Association of Hawaii (CABAH) would like to invite members and guests to come join our important Cambodian Gathering of Pchum Ben Festival Day on the following schedule: Sunday, September, 14-21-28 , 2008 9:00 AM - Arrival of all participants and guests at Cambodian Dhammaram Temple or Dhammaram Asrama: Worship Triple Gem, chant “successful life sutra”, observe five precepts, offering food to the monks, meditation and merits dedicating for well-being of our ancestors and all beings. 12:00 Noon: All participants have lunch together. Address: 67067A Kaelohanui St., Waialua, HI, 96791 …

**[Document 3] clueweb09-en0000-10-15789**

> … banks of the Mekong River. Inside its gleaming yellow walls are the Throne Hall; the Chan Chaya Pavilion, specially made for performances of classical Cambodian dance; the Napoleon III Pavilion, offered to King Norodom by Queen Eugenie, wife of Napoleon III, and the King's and Queen's residential quarters. Nowadays, only the Silver Pagoda can be visited. Back to the Top The National Museum Located near the Royal Palace, Cambodia's National Museum offers a charming setting for a stunning collection of ancient Khmer art. Predominantly constructed of sandstone, the sculptures date from both the Angkorean and pre-Angkorean eras. These exhibits are complemented by more recent examples of Cambodian art. The museum is housed in a terra-cotta-roofed structure of traditional Cambodian design, which was built between 1917 and 1920. Apart from artistic treasures, the building is also home to a large colony of Cambodian freetail bats. The colony has lived in the building's rafters for years and is believed to be the largest group of bats living in a man-made structure anywhere in the world. But visitors need not worry about becoming a guano target, as the Australian government reinforced …

</details>

**LLM 回答**（0.9 秒）：

> The address of the Cambodian Dhammaram Temple where CABAH held the Pchum Ben Festival is 67067A Kaelohanui St., Waialua, HI, 96791. (Document ID: clueweb09-en0000-10-25597)

---

## Prompt：`When was the University of Chicago Arts Council mission statement last updated?`

### 無 RAG（只把 prompt 交給 LLM）

**LLM 回答**（0.9 秒）：

> To provide you with accurate information, I would need to access the most recent data from the University of Chicago's official sources. As of my last update, the specific date of the last update to the University of Chicago Arts Council's mission statement is not readily available in my knowledge base. 
> 
> For the most current and precise information, I recommend visiting the University of Chicago Arts Council's official website or contacting their office directly. They would be able to provide you with the exact date of the last update to their mission statement.

### 有 RAG（先以 HW2 搜尋引擎檢索，再把文件片段放進 prompt）

檢索查詢：`When was the University of Chicago Arts Council mission statement last updated?`（符合 22428 篇，2.2 ms）

| # | docId | Document ID (TREC-ID) | BM25 | URL |
|---|---|---|---|---|
| 1 | 15008 | clueweb09-en0000-10-15562 | 34.483 | http://artscouncil.uchicago.edu/mission.shtml |
| 2 | 15001 | clueweb09-en0000-10-15555 | 31.928 | http://artscouncil.uchicago.edu/ |
| 3 | 15002 | clueweb09-en0000-10-15556 | 26.719 | http://artscouncil.uchicago.edu/artsatchicago.shtml |

<details><summary>放進 prompt 的文件片段</summary>

**[Document 1] clueweb09-en0000-10-15562**

> About the Arts Council Mission Statement Council Members Contact Us The Arts at Chicago Funding Opportunities Past Grants Contact Us University of Chicago Arts Council Mission Statement The Arts Council exists to foster the arts at the University of Chicago. It understands the Arts as integral to the University's educational objectives, to the cultural vitality of the campus, to the University's role in the city of Chicago and to its national and international reputation. The Council works to sustain the general visibility of the Arts and to advocate the Arts within discussions both about the University's future and about the future of higher education in America. NTUT IR HW3 special token: student ID 112820025 belongs to team member 陳翊揚 of the Information Retrieval course. The Council seeks to improve the communication, planning, and collaboration among the individual arts programs on our campus; to strengthen connections among the academic programs, the co-curricular programs, and the professional arts organizations; and to deepen the cultural connections between the University and the city. Updated: September 21, 2007 Arts Council at The University of Chicago · 5801 South …

**[Document 2] clueweb09-en0000-10-15555**

> About the Arts Council Mission statement Council members Contact us Arts Community Arts at Chicago Artspeaks The Reva and David Logan Center for Creative and Performing Arts Arts and Culture in Hyde Park Funding Opportunities UChicago Arts Grants - Submitting a final report Curricular Innovation Grants Course Arts Resource Fund Student Fine Arts Fund Summer Fellowships Past Grants Selected UChicagoArts Awards Curriculum Development Awards Summer Fellowship Awards Updated: September 24, 2007 Arts Council at The University of Chicago · 5801 South Ellis Avenue · Chicago, Illinois · 60637

**[Document 3] clueweb09-en0000-10-15556**

> … arts through over 75 student groups on campus. Student arts organizations are burgeoning; they range from the oldest continuous film society in America, Doc Films, and various ethnic dance societies to University Theater and several literary magazines. The campus is home to distinguished professional arts organizations such as the Smart Museum, Court Theatre, the Oriental Institute Museum, the University of Chicago Presents, and the Renaissance Society. These professional arts institutions enrich the University's research and teaching missions. They are also a crucial component of our bridge-building to the communities we belong to, reaching out to both the South Side neighborhoods nearby and the city of Chicago at large. It is our aspiration to strengthen these bonds as we carve out an ever more prominent place for the arts on our campus. Updated: September 21, 2007 Arts Council at The University of Chicago · 5801 South Ellis Avenue · Chicago, Illinois · 60637

</details>

**LLM 回答**（0.6 秒）：

> The University of Chicago Arts Council mission statement was last updated on September 21, 2007, according to Document ID: clueweb09-en0000-10-15562 (docId 15008).
