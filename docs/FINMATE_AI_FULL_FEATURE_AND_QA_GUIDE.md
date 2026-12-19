# TÀI LIỆU MÔ TẢ TOÀN BỘ CHỨC NĂNG & HƯỚNG DẪN KIỂM THỬ (QA) — FINMATE AI

> **Phiên bản tài liệu:** Full Đợt 1 → Đợt 7 (Hoàn chỉnh chuẩn thương mại + Edge AI Đa tầng)  
> **Cập nhật lần cuối:** 20/12/2026  
> **Ứng dụng:** FinMate AI (`com.example.pjmobile`) · Android (Kotlin + Jetpack Compose + Material 3)  
> **Repository GitHub:** https://github.com/PoemN-1212/FinMate-AI.git  
> **Kiểm chứng tự động:** **78/78 Unit Tests Pass** · `assembleDebug` & `assembleRelease` (R8) **BUILD SUCCESSFUL**

---

## MỤC LỤC NHANH
1. [Tổng quan kiến trúc & Điểm khác biệt cốt lõi](#1-tổng-quan-kiến-trúc--điểm-khác-biệt-cốt-lõi)
2. [Hướng dẫn cài đặt & chạy app cho bạn cùng nhóm](#2-hướng-dẫn-cài-đặt--chạy-app-cho-bạn-cùng-nhóm)
3. [Danh sách 4 tài khoản mẫu đã nạp sẵn trên Database Supabase](#3-danh-sách-4-tài-khoản-mẫu-đã-nạp-sẵn-trên-database-supabase)
4. [Mô tả chi tiết TOÀN BỘ chức năng hiện có trong ứng dụng](#4-mô-tả-chi-tiết-toàn-bộ-chức-năng-hiện-có-trong-ứng-dụng)
   - [4.1. Xác thực, Tài khoản, Bảo mật & Phân quyền Admin (RBAC)](#41-xác-thực-tài-khoản-bảo-mật--phân-quyền-admin-rbac)
   - [4.2. Tab 1 — Tổng quan (Dashboard) & Radar Hành vi](#42-tab-1--tổng-quan-dashboard--radar-hành-vi)
   - [4.3. Tab 2 — Trợ lý AI (Edge AI Chat Fast Path & Slow Path)](#43-tab-2--trợ-lý-ai-edge-ai-chat-fast-path--slow-path)
   - [4.4. Tab 3 — Quét Hóa đơn (Offline OCR, Tách món & Share-to-Log)](#44-tab-3--quét-hóa-đơn-offline-ocr-tách-món--share-to-log)
   - [4.5. Tab 4 — Sổ & Mục (5 mục con: Sổ, Ngân sách, Kế hoạch, Sổ nợ, Cài đặt)](#45-tab-4--sổ--mục-5-mục-con-sổ-ngân-sách-kế-hoạch-sổ-nợ-cài-đặt)
   - [4.6. Tiện ích hệ thống Android (Widget, Thông báo nền, Đồng bộ)](#46-tiện-ích-hệ-thống-android-widget-thông-báo-nền-đồng-bộ)
5. [Bảng Checklist Kiểm thử QA (22 Kịch bản cho bạn cùng nhóm tick test)](#5-bảng-checklist-kiểm-thử-qa-22-kịch-bản-cho-bạn-cùng-nhóm-tick-test)

---

## 1. Tổng quan kiến trúc & Điểm khác biệt cốt lõi

**FinMate AI** là ứng dụng quản lý tài chính cá nhân xây dựng theo mô hình **Offline-First + Cloud Sync + Edge AI Đa tầng (100% không gọi Cloud AI trả phí)**:

| Tầng công nghệ | Chi tiết triển khai thực tế trong app |
| :--- | :--- |
| **Giao diện & Luồng** | Kotlin + Jetpack Compose (Material Design 3), Navigation Compose (4 Tab chính + 5 mục con + Admin Console + App Lock + BottomSheets). |
| **Lưu trữ Offline-First (Dual-DB)** | • **Room SQLite v5** trên máy là nguồn dữ liệu chính: mọi thao tác tức thì `< 10 ms`, hoạt động đầy đủ kể cả khi **bật Chế độ máy bay (Airplane Mode)**.<br>• **Supabase Cloud (PostgreSQL + Auth + RLS + Storage)** đồng bộ 2 chiều theo **Delta Sync (UUID + Last-Write-Wins)** tự động sau ~700 ms khi thay đổi dữ liệu, khi mở lại app (`ON_RESUME`) và chạy nền bằng `WorkManager`. |
| **Edge AI Tầng 1 — Fast Path NLP** | Mô hình **TextCNN** chưng cất tri thức từ `XLM-RoBERTa-base` (Knowledge Distillation trên 20.000 câu không nhãn), xuất file `finmate_textcnn.tflite` (`1.30 MB`) + `vocab.json` + bộ bóc tiền/thời gian `VietnameseAmountParser`. Phân loại đồng thời `intent` (4 nhãn) + `category` (9 danh mục) trong **3–6 ms** ngay trên CPU điện thoại. Kèm **Bộ nhớ tự học cá nhân** (`nlp_corrections`) ghi nhớ cách nói riêng của từng người dùng. |
| **Edge AI Tầng 2 — Offline Receipt OCR** | **CameraX + Google ML Kit Text Recognition v2 (Bundled)** nhận diện hóa đơn không cần mạng + `ReceiptParser` bóc tổng tiền (loại trừ tiền thừa/khách đưa), nhận diện bill chuyển khoản ngân hàng và **tách từng dòng món hàng (Line-Item OCR)**. |
| **Edge AI Tầng 3 — Slow Path RAG & Local SLM** | **MediaPipe LLM Inference (`tasks-genai`)** nạp model lượng tử 4-bit (`.task`/`.bin`) từ bộ nhớ ngoài qua SAF (giữ APK nhẹ) + `BuildRagContextUseCase` đóng gói JSON số liệu thật từ Room DB để sinh lời khuyên **0% bịa số liệu** (có `RuleBasedAdvisorFallback` khi máy chưa nạp model SLM). |
| **Tính năng khác biệt thị trường** | • **Zero-Tap Auto-Logging**: đọc thông báo ngân hàng VN (VCB, MB, TCB, BIDV, ACB, TPBank, MoMo, ZaloPay) hoàn toàn offline (`NotificationListenerService`) + 4 nút giả lập demo 1 chạm.<br>• **VietQR Offline chuẩn EMVCo / Napas 247**: sinh mã QR đòi tiền ngay trong Sổ nợ không cần API mạng.<br>• **Share-to-Log**: chia sẻ ảnh chụp màn hình bill chuyển khoản vào app để tự ghi sổ.<br>• **Radar Hành vi**: Heatmap 7×4 khung giờ, Latte Factor (quy đổi ×12 tháng), Chi tiêu theo Cảm xúc (Mood Tag), Thử thách Ngày 0 Đồng 28 ngày.<br>• **AI Lộ trình Mục tiêu (Goal Coach)** & **3 Tính cách Trợ lý AI (Persona)**. |

---

## 2. Hướng dẫn cài đặt & chạy app cho bạn cùng nhóm

1. Clone repo GitHub về máy:
   ```bash
   git clone https://github.com/PoemN-1212/FinMate-AI.git
   ```
2. Mở thư mục `FinMate-AI` bằng **Android Studio** (chờ Gradle Sync hoàn tất — file `local.properties` sẽ tự sinh).
3. Chọn máy ảo Android (khuyến nghị API 34–37, RAM ≥ 4 GB) hoặc điện thoại thật bật **USB Debugging** (`minSdk = 24`).
4. Bấm **Run (▶)** để cài đặt app.
5. **Không cần cài thêm XAMPP hay chạy server cục bộ**: ứng dụng đã nối sẵn với **Supabase Cloud** (`finmate-ai`) và dữ liệu mẫu đã được nạp sẵn trên Database!

---

## 3. Danh sách 4 tài khoản mẫu đã nạp sẵn trên Database Supabase

Toàn bộ dữ liệu dưới đây đã được nạp trực tiếp trên **Supabase Cloud** — chỉ cần đăng nhập trên bất kỳ máy nào là dữ liệu tự động kéo về máy trong 1–2 giây:

| # | Vai trò | Email | Mật khẩu | Họ tên | Câu hỏi bảo mật → Đáp án | Dữ liệu đã nạp sẵn trên Cloud & Mục đích test |
| :-: | :---: | :--- | :--- | :--- | :--- | :--- |
| **1** | **`ADMIN`** | `demo@finmate.app` | `Demo@1234` | Nguyễn Minh Anh | *(Bấm nút **"Tạo / Dùng tài khoản demo"** 1 chạm)* | **Tài khoản Demo tổng hợp đầy đủ nhất:** 3 ví, **34 giao dịch** (T10–T12/2026, đủ 9 danh mục, có Latte Factor, đỉnh tối T6–T7, đột biến Z-score `680k`, Streak 6 ngày), **5 ngân sách** (có mục đỏ >100% & vàng >80%), **3 mục tiêu có hạn** (test AI Goal Coach), **3 lịch định kỳ**, **4 khoản Sổ nợ/Split Bill** (test VietQR), **3 cụm AI tự học**, **13 tin chat** + mở được **Admin Console**. |
| **2** | **`ADMIN`** | `admin@finmate.app` | `Admin@1234` | Quản Trị Viên FinMate | *Tên trường đại học của bạn là gì?* → **`finmate`** | **Tài khoản Quản trị chính:** 3 ví, **31 giao dịch**, 4 ngân sách, **3 mục tiêu**, 2 lịch định kỳ, **4 khoản Sổ nợ**, **3 cụm AI tự học**, **5 tin chat** — dùng để test **Admin Console** (khóa/mở khóa `sinhvien@finmate.app`, xem Audit Logs). |
| **3** | **`USER`** | `sinhvien@finmate.app` | `User@1234` | Trần Bảo Ngọc | *Món ăn yêu thích của bạn là gì?* → **`bun bo`** | **Tài khoản Người dùng thường có full dữ liệu:** 3 ví, **31 giao dịch**, 4 ngân sách, **3 mục tiêu**, 2 lịch định kỳ, **4 khoản Sổ nợ**, **3 cụm AI tự học**, **5 tin chat** — dùng để test góc nhìn `USER` (không có nút Admin Console) và test bị Admin khóa/mở khóa. |
| **4** | **`USER`** | `testmoi@finmate.app` | `Test@1234` | Lê Minh Khoa | *Thành phố bạn sinh ra là ở đâu?* → **`sai gon`** | **Tài khoản trắng (Cold-Start — 0 giao dịch):** giữ nguyên sạch để test giao diện trống, test **Quên mật khẩu 2 bước** (đáp án `sai gon`), test **Nạp dữ liệu mẫu** trong Cài đặt (có sẵn đầy đủ thẻ Cảm xúc `Mood`), test **Nhập CSV** và test tạo mới khi bật Airplane Mode. |

> **Mẹo kiểm thử Thẻ Cảm xúc (Mood Analytics):** Hiện cột `mood` lưu cục bộ trên Room SQLite v5 để đảm bảo tương thích ngược với Cloud. Để thấy ngay biểu đồ Cảm xúc đầy đủ mà không cần gắn tay từng giao dịch, bạn hãy đăng nhập `testmoi@finmate.app` → vào **Sổ & Mục → Cài đặt → Nạp dữ liệu mẫu tiếng Việt (Demo)** (bộ nạp trong app sẽ tự gắn sẵn 4 cảm xúc `Thiết yếu / Vui vẻ / Xã giao / Stress` cho 25+ giao dịch), hoặc mở sửa 2–3 giao dịch bất kỳ ở tài khoản `demo@finmate.app` và chọn thẻ cảm xúc!

---

## 4. Mô tả chi tiết TOÀN BỘ chức năng hiện có trong ứng dụng

### 4.1. Xác thực, Tài khoản, Bảo mật & Phân quyền Admin (RBAC)

1. **Đăng nhập (`AuthFlow.kt`):**
   - Nhập Email & Mật khẩu (có nút mắt ẩn/hiện mật khẩu), tự động kiểm tra định dạng hợp lệ.
   - Tùy chọn **Nhớ đăng nhập**: lưu phiên an toàn để có thể mở lại app ngay cả khi mất mạng hoàn toàn.
   - Nút **Tạo / Dùng tài khoản demo**: đăng nhập 1 chạm vào `demo@finmate.app` để trải nghiệm ngay.
   - Chặn đăng nhập ngay nếu tài khoản đang ở trạng thái **`LOCKED`** (bị Admin khóa).
2. **Đăng ký tài khoản mới:**
   - Nhập Họ tên, Email, Mật khẩu + Xác nhận mật khẩu (hiển thị thanh **Độ mạnh mật khẩu** theo thời gian thực: Yếu / Trung bình / Mạnh).
   - Chọn **Câu hỏi bảo mật** và nhập đáp án (được băm `bcrypt` lưu trong schema `private.user_security` trên Postgres — ngay cả API của chính user cũng không đọc ngược được hash).
   - Tự động khởi tạo 3 ví mặc định (*Tiền mặt*, *Ngân hàng*, *Ví điện tử*) và tin nhắn chào mừng.
3. **Quên mật khẩu 2 bước (Không cần gửi mail OTP):**
   - Bước 1: Nhập Email → gọi RPC `get_security_question` hiển thị đúng câu hỏi bảo mật của tài khoản.
   - Bước 2: Nhập đáp án bảo mật + mật khẩu mới → gọi RPC `reset_password_with_security_answer` xác minh hash và đổi mật khẩu tức thì.
4. **Khóa ứng dụng (`AppLockScreen.kt`):**
   - Bàn phím số **PIN 4 chữ số** (băm bằng `PBKDF2WithHmacSHA256` kèm salt ngẫu nhiên, không lưu PIN dạng chữ thường).
   - Hỗ trợ **Mở khóa Sinh trắc học** (`BiometricPrompt` — vân tay / khuôn mặt Android).
   - Tự khóa lại mỗi khi thoát hoàn toàn và mở lại ứng dụng.
5. **Admin Console (`AdminConsoleScreen.kt` — chỉ hiện với vai trò `ADMIN`):**
   - **Thẻ KPI hệ thống:** Tổng người dùng, Đang hoạt động, Đang bị khóa, Số Admin, Người dùng mới 7 ngày, Tổng giao dịch, Tổng ví, Tổng mục tiêu toàn hệ thống.
   - **Quản lý Người dùng:** Tìm kiếm theo tên/email, lọc theo trạng thái (`Tất cả / Hoạt động / Bị khóa / Admin`), xem số ví & số giao dịch của từng tài khoản (**bảo vệ quyền riêng tư:** Admin tuyệt đối không đọc được nội dung/ghi chú chi tiêu cá nhân).
   - **Thao tác quản trị:** **Khóa / Mở khóa** tài khoản (khi khóa sẽ thu hồi phiên `auth.sessions` và chặn ngay ở lớp RLS Postgres), **Nâng/Hạ vai trò** `USER ↔ ADMIN` (chặn tự hạ quyền chính mình).
   - **Tab Nhật ký kiểm toán (`Audit Log`):** Ghi lại toàn bộ lịch sử thao tác quản trị (ai thực hiện, hành động gì, thời gian nào).

---

### 4.2. Tab 1 — Tổng quan (Dashboard) & Radar Hành vi

1. **Thanh trên cùng:** Logo Ngọc Trai (Pearl Snowflake Wallet), lời chào cá nhân hóa theo chủ đề, và **Badge trạng thái đồng bộ Cloud**:
   - Xanh **`Đã đồng bộ`**: toàn bộ dữ liệu trên máy đã khớp Supabase.
   - Vàng **`Chờ (N)`**: đang có N thay đổi chưa đẩy lên Cloud (bấm vào để đồng bộ ngay lập tức).
   - Vàng **`Offline`**: máy đang không có mạng, app vẫn hoạt động bình thường trên SQLite.
   - Xanh dương **`Đồng bộ...`**: đang chạy Push/Pull Delta Sync.
2. **Bộ chọn tháng (`< Tháng 12, 2026 >`):** Bấm `<` / `>` để xem số liệu các tháng trước/sau; bấm vào tên tháng để quay nhanh về tháng hiện tại.
3. **Thẻ Số dư Tổng quan (Hero Card):**
   - Hiển thị **Tổng số dư** cộng dồn tất cả các ví đang hoạt động.
   - Nút biểu tượng **Con mắt**: ẩn toàn bộ con số thành `•••••• đ` (bảo vệ riêng tư nơi công cộng).
   - **Dòng tiền ròng tháng** (`Thu - Chi`) và **Tỷ lệ tiết kiệm (%)**.
   - 2 ô **Thu nhập** & **Chi tiêu** kèm **chỉ số so sánh với tháng trước** (VD: `+12% vs T11`, `-8% vs T11`).
4. **Dải Ví & Tài khoản (cuộn ngang):** Hiển thị từng ví (*Tiền mặt*, *Ngân hàng*, *Ví điện tử*…) kèm số dư thực tế hiện tại; bấm vào để sang màn quản lý ví.
5. **Thẻ Sức khỏe Tài chính & Dự báo (`FinancialAnalyticsEngine` — 100% On-Device):**
   - **Điểm Sức khỏe Tài chính (`0–100`)** kèm xếp hạng (*Xuất sắc / Tốt / Trung bình / Cần chú ý*) dựa trên tỷ lệ tiết kiệm, kỷ luật ngân sách và nhịp chi tiêu.
   - **Chuỗi ngày ghi chép (Streak)** + danh hiệu gamification (*Khởi đầu / Bền bỉ / Kỷ luật vàng*…).
   - **Safe-to-Spend (An toàn để tiêu mỗi ngày)** & cảnh báo tốc độ đốt tiền (**Burn-Rate**).
6. **Thẻ Phát hiện Chi tiêu Bất thường & Trùng lặp:**
   - Tự động quét chi tiêu trong tháng bằng thuật toán thống kê **Z-score** để chỉ mặt các khoản đột biến bất thường (VD: tiệc `680k` vượt xa mức ăn uống thường ngày).
   - Phát hiện giao dịch nghi ngờ bấm đúp / trùng lặp (cùng số tiền, cùng danh mục trong vòng `< 5 phút`). Bấm vào từng cảnh báo để mở thẳng giao dịch đó kiểm tra/xóa.
7. **Thẻ Lối tắt Ghi nhanh bằng Trợ lý AI:** Bấm 1 chạm chuyển sang Tab Trợ lý AI.
8. **Thẻ "Radar Hành vi & Ngày 0 Đồng" → Bấm mở bảng phân tích chuyên sâu (`BehavioralInsightsSheet.kt`):**
   - **1) Bản đồ nhiệt Khung giờ chi tiêu (Heatmap 7×4):** Ma trận 7 ngày (`T2 → CN`) × 4 khung giờ (`Sáng 5h–11h`, `Trưa 11h–14h`, `Chiều 14h–18h`, `Tối 18h–5h`), tô màu đậm dần theo số tiền và tự viết kết luận khung giờ rò rỉ mạnh nhất (VD: *"Khung giờ rò rỉ mạnh nhất: Tối T7 (gấp 2,4× mức TB) — khung giờ cuối tuần dễ vung tay!"*).
   - **2) Radar Rò rỉ tiền ngầm (Hiệu ứng Latte Factor):** Tự động gom nhóm 4 khoản chi vặt dễ cháy túi (*🧋 Cà phê & Trà sữa*, *🛍️ Mua sắm nhỏ / Săn sale*, *🛵 Gọi xe công nghệ*, *🍿 Ăn vặt & Tiện lợi*), tính tổng tháng, **quy đổi thất thoát 1 năm (`×12`)** và chỉ ra số tiền tiết kiệm được nếu cắt giảm 30%.
   - **3) Chi tiêu theo Cảm xúc (Mood Analytics):** Phân tích tỷ trọng & mức chi trung bình/lần theo 4 tâm trạng (`🎯 Thiết yếu`, `😊 Vui vẻ`, `🥂 Xã giao`, `😤 Stress`); tự bật cảnh báo tâm lý nếu mức chi lúc *Stress* cao hơn *Thiết yếu*.
   - **4) Thử thách Ngày 0 Đồng (28 ngày):** Lưới 28 ô lịch kiểu **GitHub Contribution Graph** đánh màu 3 cấp độ: Xanh đậm (`0đ` chi ngoài thiết yếu — Hoàn hảo), Xanh nhạt (`≤ 100k`), Cam/Đỏ (`> 100k`), đếm chuỗi 0đ hiện tại, ước tính tiền giữ lại được và nút chuyển nhanh sang nạp **Mục tiêu tiết kiệm**.
9. **Biểu đồ Tròn (Donut Chart) & Biểu đồ Cột 6 tháng:**
   - Donut Chart vẽ trực tiếp bằng Compose Canvas hiển thị Tổng chi ở tâm và danh sách tỷ trọng % từng danh mục.
   - Biểu đồ Cột nhóm 6 tháng gần nhất đối chiếu **Thu nhập (Xanh)** vs **Chi tiêu (Đỏ)**.
10. **Cảnh báo Ngân sách tháng & 5 Giao dịch gần nhất:**
    - Thanh tiến độ ngân sách đổi màu theo ngưỡng (Xanh `< 80%`, Vàng `80–99%`, Đỏ `≥ 100%`).
    - 5 giao dịch mới nhất kèm badge nguồn (`Chat AI`, `OCR`, `Ngân hàng`, `Định kỳ`, `Sổ nợ`) và biểu tượng cảm xúc (nếu có). Bấm vào để chỉnh sửa/xóa; bấm nút tròn **`+`** góc dưới phải để ghi nhanh giao dịch mới.

---

### 4.3. Tab 2 — Trợ lý AI (Edge AI Chat Fast Path & Slow Path)

1. **Thanh chọn 3 Tính cách Trợ lý AI (AI Persona):**
   - **Chuyên gia:** điềm đạm, logic, tập trung vào con số và kỷ luật tài chính.
   - **Bạn thân Gen Z:** gần gũi, thân thiện, vui tính, dùng từ ngữ trẻ trung.
   - **Nghiêm khắc:** thẳng thắn, "cà khịa" nhẹ nhưng đúng trọng tâm mỗi khi bạn vung tay hoặc sắp vượt ngân sách.
   - Áp dụng đồng bộ cho cả phản hồi ghi tiêu, thống kê, tư vấn RAG/SLM và Lộ trình Mục tiêu.
2. **Luồng Fast Path NLP (`< 10 ms`, 100% Offline):**
   - Nhập tiếng Việt tự nhiên, chấp nhận viết tắt, tiếng lóng, thiếu dấu:
     - **Ghi chi tiêu (`LOG_EXPENSE`):** `"sáng ăn bún bò 45k"`, `"cf highland 55k"`, `"do xang 50 canh"`, `"ck tien nha 3tr5"`, `"mua áo shopee 250.000đ"`.
     - **Ghi thu nhập (`LOG_INCOME`):** `"nhận lương 12tr5"`, `"thưởng dự án 1.5tr"`, `"mẹ cho 2 củ rưỡi"`.
     - **Hỏi thống kê SQL (`QUERY_SUMMARY`):** `"hôm nay tiêu bao nhiêu?"`, `"tuần này ăn uống hết bao nhiêu?"`, `"tháng này mua sắm hết bao nhiêu?"`, `"tháng trước tổng thu nhập bao nhiêu?"` → chạy trực tiếp câu lệnh SQL `SUM`/`GROUP BY` trên Room DB (**0% ảo giác / bịa số**).
   - Mỗi câu trả lời bot hiển thị rõ nhãn minh bạch công cụ & tốc độ xử lý (VD: `TextCNN .tflite · 3.5 ms · 96%` hoặc `Bộ nhớ cá nhân · 100%` hoặc `Fast Path SQL · 0% ảo giác`).
   - Ngay dưới tin nhắn ghi giao dịch có nút **"Chỉnh sửa"** để mở `AddEditTransactionSheet` sửa lại số tiền/danh mục/ví/cảm xúc.
3. **Tự học theo thói quen cá nhân (On-Device Personalization):**
   - Khi người dùng bấm **Chỉnh sửa** giao dịch vừa tạo từ Chat/OCR và đổi sang danh mục khác, `PersonalNlpMemoryStore` tự động ghi nhớ cụm từ đó vào bảng `nlp_corrections` (cả local & sync Cloud).
   - Lần sau gõ lại cụm từ tương tự, app ưu tiên nhận diện chính xác **100%** theo thói quen riêng của bạn!
4. **Nhập bằng Giọng nói tiếng Việt (`vi-VN`):**
   - Bấm biểu tượng **Micro** cạnh ô nhập tin nhắn để nói trực tiếp câu ghi tiêu/hỏi thống kê bằng tiếng Việt.
5. **Luồng Slow Path — AI Tư vấn Tài chính (`ADVICE_REQUEST` + On-Device RAG):**
   - Kích hoạt tự động khi hỏi câu tư vấn (VD: *"Tháng này tôi tiêu hoang mục nào? Lập kế hoạch tiết kiệm với 800k còn lại"*) hoặc bấm trực tiếp nút **"AI Tư vấn"** trên thanh gợi ý.
   - `BuildRagContextUseCase` trích xuất JSON số liệu thật từ Room DB (Thu/Chi, Số dư, Top danh mục tốn nhất, Danh mục vượt ngân sách, Điểm sức khỏe, Safe-to-Spend) → đưa vào **Local SLM (MediaPipe `tasks-genai`)** nếu người dùng đã nạp file model `.task`/`.bin`, hoặc chạy **`RuleBasedAdvisorFallback`** theo đúng Persona đang chọn — luôn đảm bảo **100% số liệu thật**.
6. **Chip gợi ý nhanh & Xóa lịch sử chat:** Dải câu mẫu phía trên ô gõ giúp test nhanh bằng 1 chạm; nút thùng rác góc phải xóa lịch sử hội thoại.

---

### 4.4. Tab 3 — Quét Hóa đơn (Offline OCR, Tách món & Share-to-Log)

1. **Chụp trực tiếp bằng CameraX:**
   - Xin quyền Camera chuẩn Android, hiển thị khung ngắm trực tiếp (Live Preview), nút bật/tắt **Đèn Flash**, và nút chụp tròn lớn.
2. **Chọn ảnh từ Thư viện (`PickVisualMedia`):**
   - Hỗ trợ chọn ảnh hóa đơn siêu thị, quán ăn hoặc **ảnh chụp màn hình chuyển khoản ngân hàng (VCB, MB, Techcombank, MoMo, ZaloPay)** ngay trên máy ảo hoặc điện thoại thật.
3. **Nút "Thử ngay" (Hóa đơn mẫu Bách Hóa Xanh):**
   - Chạy thử toàn bộ pipeline `ReceiptParser` + `TextCNN .tflite` ngay lập tức (kể cả khi máy ảo không có ảnh hóa đơn) — chứng minh lọc đúng `TỔNG CỘNG 185.000đ` và loại bỏ `Tiền khách đưa 500.000đ` / `Tiền thừa 315.000đ`, đồng thời tách được từng món hàng!
4. **Quét tách từng món (Line-Item OCR) & Xác nhận (`ReceiptConfirmSheet.kt`):**
   - Tự bóc: **Tên cửa hàng / Ngân hàng**, **Tổng tiền**, **Ngày giao dịch**, **Danh mục gợi ý** (qua `HybridNlpEngine`), và **Danh sách từng món hàng** (hỗ trợ cả dòng đơn `Cà phê sữa 35.000` lẫn hóa đơn nhiệt 2 dòng có SL × Đơn giá).
   - Cho phép chọn giữa 2 chế độ lưu:
     - **Lưu gộp 1 giao dịch:** lưu theo Tổng cộng hóa đơn.
     - **Tách lưu N giao dịch:** tích chọn các món muốn lưu riêng — mỗi món được `TextCNN .tflite` tự gán danh mục riêng và lưu thành từng giao dịch độc lập!
   - Xem lại **Văn bản OCR thô** để đối chiếu, chỉnh sửa Ví/Cảm xúc trước khi lưu.
   - Lưu ảnh hóa đơn cục bộ (`ReceiptImageStore`) và tự động nén JPEG (`≤ 1 MB`) tải lên **Supabase Storage** (`receipts/<userId>/<txId>.jpg`) khi có mạng; mở lại giao dịch trong Sổ sẽ xem được ảnh hóa đơn đính kèm.
5. **Share-to-Log (Nhận ảnh chia sẻ từ ứng dụng ngoài):**
   - Đăng ký `IntentFilter ACTION_SEND (image/*)` trong `AndroidManifest.xml`.
   - Từ bất kỳ app nào (Thư viện ảnh, Zalo, app Ngân hàng) bấm **Chia sẻ → FinMate AI** → app tự chuyển sang Tab Quét OCR, nhận diện ảnh bill chuyển khoản đó và bật ngay bảng xác nhận lưu giao dịch!

---

### 4.5. Tab 4 — Sổ & Mục (5 mục con: Sổ, Ngân sách, Kế hoạch, Sổ nợ, Cài đặt)

#### Mục con 1: `Sổ` (Lịch sử giao dịch & Lịch theo ngày)
- **Tìm kiếm thời gian thực** theo ghi chú giao dịch.
- **Lọc đa tiêu chí:** theo Loại (`Tất cả / Chi tiêu / Thu nhập / Chuyển ví`), theo 9 Danh mục, và theo Nguồn (`Thủ công / Chat AI / OCR / Định kỳ / Mục tiêu / Sổ nợ / Ngân hàng`).
- **Chuyển chế độ Danh sách ↔ Lịch chi tiêu (Calendar Grid):** bấm biểu tượng Lịch góc trên để xem lưới lịch cả tháng, mỗi ngày hiển thị chấm/tổng Thu–Chi; bấm vào 1 ngày cụ thể để lọc đúng giao dịch ngày đó.
- **Nút xuất nhanh PDF tháng** ngay trên thanh công cụ.
- **Thêm / Sửa / Xóa giao dịch (`AddEditTransactionSheet.kt`):**
  - Chọn Loại (`Chi tiêu / Thu nhập / Chuyển ví`), nhập số tiền (format tự động dấu chấm hàng nghìn), chọn Danh mục (9 icon màu riêng), chọn Ví nguồn (và Ví đích nếu chuyển ví), chọn Ngày/Giờ, nhập Ghi chú.
  - **Gắn thẻ Cảm xúc 1 chạm (Mood Tag):** `🎯 Thiết yếu`, `😊 Vui vẻ`, `🥂 Xã giao`, `😤 Stress` (bấm lại để bỏ chọn).
  - Hiển thị ảnh hóa đơn thu nhỏ (nếu giao dịch tạo từ OCR).

#### Mục con 2: `Ngân sách` (Budget Management)
- Hiển thị tổng hạn mức, tổng đã chi và tỷ lệ % chung toàn tháng.
- Danh sách ngân sách từng danh mục với thanh tiến độ đổi màu (Xanh / Vàng ≥80% / Đỏ ≥100%).
- **Thêm / Sửa / Xóa hạn mức** cho từng danh mục.
- Nút **Sao chép từ tháng trước**: nhân bản nhanh toàn bộ định mức ngân sách tháng trước sang tháng đang chọn chỉ với 1 chạm.

#### Mục con 3: `Kế hoạch` (Đa ví, Mục tiêu tiết kiệm + AI Goal Coach, Giao dịch định kỳ)
1. **Ví & Tài khoản:**
   - Thêm/sửa/xóa ví (*Tiền mặt*, *Ngân hàng*, *Ví điện tử*, *Thẻ tín dụng*), tùy chỉnh màu sắc và số dư ban đầu.
   - **Chuyển tiền giữa 2 ví:** ghi nhận giao dịch `TRANSFER` tự trừ ví nguồn & cộng ví đích mà không làm sai lệch tổng Thu/Chi tháng.
2. **Mục tiêu tiết kiệm & AI Lộ trình (`GoalCoachSheet.kt`):**
   - Tạo/sửa/xóa mục tiêu tiết kiệm kèm **chọn nhanh hạn hoàn thành** (`1 tháng`, `3 tháng`, `6 tháng`, `12 tháng`, hoặc `Không giới hạn`).
   - Bấm **Nạp tiền** vào mục tiêu: chọn ví trích tiền → tự cộng tiến độ mục tiêu và ghi giao dịch `GOAL`.
   - **Bấm nút `AI Lộ trình` (AI Goal Coach):**
     - Hiển thị trạng thái mục tiêu: **Hoàn thành / Vượt tiến độ / Đúng lộ trình / Cần tăng tốc**.
     - Tính chính xác số tiền cần để dành **Mỗi ngày / Mỗi tuần / Mỗi tháng** để kịp hạn.
     - Lời khuyên cá nhân hóa theo đúng **Tính cách AI (Persona)** đang bật.
     - **Đề xuất cắt giảm từ dữ liệu thật:** tự quét Latte Factor & Top danh mục chi tiêu của chính bạn để gợi ý cụ thể (VD: *"Cắt giảm 30% Cà phê & Trà sữa → tiết kiệm thêm +120k/tháng → rút ngắn `-9 ngày` đạt mục tiêu!"*).
     - Nút **Hỏi Trợ lý AI lập kế hoạch sâu hơn**: tự gửi prompt có sẵn số liệu mục tiêu sang Tab Chat AI để phân tích chi tiết.
3. **Giao dịch định kỳ (`RecurringRule`):**
   - Tạo lịch lặp (`Hàng ngày / Hàng tuần / Hàng tháng / Hàng năm`) cho tiền trọ, Wifi/4G, lương định kỳ…
   - Công tắc bật/tắt từng lịch, tự động ghi giao dịch khi đến hạn và đẩy thông báo nhắc.

#### Mục con 4: `Sổ nợ` (Sổ Nợ / Cho vay, Chia tiền nhóm Split Bill & VietQR Offline)
1. **Thẻ tổng quan 2 chiều:** Tổng **Đang cho vay (Phải thu)** vs Tổng **Đang đi vay (Phải trả)** + bộ lọc *Chưa xong / Đã xong / Tất cả*.
2. **Thêm khoản nợ / cho vay đơn lẻ:** Chọn *Cho vay* hoặc *Đi vay*, nhập tên người, số tiền, hạn trả, ghi chú.
3. **Chia tiền nhóm (Split Bill):**
   - Nhập tên buổi đi chơi/ăn uống (VD: *Tiệc lẩu hải sản*), tổng hóa đơn, chọn *Mình ứng trước* hoặc *Người khác trả*.
   - Thêm danh sách thành viên → chọn **Chia đều** (tự chia đúng theo đầu người kể cả bản thân) hoặc **Nhập số tiền tùy chỉnh từng người**.
   - Tùy chọn tự ghi **phần chi của mình** vào sổ giao dịch (`source = DEBT`), đồng thời sinh hàng loạt phiếu nợ cho từng thành viên.
4. **Tạo mã VietQR đòi tiền 100% Offline (`VietQrDialog.kt`):**
   - Trên mỗi khoản **Cho vay chưa tất toán**, bấm nút **`QR`**.
   - Nhập **1 lần duy nhất** Ngân hàng (12 ngân hàng VN phổ biến: Vietcombank, MB, Techcombank, BIDV, VietinBank, ACB, TPBank, VPBank, Sacombank, Agribank, HDBank, VIB), Số tài khoản và Tên chủ tài khoản (tự lưu lại cho các lần sau).
   - App tự mã hóa chuỗi **EMVCo / Napas 247 + CRC16-CCITT** và vẽ QR Bitmap ngay trên thiết bị (không gọi bất kỳ API mạng nào) điền sẵn **đúng STK + đúng số tiền nợ + nội dung thanh toán** — đưa điện thoại cho bạn quét bằng app ngân hàng nào cũng tự nhận sẵn số tiền!
5. **Tất toán (Đã trả) / Mở lại / Xóa:** Khi bấm **Đã trả**, cho chọn có tự động ghi nhận giao dịch Thu nợ (Thu nhập) / Trả nợ (Chi tiêu) vào ví đã chọn hay không.

#### Mục con 5: `Cài đặt` (Settings)
1. **Tài khoản & Phân quyền:** Đổi họ tên, Đổi mật khẩu, Đăng xuất, nút **Mở Admin Console** (hiện với `ADMIN`), nút **Kích hoạt quyền Admin đầu tiên** (khi hệ thống chưa có Admin).
2. **Offline-First & Supabase Cloud:** Xem số bản ghi chờ đồng bộ, thời gian đồng bộ gần nhất, nút **Đồng bộ ngay**.
3. **Khóa ứng dụng (PIN & Vân tay):** Thiết lập / Đổi / Tắt PIN 4 số + bật/tắt Sinh trắc học.
4. **Trạng thái Edge AI (100% trên thiết bị):**
   - Xem trạng thái nạp model `finmate_textcnn.tflite` (`1.30 MB`) & kích thước từ điển `vocab.json`.
   - Nút **Chạy thử Benchmark tốc độ NLP (10 câu)**: đo trực tiếp độ trễ trung bình (ms/câu) và độ chính xác ngay trên thiết bị đang chạy (rất hữu ích khi bảo vệ đồ án!).
   - Nút **Quản lý bộ nhớ tự học (`N`)**: xem danh sách cụm từ cá nhân AI đã học, tự dạy thêm cụm từ mới (VD: `"quán cô Ba" → Ăn uống`), hoặc xóa từng mục / xóa hết.
   - **Local SLM (Slow Path):** nút chọn file `.task` / `.bin` (Gemma / Qwen 4-bit) từ bộ nhớ ngoài qua Android Storage Access Framework, xem trạng thái đã nạp, và nút **Gỡ model SLM** để giải phóng bộ nhớ.
5. **Giao diện & Chủ đề:**
   - 3 chế độ chủ đề: **Giáng sinh** (tông xanh ngọc đêm đông + mũ Noel), **Sáng Classic**, **Tối Classic**.
   - Công tắc bật/tắt **Hiệu ứng tuyết rơi** độc lập.
6. **Nhắc nhở & Cảnh báo tự động (Notifications + WorkManager):**
   - Nút cấp quyền thông báo Android 13+ (`POST_NOTIFICATIONS`).
   - Công tắc **Nhắc ghi chi tiêu mỗi tối** + chọn khung giờ (`20:00`, `21:00`, `22:00`).
   - Công tắc **Cảnh báo ngân sách 80% / 100%** (tự đẩy thông báo ngay khi vừa thêm giao dịch làm vượt ngưỡng!).
   - Công tắc **Nhắc lịch giao dịch định kỳ**.
   - Nút **Gửi thử thông báo ngay** để kiểm tra hiển thị trên thanh trạng thái.
7. **Tự ghi từ Thông báo Ngân hàng (Zero-Tap Auto-Logging):**
   - Công tắc bật/tắt dịch vụ lắng nghe thông báo.
   - Nút mở màn hình hệ thống cấp quyền **Notification Access** cho FinMate AI.
   - **4 nút giả lập thông báo ngân hàng 1 chạm** để demo/test ngay lập tức: `VCB -55k (Highlands)`, `MB -42k (Grab)`, `MoMo -65k (Phúc Long)`, `TCB +12,5tr (Lương)`.
8. **Tính cách Trợ lý AI (Persona):** Chọn *Chuyên gia / Bạn thân Gen Z / Nghiêm khắc*.
9. **Quyền riêng tư & Hiển thị:** Bật/tắt mặc định ẩn số dư khi mở app.
10. **Dữ liệu tài khoản:**
    - **Xuất báo cáo PDF tháng (`MonthlyPdfReportGenerator.kt`):** sinh file PDF khổ A4 chuyên nghiệp bằng Android `PdfDocument` gốc gồm thẻ KPI Thu/Chi/Ròng, biểu đồ tròn Donut vẽ trực tiếp lên PDF, bảng tiến độ Ngân sách, Sổ nợ còn mở và sổ giao dịch phân trang tự động.
    - **Xuất CSV** & **Nhập CSV** (đọc/ghi qua trình chọn file chuẩn Android SAF).
    - **Nạp dữ liệu mẫu tiếng Việt (Demo):** nạp nhanh trọn bộ dữ liệu Đợt 1–7 (kèm đủ 4 thẻ Cảm xúc, Latte Factor, Sổ nợ, Mục tiêu, Bộ nhớ AI tự học).
    - **Xóa toàn bộ dữ liệu tài khoản:** dọn sạch dữ liệu tài khoản đang đăng nhập (có hộp thoại xác nhận, đồng bộ xóa mềm lên Cloud).

---

### 4.6. Tiện ích hệ thống Android (Widget, Thông báo nền, Đồng bộ)

1. **Home Screen Widget (`FinMateBalanceWidgetProvider.kt`):**
   - Thêm từ màn hình chính điện thoại: nhấn giữ màn hình Home → chọn **Widgets → FinMate AI**.
   - Hiển thị nhanh Tổng số dư, Thu nhập & Chi tiêu tháng hiện tại (tự cập nhật mỗi khi có giao dịch mới!).
   - Gồm 2 nút tắt 1 chạm: **Chat AI** (mở thẳng Tab Trợ lý AI) và **Quét hóa đơn** (mở thẳng Tab Quét OCR) kể cả khi app đang mở ở tab khác (`launchMode="singleTop"`).
2. **Đồng bộ tự động 2 chiều (`SyncEngine.kt` & `FinMateSyncWorker.kt`):**
   - Tự đẩy lên Cloud sau ~700 ms mỗi khi thêm/sửa/xóa bất kỳ bản ghi nào (giao dịch, ví, ngân sách, mục tiêu, định kỳ, chat, sổ nợ, bộ nhớ AI).
   - Tự kéo thay đổi mới về mỗi khi mở lại app (`ON_RESUME`) và chạy định kỳ qua `WorkManager` khi có mạng.

---

## 5. Bảng Checklist Kiểm thử QA (22 Kịch bản cho bạn cùng nhóm tick test)

> **Hướng dẫn cho người test:** Chạy lần lượt từ nhóm I đến nhóm VI. Nếu bước nào lệch so với cột **Kết quả mong đợi**, hãy chụp màn hình (kèm tài khoản đang dùng và bước thao tác) gửi lại để xử lý ngay!

### Nhóm I — Đăng nhập, Phân quyền & Bảo mật
- [ ] **TC-01 · Đăng nhập nhanh Demo:** Bấm nút *"Tạo / Dùng tài khoản demo"* → vào thẳng Tổng quan với tên *Nguyễn Minh Anh*, thấy 3 ví, ~34 giao dịch, badge xanh **`Đã đồng bộ`**.
- [ ] **TC-02 · Đăng ký & Quên mật khẩu 2 bước:** Đăng xuất → bấm *Quên mật khẩu* → nhập `testmoi@finmate.app` → hiện câu hỏi *"Thành phố bạn sinh ra là ở đâu?"* → nhập đáp án `sai gon` + mật khẩu mới → đăng nhập lại bằng mật khẩu mới thành công *(nhớ đổi lại `Test@1234` sau khi test)*.
- [ ] **TC-03 · Admin Console & Khóa tài khoản (RBAC):** Đăng nhập `admin@finmate.app` (`Admin@1234`) → vào **Cài đặt → Mở Admin Console** → tìm `sinhvien@finmate.app` → bấm **Khóa** → đăng xuất và thử đăng nhập `sinhvien@finmate.app` (`User@1234`) → bị từ chối với thông báo tài khoản đã khóa → đăng nhập lại Admin, kiểm tra tab **Audit Log** có ghi nhận thao tác khóa, sau đó bấm **Mở khóa** lại.
- [ ] **TC-04 · Khóa PIN 4 số & Sinh trắc học:** Vào **Cài đặt → Khóa ứng dụng** → đặt PIN `1234` → tắt hẳn app rồi mở lại → bắt buộc nhập đúng `1234` mới vào được app (nhập sai báo lỗi) → sau đó tắt PIN nếu không cần dùng tiếp.

### Nhóm II — Tổng quan, Đa ví, Ngân sách & Lịch sử
- [ ] **TC-05 · Tổng quan & Analytics (`demo@finmate.app`):** Kiểm tra 3 ví hiển thị đúng số dư, bấm nút **Con mắt** ẩn/hiện số tiền, thấy **Điểm Sức khỏe Tài chính**, **Streak**, cảnh báo **Chi tiêu bất thường (`680k`)**, biểu đồ **Donut** & **Cột 6 tháng**, thanh cảnh báo ngân sách *Mua sắm* vượt 100% (đỏ) và *Ăn uống* gần chạm 100% (vàng).
- [ ] **TC-06 · Chế độ Lịch & Bộ lọc Sổ giao dịch:** Vào **Sổ & Mục → Sổ** → gõ từ khóa `"trà sữa"` để tìm kiếm → thử lọc theo Danh mục `Ăn uống` → bấm biểu tượng **Lịch** góc phải xem chi tiêu từng ngày và chạm vào ngày `19` để xem giao dịch ngày đó.
- [ ] **TC-07 · Đa ví & Chuyển tiền giữa 2 ví:** Vào **Sổ & Mục → Kế hoạch** → bấm **Chuyển tiền** `500.000 đ` từ *Ngân hàng* sang *Tiền mặt* → kiểm tra *Ngân hàng* giảm 500k, *Tiền mặt* tăng 500k, **Tổng số dư không đổi** và không cộng nhầm vào Chi tiêu tháng.
- [ ] **TC-08 · Ngân sách & Sao chép tháng trước:** Vào **Sổ & Mục → Ngân sách** → chuyển sang tháng sau (`Tháng 01, 2027`) → bấm **Sao chép từ tháng trước** → toàn bộ 5 hạn mức tự động được tạo sang tháng 01/2027.

### Nhóm III — Edge AI Fast Path, Tự học cá nhân, Persona & Slow Path
- [ ] **TC-09 · Chat AI Ghi tiêu + Độ trễ TextCNN:** Vào Tab **Trợ lý AI** → lần lượt gửi:
  1. `"sáng ăn bún bò 45k"` → tự tạo chi tiêu `45.000 đ` mục `Ăn uống`, hiện badge `TextCNN .tflite · <10 ms`.
  2. `"do xang 50 canh"` → tự tạo chi tiêu `50.000 đ` mục `Di chuyển`.
  3. `"nhận thưởng 1tr5"` → tự tạo thu nhập `1.500.000 đ` mục `Thu nhập`.
  4. `"tháng này ăn uống hết bao nhiêu?"` → trả về con số **khớp 100%** với Tổng mục Ăn uống trên Tổng quan.
- [ ] **TC-10 · Nhập Giọng nói tiếng Việt:** Bấm biểu tượng **Micro** trong Chat AI → nói `"uống cà phê 35 nghìn"` → tự nhận chữ và gửi ghi giao dịch.
- [ ] **TC-11 · Edge AI Tự học theo thói quen (On-Device Personalization):** Gửi `"đi quán cô Ba 40k"` → nếu AI gán sai danh mục, bấm nút **Chỉnh sửa** dưới bong bóng bot → đổi sang `Ăn uống` và Lưu → vào **Cài đặt → Quản lý bộ nhớ tự học** xác nhận cụm từ đã được lưu → quay lại Chat gõ `"quán cô Ba 50k"` → AI nhận ngay `Ăn uống` với nhãn **`Bộ nhớ cá nhân · 100%`**!
- [ ] **TC-12 · Đổi 3 Tính cách AI & AI Tư vấn (Slow Path RAG):** Ở đầu Tab Trợ lý AI, lần lượt đổi giữa **Chuyên gia → Bạn thân Gen Z → Nghiêm khắc** và bấm nút **AI Tư vấn** (hoặc gõ *"Tháng này tôi tiêu hoang mục nào?"*) → kiểm tra giọng điệu thay đổi rõ rệt nhưng mọi con số thu/chi/vượt ngân sách đều **chính xác 100%**.
- [ ] **TC-13 · Benchmark tốc độ NLP:** Vào **Cài đặt → Chạy thử Benchmark tốc độ NLP (10 câu)** → hiển thị báo cáo độ trễ trung bình (ms/câu) và độ chính xác ngay trên máy.

### Nhóm IV — Offline OCR, Line-Item Tách món & Share-to-Log
- [ ] **TC-14 · Quét Hóa đơn mẫu & Tách từng món (Line-Item OCR):** Vào Tab **Quét OCR** → bấm nút **"Thử ngay"** (mẫu Bách Hóa Xanh) → kiểm tra `ReceiptConfirmSheet` bắt đúng tổng `185.000 đ` (lọc bỏ tiền thừa `315k`), hiện danh sách từng món hàng → thử chuyển sang chế độ **Tách lưu N giao dịch** → bấm Lưu → quay lại tab **Sổ** kiểm tra đủ N giao dịch riêng lẻ!
- [ ] **TC-15 · Chọn ảnh hóa đơn / Share-to-Log:** Bấm **Chọn ảnh từ thư viện** chọn 1 ảnh hóa đơn hoặc bill chuyển khoản (hoặc từ app Ảnh của Android bấm **Chia sẻ → FinMate AI**) → app tự chuyển vào Tab Quét OCR, nhận diện số tiền & mở bảng xác nhận lưu.

### Nhóm V — Tính năng Đột phá Đợt 6 & Đợt 7 (Điểm ăn tiền)
- [ ] **TC-16 · Zero-Tap Tự ghi từ Thông báo Ngân hàng:** Vào **Cài đặt → Tự ghi từ Thông báo Ngân hàng** → bấm thử các chip demo **`VCB -55k (Highlands)`** và **`TCB +12,5tr (Lương)`** → thấy thông báo hệ thống bật lên, tiền tự cộng/trừ vào ví và xuất hiện trong Sổ với nhãn nguồn **`Ngân hàng`**.
- [ ] **TC-17 · Sổ nợ, Chia tiền nhóm & VietQR Offline:** Vào **Sổ & Mục → Sổ nợ**:
  1. Bấm nút **`QR`** ở khoản *Minh Khôi · 170.000 đ* → nhập 1 STK + chọn ngân hàng (VD: Vietcombank) → hiện **mã QR chuẩn VietQR** kèm tên ngân hàng, STK và đúng `170.000 đ` (thử quét bằng app ngân hàng thật để kiểm chứng tự điền sẵn số tiền!).
  2. Bấm **Chia tiền nhóm** → tạo bill `400.000 đ` chia đều cho 2 người bạn + tích ghi phần của mình → kiểm tra tự sinh 2 phiếu nợ và 1 giao dịch chi tiêu.
  3. Bấm **Đã trả** ở 1 khoản nợ → chọn ghi nhận vào ví → số dư ví tự động tăng/giảm tương ứng.
- [ ] **TC-18 · Radar Hành vi, Latte Factor, Cảm xúc & Ngày 0 Đồng:**
  1. Trên **Tổng quan**, bấm thẻ **Radar Hành vi & Ngày 0 Đồng** → kiểm tra hiển thị đủ **Heatmap 7×4**, **Latte Factor** (Cà phê & Trà sữa, Săn sale, Gọi xe, Ăn vặt kèm tổng quy đổi ×12 tháng), và **Lịch 28 ngày 0đ** màu xanh kiểu GitHub.
  2. Thử gắn thẻ Cảm xúc (`😤 Stress`, `🎯 Thiết yếu`, `😊 Vui vẻ`) khi thêm/sửa vài giao dịch (hoặc dùng `testmoi@finmate.app` bấm **Nạp dữ liệu mẫu**) → mở lại Radar kiểm tra phần **Chi tiêu theo Cảm xúc** hiển thị tỷ trọng & cảnh báo tâm lý.
- [ ] **TC-19 · AI Lộ trình đạt Mục tiêu (Goal Coach):** Vào **Sổ & Mục → Kế hoạch → Mục tiêu tiết kiệm** → bấm nút **`AI Lộ trình`** trên mục tiêu *"Du lịch Đà Lạt cùng nhóm"* (Cần tăng tốc) và *"Mua Laptop đồ án AI"* → kiểm tra hiển thị mức cần tiết kiệm **ngày/tuần/tháng**, các gợi ý cắt giảm có số ngày rút ngắn **`-X ngày`**, rồi bấm **Hỏi Trợ lý AI lập kế hoạch sâu hơn** để chuyển sang Chat phân tích tiếp.

### Nhóm VI — Offline Airplane Mode, Xuất PDF/CSV, Giao diện, Thông báo & Widget
- [ ] **TC-20 · Kiểm chứng 100% Offline (Chế độ máy bay — Bắt buộc cho Demo Bảo vệ):**
  1. Bật **Airplane Mode** (tắt hoàn toàn Wi-Fi & 4G).
  2. Thực hiện liên tiếp 4 việc: **Chat ghi tiêu**, **Quét hóa đơn (Thử ngay)**, **Bấm AI Tư vấn**, **Mở mã VietQR đòi nợ**.
  3. Xác nhận cả 4 luồng chạy mượt không báo lỗi mạng; badge trên Tổng quan hiện **`Offline (x)`**.
  4. Tắt Airplane Mode → chờ vài giây (hoặc bấm vào badge) → badge chuyển xanh **`Đã đồng bộ`** và dữ liệu mới xuất hiện trên bảng Supabase!
- [ ] **TC-21 · Xuất báo cáo PDF tháng, Xuất/Nhập CSV & Giao diện:**
  1. Vào **Cài đặt → Xuất báo cáo PDF (Tháng 12, 2026)** → lưu file `.pdf` và mở kiểm tra có đủ thẻ KPI, biểu đồ tròn Donut, ngân sách, sổ nợ và bảng chi tiết.
  2. Thử **Xuất CSV**; chuyển sang `testmoi@finmate.app` thử **Nhập CSV** vừa xuất.
  3. Vào **Cài đặt → Giao diện & Chủ đề**: chuyển thử **Giáng sinh ↔ Sáng Classic ↔ Tối Classic** và bật/tắt **Hiệu ứng tuyết rơi**.
- [ ] **TC-22 · Thông báo tự động & Home Screen Widget:**
  1. Vào **Cài đặt → Nhắc nhở & Cảnh báo tự động** → bấm **Cấp quyền** (nếu Android 13+) → bấm **Gửi thử thông báo ngay** → thấy thông báo hiện trên thanh trạng thái.
  2. Thêm 1 khoản chi `Ăn uống` lớn để vượt 100% ngân sách tháng → xác nhận thông báo cảnh báo ngân sách tự bật lên.
  3. Ra màn hình chính Android → thêm **Widget FinMate AI** → xác nhận hiển thị đúng số dư, bấm nút **Chat AI** và **Quét** trên Widget mở đúng thẳng tab tương ứng.
