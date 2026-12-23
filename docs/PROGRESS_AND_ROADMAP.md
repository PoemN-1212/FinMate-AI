# Báo cáo Tiến độ & Lộ trình Phát triển — FINMATE AI

> **Ngày cập nhật:** 24/12/2026  
> **Repository GitHub:** https://github.com/PoemN-1212/FinMate-AI.git  
> **Tên ứng dụng:** **FinMate** (`com.example.pjmobile`)  
> **Supabase Project:** `finmate-ai` (`https://xjsthfvrauvkfkxcxpma.supabase.co`)  
> **Quy mô mã nguồn:** 81 file Kotlin chính + 9 file Unit Test (**85/85 tests pass**), Room DB v5

---

## Tóm tắt Tiến độ Tổng thể

```mermaid
flowchart LR
    W1["Đợt 1: Nền tảng & App chuẩn — 100%"]
    W2["Đợt 2: Edge AI Fast Path & Kaggle KD — 100%"]
    W3["Đợt 3: Offline OCR & Storage — 100%"]
    W4["Đợt 4: Local SLM On-Device RAG — 100%"]
    W5["Đợt 5 & 6: R8 Release & App thật — 100%"]
    W7["Đợt 7: Tính năng khác biệt & AI Goal Coach — 100%"]

    W1 --> W2 --> W3 --> W4 --> W5 --> W7
```

| Hạng mục | Trạng thái | Tỷ lệ | Ghi chú |
| :--- | :--- | :---: | :--- |
| Môi trường dev, CLI, SDK, AVD, GitHub | Hoàn thành | 100% | Đã push `main` (`901c34a`) |
| Logo Ngọc Trai (Pearl Snowflake Wallet) & Adaptive Icons | Hoàn thành | 100% | Viên ngọc trai xà cừ khắc bông tuyết nằm giữa chiếc ví trắng đội mũ Noel; đủ 5 mật độ + 1024px |
| Supabase Cloud (DB + RLS + RBAC + Storage + Fix `PGRST102`) | Hoàn thành | 100% | Đã vá lỗi đồng bộ `serializeNulls()`, auto-sync realtime (~700ms), `002_phase6_debts_and_personal_nlp.sql` |
| Đợt 1A — Offline-First Room + Sync + Auth + Admin | Hoàn thành | 100% | Build xanh, 0 warning |
| Đợt 1B — Đa ví, Goals, Recurring, Calendar, PIN, Analytics | Hoàn thành | 100% | Đã verify đăng nhập & sync trên máy ảo |
| Đợt 2 — Fast-Path NLP (`TextCNN` + Regex + Voice + Kaggle) | Hoàn thành | 100% | `finmate_textcnn.tflite` (`1.30 MB`, Intent F1 `0.9762`, Category F1 `0.8826`, `3.5–6.4 ms` Android) |
| Đợt 3 — Offline Receipt OCR + **Line-Item OCR tách từng món** | Hoàn thành | 100% | CameraX + ML Kit v2 Bundled + `ReceiptParser` tách từng món & cho chọn lưu gộp hoặc tách lưu N giao dịch |
| Đợt 4 — Slow-Path Local SLM (MediaPipe + On-Device RAG) | Hoàn thành | 100% | MediaPipe `tasks-genai:0.10.27` + On-Device RAG JSON + SAF nạp/gỡ model ngoài + Fallback 0% bịa số |
| Đợt 5 & 6 — Nâng cấp chuẩn App thương mại + Edge AI tự học | Hoàn thành | 100% | R8 Release, **On-Device Personalization**, **Sổ Nợ & Split Bill**, **Notifications + WorkManager**, **Xuất PDF tháng**, **Home Screen Widget**, **Chuyển giao diện Noel/Sáng/Tối** |
| Đợt 7 — Tính năng khác biệt, **Action Agent** & **Admin Portal** | Hoàn thành | 100% | **Offline AI Action Agent** (Chat tự tạo Sổ nợ, Ngân sách, Mục tiêu, Định kỳ, Chuyển ví + Hội thoại kiến thức), **Ví Ngân hàng ↔ VietQR Privacy-First** (QR tĩnh/động & chuyển nhanh nhiều ví), **Zero-Tap Bank Auto-Logging**, **Radar Hành vi & AI Goal Coach**, **Admin Portal có biểu đồ Donut/Bar & tách sạch khỏi User thường**, đổi tên **FinMate** & sửa IME bàn phím Chat |

---

## Phần I — Chi tiết những gì đã hoàn thành

### 1.1. Môi trường & Công cụ phát triển
- Cài đặt & kích hoạt plugin **Android CLI** (`android-cli-plugin`) và bộ lệnh **`android` CLI `1.1.17205650`**.
- Thiết lập biến môi trường User trên Windows:
  - `ANDROID_HOME = D:\Mobile`
  - `JAVA_HOME = D:\Androi Studio\jbr` (OpenJDK `21.0.10`)
  - Thêm `D:\Mobile\platform-tools` và `C:\Users\Thai Le\AppData\AndroidCLI` vào `PATH`.
- Cài đặt plugin **Supabase** chính thức trong Antigravity.
- Cấu hình Toolchain project chuẩn: **AGP `9.3.3`**, **Gradle `9.5.0`**, **Kotlin `2.2.10`** (built-in Kotlin của AGP 9), **Compose BOM `2026.02.01`**, **KSP `2.3.16`**, **Room `2.8.5`**, **Navigation Compose `2.10.2`**, **WorkManager `2.10.1`**, **Biometric `1.1.0`**, **OkHttp `4.12.0`**, **Gson `2.12.1`**, `compileSdk = 37.1`, `minSdk = 24`, `targetSdk = 36`.
- Khởi tạo Git, cập nhật `.gitignore` (chặn `build/`, `.gradle/`, `.kotlin/`, `local.properties`, file workspace IDE), xóa thư mục `backend/` XAMPP cũ để tránh nhầm lẫn, viết `README.md` và đẩy lên GitHub.

### 1.2. Quyết định kiến trúc cuối cùng
Từ 3 phương án (SQLite thuần → MySQL/XAMPP thuần → **Offline-First + Cloud Sync**), dự án đã chốt **kiến trúc chuẩn ứng dụng thương mại (Offline-First Dual-DB)**:
- **Room (SQLite) trên thiết bị** là nguồn dữ liệu chính (Single Source of Truth) cho UI: thao tác tức thì (`< 10 ms`), chạy được cả khi mất mạng / bật Airplane Mode.
- **Supabase Cloud (PostgreSQL + Auth + Storage)** là nơi lưu trữ tập trung & đồng bộ đa thiết bị qua **HTTPS** (dùng `Publishable Key`, **không** nhúng `service_role` key vào APK).
- **Delta Sync Engine + `WorkManager`**: mỗi bản ghi dùng **`UUID`**, có `syncStatus` (`SYNCED` / `PENDING` / `FAILED`), `updatedAt`, và xóa mềm `deletedAt`; xung đột xử lý theo **Last-Write-Wins** (`updatedAt` mới hơn thắng).
- **3 Module Edge AI** (Đợt 2–4) vẫn suy luận **100% cục bộ trên thiết bị** (không gọi OpenAI/Gemini API trả phí).

### 1.3. Hạ tầng Cloud Supabase (`supabase/migrations/001_finmate_schema.sql`)
- **8 bảng trong schema `public`** (tất cả đều bật **Row Level Security**, có `GRANT` tường minh cho `authenticated`, tối ưu `(SELECT auth.uid())` và đánh index đầy đủ):
  1. `profiles` (`id`, `full_name`, `email`, `role` `USER|ADMIN`, `status` `ACTIVE|LOCKED`, `last_login_at`, `created_at`, `updated_at`) — kèm trigger `on_auth_user_created` tự tạo profile và **ép cứng `role = 'USER'`** (chặn tự nâng quyền).
  2. `wallets` (Tiền mặt, Ngân hàng, Ví điện tử, Thẻ tín dụng).
  3. `transactions` (`EXPENSE`, `INCOME`, `TRANSFER`, `wallet_id`, `to_wallet_id`, `amount BIGINT`, `source`, `receipt_url`).
  4. `budgets` (partial unique index theo `(user_id, category, month_year) WHERE deleted_at IS NULL`).
  5. `saving_goals` (mục tiêu tiết kiệm, tiến độ, hạn hoàn thành).
  6. `recurring_rules` (lịch định kỳ `DAILY|WEEKLY|MONTHLY|YEARLY`).
  7. `chat_messages` (lịch sử chat Trợ lý AI + `linked_transaction_id` + `metadata`).
  8. `audit_logs` (nhật ký bảo mật cho Admin Console).
- **Schema `private` (không expose ra PostgREST):**
  - `private.user_security`: lưu `security_question` và `security_answer_hash` (băm `bcrypt` bằng `pgcrypto`), ngay cả REST query của chính user cũng không đọc được hash.
  - Hàm helper `private.is_active_user()` (chặn ngay tài khoản `LOCKED` ở cấp Postgres RLS) và `private.is_admin()`.
- **8 hàm RPC bảo mật** (`SET search_path = ''`): `set_my_security_question`, `get_security_question`, `reset_password_with_security_answer`, `promote_first_admin_if_none`, `admin_get_dashboard_stats`, `admin_list_users`, `admin_set_user_status` (khóa tài khoản tự xóa `auth.sessions`), `admin_set_user_role`.
- **Storage bucket `receipts`**: private, giới hạn 5 MB (`jpeg/png/webp`), cô lập theo thư mục `auth.uid()` cho Đợt 3 OCR.
- Đã tắt **Confirm email** (`mailer_autoconfirm = True`) trên Supabase Dashboard.

### 1.4. Ứng dụng Android — Full Đợt 1
| Phân hệ | Tính năng đã làm | File chính |
| :--- | :--- | :--- |
| **Theme & Thương hiệu** | Bảng màu Emerald/Slate Fintech (Sáng/Tối/Hệ thống), logo riêng & Adaptive Icons, đồng bộ màu icon thanh trạng thái | `ui/theme/*`, `res/mipmap-*`, `res/drawable-nodpi/ic_finmate_logo.png`, `docs/finmate_logo_1024.png` |
| **Domain & Security** | 9 danh mục chuẩn NLP, UUID models, `CurrencyFormatter`, `DateTimeUtils` (tương thích `minSdk 24`), `PinHasher` (`PBKDF2WithHmacSHA256` + salt ngẫu nhiên) | `domain/model/*`, `domain/util/*`, `domain/security/PinHasher.kt` |
| **On-Device Analytics** | Điểm Sức khỏe Tài chính (0–100), dự báo Burn-Rate / Safe-to-Spend, phát hiện chi tiêu đột biến (Z-score) & trùng lặp (< 5 phút), chuỗi ngày ghi chép (Streak & huy hiệu) | `domain/analytics/FinancialAnalyticsEngine.kt` |
| **Offline-First & Sync** | Room DB v2 (6 entity + 6 DAO + exported schema `2.json`), `SupabaseClient` (HTTPS + auto refresh token), `SyncEngine` (Push/Pull LWW), `FinMateSyncWorker` | `data/local/*`, `data/remote/*`, `data/sync/*` |
| **Xác thực & Tài khoản** | Đăng nhập, Đăng ký (độ mạnh mật khẩu + câu hỏi bảo mật), Quên mật khẩu 2 bước, Tài khoản demo (`demo@finmate.app` / `Demo@1234`), Nhớ phiên (mở app được khi offline), Đổi tên, Đổi mật khẩu, Đăng xuất | `ui/auth/*`, `data/repository/AuthRepository.kt` |
| **Khóa ứng dụng** | Bàn phím PIN 4 số + `BiometricPrompt` (vân tay/khuôn mặt) | `ui/security/AppLockScreen.kt`, `MainActivity.kt` (`FragmentActivity`) |
| **Admin Console (RBAC)** | Tổng quan KPI hệ thống, tìm/lọc user, Khóa/Mở khóa, Đổi vai trò `USER ↔ ADMIN`, xem Audit Log (bảo vệ quyền riêng tư: Admin không đọc ghi chú cá nhân), nút kích hoạt Admin đầu tiên | `ui/admin/*`, `data/repository/AdminRepository.kt` |
| **4 Tab giao diện chính** | **Tổng quan** (Sync pill, thẻ số dư ẩn/hiện, dải Đa ví, Sức khỏe tài chính, cảnh báo bất thường, Donut & Bar chart Canvas, cảnh báo ngân sách, 5 GD gần nhất); **Trợ lý AI** (lưu Room, chip gợi ý); **Quét OCR** (khung chờ Đợt 3); **Sổ & Mục** (4 mục con: *Sổ* có tìm/lọc/Lịch, *Ngân sách* + chép tháng trước, *Kế hoạch* gồm Ví/Mục tiêu/Định kỳ, *Cài đặt* + Xuất/Nhập CSV + Nạp dữ liệu mẫu) | `ui/dashboard/*`, `ui/chat/*`, `ui/scan/*`, `ui/ledger/*`, `ui/components/*`, `ui/navigation/FinMateApp.kt` |

### 1.5. Các lỗi đã phát hiện & xử lý triệt để
1. **`compileSdk` thiếu bản 37:** Các thư viện mặc định (`core-ktx:1.19.1`, `lifecycle-runtime-compose:2.11.0`) yêu cầu `compileSdk >= 37` → đã nâng từ `release(36)` lên `release(37)` (`minorApiLevel = 1`).
2. **Trùng tài nguyên icon `.webp` cũ:** Đã xóa toàn bộ 10 file `ic_launcher*.webp` mặc định sau khi xuất logo PNG mới.
3. **Lỗi đọc JSON đăng nhập Supabase (`cannot be cast to java.lang.Void`):** Do Kotlin suy luận `T = Nothing` khi gọi `gson.fromJson(raw, responseType)` với `Type` → đã tách `parseJson<T>` và truyền rõ `gson.fromJson<T>(raw, responseType)` trong `SupabaseClient.kt`, kèm unit test hồi quy.
4. **Warning deprecation:** Đã xử lý sạch (`Icons.AutoMirrored.Rounded.*`, `ExposedDropdownMenuAnchorType`) → build hiện tại **0 warning Kotlin**.

### 1.6. Trạng thái kiểm chứng
- **Đã xác minh tự động:**
  - `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` → **`BUILD SUCCESSFUL`** (42s), **0 lỗi, 0 warning**.
  - **9/9 unit tests passed** (`FinMateCoreUnitTest`: 8, `ExampleUnitTest`: 1).
  - Test đăng nhập thật tài khoản demo trên máy ảo **`Pixel_10_Pro_XL` (`android-37.2`)**: tạo 3 ví mặc định, đồng bộ lên Supabase thành công (`Đã đồng bộ`), **0 crash** trong `logcat`.
- **Chưa kiểm thử tay trên thiết bị (nên test sớm):**
  - Bật **Airplane Mode** → thêm/sửa/xóa giao dịch → tắt Airplane Mode → xác nhận `WorkManager` tự đẩy lên bảng Supabase.
  - Luồng **Admin Console** với 2 tài khoản thật (kích hoạt Admin đầu tiên, khóa tài khoản thứ 2, kiểm tra bị chặn đăng nhập, xem `audit_logs`).
  - Luồng **Quên mật khẩu** (`reset_password_with_security_answer`) với tài khoản tự đăng ký mới.
  - Bật **PIN 4 số + Biometric**, đóng hẳn app rồi mở lại.
  - **Xuất / Nhập CSV** qua trình chọn file Android.

---

## Phần II — Lộ trình chi tiết các việc cần làm trong tương lai

### Đợt 2 — Edge AI Fast Path + Giọng nói + Pipeline Kaggle KD *(Trọng tâm kỹ thuật)*

**Mục tiêu:** Nhắn tin hoặc nói tiếng Việt (kể cả khi bật Airplane Mode) → tự động trích xuất số tiền/thời gian, phân loại `intent` + `category` trong `< 10 ms` bằng `TextCNN` (`.tflite` ~3 MB), lưu giao dịch vào Room hoặc truy vấn SQL trả về số liệu chính xác 100%.

| Mã | Công việc | Thư mục / File dự kiến | Tiêu chí hoàn thành (Done) |
| :--- | :--- | :--- | :--- |
| `W2-01` | Thêm dependency LiteRT / TFLite (`com.google.ai.edge.litert:litert`) & cấu hình `androidResources { noCompress += "tflite" }` | `gradle/libs.versions.toml`, `app/build.gradle.kts` | Gradle sync & build sạch, không nén file `.tflite` |
| `W2-02` | Viết `VietnameseAmountParser` (Regex số tiền & thời gian VN: `45k`, `1tr2`, `1.5tr`, `250.000đ`, `2 củ rưỡi`, `30 nghìn`, `hôm nay`, `hôm qua`, `tuần này`, `tháng trước`, `tháng X`, và tách `cleanNote`) | `app/src/main/java/.../ai/nlp/VietnameseAmountParser.kt` + Unit Test | Pass >= 25 test case (tiền, thời gian, viết tắt, ghi chú) |
| `W2-03` | Viết `IntentCategoryClassifier` interface, `KeywordFallbackClassifier` (phủ từ viết tắt `cf`, `ts`, `bhx`, `grab`, `xăng`...), `TfliteIntentClassifier` (đọc `assets/models/finmate_textcnn.tflite` + `vocab.json`, đo `latencyMs`), và `HybridNlpEngine` (tự chọn TFLite nếu có, ngược lại dùng Fallback) | `app/src/main/java/.../ai/nlp/*` + Unit Test | Chạy mượt ngay cả khi chưa có file `.tflite`; trả về `intent`, `category`, `confidence`, `latencyMs`, `engine` |
| `W2-04` | Viết `QueryFinancialSummaryUseCase` (chạy SQL `SUM`/`GROUP BY` trên Room DB theo `category` + `TimeRange`, 0% bịa số liệu) & `ProcessChatInputUseCase` (định tuyến `LOG_EXPENSE`, `LOG_INCOME`, `QUERY_SUMMARY`, `ADVICE_REQUEST`) | `app/src/main/java/.../domain/usecase/*` | `LOG_*` tạo giao dịch thật (`source = CHAT`) & gắn `linkedTransactionId`; `QUERY_SUMMARY` khớp 100% Dashboard |
| `W2-05` | Nâng cấp `ChatScreen` & `ChatViewModel`: nối `ProcessChatInputUseCase`, hiển thị badge `TFLite · 4.2 ms · 94%` / `Fallback`, nút **Mic nhập giọng nói tiếng Việt** (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, `vi-VN`), nút **"AI Tư vấn"**, và cập nhật trạng thái Fast Path trong `SettingsSection` | `ui/chat/*`, `ui/ledger/SettingsSection.kt` | Gõ & nói câu mẫu đều ghi/hỏi được; bấm "Chỉnh sửa giao dịch" trong chat mở đúng BottomSheet |
| `W2-06` | Viết pipeline huấn luyện Kaggle: sinh dataset 3.000–5.000 câu tiếng Việt (đủ 4 intent × 9 category + tiếng lóng/viết tắt), fine-tune `PhoBERT-base` Teacher, train `TextCNN` Student (không KD & có KD KL-Divergence với nhiệt độ `T` + Cross-Entropy), export `finmate_textcnn.tflite` + `vocab.json` | `ml/dataset_generator.py`, `ml/finmate_kd_train.ipynb`, `ml/README.md` | Chạy được trên Kaggle GPU T4 miễn phí; xuất ra `finmate_textcnn.tflite` (~3 MB) + `vocab.json` + bảng Macro-F1 |

**Hợp đồng `vocab.json` thống nhất giữa `ml/` (Python) và Android (Kotlin):**
```json
{
  "max_len": 32,
  "pad_token": "<PAD>",
  "unk_token": "<UNK>",
  "word2idx": { "<PAD>": 0, "<UNK>": 1, "ăn": 2, "bún": 3 },
  "intent_labels": ["LOG_EXPENSE", "LOG_INCOME", "QUERY_SUMMARY", "ADVICE_REQUEST"],
  "category_labels": ["AN_UONG", "DI_CHUYEN", "MUA_SAM", "HOA_DON", "GIAI_TRI", "HOC_TAP", "SUC_KHOE", "THU_NHAP", "KHAC"]
}
```

---

### Đợt 3 — Offline Receipt OCR + Lưu ảnh lên Supabase Storage

**Mục tiêu:** Chụp hóa đơn hoặc chọn ảnh từ thư viện → nhận diện chữ **100% offline** bằng ML Kit v2 → bóc tổng tiền, ngày, tên cửa hàng → đẩy sang `HybridNlpEngine` gán danh mục → hiện BottomSheet xác nhận lưu (kèm upload ảnh nền lên Supabase Storage bucket `receipts` khi có mạng).

| Mã | Công việc | Thư mục / File dự kiến | Tiêu chí hoàn thành (Done) |
| :--- | :--- | :--- | :--- |
| `W3-01` | Thêm dependency CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) & `com.google.mlkit:text-recognition` (bản bundled để chạy được khi bật Airplane Mode) + quyền `CAMERA` | `gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml` | Build sạch, chạy offline không đòi tải model Google Play |
| `W3-02` | Viết `ReceiptParser` (ưu tiên `TỔNG CỘNG`, `TỔNG TIỀN`, `THANH TOÁN`, `TOTAL`, `GRAND TOTAL`; loại trừ `TIỀN KHÁCH ĐƯA`, `TIỀN THỪA`, `CHANGE`, SĐT/MST; bóc ngày `dd/MM/yyyy`; lấy tên cửa hàng 2–3 dòng đầu) | `app/src/main/java/.../ai/ocr/ReceiptParser.kt` + Unit Test | Pass >= 10 mẫu text hóa đơn siêu thị/quán ăn VN |
| `W3-03` | Viết `ReceiptOcrEngine` bọc ML Kit `TextRecognition.getClient(...)` (suspend `InputImage -> String`) | `app/src/main/java/.../ai/ocr/ReceiptOcrEngine.kt` | Trả về văn bản thô từ `Uri` hoặc `ImageProxy` |
| `W3-04` | Hoàn thiện `ScanScreen` (xin quyền Camera, preview CameraX, bật/tắt flash, nút chụp, nút **Chọn ảnh từ thư viện** `PickVisualMedia`) + `ReceiptConfirmSheet` (cho sửa số tiền/danh mục/ví/ngày/ghi chú + xem text OCR thô) | `ui/scan/ScanScreen.kt`, `ui/scan/ScanViewModel.kt`, `ui/scan/ReceiptConfirmSheet.kt` | Test chọn ảnh hóa đơn trên máy ảo & chụp trên máy thật đều ra đúng tổng tiền và lưu được (`source = OCR`) |
| `W3-05` | Upload ảnh hóa đơn lên Supabase Storage `receipts/<userId>/<txId>.jpg` (nén JPEG <= 1 MB), cập nhật `receipt_url` trong Room & đồng bộ; hiển thị ảnh thu nhỏ khi mở lại giao dịch | `data/remote/SupabaseClient.kt`, `data/sync/SyncEngine.kt`, `ui/components/AddEditTransactionSheet.kt` | Ảnh lưu đúng thư mục user trên Supabase Storage; user khác không truy cập được |

---

### Đợt 4 — Slow-Path Local SLM (On-Device RAG)

**Mục tiêu:** Khi người dùng hỏi tư vấn tài chính phức tạp (`intent == ADVICE_REQUEST` hoặc bấm **"AI Tư vấn"**), tạo JSON tóm tắt số liệu thật từ Room DB rồi đưa vào Local SLM (4-bit ~1 GB đọc từ bộ nhớ ngoài, **tuyệt đối không nhét vào `assets/`**) để sinh lời khuyên tiếng Việt không ảo giác số liệu.

| Mã | Công việc | Thư mục / File dự kiến | Tiêu chí hoàn thành (Done) |
| :--- | :--- | :--- | :--- |
| `W4-01` | Viết `BuildRagContextUseCase` (tạo JSON gọn: `month`, `totalIncome`, `totalExpense`, `balance`, `savingsRate`, `daysLeft`, `topCategories`, `overBudgetCategories`, `nearBudgetCategories`, `healthScore`) | `app/src/main/java/.../domain/usecase/BuildRagContextUseCase.kt` | JSON ngắn gọn, khớp 100% số liệu Room DB |
| `W4-02` | Viết `RuleBasedAdvisorFallback` (sinh lời khuyên tiếng Việt hữu ích dựa trên JSON thật khi người dùng chưa nạp file model SLM hoặc máy RAM yếu) | `app/src/main/java/.../ai/slm/RuleBasedAdvisorFallback.kt` | Trả lời mạch lạc, 0% bịa số, ghi rõ chế độ *Phân tích nhanh* |
| `W4-03` | Thêm `com.google.mediapipe:tasks-genai`, viết `LocalSlmEngine` load model `.task`/`.bin` (`Gemma 3 1B` hoặc `Qwen2.5-1.5B` 4-bit) từ bộ nhớ ngoài + quản lý giải phóng RAM (`close()`) | `app/src/main/java/.../ai/slm/LocalSlmEngine.kt` | APK vẫn nhẹ (không chứa file model); xử lý lỗi gọn nếu RAM không đủ |
| `W4-04` | Kích hoạt nút **"Chọn file model SLM từ bộ nhớ ngoài"** trong `SettingsSection` (dùng SAF `OpenDocument` / lưu đường dẫn) và nối vào `ProcessChatInputUseCase` | `ui/ledger/SettingsSection.kt`, `domain/usecase/ProcessChatInputUseCase.kt` | Hiển thị trạng thái *Đã nạp* / *Chưa nạp*; chat tư vấn gọi SLM nếu sẵn sàng, ngược lại rơi về Fallback |

---

### Đợt 5 — Hoàn thiện, Thực nghiệm & Chuẩn bị Bảo vệ Đồ án

| Mã | Công việc | Ghi chú / Tiêu chí Done |
| :--- | :--- | :--- |
| `W5-01` | Dọn dẹp nhỏ: xóa file thừa `app/src/main/res/xml/network_security_config.xml`, kiểm tra `isMinifyEnabled = true` cho bản release APK + keep rules cho Gson/TFLite/ML Kit | Giảm dung lượng APK release đáng kể |
| `W5-02` | Kiểm thử end-to-end toàn bộ checklist tay (Airplane Mode sync, Admin Console 2 user, Quên mật khẩu RPC, PIN/Biometric, CSV, chuyển ví, định kỳ) | Đính kèm ảnh chụp màn hình vào báo cáo |
| `W5-03` | Chạy benchmark thực nghiệm trên cùng tập Test tiếng Việt & trên điện thoại Android thật: so sánh **(1) Teacher `XLM-RoBERTa-base` (`1,060.69 MB`, `88.22 ms`, Intent F1 `0.9675`, Category F1 `0.8666`)** vs **(2) `TextCNN` train chay (`1.30 MB`, Intent F1 `0.9237`, Category F1 `0.8641`)** vs **(3) `TextCNN` + Semi-Supervised KD 20k không nhãn (`1.30 MB`, `0.19 ms` CPU / `6.4 ms` Android Emulator, Intent F1 `0.9762`, Category F1 `0.8826`)** | Đã lưu `docs/benchmark_results.csv` & `docs/kd_comparison_chart.png` — sẵn sàng chèn Slide Kết quả! |
| `W5-04` | Demo thực tế **bật Airplane Mode** trên điện thoại Android thật: quay video backup 3 luồng (Chat ghi tiêu, Quét hóa đơn, Hỏi thống kê/Tư vấn) + đồng bộ lại lên Supabase khi bật Wi-Fi | Tránh rủi ro mạng/máy chiếu lúc bảo vệ |
| `W5-05` | Chạy kiểm tra Supabase Security & Performance Advisors trong Dashboard, hoàn thiện slide & báo cáo WORD/LaTeX | Không còn cảnh báo RLS critical |

---

## Phần III — Gợi ý phân công cho 2 người (tránh xung đột Git)

Nguyên tắc vàng: **Mỗi người sở hữu thư mục riêng**, chỉ chạm `app/build.gradle.kts` / `libs.versions.toml` khi thực sự cần và merge PR nhỏ, thường xuyên.

| Giai đoạn | **Thành viên A (Android Core / UI / OCR)** | **Thành viên B (AI/ML / NLP / Benchmark)** |
| :--- | :--- | :--- |
| **Giai đoạn 1 (Tuần 1)** | • Chạy checklist test tay Đợt 1 (`W5-02`)<br/>• `W2-01` (thêm LiteRT vào Gradle)<br/>• `W2-04` & `W2-05` (UseCase + nâng cấp `ChatScreen` + nút Mic giọng nói)<br/>• *Sở hữu:* `ui/chat/`, `domain/usecase/` | • `W2-02` (`VietnameseAmountParser` + 25 unit tests)<br/>• `W2-03` (`KeywordFallbackClassifier` + `TfliteIntentClassifier` + `HybridNlpEngine`)<br/>• Bắt đầu `W2-06` (tạo dataset 3.000–5.000 câu tiếng Việt trong `ml/`)<br/>• *Sở hữu:* `ai/nlp/`, `ml/` |
| **Giai đoạn 2 (Tuần 2)** | • `W3-01`, `W3-03`, `W3-04` (CameraX + ML Kit + `ScanScreen` + `ReceiptConfirmSheet`)<br/>• `W3-05` (Upload ảnh lên Supabase Storage `receipts`)<br/>• *Sở hữu:* `ui/scan/`, `data/remote/`, `data/sync/` | • Hoàn thiện `W2-06` trên Kaggle (train `PhoBERT-base` Teacher + `TextCNN` Student KD, xuất `.tflite` + `vocab.json` vào `app/src/main/assets/models/`)<br/>• `W3-02` (`ReceiptParser` + unit test 10 mẫu hóa đơn)<br/>• *Sở hữu:* `ml/`, `ai/ocr/ReceiptParser.kt` |
| **Giai đoạn 3 (Tuần 3)** | • `W4-04` (UI nạp file SLM trong `SettingsSection` + nối Chat)<br/>• `W5-01` (dọn file thừa, build Release APK)<br/>• `W5-04` (quay video demo trên máy thật) | • `W4-01`, `W4-02`, `W4-03` (`BuildRagContextUseCase`, `RuleBasedAdvisorFallback`, `LocalSlmEngine`)<br/>• `W5-03` (benchmark Macro-F1 / MB / ms + vẽ biểu đồ) |

### Quy ước nhánh Git cho nhóm
- `feat/w2-amount-parser` · `feat/w2-tflite-nlp` · `feat/w2-kaggle-kd` · `feat/w2-chat-voice`
- `feat/w3-receipt-ocr` · `feat/w3-storage-upload`
- `feat/w4-local-slm` · `chore/w5-release-cleanup`
- **Trước khi mở Pull Request:** chạy `.\gradlew.bat assembleDebug testDebugUnitTest` đảm bảo xanh 100%, không commit file model SLM (~1 GB) vào Git!

### Hướng dẫn nhanh gửi kèm cho bạn cùng nhóm
1. Nhận lời mời **Collaborator** trên GitHub: https://github.com/PoemN-1212/FinMate-AI
2. Chạy:
   ```bash
   git clone https://github.com/PoemN-1212/FinMate-AI.git
   ```
3. Mở thư mục bằng **Android Studio** → chờ Gradle Sync (tự sinh `local.properties`).
4. Chọn máy ảo hoặc điện thoại (`minSdk >= 24`) → bấm **Run** → bấm **Tạo / Dùng tài khoản demo** (`demo@finmate.app` / `Demo@1234`) để test ngay.
