# Thiết kế Ứng dụng Học Tiếng Anh Cá Nhân Hóa — LexiVACT (Android Native APK)

> **Trạng thái:** Bản thiết kế hoàn chỉnh sau rà soát kỹ thuật (*Builder Check*) — chờ người dùng duyệt trước khi chuyển sang lập kế hoạch triển khai.
> **Ngày lập:** 01/01/2027
> **Tên ứng dụng đề xuất *(quyết định của người thiết kế — có thể đổi)*:** **LexiVACT** (`com.lexivact.app`)

---

## 1. Mục đích & Chân dung Người học (Intent & Why)

- **Người dùng mục tiêu:** Học sinh lớp 12 (thi năm 2027), có nền Tiếng Anh lớp 9 khá tốt (**7,5 điểm tuyển sinh lớp 10 năm 2024**) nhưng bỏ dở xuyên suốt cấp 3 (lớp 10–11). Người học không mất gốc hoàn toàn mà bị **gỉ phản xạ ngữ pháp**, **hổng từ vựng học thuật B1–B2/C1 THPT** và **chưa quen sức bền đọc hiểu học thuật dài**.
- **Mục tiêu 2 pha rõ ràng:**
  - **Pha 1 (90 ngày đầu — Ưu tiên số 1):** Xây lại nền + nạp từ vựng ngữ cảnh + luyện chuyên sâu kỳ thi **ĐGNL ĐHQG-HCM (V-ACT) Đợt 1**, nhắm mốc **25+/30 câu (~250+/300 điểm phần Tiếng Anh)**.
  - **Pha 2 (90 ngày tiếp theo — Tổng 6 tháng):** Chuyển tiếp mượt sang kỳ thi **Tốt nghiệp THPT 2027 (QĐ 764)**, nhắm mốc **8,5–9,0+/10 điểm** (và hỗ trợ ôn tiếp V-ACT Đợt 2 nếu dự thi).
- **Quỹ thời gian cam kết:** **75–90+ phút/ngày** (~110–135 giờ cho Pha 1; ~220–270 giờ cho cả 2 pha), học hoàn toàn trên **điện thoại Android cá nhân** qua một file `.apk` cài độc lập, chạy **100% offline trọn vẹn suốt 90 ngày Pha 1** mà không phụ thuộc mạng hay bắt buộc nạp thêm đề bên ngoài.

---

## 2. Mục tiêu, Phi mục tiêu & Điều cấm kỵ (Goals, Non-Goals, Anti-Goals)

### Mục tiêu (Goals)
1. **Chẩn đoán đầu vào thông minh (~15 phút):** Đo chính xác mảng ngữ pháp lớp 9–12 nào còn chắc (lướt nhanh), mảng nào gỉ nền hay hổng nặng (đưa lên đầu lộ trình 90 ngày), đồng thời định chuẩn bậc từ vựng và bậc bài đọc khởi điểm.
2. **Nhịp học 3 block rõ ràng mỗi ngày (75–90+ phút):** Từ vựng gõ sâu SRS + Ngữ pháp ngắn 5 phút/Ma trận bẫy/Luyện ngay + Đọc hiểu chạm lưu từ/Sổ lỗi 1–3–7.
3. **Học từ vựng đi vào thực chiến:** Bắt buộc **gõ chính tả & điền vào câu ngữ cảnh** (collocation, word form), soi chính xác từng ký tự sai, phát âm giọng đọc TTS offline của Android, và chạm lưu từ lạ trực tiếp khi đọc bài.
4. **Kho offline V1 đủ sức chạy trọn 90 ngày V-ACT:** Đóng gói sẵn ~1.500 từ vựng SRS, 16 chuyên đề ngữ pháp (~320 câu luyện), 30 bài đọc hiểu phân tầng và 8 đề thi thử V-ACT trọn vẹn, kèm gói khởi động Pha 2 THPTQG.
5. **Mở rộng chuẩn hóa & Gia sư AI tùy chọn:** Dùng một chuẩn **LexiVACT JSON v1** thống nhất (kèm nút xuất file mẫu/prompt mẫu), nhập CSV từ vựng (Anki/Quizlet), sao lưu/khôi phục JSON toàn phần, và tùy chọn gắn **API key Gemini (BYOK)** để phân tích bài ngoài và sinh bài luyện theo Sổ lỗi.

### Phi mục tiêu (Non-Goals — ngoài phạm vi V1)
- Không xây hệ thống tài khoản đăng nhập hay đồng bộ đám mây (Cloud Sync).
- Không có bài luyện Phát âm / Trọng âm rời (đã bị loại bỏ hoàn toàn khỏi THPTQG từ 2025 và không có trong V-ACT).
- Không có tính năng chụp ảnh/OCR đề giấy qua Camera trong V1 (người dùng chọn nhập text/CSV/JSON).
- Không làm hệ thống Gamification nặng kiểu mạng xã hội (bảng xếp hạng, tim mạng, cửa hàng vật phẩm, avatar).
- Không sao chép nguyên văn câu hỏi, bài đọc hay bài giảng có bản quyền từ các trang web/sách thương mại bên thứ ba; toàn bộ bài giảng, câu ví dụ điền khuyết, bài đọc và câu hỏi thi đều biên soạn mới 100% bám sát cấu trúc chính thức *(riêng từ điển tra chạm offline dùng nguồn từ vựng mở có ghi công bản quyền — xem Mục 6.2)*.

### Điều cấm kỵ (Anti-Goals — làm hỏng mục tiêu dù app chạy được)
- **Học vẹt thụ động:** Chỉ lật thẻ nghĩa đơn EN→VI mà không gõ, không có câu ngữ cảnh hay collocation.
- **Quá tải & Bỏ cuộc giữa chừng (Burnout):** Nhồi tường chữ lý thuyết dài hàng trang, hoặc để thẻ ôn SRS tích tụ hàng trăm thẻ sau 2–3 ngày bận ôn môn khác.
- **Mỏi mắt khi học 90 phút/ngày trên điện thoại:** Chữ bài đọc quá nhỏ, thiếu Dark Mode, hoặc chuyển qua lại khó khăn giữa đoạn văn và câu hỏi.
- **Mất dữ liệu 90 ngày học:** Cập nhật bản APK mới hoặc dọn cache máy làm mất lịch sử SRS và Sổ lỗi.
- **Không build được APK trên môi trường ARM64 thực tế của thiết bị:** Dùng công cụ/plugin đòi hỏi binary x86_64 hoặc ngốn RAM vượt giới hạn thiết bị Android.

---

## 3. Khung Chương trình 2 Pha (Căn cứ Dữ liệu Đề 2025–2027)

### 3.1. Pha 1 — V-ACT Đợt 1 (Ngày 1–90, 12 tuần)
Cấu trúc phần Tiếng Anh V-ACT (ổn định 2025–2026–2027, 30 câu / 300 điểm tối đa, khuyến nghị phân bổ **35–40 phút** trong tổng 150 phút toàn bài):

| Dạng bài V-ACT | Số câu | Trọng tâm ra đề & bẫy |
| :--- | :---: | :--- |
| **1. Chọn từ / cụm từ** | 5 | 4 câu ngữ pháp + 1 câu từ vựng/collocation trong ngữ cảnh câu đơn (~13–14 từ). |
| **2. Tìm lỗi sai (A/B/C/D gạch chân)** | 5 | Mạo từ, đại từ, sở hữu, mệnh đề quan hệ, hòa hợp S-V, thì, từ loại, cấu trúc song song. |
| **3. Chọn câu đồng nghĩa / gần nghĩa nhất** | 5 | Phương án sai dùng lại gần nguyên bộ từ gốc nhưng **đảo quan hệ logic** (nhượng bộ ↔ nguyên nhân ↔ kết quả, bị động, điều kiện, so sánh, tường thuật, modal). |
| **4. Đọc hiểu (2 bài: 7 câu + 8 câu)** | 15 | Dài 320–355 từ/bài, câu phức lên tới 25–45 từ; từ hiếm rất ít (97–100% nằm trong vốn lớp 6–12). Phân bổ 8 kiểu hỏi chuẩn: Chi tiết (3), Ý chính/Nhan đề (2), Quy chiếu đại từ (2), Nghĩa từ trong ngữ cảnh (2), Điều KHÔNG nói NOT/EXCEPT (2), Suy luận (2), Mục đích tác giả (1), Nối ý nhiều đoạn (1). Phần lớn câu chỉ rõ đoạn văn cần đọc. |

**16 Chuyên đề Ngữ pháp cốt lõi (phủ 100% 14 điểm kiến thức câu lẻ V-ACT + 2 cầu nối đọc hiểu/THPTQG):**
1. **Thì & Phối hợp thì** *(Tense — ôn nhanh nền lớp 9, nhấn Past Simple vs Present Perfect / Past Continuous)*
2. **Hòa hợp Chủ ngữ – Động từ** *(Subject–Verb Agreement — chủ ngữ phức, `neither/either`, `the number of / a number of`)*
3. **Động từ khuyết thiếu & Suy đoán quá khứ** *(Modal Verbs & `must/might/should/needn't have V3`)*
4. **Cụm động từ trọng tâm** *(Phrasal Verbs — học thuật & đời sống V-ACT)*
5. **Mạo từ** *(Articles `a/an/the/Ø` — tần suất cao ở Tìm lỗi sai)*
6. **Lượng từ & Từ hạn định** *(Quantifiers: `few/a few`, `little/a little`, `most/almost`, `other/another`)*
7. **Đại từ & Sở hữu** *(Pronouns & Possessives — lỗi gạch chân & quy chiếu bài đọc)*
8. **Từ loại & Bẫy chính tả** *(Word Formation + quy tắc `i before e except after c` & biến đổi gốc từ)*
9. **So sánh & So sánh kép** *(Comparison — thường xuất hiện 2 câu/đề V-ACT)*
10. **Câu điều kiện, Câu ước & Đảo ngữ điều kiện** *(Conditionals 1–2–3, Mixed, `Had/Were/Should`)*
11. **Mệnh đề Mục đích, Kết quả & Nhượng bộ** *(Purpose/Result/Concession — trọng tâm câu Đồng nghĩa)*
12. **Mệnh đề Quan hệ & Rút gọn** *(Relative Clauses, cấm `that` sau dấu phẩy `, which`)*
13. **Câu Tường thuật & Động từ tường thuật** *(Reported Speech — lùi thì, đổi trạng từ, `advise/warn/suggest`)*
14. **Câu Bị động & Thể sai khiến** *(Passive Voice & `have/get sth done`)*
15. **Phân từ & Câu chẻ** *(Participles `V-ing / V3 / Having V3`, lỗi chủ ngữ lơ lửng Dangling Participle, Cleft Sentences — cầu nối đọc hiểu sâu & THPTQG)*
16. **Cấu trúc Song song & Liên từ mạch văn** *(Parallelism & Discourse Connectors)*

**8 Chủ đề Từ vựng học thuật V-ACT/THPTQG + 4 Bộ kỹ năng từ:**
- **8 chủ đề:** Education, Technology & AI, Environment & Climate, Health & Lifestyle, Society & Culture, Work & Economy, Science & Research, Communication & Media.
- **4 bộ bổ trợ:** Collocations cố định (`strike a balance`, `take measures`, `make a contribution to`), Phrasal Verbs (`carry out`, `bring about`, `cut down on`), Cặp Đồng nghĩa – Trái nghĩa (`abundant/scarce`, `flexible/rigid`, `substantial/slight`), và Từ dễ nhầm (`affect/effect`, `economic/economical`, `preserve/conserve`).

**Phân nhịp 12 tuần Pha 1 (khớp chặt kho offline V1 — không thiếu bài trong suốt 90 ngày):**
- **Tuần 1–4 (Ngày 1–28 — Phục hồi nền + Nạp từ tốc độ cao):**
  - *Từ vựng:* 17–18 từ mới/ngày (~500 từ đầu tiên, bắt đầu đúng bậc CEFR từ chẩn đoán).
  - *Ngữ pháp:* Hoàn tất toàn bộ 16 chuyên đề theo thứ tự ưu tiên `Hổng ưu tiên` → `Gỉ nền` → lướt nhanh `Vững` (~4 chuyên đề/tuần, làm bộ 12 câu khởi động mỗi chuyên đề).
  - *Đọc hiểu:* 8 bài đọc chuyển tiếp B1–B1+ (2 bài/tuần, 220–260 từ) + Sổ lỗi 1–3–7; cuối Tuần 4 làm **Đề thi thử V-ACT #1** đo mốc tiến bộ lần 1.
- **Tuần 5–8 (Ngày 29–56 — Chính xác V-ACT + Sức bền Đọc hiểu B2):**
  - *Từ vựng:* 17–18 từ mới/ngày (tích lũy ~1.000 từ) + ôn gõ sâu SRS.
  - *Ngữ pháp & Dạng bài:* Luyện bộ 8 câu nâng cao/chuyên đề (xoáy sâu Tìm lỗi sai & Câu đồng nghĩa) + 4 Mini-mock 15 câu tổng hợp từ ngân hàng luyện tập & Sổ lỗi.
  - *Đọc hiểu:* 12 bài đọc chuẩn V-ACT B2 (3 bài/tuần, 320–355 từ, 7–8 câu/bài); làm **Đề thi thử V-ACT #2** (Tuần 6) và **#3** (Tuần 8).
- **Tuần 9–12 (Ngày 57–90 — Nước rút Luyện đề bấm giờ + Khóa mốc 25+/30):**
  - *Từ vựng:* Hoàn tất ~500 từ B2–C1 & collocation phân hóa còn lại (đạt mốc **~1.500 từ sâu**) + tổng ôn SRS trước ngày thi.
  - *Đọc hiểu & Luyện đề:* 10 bài đọc khó B2–C1 (câu phức 30–45 từ) + **5 Đề thi thử V-ACT trọn vẹn (#4 → #8)** bấm giờ 35–40 phút (mật độ ~1–2 đề/tuần) + thanh lọc toàn bộ Sổ lỗi tồn đọng.

### 3.2. Pha 2 — Tốt nghiệp THPT 2027 (Ngày 91–180, QĐ 764)
- **Cấu trúc 40 câu / 50 phút (100% trắc nghiệm 4 chọn 1):** 6 câu điền Quảng cáo/Thông báo + 6 câu điền Tờ rơi + 5 câu Sắp xếp (hội thoại/thư/đoạn văn) + 5 câu Điền mệnh đề/câu vào đoạn văn + 18 câu Đọc hiểu (1 bài 8 câu + 1 bài 10 câu có thêm câu chèn câu & tóm tắt đoạn).
- **Chuyển pha tự động / chủ động:** Sau ngày thi V-ACT Đợt 1 (hoặc chuyển tay bất kỳ lúc nào trên màn hình chính), app chuyển chế độ luyện ưu tiên sang 4 dạng THPTQG trong khi **giữ nguyên toàn bộ lịch sử từ vựng SRS (~1.500+ từ) và Sổ lỗi** tích lũy từ Pha 1.
- V1 tích hợp sẵn toàn bộ giao diện chấm bài Pha 2, **2 đề thi thử THPTQG trọn vẹn (80 câu)** + 4 bộ luyện mẫu từng dạng; khi bước vào Pha 2 người dùng có thể nạp thêm gói đề **LexiVACT JSON v1** hoặc dùng Gia sư AI (BYOK) sinh đề liên tục.

---

## 4. Lựa chọn Phương án Kỹ thuật (Approaches)

Ba phương án xây dựng file `.apk` chạy offline trên Android đã được đánh giá và trình bày với người dùng:

| Phương án | Cách triển khai | Ưu điểm | Đánh đổi |
| :--- | :--- | :--- | :--- |
| **PA1** | Vỏ Android WebView gọn nhẹ + React/TS/Tailwind offline + Bridge Native | Build siêu nhanh trên điện thoại, nhẹ (~5–10MB), dễ sửa UI đọc hiểu | Không dùng 100% Material 3 native |
| **PA2 (Người dùng chọn)** | **Android Native thuần 100% (Kotlin + Jetpack Compose + Room SQLite + WorkManager)** | Cảm giác bấm/cuộn & Material 3 chuẩn Android 100%, SQLite Room quản lý dữ liệu lớn chặt chẽ, tích hợp trực tiếp TTS & Notification không qua cầu nối | Biên dịch Kotlin + Compose + Gradle trên điện thoại ARM64 nặng RAM và chậm hơn; cần cấu hình kỹ ARM64 (`aapt2`, giới hạn heap) |
| **PA3** | Capacitor + React/TS đóng gói bằng Gradle | Có sẵn hệ sinh thái plugin chuẩn | Kéo nhiều dependency Gradle & plugin thứ ba, dễ xung đột trên ARM64 |

**Quyết định đã chốt:** Thực hiện theo **Phương án 2 — Android Native thuần 100% (Kotlin + Jetpack Compose + Room SQLite + WorkManager + Android TextToSpeech)**.

---

## 5. Luồng Người dùng & Bản phác thảo Màn hình (User Flows & Screen Map)

### 5.1. Luồng Lần đầu Mở app (Onboarding & Test Chẩn đoán ~15 phút)
1. **Thiết lập nhanh (1 màn hình):** Nhập/xác nhận ngày thi **V-ACT Đợt 1** (mặc định +90 ngày), ngày thi **THPTQG** (mặc định +180 ngày), khung giờ **nhắc học hằng ngày** (mặc định 20:00), và mục tiêu số từ mới/ngày (mặc định **17 từ**, chỉnh 10–30).
2. **Bài Test Chẩn đoán (~15 phút, 28 câu):**
   - **16 câu Ngữ pháp nhanh** (1 câu đại diện/chuyên đề) kèm **nút chọn mức tự tin 1 chạm (`Chắc chắn` / `Phân vân`)** ngay cạnh nút nộp câu và bộ đếm thời gian ngầm *(quyết định của người thiết kế để phân đủ 3 tầng trong đúng 15 phút mà không kéo dài thành 50 câu)*:
     - Đúng + `Chắc chắn` + thời gian ≤ 40 giây → **`Vững`** (xếp chế độ lướt nhanh 2 phút).
     - Đúng + `Phân vân` (hoặc > 40 giây) → **`Gỉ nền`** (xếp ôn tuần 3–4).
     - Sai (bất kể mức tự tin) → **`Hổng ưu tiên`** (đẩy lên đầu tuần 1–2).
     - *(Sau khi học từng chuyên đề và làm bộ luyện tập 12–20 câu, mốc đạt `≥80%` mới đánh dấu chuyên đề `Thành thạo`)*.
   - **6 câu Từ vựng & Collocation** phân tầng B1 / B1+ / B2 → **trực tiếp đặt tầng khởi đầu cho hàng đợi từ vựng Block 1** *(quyết định của người thiết kế)*: `0–2/6` bắt đầu từ nhóm B1 nền; `3–4/6` bắt đầu từ B1+ đan xen; `5–6/6` ưu tiên thẳng từ B2–C1 học thuật.
   - **1 bài đọc ngắn (~220 từ, 6 câu)** → **trực tiếp đặt tầng khởi đầu cho Block 3** *(quyết định của người thiết kế)*: `0–3/6` đi từ 8 bài đọc chuyển tiếp B1–B1+ (220–260 từ); `4–6/6` mở khóa ngay bài chuẩn V-ACT B2 (320–355 từ).
   - *(Có nút "Bỏ qua & bắt đầu lộ trình tiêu chuẩn" nếu người dùng muốn làm bài chẩn đoán sau).*
3. **Bản đồ Chẩn đoán & Lộ trình 90 ngày:** Hiển thị rõ điểm mạnh lớp 9 còn giữ được, danh sách chuyên đề ưu tiên tuần 1–2, tầng từ vựng/đọc hiểu và nút bắt đầu Ngày 1.

### 5.2. Cấu trúc Điều hướng 4 Tab chính (Bottom Navigation Bar)
```
+------------------------------------------+
|  LexiVACT          [Pha 1: V-ACT v] [☀/🌙]|
+------------------------------------------+
|  [Đếm ngược] V-ACT: 89 ngày | THPT: 179  |
|  🔥 Chuỗi: 7 ngày    🎯 Dự đoán: 21/30   |
|  ┌─ Biểu đồ điểm dự đoán (sparkline) ──┐ |
|  │ 14 -> 17 -> 19 -> 21 / 30           │ |
|  └─────────────────────────────────────┘ |
|                                          |
|  NHIỆM VỤ HÔM NAY (Mục tiêu ~80 phút)    |
|  [1] Từ vựng gõ sâu SRS       0/17 mới   |
|      24 thẻ đến hạn • ~25p     [Học ngay]|
|  [2] Ngữ pháp: Mệnh đề QH     5p + 12 câu|
|      Ưu tiên từ chẩn đoán      [Bắt đầu] |
|  [3] Đọc hiểu + Sổ lỗi        1 bài + 6  |
|      Bài B2 (330 từ, 7 câu)    [Luyện]   |
+------------------------------------------+
|  [Hôm nay]   [Lộ trình]  [Thi thử]  [Kho]|
+------------------------------------------+
```

### 5.3. Chi tiết 4 Màn hình Học cốt lõi

#### A. Block 1 — Từ vựng Gõ sâu SRS (`VocabTypingScreen`)
```
+------------------------------------------+
| ← Từ vựng hôm nay   12/42   [🔊 1.0x][🐢]|
+------------------------------------------+
| Chủ đề: Environment • B2 • Collocation   |
|                                          |
| "Governments must take urgent ______ to  |
|  reduce harmful carbon emissions."       |
|                                          |
| Gợi ý nghĩa: biện pháp (danh từ số nhiều)|
| Họ từ: measure (v/n) -> ______           |
|                                          |
| [ meassures___________________________ ] |
|    ↳ Soi lỗi: m e a s [s dư] u r e s     |
|                                          |
| [💡 Gợi ý chữ cái (1/3)]    [Kiểm tra ✓] |
+------------------------------------------+
```
- **Học từ mới trước khi gõ:** Với từ gặp lần đầu, hiển thị thẻ học ngắn (Từ + IPA + nút nghe TTS + Nghĩa + Collocation + Câu ví dụ + Bẫy chính tả nếu có) rồi chuyển ngay sang **gõ từ vào câu ngữ cảnh** để khóa trí nhớ chủ động.
- **Thang gợi ý 3 nấc khi bí:**
  - Nấc 1: Hiện chữ đầu, chữ cuối và độ dài (`m _ _ _ _ _ _ s`).
  - Nấc 2: Hiện IPA + một nửa số chữ cái (`m e _ s _ r _ s`).
  - Nấc 3: Hiện đáp án đầy đủ (tự đánh dấu phải gõ lại ở cuối phiên và xếp mức `Again`).
- **Bộ soi lỗi từng ký tự (Character-level Diff):** Dùng thuật toán căn chỉnh Levenshtein tô xanh chữ đúng, đỏ chữ sai/thừa và gạch chân chữ thiếu (nổi bật lỗi `ie/ei`, phụ âm đôi, hậu tố sai).
- **Chấm SRS thông minh (SM-2+):** Gõ đúng ngay lần đầu không gợi ý → gợi ý `Good`/`Easy`; lệch 1–2 ký tự phải sửa lại hoặc dùng gợi ý 1–2 → gợi ý `Hard`; dùng nấc 3 hoặc sai hẳn → `Again` (lặp lại trong phiên + hẹn lại ngày mai).
- **Chống dồn thẻ (Anti-Burnout Cap):** Giới hạn thẻ mới mặc định **17 từ/ngày** (phủ tròn ~1.500 từ trong 88 ngày) và trần ôn tập hiển thị **40 thẻ/phiên** (nếu bận nghỉ 2–3 ngày, thẻ quá hạn được chia đều tự động sang các ngày kế tiếp).

#### B. Block 2 — Ngữ pháp 5 phút + Ma trận bẫy + Luyện dạng bài (`GrammarModuleScreen` & `DrillScreen`)
- **Micro-lesson (cuộn dọc ngắn gọn):**
  1. Ý chính bằng tiếng Việt đời thường (2–3 câu dễ hiểu).
  2. Công thức & Dấu hiệu nhận biết.
  3. **Thẻ Ma trận bẫy 6 cột** dạng thẻ vuốt ngang / mở rộng gọn gàng cho điện thoại (*Dấu hiệu → Hay nhầm → Lý do → Quy tắc đúng → Ví dụ đối chiếu → Câu tự kiểm tra*).
  4. Nút **Luyện tập ngay** (12 câu khởi động + 8 câu nâng cao mở khóa ở tuần 5–8).
- **Trình hiển thị đa dạng bài:**
  - *V-ACT Chọn từ:* Câu đơn/đoạn ngắn với chỗ trống + 4 phương án A/B/C/D.
  - *V-ACT Tìm lỗi sai:* Hiển thị câu hoàn chỉnh với **4 cụm A, B, C, D gạch chân bấm chọn trực tiếp** trên câu hoặc qua 4 nút bên dưới.
  - *V-ACT Câu đồng nghĩa:* Câu gốc in đậm + 4 câu lựa chọn; sau khi nộp **tô nổi bật mối quan hệ bị đảo ngược** ở từng phương án nhiễu (ví dụ: gốc *Although* [nhượng bộ] ↔ phương án sai *because* [nguyên nhân]).
  - *Pha 2 THPTQG:*
    - Điền Quảng cáo/Tờ rơi (khung văn bản ở trên, danh sách chỗ trống 1–6 ở dưới).
    - **Sắp xếp hội thoại/thư/đoạn văn (`THPT_ORDERING`) *(quyết định của người thiết kế)*:** Hiển thị thống nhất theo đúng chuẩn thi thật **4 chọn 1 (A/B/C/D)** ở cả Luyện tập lẫn Thi thử — các câu `a–e` trình bày thành thẻ đánh nhãn rõ ràng phía trên 4 phương án thứ tự A/B/C/D để rèn đúng kỹ năng loại trừ câu mở/câu kết và giữ 1 cấu trúc dữ liệu + 1 bộ giải thích nhiễu thống nhất.
    - Điền mệnh đề/câu vào đoạn văn (khung đoạn văn đánh dấu vị trí `(18)–(22)` + 4 mệnh đề A/B/C/D).
- **Phản hồi sau từng câu:** Hiển thị **giải thích vì sao đáp án đúng** + **lý do từng phương án nhiễu A/B/C/D sai**. Mọi câu sai tự động ghi vào **Sổ lỗi** kèm thẻ bẫy (`trapTag`) và lịch ôn lại **1 – 3 – 7 ngày**.

#### C. Block 3 — Phòng Đọc hiểu Chạm lưu từ & Sổ lỗi (`ReadingStudioScreen` & `ErrorNotebookScreen`)
```
+------------------------------------------+
| ← Bài đọc B2 #04   [A-][A+]  [📖 Đề|Câu] |
+------------------------------------------+
| [1] Urban green spaces play a crucial    |
| role in mitigating [heat] island effects |
| across rapidly expanding megacities...   |
|  ┌─ Từ điển offline ──────────────────┐  |
|  │ mitigate (v) /ˈmɪt.ɪ.ɡeɪt/  [🔊]  │  |
|  │ Giảm nhẹ, làm dịu bớt             │  |
|  │ [+ Lưu vào hàng đợi gõ SRS]       │  |
|  └────────────────────────────────────┘  |
+------------------------------------------+
| Câu 3/7 (Đoạn 2 • Nghĩa từ trong bài)    |
| The word "mitigating" in paragraph 1 is  |
| closest in meaning to:                   |
| (A) worsening   (B) reducing             |
| (C) measuring   (D) ignoring             |
|              [Xem bằng chứng] [Nộp câu]  |
+------------------------------------------+
```
- **Bố cục tối ưu màn hình dọc:** Nửa trên hiển thị đoạn văn đánh số `[1]`, `[2]`, `[3]`, nút tăng giảm cỡ chữ (`14sp`–`22sp`), giãn dòng thoáng (`1.6x`) và chế độ mở rộng/thu gọn vùng bài đọc.
- **Chạm tra & lưu từ (Tap-to-Save):** Mọi từ trong bài đọc đều chạm được. App đưa từ về dạng gốc (lemmatization theo luật hậu tố + bảng động từ bất quy tắc) rồi tra trong **Từ điển tra chạm offline (~2.500–3.000 từ phổ thông lớp 6–12 + ~1.500 từ SRS)**. Chạm 1 lần để lưu từ đó kèm **chính câu văn đang đọc làm câu điền khuyết** vào hàng đợi gõ SRS! (Nếu từ ngoài từ điển offline, cho phép tự nhập nghĩa nhanh hoặc bấm hỏi Gia sư AI nếu đã gắn API key).
- **Đối chiếu bằng chứng:** Sau khi nộp câu, nút **"Xem bằng chứng"** tự cuộn tới đúng câu gốc trong đoạn văn và tô vàng bằng chứng, đồng thời cảnh báo bẫy từ tuyệt đối (`only`, `all`, `always`, `never`) với dạng `NOT/TRUE`.
- **Sổ lỗi thông minh (1–3–7 ngày):** Hiển thị số câu lỗi đến hạn hôm nay, lọc theo loại bẫy, bắt buộc làm lại đạt **3 lần đúng liên tiếp** (sau +1 ngày → +3 ngày → +7 ngày) mới đánh dấu `Đã khắc phục`.

#### D. Phòng Thi thử (`MockExamScreen`) & Kho / Nhập liệu / Gia sư AI (`LibraryAndSettingsScreen`)
- **Phòng Thi thử:**
  - Chế độ **V-ACT 30 câu** (chọn bấm giờ 35 hoặc 40 phút) và **THPTQG 40 câu** (50 phút).
  - Lưới điều hướng số câu (đã làm / chưa làm / gắn cờ), đo thời gian trung bình mỗi dạng bài, màn hình tổng kết chấm điểm raw (`/30` hoặc `/10`), quy đổi tham khảo `/300` (theo trọng số độ khó từng nhóm câu) + đẩy toàn bộ câu sai vào Sổ lỗi.
- **Chuẩn LexiVACT JSON v1 thống nhất & Nhập/Xuất (Storage Access Framework):**
  - **1 chuẩn `LexiVactPackV1` (`schemaVersion: 1`)** dùng chung cho: (1) Kho dữ liệu gốc đóng gói trong APK (`assets/seed/`), (2) File gói đề/bài đọc/từ vựng người dùng nhập qua trình chọn file Android (`ACTION_OPEN_DOCUMENT`), và (3) Đầu ra cấu trúc JSON của Gia sư AI Gemini (`responseMimeType: "application/json"`).
  - Có màn hình **"Xuất file mẫu JSON & Sao chép Prompt mẫu"** ngay trong tab Kho để người dùng dễ tạo thêm gói đề Pha 2 THPTQG hoặc chia sẻ gói bài luyện.
  - Nhập từ vựng **CSV** (hỗ trợ cả file 2 cột `word,meaning` kiểu Quizlet/Anki lẫn 7 cột đầy đủ `word,pos,meaning,ipa,clozeSentence,collocation,theme`).
  - Xuất / Nhập **file sao lưu JSON toàn phần** (toàn bộ tiến độ, SRS, lịch sử thi thử, Sổ lỗi, từ tự thêm) qua `ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`.
- **Gia sư AI văn bản (BYOK Gemini — Tùy chọn, tắt mặc định khi chưa nhập key):**
  - Lưu API key mã hóa bằng Android Keystore (`EncryptedSharedPreferences`), chỉ gọi trực tiếp HTTPS tới Google Gemini API khi người dùng chủ động bấm.
  - 3 công cụ thiết thực:
    1. **Giải thích sâu câu sai:** Phân tích cả 4 phương án A–D và chỉ rõ lỗi tư duy của người học.
    2. **Phân tích đoạn văn / câu hỏi dán ngoài:** Tách câu dài, phân tích cấu trúc ngữ pháp, trích xuất danh sách từ vựng B2–C1 cho phép chọn lưu ngay vào hàng đợi gõ SRS.
    3. **Sinh bài luyện theo Sổ lỗi:** Lấy top 3 `trapTag` hay sai nhất → yêu cầu Gemini trả về gói `LexiVactPackV1` 5–10 câu V-ACT/THPTQG, app kiểm tra schema hợp lệ rồi lưu thẳng vào Room để luyện offline.

---

## 6. Kiến trúc Hệ thống, Kho Dữ liệu V1 & Ràng buộc Build ARM64

### 6.1. Kiến trúc Ứng dụng Android Native (MVVM + Clean Layers)
- **Ngôn ngữ & UI:** Kotlin, Jetpack Compose (Material 3), Navigation Compose.
- **Bảng màu học tập dịu mắt *(quyết định của người thiết kế)*:** Tắt `dynamicColor` mặc định để giữ độ tương phản chuẩn cho 90 phút đọc/gõ mỗi ngày:
  - *Light Mode:* Nền `#F8FAFC`, thẻ `#FFFFFF`, chữ chính `#0F172A`, chữ phụ `#475569`, màu nhấn `#2563EB`.
  - *Dark Mode:* Nền `#0F172A`, thẻ `#1E293B`, chữ chính `#F1F5F9`, chữ phụ `#94A3B8`, màu nhấn `#60A5FA`.
  - *Màu phản hồi chấm bài:* Đúng `#16A34A`/`#4ADE80`, Gần đúng/Cảnh báo `#D97706`/`#FBBF24`, Sai `#DC2626`/`#F87171`.
- **Cơ sở dữ liệu (Room SQLite):**
  - `user_profile` (ngày thi V-ACT/THPTQG, pha hiện tại, mục tiêu từ mới/ngày, giờ nhắc học, cỡ chữ, Dark Mode, streak, tầng khởi điểm Vocab/Reading từ chẩn đoán).
  - `vocab_items` (từ, POS, IPA, nghĩa Việt, chủ đề, CEFR, word family JSON, collocations JSON, đồng/trái nghĩa JSON, câu điền khuyết, đáp án, ghi chú bẫy chính tả, nguồn `SEED|CUSTOM|READING|AI`).
  - `vocab_srs_state` (thuật toán SM-2+: `easeFactor`, `intervalDays`, `repetitions`, `lapses`, `dueDateEpochDay`, `lastTypingAccuracy`).
  - `offline_glossary` (từ điển tra chạm ~2.500–3.000 mục từ phổ thông lớp 6–12 kèm lemma, POS, IPA, nghĩa Việt ngắn).
  - `grammar_modules` (16 chuyên đề, micro-lesson cấu trúc rõ ràng, bảng ma trận bẫy 6 cột, trạng thái chẩn đoán `SOLID|RUSTY|GAP`, điểm thành thạo luyện tập).
  - `questions` (ngân hàng đa dạng bài: `VACT_WORD_CHOICE`, `VACT_ERROR_ID`, `VACT_CLOSEST_MEANING`, `VACT_READING`, `THPT_AD_CLOZE`, `THPT_LEAFLET_CLOZE`, `THPT_ORDERING`, `THPT_CLAUSE_INSERT`, `THPT_READING`; kèm `passageId`, `segmentsJson` cho sắp xếp/gạch chân, `trapTag`, `evidenceSentenceIdx`, `optionExplanationsJson` giải thích cả 4 đáp án A–D).
  - `reading_passages` (tiêu đề, pha `VACT|THPT`, độ khó CEFR, danh sách đoạn văn JSON, số từ, loại văn bản).
  - `error_logs` (`questionId`, `selectedOptionIndex`, `trapTag`, `stage` [0→1→2→3 cho lịch 1–3–7 ngày], `nextReviewEpochDay`, `resolved`).
  - `mock_exams` & `mock_attempts` (danh sách đề 30 câu / 40 câu, lịch sử làm bài, điểm raw, điểm ước lượng `/300`, thời gian trung bình từng dạng, dữ liệu biểu đồ dự đoán).
  - `daily_study_logs` (ngày, số phút học, trạng thái hoàn thành 3 block, số từ đã gõ, duy trì Streak).
  - **Bảo toàn dữ liệu nâng cấp (Seed Versioning):** Dữ liệu học liệu gốc chia thành các gói `LexiVactPackV1` trong `assets/seed/` có mã `seedVersion`; khi cập nhật APK nâng `seedVersion`, app chỉ thêm/cập nhật nội dung học liệu và **tuyệt đối giữ nguyên** mọi bảng tiến độ người học (`vocab_srs_state`, `error_logs`, `mock_attempts`, `daily_study_logs`, `user_profile`).
- **Dịch vụ Android gốc:**
  - **Offline TTS:** `android.speech.tts.TextToSpeech` ưu tiên giọng `Locale.US`/`Locale.UK` offline trên máy, tốc độ `1.0x` và `0.75x`, có hướng dẫn mở cài đặt tải gói giọng nói nếu thiết bị chưa cài sẵn.
  - **Nhắc lịch học hằng ngày:** `WorkManager` / `AlarmManager` (khôi phục sau `BOOT_COMPLETED`) gửi thông báo đúng giờ đã chọn kèm số thẻ SRS & Sổ lỗi chờ ôn; xin quyền `POST_NOTIFICATIONS` chuẩn Android 13+.
  - **Mạng BYOK AI:** `OkHttp` + `kotlinx.serialization` gọi trực tiếp Gemini REST API; không có bất kỳ kết nối mạng nền nào khi chưa nhập key.

### 6.2. Quy mô Kho Học liệu V1 Trọn gói 90 Ngày Offline & Nguồn Từ điển Mở
- **Kho học liệu biên soạn mới 100% đóng gói sẵn trong APK (`assets/seed/`, chuẩn `LexiVactPackV1`):**
  - **Bài Test Chẩn đoán:** 28 câu chuẩn hóa (16 ngữ pháp + 6 từ vựng/collocation + 1 bài đọc ngắn 220 từ 6 câu).
  - **16 Chuyên đề Ngữ pháp:** Đầy đủ micro-lesson, ma trận bẫy 6 cột (3–4 bẫy/chuyên đề), và **~320 câu luyện tập** (20 câu/chuyên đề: 12 câu khởi động + 8 câu nâng cao phủ Chọn từ, Tìm lỗi sai, Câu đồng nghĩa, giải thích đủ 4 đáp án).
  - **Kho Từ vựng Gõ sâu SRS:** **~1.500 mục từ & collocation B1–C1 cốt lõi** phủ đủ 8 chủ đề V-ACT + 4 bộ bổ trợ (đủ cho toàn bộ 90 ngày ở mức ~17 từ mới/ngày mà không cần nhập thêm; mỗi mục đủ IPA, POS, nghĩa, họ từ, collocation, đồng/trái nghĩa, câu điền khuyết và ghi chú bẫy chính tả).
  - **Đọc hiểu V-ACT:** **30 bài đọc phân tầng (~225 câu hỏi)** gồm 8 bài khởi động B1–B1+ (220–260 từ, 6–7 câu) và 22 bài chuẩn V-ACT B2–C1 (320–355 từ, 7–8 câu, câu phức 30–45 từ, phủ đủ 8 kiểu hỏi V-ACT kèm chỉ số câu bằng chứng).
  - **Đề thi thử V-ACT trọn vẹn:** **8 đề thi thử V-ACT đầy đủ (240 câu hoàn toàn mới, không trùng ngân hàng luyện tập)** đúng khung 5–5–5–7–8, đủ rải đều từ Tuần 4 đến hết Tuần 12.
  - **Gói khởi động Pha 2 THPTQG:** **2 đề thi thử THPTQG trọn vẹn (80 câu, chuẩn QĐ 764)** + 4 bộ luyện mẫu cho 4 dạng riêng THPTQG, sẵn sàng nạp thêm gói `LexiVactPackV1` hoặc sinh thêm bằng Gia sư AI sau khi thi xong V-ACT Đợt 1.
- **Nguồn gốc Từ điển tra chạm offline (`offline_glossary`, ~2.500–3.000 mục từ) *(quyết định của người thiết kế)*:** Được tổng hợp và lọc ở bước build bằng script từ **tập dữ liệu từ vựng nguồn mở hợp pháp** (như Wiktionary/Kaikki theo giấy phép CC-BY-SA và danh sách IPA mở), chuẩn hóa về các gốc từ lớp 6–12 & V-ACT để đảm bảo IPA và nghĩa chính xác, kèm mục **"Nguồn dữ liệu & Giấy phép nguồn mở"** ghi công đầy đủ trong phần Cài đặt của app.
- **Kiểm định chất lượng học liệu tự động (Build-time Content QA):** Vì kho V1 rất dày (~1.500 từ + ~640+ câu hỏi + 30 bài đọc), toàn bộ các file seed JSON sẽ được tách theo chuyên đề/chủ đề và chạy qua bộ script kiểm định tự động trước khi đóng gói APK (kiểm tra schema `LexiVactPackV1`, 0 trùng ID, 100% đáp án nằm trong `0..3`, đáp án điền khuyết khớp câu ngữ cảnh, chỉ số câu bằng chứng hợp lệ trong đoạn văn, đủ giải thích cho 4 phương án).

### 6.3. Ràng buộc Môi trường Build APK Trực tiếp trên Thiết bị Android ARM64
Đã kiểm chứng trực tiếp trên máy của người dùng:
- **Có sẵn:** `openjdk-17` và `openjdk-21` (`$PREFIX/lib/jvm/`), `android-sdk` (`platforms/android-35`, `build-tools/34.0.0`), `aapt2`/`aidl`/`apksigner` bản **ARM64 native** đã symlink sẵn vào `build-tools/34.0.0/`, 54 GB dung lượng trống, `gradle` sẵn có qua `pkg`.
- **Cấu hình bắt buộc cho build ARM64 ổn định:**
  - Khai báo `android.aapt2FromMavenOverride=/data/user/0/com.agy/files/usr/bin/aapt2` trong `gradle.properties`.
  - Giới hạn bộ nhớ Gradle tránh tràn RAM điện thoại: `org.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m` và `org.gradle.workers.max=2`.
  - Dùng AGP 8.x (đóng gói và căn chỉnh APK bằng `zipflinger` thuần Java, không gọi binary `zipalign` x86_64 trong `build-tools/34.0.0`).
  - Dùng **KSP** (chạy JVM thuần) cho Room thay vì `kapt` để tối ưu tốc độ và tính ổn định trên ARM64.
  - Bước 0 trong kế hoạch triển khai bắt buộc là **smoke-test build APK tối thiểu** để xác minh 100% chuỗi công cụ Kotlin + Compose + Room + KSP biên dịch ra `.apk` sạch trên máy ARM64 trước khi triển khai các tính năng lớn.
  - Xuất file `.apk` đã ký vào `/storage/emulated/0/Download/LexiVACT-v1.0.apk` để người dùng bấm cài trực tiếp (vì dịch vụ Shizuku `rish` hiện chưa chạy).

---

## 7. Những phần Để lại cho Giai đoạn Lập kế hoạch & Triển khai (Left to Builder)
- Phiên bản chi tiết của Kotlin, AGP, Jetpack Compose BOM, Room, KSP và WorkManager tương thích ổn định nhất với JDK 17/21 và Android SDK 35 trên môi trường ARM64.
- Chi tiết DDL SQL các bảng Room, khóa ngoại và chỉ mục (`@Index`) tối ưu truy vấn hàng đợi SRS/Sổ lỗi.
- Cấu trúc chi tiết các lớp ViewModel, UI State (`StateFlow`), và thành phần Compose tái sử dụng (biểu đồ sparkline vẽ bằng Compose `Canvas`).
- Bộ Unit Test JVM cho các lõi logic không phụ thuộc Android: thuật toán SRS SM-2+, thuật toán soi lỗi gõ Levenshtein, chấm điểm chẩn đoán & phân bổ lộ trình 12 tuần, bộ lọc Sổ lỗi 1–3–7, và trình parse/validate CSV & `LexiVactPackV1`.
- Script kiểm định chất lượng học liệu tự động (build-time seed validator) và pipeline chia nhỏ/tổng hợp từ điển nguồn mở `offline_glossary`.
