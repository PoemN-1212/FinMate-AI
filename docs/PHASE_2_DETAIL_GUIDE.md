# Báo cáo Chi tiết Phase 2 — Edge AI Fast Path & Knowledge Distillation

> **Tài liệu kỹ thuật nội bộ FinMate AI** · Dùng để nắm rõ kiến trúc Phase 2 trước khi triển khai, phân công nhóm và tham khảo viết báo cáo/slide bảo vệ đồ án.

---

## 1. Bức tranh tổng thể: Phase 2 biến đổi app như thế nào?

Hiện tại (sau khi hoàn thành Đợt 1), tab **Trợ lý AI** (`ChatViewModel.kt`) mới chỉ lưu tin nhắn vào Room DB và trả về câu thông báo mẫu.

Sau khi hoàn thành **Phase 2**, tab Trợ lý AI sẽ trở thành **bộ não nhập liệu và truy vấn tài chính 100% Offline (Fast Path)** — hoạt động ngay cả khi điện thoại bật **Chế độ máy bay (Airplane Mode)** với độ trễ `< 10 ms`:

| Tình huống sử dụng | Trước Phase 2 (Đợt 1) | Sau Phase 2 (Đợt 2) |
| :--- | :--- | :--- |
| Nhắn *"sáng ăn bún bò 45k"* hoặc bấm Mic nói | Chỉ lưu text, không tạo giao dịch | Tự hiểu **Chi tiêu · Ăn uống · 45.000đ**, tạo ngay giao dịch trong Room (và sync Supabase khi có mạng), trả lời xác nhận + nút **Chỉnh sửa** |
| Nhắn *"nhận lương 12tr5"* | Không hiểu | Tự hiểu **Thu nhập · 12.500.000đ**, cộng thẳng vào ví mặc định |
| Nhắn *"tháng này ăn uống hết bao nhiêu?"* | Không trả lời được | Chạy câu lệnh **SQL `SUM` trên Room DB**, trả về con số **chính xác 100% (0% bịa số liệu)**, khớp tuyệt đối màn Tổng quan |
| Nhắn *"hôm qua tiêu những gì?"* | Không trả lời được | Lọc đúng khoảng thời gian `YESTERDAY`, tổng hợp theo danh mục |
| Nhắn *"tháng này tôi tiêu hoang mục nào? lập kế hoạch tiết kiệm"* | Không phân biệt được | Nhận diện `intent = ADVICE_REQUEST` → chuyển sang nhánh **Phân tích / Tư vấn** (nối trực tiếp vào Slow Path ở Phase 4) |

> **Nguyên tắc vàng của Fast Path:** AI **không bao giờ tự bịa phép cộng/trừ**. AI chỉ làm đúng việc nó giỏi nhất là **đọc hiểu câu tiếng Việt tự nhiên** (xác định ý định & danh mục), còn bóc số tiền giao cho **Regex** và thống kê giao cho **SQLite (Room)** tính chính xác tuyệt đối.

---

## 2. Sơ đồ luồng hoạt động bên trong Phase 2

```mermaid
flowchart TD
    IN["Người dùng gõ text hoặc nói (Mic vi-VN)<br/>VD: 'Sáng nay ăn bún bò 45k'"]

    subgraph L1["Tầng 1: Trích xuất có cấu trúc (Kotlin Regex)"]
        P1["VietnameseAmountParser"]
        P1A["amount = 45000"]
        P1B["timeRange = TODAY"]
        P1C["cleanNote = 'Đi ăn bún bò'"]
        P1 --> P1A & P1B & P1C
    end

    subgraph L2["Tầng 2: Phân loại Ngôn ngữ (HybridNlpEngine)"]
        C0{"Có file .tflite<br/>trong assets/models/?"}
        C1["TfliteIntentClassifier<br/>TextCNN ~3 MB + vocab.json<br/>(< 10 ms trên CPU)"]
        C2["KeywordFallbackClassifier<br/>Luật từ khóa & viết tắt VN<br/>(Dự phòng chạy ngay)"]
        OUT2["intent + category + confidence + latencyMs"]
        C0 -- "Có" --> C1 --> OUT2
        C0 -- "Chưa có" --> C2 --> OUT2
    end

    subgraph L3["Tầng 3: Định tuyến Nghiệp vụ (ProcessChatInputUseCase)"]
        R{"intent là gì?"}
        A1["LOG_EXPENSE / LOG_INCOME<br/>Lưu Transaction (source=CHAT)<br/>vào Room DB -> Sync PENDING"]
        A2["QUERY_SUMMARY<br/>Chạy SQL SUM / GROUP BY<br/>trên Room DB (0% bịa số)"]
        A3["ADVICE_REQUEST<br/>Tổng hợp dữ liệu & chuyển<br/>nhánh Tư vấn (Slow Path)"]
        R --> A1 & A2 & A3
    end

    IN --> L1
    IN --> L2
    L1 --> L3
    L2 --> L3
    L3 --> UI["Cập nhật bong bóng Chat + Badge 'TFLite · 4.2 ms · 94%' + Nút Chỉnh sửa"]
```

---

## 3. Giải thích chi tiết 4 mảnh ghép kỹ thuật

### Mảnh ghép 1: Bộ bóc tách tiếng Việt `VietnameseAmountParser` (Regex)

Mạng nơ-ron phân loại (`TextCNN`) chỉ xuất nhãn hữu hạn, nên việc bóc số tiền, thời gian và ghi chú giao cho Regex viết bằng Kotlin (chạy `< 0.5 ms`):

| Nhóm dữ liệu | Các cách nói/viết tiếng Việt được hỗ trợ | Kết quả bóc tách |
| :--- | :--- | :--- |
| **Tiền viết tắt `k` / `nghìn`** | `45k`, `45K`, `45.5k`, `45k5`, `45 nghìn`, `45 ngàn` | `45000`, `45500` |
| **Tiền triệu / `tr` / `củ`** | `1tr2`, `1tr25`, `1.5tr`, `1,5 triệu`, `2 củ`, `2 củ rưỡi`, `1m2` | `1200000`, `1250000`, `1500000`, `2500000` |
| **Tiền đầy đủ** | `250.000đ`, `250,000 vnd`, `1.200.000`, `50000` | `250000`, `1200000`, `50000` |
| **Tiền trăm** | `2 trăm`, `2 trăm rưỡi`, `500k` | `200000`, `250000`, `500000` |
| **Mốc thời gian (`TimeRange`)** | `hôm nay / sáng nay` → `TODAY`; `hôm qua / tối qua` → `YESTERDAY`; `tuần này` → `THIS_WEEK`; `tháng này / tháng trước / tháng X` → khoảng ngày tương ứng | `[startMillis, endMillis]` |
| **Ghi chú sạch (`cleanNote`)** | Cắt số tiền & từ thời gian khỏi `"Sáng nay đi ăn bún bò 45k"` | `"Đi ăn bún bò"` |

---

### Mảnh ghép 2: Bộ não AI Chưng cất `TextCNN` & Cơ chế `HybridNlpEngine`

#### 2.1. Knowledge Distillation (Chưng cất Tri thức)
- **Teacher (`PhoBERT-base`, ~540 MB):** Fine-tune trên Kaggle (GPU T4 miễn phí) với tập **3.000–5.000 câu tiếng Việt** (đủ tiếng lóng, viết tắt `cf`, `ts`, `bhx`, `grab`...).
- **Student (`TextCNN`, ~3 MB):** Mạng 1D-CNN đa kích thước kernel (`2, 3, 4`), nhẹ hơn Teacher ~180 lần, suy luận `< 10 ms` trên CPU điện thoại.
- **Hàm mất mát Response-Based KD:**

$$\mathcal{L}_{\text{total}} = \alpha \cdot \mathcal{L}_{\text{CE}}\big(y_{\text{true}},\, p_S\big) + (1 - \alpha) \cdot T^2 \cdot \mathcal{L}_{\text{KL}}\!\left(\sigma\!\left(\frac{z_T}{T}\right) \,\Big\|\, \sigma\!\left(\frac{z_S}{T}\right)\right)$$

Trong đó $z_T, z_S$ là logits của Teacher và Student, $T$ là nhiệt độ làm mềm ($T \approx 3.0$), $\alpha \approx 0.3\text{–}0.5$. Bài toán Multi-Task tính tổng loss cho cả 2 đầu ra: $\mathcal{L} = \mathcal{L}_{\text{intent}} + \mathcal{L}_{\text{category}}$.

#### 2.2. Hợp đồng dữ liệu Python (Kaggle) ↔ Android (Kotlin)
- Tiền xử lý đồng nhất 100%: `lowercase` → thay số tiền thành `<NUM>` → tách từ theo khoảng trắng → tra `word2idx` trong `assets/models/vocab.json` → đệm/cắt về `max_len = 32` (`Int32[1, 32]`).
- Đầu ra `.tflite`:
  - `intent_probs`: `Float32[1, 4]` → `["LOG_EXPENSE", "LOG_INCOME", "QUERY_SUMMARY", "ADVICE_REQUEST"]`
  - `category_probs`: `Float32[1, 9]` → `["AN_UONG", "DI_CHUYEN", "MUA_SAM", "HOA_DON", "GIAI_TRI", "HOC_TAP", "SUC_KHOE", "THU_NHAP", "KHAC"]`

#### 2.3. Cơ chế tự chuyển đổi `HybridNlpEngine`
- Chưa thả file `.tflite` → tự động chạy **`KeywordFallbackClassifier`** (app hoạt động mượt ngay từ đầu).
- Đã thả `finmate_textcnn.tflite` + `vocab.json` vào `app/src/main/assets/models/` → tự động chuyển sang **`TfliteIntentClassifier` (LiteRT)** và đo `latencyMs` thật trên thiết bị.

---

### Mảnh ghép 3: Định tuyến & Truy vấn SQL `0% bịa số liệu`

1. **`QueryFinancialSummaryUseCase`:** Truy vấn `SUM` / `GROUP BY` trên Room DB theo `userId`, `category?`, `[startMillis, endMillis]`, loại trừ `TRANSFER`, so sánh kèm hạn mức ngân sách tháng.
2. **`ProcessChatInputUseCase`:**
   - `LOG_EXPENSE` / `LOG_INCOME`: tạo giao dịch thật (`source = CHAT`, `syncStatus = PENDING`), gắn `linkedTransactionId` vào tin nhắn Bot; nếu người dùng quên nhập số tiền thì nhắc khéo thay vì tạo giao dịch `0đ`.
   - `QUERY_SUMMARY`: gọi `QueryFinancialSummaryUseCase`, trả số liệu khớp 100% Dashboard.
   - `ADVICE_REQUEST`: phân tích nhanh dựa trên `FinancialAnalyticsEngine` (sẵn sàng cắm Local SLM ở Phase 4).

---

### Mảnh ghép 4: Nâng cấp `ChatScreen`, Giọng nói `vi-VN` & Cài đặt AI

1. **Nút Mic (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, `vi-VN`):** Nói tiếng Việt tự nhiên → chuyển thành văn bản → ghi giao dịch / hỏi thống kê tự động.
2. **Bong bóng Chat nâng cấp:** Hiển thị badge tốc độ (`TextCNN · 4.2 ms · 94%` hoặc `Fallback · 0.4 ms`) + nút **Chỉnh sửa** mở ngay `AddEditTransactionSheet` cho giao dịch vừa ghi.
3. **Thẻ Edge AI Fast Path trong `SettingsSection`:** Báo trạng thái model (`Đã nạp .tflite` / `Fallback`) + nút chạy thử benchmark tốc độ trên thiết bị thật.

---

## 4. Quy trình huấn luyện trên Kaggle (`ml/`)

```mermaid
flowchart LR
    S1["1. dataset_generator.py<br/>Sinh 4.000+ câu VN"]
    S2["2. Fine-tune PhoBERT-base<br/>(Teacher ~540 MB)"]
    S3["3. Train TextCNN không KD<br/>(Mốc đối chiếu)"]
    S4["4. Train TextCNN + KD<br/>(KL-Div + CE)"]
    S5["5. Export finmate_textcnn.tflite<br/>+ vocab.json"]
    S6["6. Copy vào<br/>app/src/main/assets/models/"]

    S1 --> S2 --> S4 --> S5 --> S6
    S1 --> S3 --> S5
```

---

## 5. Lộ trình file cần tạo & sửa (`W2-01` → `W2-06`)

| Mã | Nội dung | File chính |
| :--- | :--- | :--- |
| `W2-01` | Thêm LiteRT (`com.google.ai.edge.litert:litert`) + `noCompress += "tflite"` | `gradle/libs.versions.toml`, `app/build.gradle.kts` |
| `W2-02` | `VietnameseAmountParser` + ≥ 25 unit tests | `ai/nlp/VietnameseAmountParser.kt`, `VietnameseAmountParserTest.kt` |
| `W2-03` | `IntentCategoryClassifier`, `VocabTokenizer`, `KeywordFallbackClassifier`, `TfliteIntentClassifier`, `HybridNlpEngine` + tests | `ai/nlp/*`, `HybridNlpEngineTest.kt` |
| `W2-04` | `QueryFinancialSummaryUseCase`, `ProcessChatInputUseCase`, mở rộng DAO/Repository | `domain/usecase/*`, `Daos.kt`, `FinanceRepository.kt`, `AppContainer.kt` |
| `W2-05` | Nâng cấp `ChatScreen` + `ChatViewModel` + Mic `vi-VN` + `SettingsSection` | `ui/chat/*`, `ui/ledger/SettingsSection.kt`, `ui/navigation/FinMateApp.kt` |
| `W2-06` | Bộ code Kaggle sinh dataset, train KD & export `.tflite` | `ml/dataset_generator.py`, `ml/finmate_kd_train.ipynb`, `ml/README.md` |

---

## 6. 5 Câu hỏi Hội đồng hay hỏi về Phase 2

1. **Sao không gọi ChatGPT/Gemini API?** → Riêng tư tài chính tuyệt đối, 0 đồng chi phí API, chạy 100% offline kể cả bật Airplane Mode, độ trễ `< 10 ms`.
2. **Model nhỏ 3 MB có bịa/tính sai tiền không?** → Không: AI chỉ đoán `intent`/`category`; Regex bóc số tiền và SQLite tính `SUM`/`GROUP BY` chuẩn 100%.
3. **Chứng minh Knowledge Distillation hiệu quả bằng cách nào?** → So sánh thực nghiệm 3 mốc trên cùng tập Test (`PhoBERT-base` vs `TextCNN` không KD vs `TextCNN` + KD) theo **Macro-F1**, **MB**, **ms**.
4. **Model đoán sai danh mục thì sao?** → Bong bóng xác nhận có nút **Chỉnh sửa** 1 chạm mở ngay form giao dịch vừa lưu.
5. **Sao chọn `TextCNN` thay vì `MobileBERT`?** → Câu ghi chép tài chính rất ngắn (3–12 từ); `TextCNN` bắt n-gram cực tốt, chỉ ~3 MB và tra từ điển `vocab.json` siêu nhanh không cần BPE tokenizer nặng.
