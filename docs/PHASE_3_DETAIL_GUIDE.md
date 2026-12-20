# Thuyết minh Chi tiết Phase 3 — Quét & Trích xuất Hóa đơn Tự động (Offline OCR)

> **Tài liệu kỹ thuật nội bộ FinMate AI** · Giải thích chi tiết kiến trúc Phase 3 (`W3-01` → `W3-05`) trước khi triển khai và dùng tham khảo viết báo cáo/slide bảo vệ đồ án.

---

## 1. Bức tranh tổng thể: Phase 3 làm được gì?

Sau khi hoàn thành **Phase 3**, tab **Quét OCR** (`ScanScreen.kt`) chuyển từ khung mockup thành **máy quét hóa đơn 100% Offline** hoạt động ngay cả khi bật **Chế độ máy bay (Airplane Mode)**:

| Thành phần | Trước Phase 3 | Sau Phase 3 |
| :--- | :--- | :--- |
| **Camera & Chọn ảnh** | Chỉ hiện khung mô phỏng tĩnh | **CameraX** preview trực tiếp + bật/tắt đèn Flash + chụp ảnh + **Photo Picker** chọn ảnh từ thư viện |
| **Nhận diện chữ (OCR)** | Chưa có | **Google ML Kit Text Recognition v2 (bản Bundled)** chạy **100% cục bộ**, không cần Internet |
| **Bóc tách số liệu hóa đơn** | Chưa có | **`ReceiptParser`** lọc nhiễu (MST, SĐT, tiền thừa, tiền khách đưa), bóc chuẩn **Tổng tiền**, **Ngày giờ**, **Tên cửa hàng** |
| **Tự gán Danh mục AI** | Chưa nối | Đẩy tên cửa hàng & món hàng sang **`HybridNlpEngine` (Module 2 — `TextCNN .tflite`)** để tự đoán đúng danh mục |
| **Duyệt & Lưu ảnh** | Chưa có | Mở **`ReceiptConfirmSheet`** cho duyệt nhanh 1 chạm + nén JPEG lưu cục bộ + đồng bộ nền lên private bucket **`receipts`** trên Supabase Storage |

---

## 2. Sơ đồ luồng hoạt động trọn vẹn

```mermaid
flowchart TD
    IN1["Nhánh 1: Chụp ảnh bằng CameraX<br/>(có đèn Flash, chạy mượt máy thật)"]
    IN2["Nhánh 2: Chọn ảnh từ Thư viện<br/>(Photo Picker — test ngon trên máy ảo)"]

    OCR["Tầng 1: ReceiptOcrEngine<br/>Google ML Kit Text Recognition v2 (Bundled)<br/>100% Offline (~200-500 ms)"]

    PARSE["Tầng 2: ReceiptParser (Kotlin)<br/>• Lọc bỏ MST, SĐT, Tiền khách đưa, Tiền thừa<br/>• Chấm điểm dòng TỔNG CỘNG / THANH TOÁN / TOTAL<br/>• Bóc ngày dd/MM/yyyy & tên cửa hàng"]

    NLP["Tầng 3: HybridNlpEngine (Module 2)<br/>TextCNN .tflite / Fallback<br/>Đọc tên cửa hàng + món hàng -> Tự gán Danh mục"]

    SHEET["ReceiptConfirmSheet (UI duyệt nhanh)<br/>Xem ảnh nhỏ · Sửa tiền/danh mục/ví/ngày · Xem text OCR thô"]

    SAVE_LOCAL["Lưu Offline-First tức thì<br/>1. Nén JPEG <= 300 KB lưu vào files/receipts/<txId>.jpg<br/>2. Lưu Transaction (source=OCR, syncStatus=PENDING) vào Room DB"]

    SYNC_CLOUD["Đồng bộ nền (khi có mạng)<br/>Upload JPEG lên Supabase Storage:<br/>receipts/<userId>/<txId>.jpg (Private RLS)<br/>& cập nhật receipt_url lên bảng transactions"]

    IN1 & IN2 --> OCR --> PARSE --> NLP --> SHEET --> SAVE_LOCAL --> SYNC_CLOUD
```

---

## 3. Chi tiết 5 mảnh ghép kỹ thuật (`W3-01` → `W3-05`)

1. **`W3-01` — CameraX + ML Kit v2 Bundled:** Dùng `com.google.mlkit:text-recognition:16.0.1` (bản bundled nhúng sẵn model vào APK để chạy được ngay khi bật Airplane Mode, không đòi Google Play tải model) + CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) + quyền `CAMERA`.
2. **`W3-02` — `ReceiptParser` (3 lớp lọc nhiễu hóa đơn Việt Nam):**
   - *Lớp 1 (Blacklist):* Loại bỏ `tiền khách đưa`, `tiền thừa`, `trả lại`, `change`, `MST`, `SĐT`, `hotline`, `số HĐ`, `barcode`.
   - *Lớp 2 (Keyword Priority):* Ưu tiên `TỔNG THANH TOÁN / GRAND TOTAL / PHẢI TRẢ` (100đ) > `TỔNG CỘNG / TỔNG TIỀN / TOTAL` (85đ) > `THÀNH TIỀN / SUBTOTAL` (60đ), hỗ trợ hóa đơn tách nhãn và số thành 2 dòng liên tiếp.
   - *Lớp 3 (Ngày & Thương hiệu):* Bóc ngày `dd/MM/yyyy` / `dd-MM-yyyy` / `yyyy-MM-dd` và tên cửa hàng ở đầu hóa đơn.
3. **`W3-03` — Kết nối liên tầng OCR → Module 2:** Ghép `merchantName + itemHints` đẩy sang `HybridNlpEngine` (`TextCNN .tflite` / `Fallback`) để tự động phân loại danh mục.
4. **`W3-04` — `ScanScreen` thật + `ReceiptConfirmSheet`:** CameraX preview + Flash + chụp + Photo Picker (`PickVisualMedia`) + mẫu test nhanh hóa đơn VN + BottomSheet duyệt nhanh có xem văn bản OCR thô.
5. **`W3-05` — Offline-First Image Store + Supabase Storage (`receipts`):** Nén JPEG (`<= 1280px`, ~150–300 KB) lưu ngay vào `files/receipts/<txId>.jpg` (`receiptUrl = "local:<txId>.jpg"`), đồng bộ nền lên `receipts/<userId>/<txId>.jpg` (Private bucket đã có RLS trong `001_finmate_schema.sql`), và hiển thị ảnh hóa đơn khi mở lại giao dịch trong `AddEditTransactionSheet`.

---

## 4. Danh sách file tạo mới & chỉnh sửa

| Mã | Công việc | File chính |
| :--- | :--- | :--- |
| `W3-01` | Thêm CameraX + ML Kit Bundled + quyền `CAMERA` | `gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml` |
| `W3-02` | `ReceiptParser` + ≥ 12 unit tests mẫu hóa đơn VN | `ai/ocr/ReceiptParser.kt`, `test/.../ai/ocr/ReceiptParserTest.kt` |
| `W3-03` | `ReceiptOcrEngine`, `ReceiptImageStore`, `ScanReceiptUseCase` | `ai/ocr/*`, `domain/usecase/ScanReceiptUseCase.kt`, `AppContainer.kt` |
| `W3-04` | `ScanScreen` thật, `ScanViewModel`, `ReceiptConfirmSheet`, `SettingsSection` | `ui/scan/*`, `FinMateApp.kt`, `SettingsSection.kt` |
| `W3-05` | Upload/tải ảnh Supabase Storage + hiển thị ảnh trong giao dịch | `SupabaseClient.kt`, `SyncEngine.kt`, `AddEditTransactionSheet.kt` |

---

## 5. 5 Câu hỏi Hội đồng hay hỏi về Phase 3

1. **Đảm bảo chạy 100% khi bật Airplane Mode?** → Dùng ML Kit v2 **Bundled** nhúng thẳng model vào APK + `TextCNN .tflite` cục bộ + lưu ảnh tạm offline trong app.
2. **Có bị bóc nhầm "Tiền khách đưa 500k" thành "Tổng cộng 185k"?** → Không, nhờ Blacklist loại trừ dòng tiền khách đưa/tiền thừa + chấm điểm ưu tiên từ khóa tổng thanh toán.
3. **Hóa đơn bị mờ khiến OCR đọc nhầm 1 số thì sao?** → Thiết kế **Human-in-the-Loop**: luôn hiện `ReceiptConfirmSheet` kèm ảnh chụp & text OCR thô để người dùng kiểm tra và sửa trong 1 chạm trước khi lưu.
4. **Hóa đơn in nhiệt bị mờ dấu tiếng Việt?** → ML Kit Latin đọc tốt chữ Việt và cả `ReceiptParser` lẫn `TextCNN` (train kèm 20% dữ liệu không dấu) đều xử lý mượt chữ thiếu dấu.
5. **Ảnh hóa đơn trên Cloud có an toàn không?** → Private bucket `receipts` (`public = FALSE`) với RLS theo `auth.uid()`, user khác tuyệt đối không truy cập được.
