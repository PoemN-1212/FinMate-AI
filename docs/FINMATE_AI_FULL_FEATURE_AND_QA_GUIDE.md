# TÀI LIỆU MÔ TẢ TOÀN BỘ CHỨC NĂNG & HƯỚNG DẪN KIỂM THỬ (QA) — FINMATE

> **Phiên bản tài liệu:** Bản hoàn chỉnh chuẩn thương mại (Đợt 1 → Đợt 7 + Action Agent + Ví Ngân hàng VietQR + Admin Portal)  
> **Cập nhật lần cuối:** 24/12/2026  
> **Tên ứng dụng:** **FinMate** (`com.example.pjmobile`) · Android (Kotlin + Jetpack Compose + Material Design 3)  
> **Repository GitHub:** https://github.com/PoemN-1212/FinMate-AI.git  
> **Kiểm chứng tự động:** **85/85 Unit Tests Pass** · 0 lỗi, 0 warning

---

## MỤC LỤC NHANH
1. [Tổng quan kiến trúc & Điểm khác biệt cốt lõi](#1-tổng-quan-kiến-trúc--điểm-khác-biệt-cốt-lõi)
2. [Hướng dẫn cài đặt & chạy app cho bạn cùng nhóm](#2-hướng-dẫn-cài-đặt--chạy-app-cho-bạn-cùng-nhóm)
3. [Danh sách 4 tài khoản mẫu đã nạp sẵn trên Database Supabase](#3-danh-sách-4-tài-khoản-mẫu-đã-nạp-sẵn-trên-database-supabase)
4. [Mô tả chi tiết TOÀN BỘ chức năng hiện có trong ứng dụng](#4-mô-tả-chi-tiết-toàn-bộ-chức-năng-hiện-có-trong-ứng-dụng)
   - [4.1. Xác thực, Bảo mật & FinMate Admin Portal (RBAC tách biệt)](#41-xác-thực-bảo-mật--finmate-admin-portal-rbac-tách-biệt)
   - [4.2. Tab 1 — Tổng quan (Dashboard) & Radar Hành vi](#42-tab-1--tổng-quan-dashboard--radar-hành-vi)
   - [4.3. Tab 2 — Trợ lý FinMate (Edge AI Fast Path, Action Agent & Slow Path RAG)](#43-tab-2--trợ-lý-finmate-edge-ai-fast-path-action-agent--slow-path-rag)
   - [4.4. Tab 3 — Quét Hóa đơn (Offline OCR, Tách món & Share-to-Log)](#44-tab-3--quét-hóa-đơn-offline-ocr-tách-món--share-to-log)
   - [4.5. Tab 4 — Sổ & Mục (5 mục con: Sổ, Ngân sách, Kế hoạch, Sổ nợ, Cài đặt)](#45-tab-4--sổ--mục-5-mục-con-sổ-ngân-sách-kế-hoạch-sổ-nợ-cài-đặt)
   - [4.6. Tiện ích hệ thống Android (Widget, Thông báo nền, Đồng bộ im lặng)](#46-tiện-ích-hệ-thống-android-widget-thông-báo-nền-đồng-bộ-im-lặng)
5. [Bảng Checklist Kiểm thử QA (25 Kịch bản cho bạn cùng nhóm tick test)](#5-bảng-checklist-kiểm-thử-qa-25-kịch-bản-cho-bạn-cùng-nhóm-tick-test)

---

## 1. Tổng quan kiến trúc & Điểm khác biệt cốt lõi

**FinMate** là ứng dụng quản lý tài chính cá nhân xây dựng theo mô hình **Offline-First + Cloud Sync im lặng + Edge AI Đa tầng (100% không gọi Cloud AI trả phí)**:

| Tầng công nghệ | Chi tiết triển khai thực tế trong ứng dụng |
| :--- | :--- |
| **Giao diện & Trải nghiệm** | Kotlin + Jetpack Compose (Material Design 3), 4 Tab chính + 5 mục con + **Admin Portal riêng biệt** + Khóa PIN/Vân tay. Giao diện gọn sạch chuẩn app thương mại (đồng bộ nền hoàn toàn im lặng, không hiện nút đồng bộ hay badge Online/Offline thừa; hỗ trợ đầy đủ `imePadding()` chống bàn phím che ô Chat; mọi hàng nút căn 1 dòng đẹp trên màn hình hẹp 360dp). |
| **Lưu trữ Dual-DB (Offline-First)** | • **Room SQLite v5** trên thiết bị là nguồn dữ liệu chính: mọi thao tác tức thì `< 10 ms`, chạy trọn vẹn cả khi bật **Chế độ máy bay (Airplane Mode)**.<br>• **Supabase Cloud (PostgreSQL + Auth + RLS + Storage)** đồng bộ ngầm 2 chiều theo **Delta Sync (UUID + Last-Write-Wins)** tự động sau ~0,7 giây mỗi khi thay đổi, khi mở lại app (`ON_RESUME`) và chạy nền qua `WorkManager`. |
| **Edge AI Tầng 1 — Fast Path NLP & Action Agent** | • Mô hình **TextCNN** chưng cất tri thức từ `XLM-RoBERTa-base` (Semi-Supervised Knowledge Distillation trên 20.000 câu không nhãn), xuất file `finmate_textcnn.tflite` (`1,30 MB`) + `vocab.json` + bộ bóc tiền/thời gian `VietnameseAmountParser` (hỗ trợ cả `2tr5 hàng tháng`, `45k5`, `2 củ rưỡi`, `50 cành`). Suy luận `< 10 ms` ngay trên CPU.<br>• **Offline Action Agent (`ChatActionParser`)**: hiểu và **tự tạo thật** Sổ nợ (Cho vay/Đi vay), Ngân sách tháng, Mục tiêu tiết kiệm (kèm hạn), Giao dịch định kỳ, Chuyển tiền giữa 2 ví, truy vấn Sổ nợ/Mục tiêu và trả lời hội thoại + kiến thức tài chính.<br>• **Bộ nhớ tự học cá nhân (`nlp_corrections`)**: tự ghi nhớ thói quen đặt tên của riêng từng người dùng. |
| **Edge AI Tầng 2 — Offline Receipt OCR** | **CameraX + Google ML Kit Text Recognition v2 (Bundled)** nhận diện hóa đơn không cần mạng + `ReceiptParser` bóc chuẩn `TỔNG CỘNG` (lọc tiền khách đưa/tiền thừa/MST), nhận diện ảnh chụp màn hình chuyển khoản ngân hàng, **tách từng món hàng (Line-Item OCR)** và nhận ảnh trực tiếp qua **Share-to-Log**. |
| **Edge AI Tầng 3 — Slow Path RAG & Local SLM** | **MediaPipe LLM Inference (`tasks-genai`)** nạp model lượng tử 4-bit (`.task`/`.bin`) từ bộ nhớ ngoài qua SAF (giữ APK nhẹ) + `BuildRagContextUseCase` đóng gói JSON số liệu thật từ Room DB sinh lời khuyên **0% bịa số liệu** (có `RuleBasedAdvisorFallback` khi chưa nạp file model SLM). |
| **Tính năng khác biệt thị trường** | • **Luồng thống nhất Ví Ngân hàng ↔ VietQR Offline (Privacy-First):** gắn STK cục bộ theo từng Ví Ngân hàng trên máy (không đẩy lên Cloud), tạo QR tĩnh/động nhận tiền nhanh ngay trên thẻ ví, chuyển nhanh nhiều ví ngân hàng trong Sổ nợ + nút 1 chạm *Đã thu vào ví này*.<br>• **Zero-Tap Auto-Logging:** đọc thông báo biến động số dư VCB, MB, TCB, BIDV, ACB, TPBank, MoMo, ZaloPay ngay trên máy (`NotificationListenerService`) + 4 nút giả lập demo 1 chạm.<br>• **Radar Hành vi:** Heatmap 7×4 khung giờ, Latte Factor (quy đổi ×12 tháng), Chi tiêu theo Cảm xúc (Mood Tag), Thử thách Ngày 0 Đồng 28 ngày.<br>• **AI Lộ trình Mục tiêu (Goal Coach)** & **3 Tính cách Trợ lý (Persona)**. |

---

## 2. Hướng dẫn cài đặt & chạy app cho bạn cùng nhóm

1. Clone hoặc cập nhật nhánh `main` mới nhất từ GitHub:
   ```bash
   git clone https://github.com/PoemN-1212/FinMate-AI.git
   ```
   *(Nếu đã clone trước đó chỉ cần chạy `git checkout main` và `git pull origin main`.)*
2. Mở thư mục dự án bằng **Android Studio** (chờ Gradle Sync hoàn tất — file `local.properties` sẽ tự sinh).
3. Chọn máy ảo Android (`API 34–37`) hoặc cắm điện thoại Android thật bật **USB Debugging** (`minSdk = 24`).
4. Bấm **Run (▶)** để cài đặt ứng dụng **FinMate**.
5. **Không cần cài XAMPP hay chạy server cục bộ:** app nối thẳng tới **Supabase Cloud** qua HTTPS và dữ liệu mẫu đã có sẵn cho tất cả tài khoản test!

---

## 3. Danh sách 4 tài khoản mẫu đã nạp sẵn trên Database Supabase

Toàn bộ dữ liệu dưới đây đã có sẵn trên **Supabase Cloud** — chỉ cần đăng nhập trên bất kỳ điện thoại hay máy ảo nào là dữ liệu tự động kéo về sau 1–2 giây:

| # | Vai trò | Email | Mật khẩu | Họ tên | Câu hỏi bảo mật → Đáp án | Vai trò & Dữ liệu mẫu sẵn có |
| :-: | :---: | :--- | :--- | :--- | :--- | :--- |
| **1** | **`ADMIN`** | `admin@finmate.app` | `Admin@1234` | Quản Trị Viên FinMate | *Tên trường đại học của bạn là gì?* → **`finmate`** | **Tài khoản Quản trị chuyên biệt:** đăng nhập mở thẳng **FinMate Admin Portal** (Biểu đồ Donut cơ cấu User/Trạng thái, Top 5 hoạt động ẩn danh, Quản lý & Chi tiết User, Khóa/Mở khóa, Đổi quyền, Audit Log; có nút chuyển sang *Ví cá nhân*). Dữ liệu cá nhân đi kèm: 3 ví, 31 GD, 4 ngân sách, 3 mục tiêu, 2 định kỳ, 4 sổ nợ, 3 AI tự học. |
| **2** | **`USER`** | `demo@finmate.app` | `Demo@1234` | Nguyễn Minh Anh | *(Nút 1 chạm **"Tạo / Dùng tài khoản demo"**)* | **Tài khoản User Demo đầy đủ nhất (KHÔNG thấy Admin):** 3 ví, **35+ giao dịch** (T10–T12/2026, đủ 9 danh mục, có Latte Factor, đỉnh tối T6–T7, đột biến Z-score `680k`), **5 ngân sách** (có mục đỏ >100% & vàng >80%), **3 mục tiêu có hạn**, **3 lịch định kỳ**, **4 khoản Sổ nợ/Split Bill**, **3 cụm AI tự học**, **15+ tin chat**. |
| **3** | **`USER`** | `sinhvien@finmate.app` | `User@1234` | Trần Bảo Ngọc | *Món ăn yêu thích của bạn là gì?* → **`bun bo`** | **Tài khoản User đầy đủ dữ liệu:** 3 ví, 31 GD, 4 ngân sách, 3 mục tiêu, 2 định kỳ, 4 sổ nợ, 3 AI tự học — dùng để test góc nhìn người dùng thường & test bị `admin@finmate.app` **khóa / mở khóa**. |
| **4** | **`USER`** | `testmoi@finmate.app` | `Test@1234` | Lê Minh Khoa | *Thành phố bạn sinh ra là ở đâu?* → **`sai gon`** | **Tài khoản trắng (Cold-Start — 0 giao dịch):** test giao diện trống, **Quên mật khẩu 2 bước** (`sai gon`), bấm **"Nạp dữ liệu mẫu"** (có sẵn 4 thẻ Cảm xúc `Mood`), **Nhập CSV**, và tạo mới khi bật Airplane Mode. |

---

## 4. Mô tả chi tiết TOÀN BỘ chức năng hiện có trong ứng dụng

### 4.1. Xác thực, Bảo mật & FinMate Admin Portal (RBAC tách biệt)

1. **Đăng nhập / Đăng ký (`AuthFlow.kt`):**
   - Đăng nhập bằng Email & Mật khẩu (có nút mắt ẩn/hiện mật khẩu, tùy chọn *Nhớ đăng nhập* cho phép mở app khi mất mạng), nút 1 chạm **Tạo / Dùng tài khoản demo** (`demo@finmate.app`, vai trò `USER` thuần).
   - Đăng ký kiểm tra độ mạnh mật khẩu theo thời gian thực + chọn **Câu hỏi bảo mật** (đáp án băm `bcrypt` lưu trong schema `private.user_security` trên PostgreSQL).
   - Chặn đăng nhập ngay lập tức nếu tài khoản đang ở trạng thái **`LOCKED`**.
2. **Quên mật khẩu 2 bước (không cần email OTP):**
   - Nhập Email → lấy đúng câu hỏi bảo mật qua RPC → nhập đáp án + mật khẩu mới để đặt lại tức thì.
3. **Khóa ứng dụng (`AppLockScreen.kt`):**
   - **Mã PIN 4 số** băm `PBKDF2WithHmacSHA256` kèm salt ngẫu nhiên + mở khóa **Vân tay / Khuôn mặt (`BiometricPrompt`)**.
4. **Phân quyền RBAC tách bạch & FinMate Admin Portal (`AdminConsoleScreen.kt`):**
   - **Tài khoản `USER` thường:** tuyệt đối **không hiển thị** bất kỳ nút, badge hay chữ nào liên quan đến Admin; lớp Postgres RLS & RPC cũng chặn cứng mọi truy cập trái phép.
   - **Tài khoản `ADMIN` (`admin@finmate.app`):** đăng nhập sẽ mở **thẳng vào FinMate Admin Portal** (có nút **`Ví cá nhân`** góc trên để chuyển sang giao diện quản lý chi tiêu cá nhân khi cần, và nút **Đăng xuất** trực tiếp trên thanh tiêu đề).
   - **Tab 1 — Tổng quan Admin:**
     - **6 Thẻ KPI:** Tổng tài khoản, Đang hoạt động, Đang bị khóa, Mới 7 ngày, Tổng giao dịch, Tổng Ví · Mục tiêu.
     - **Biểu đồ Tròn đôi (Donut Chart):** hiển thị trực quan cơ cấu **Trạng thái tài khoản** (*Hoạt động vs Bị khóa*, % ở tâm) và **Phân bổ vai trò** (*User vs Admin*).
     - **Biểu đồ Cột ngang — Top 5 Hoạt động ẩn danh:** so sánh mức độ tương tác (số giao dịch & số ví) giữa các tài khoản mà **không truy cập nội dung chi tiêu cá nhân** (bấm vào từng dòng để xem chi tiết tài khoản).
     - **Chỉ số Vận hành & An toàn:** TB giao dịch/user, TB ví/user, tỷ lệ hoạt động (%), trạng thái bảo mật (`RLS PostgreSQL`, `RBAC RPC`, `Edge AI On-Device`) + khung Nguyên tắc bảo vệ quyền riêng tư.
   - **Tab 2 — Quản lý Người dùng:**
     - Tìm kiếm theo tên/email, lọc nhanh theo Vai trò (`Admin / User`) và Trạng thái (`Hoạt động / Đã khóa`).
     - Chạm vào từng tài khoản mở **BottomSheet Chi tiết Tài khoản** (Avatar, Ngày tạo, Lần đăng nhập gần nhất, Số giao dịch, Số ví, Vai trò, Trạng thái).
     - Thao tác **Khóa / Mở khóa** (thu hồi ngay phiên `auth.sessions` và chặn ở RLS) và **Cấp / Hạ quyền Admin** đều có **hộp thoại xác nhận** tránh bấm nhầm (chặn tự khóa/tự hạ quyền chính mình).
   - **Tab 3 — Audit Log (Nhật ký kiểm toán):**
     - Ghi vết đầy đủ các hành động quản trị với nhãn phân màu (`LOCK_USER`, `UNLOCK_USER`, `CHANGE_ROLE`…), email người thực hiện, đối tượng bị tác động và dấu thời gian.

---

### 4.2. Tab 1 — Tổng quan (Dashboard) & Radar Hành vi

1. **Thanh tiêu đề & Bộ chọn tháng:** Logo Ngọc Trai (Pearl Wallet), lời chào theo chủ đề *(gọn sạch, đồng bộ nền tự chạy im lặng)*, và thanh chọn tháng `< Tháng 12, 2026 >` (chạm để về tháng hiện tại).
2. **Thẻ Số dư Tổng quan (Hero Card):** Tổng số dư cộng dồn các ví, nút mắt **Ẩn/Hiện số tiền**, Dòng tiền ròng tháng (`Thu - Chi`), Tỷ lệ tiết kiệm (%), và 2 ô Thu / Chi kèm **% biến động so với tháng trước (MoM Delta)**.
3. **Dải Ví & Tài khoản (cuộn ngang):** Hiển thị số dư thực tế từng ví (*Tiền mặt*, *Ngân hàng*, *Ví điện tử*…).
4. **Sức khỏe Tài chính & Dự báo (`FinancialAnalyticsEngine`):** Điểm `0–100` + xếp hạng, chuỗi ngày ghi chép (**Streak** + huy hiệu), **Safe-to-Spend** (an toàn để tiêu mỗi ngày) và cảnh báo tốc độ tiêu **Burn-Rate**.
5. **Phát hiện Chi tiêu Bất thường & Trùng lặp:** Quét đột biến bằng **Z-score** (VD: tiệc `680k`) và cảnh báo giao dịch nghi trùng lặp trong `< 5 phút`.
6. **Thẻ Radar Hành vi & Ngày 0 Đồng → Bấm mở `BehavioralInsightsSheet.kt`:**
   - **Bản đồ nhiệt Khung giờ 7×4 (`T2–CN` × `Sáng/Trưa/Chiều/Tối`):** tô màu nóng/lạnh và tự kết luận khung giờ rò rỉ mạnh nhất.
   - **Radar Rò rỉ tiền ngầm (Latte Factor):** gom 4 nhóm rò rỉ nhỏ (*Cà phê & Trà sữa*, *Mua sắm nhỏ / Săn sale*, *Gọi xe công nghệ*, *Ăn vặt & Tiện lợi*), quy đổi tổng thất thoát **cả năm (`×12`)** và gợi ý cắt giảm 30%.
   - **Chi tiêu theo Cảm xúc (Mood Analytics):** phân tích theo 4 tâm trạng (`🎯 Thiết yếu`, `😊 Vui vẻ`, `🥂 Xã giao`, `😤 Stress`), cảnh báo tâm lý nếu chi lúc *Stress* cao hơn *Thiết yếu*.
   - **Thử thách Ngày 0 Đồng (28 ngày):** lưới lịch xanh kiểu GitHub (`0đ Hoàn hảo` / `≤ 100k` / `> 100k`) + nút chuyển nhanh sang Mục tiêu tiết kiệm.
7. **Thẻ tóm tắt Sổ nợ, Biểu đồ Donut cơ cấu chi tiêu, Biểu đồ Cột 6 tháng, Cảnh báo Ngân sách tháng, 5 Giao dịch gần nhất** & nút nổi **`+`** thêm nhanh giao dịch.

---

### 4.3. Tab 2 — Trợ lý FinMate (Edge AI Fast Path, Action Agent & Slow Path RAG)

1. **Thanh đổi 3 Tính cách Trợ lý (AI Persona):** **Chuyên gia** (điềm đạm), **Bạn thân Gen Z** (vui tính), **Nghiêm khắc** ("cà khịa" nhẹ giữ kỷ luật) — áp dụng đồng bộ cho toàn bộ phản hồi Chat, Action Agent, RAG và Goal Coach.
2. **Offline Action Agent (`ChatActionParser.kt` — Ra lệnh tự tạo thật vào Database trong `< 5 ms`):**
   - **Tạo Sổ nợ (Cho vay / Đi vay):** `"cho Minh Khôi vay 200k tiền lẩu"`, `"Hoàng Nam nợ mình 150k tiền cơm"`, `"mình nợ Ngọc Anh 55k trà sữa"`, `"mượn Tuấn 1tr2 đóng học phí"`.
   - **Truy vấn Sổ nợ:** `"ai đang nợ mình?"`, `"xem sổ nợ"` → in danh sách thật & tổng phải thu/phải trả.
   - **Đặt / Cập nhật Ngân sách tháng:** `"đặt ngân sách ăn uống 2tr"`, `"tạo hạn mức mua sắm 800k tháng sau"`.
   - **Tạo & Xem Mục tiêu tiết kiệm:** `"tạo mục tiêu mua iPad 15tr trong 6 tháng"`, `"xem mục tiêu tiết kiệm"` (tự tính hạn & số tiền cần để dành mỗi ngày).
   - **Tạo Giao dịch định kỳ:** `"tạo lịch định kỳ tiền trọ 2tr5 hàng tháng"`, `"lịch định kỳ lương thực tập 8tr5 hàng tháng"`.
   - **Chuyển tiền giữa 2 ví:** `"chuyển 1tr từ ngân hàng sang tiền mặt"`, `"nạp 500k từ ngân hàng vào momo"` (tạo giao dịch `TRANSFER` đúng 2 ví, kèm nút *Chỉnh sửa*).
   - **Hội thoại & Kiến thức tài chính:** hiểu chào hỏi (*"xin chào"*), *"bạn làm được gì?"*, *"cảm ơn"*, và giải thích rõ *Quy tắc 50/30/20*, *Quỹ dự phòng khẩn cấp*, *Lãi kép*, *Chiến lược trả nợ Snowball/Avalanche*, *Mẹo tiết kiệm* (nếu người dùng đã nạp file Local SLM `.task`, câu hỏi kiến thức sẽ tự động chuyển cho SLM trả lời tự do như ChatGPT!).
3. **Fast Path NLP (`TextCNN .tflite` 1,30 MB + `VietnameseAmountParser`):**
   - Ghi nhanh chi tiêu / thu nhập tiếng Việt lóng, viết tắt, thiếu dấu (`"sáng ăn bún bò 45k"`, `"cf highland 55k"`, `"do xang 50 canh"`, `"nhận lương 12tr5"`), có nút **Chỉnh sửa giao dịch** ngay dưới bong bóng bot + cảnh báo tức thì nếu vừa vượt 80%/100% ngân sách.
   - Hỏi thống kê SQL chính xác 100% (`"hôm nay tiêu bao nhiêu?"`, `"tháng này ăn uống hết bao nhiêu?"`).
4. **Tự học theo thói quen cá nhân (On-Device Personalization):**
   - Khi bấm *Chỉnh sửa* giao dịch từ Chat/OCR và đổi sang danh mục khác, app tự lưu cụm từ vào bảng `nlp_corrections` để lần sau đoán đúng 100% theo cách nói riêng của bạn.
5. **Nhập bằng Giọng nói tiếng Việt (`vi-VN`):** bấm nút **Micro** cạnh ô nhập.
6. **Slow Path AI Tư vấn (`ADVICE_REQUEST` + On-Device RAG + Local SLM):**
   - Bấm nút **"AI Tư vấn"** hoặc hỏi *"Tháng này tôi tiêu hoang mục nào? Lập kế hoạch tiết kiệm với 800k còn lại"* → đóng gói JSON số liệu thật từ Room DB để tư vấn **0% bịa số liệu**.
7. **Hỗ trợ bàn phím hoàn chỉnh:** khung nhập + chip gợi ý luôn nổi gọn phía trên bàn phím và tự cuộn tới tin nhắn mới nhất.

---

### 4.4. Tab 3 — Quét Hóa đơn (Offline OCR, Tách món & Share-to-Log)

1. **Chụp CameraX trực tiếp** (có đèn Flash) + **Chọn ảnh từ thư viện** (`PickVisualMedia`) + nút **"Thử ngay"** mẫu hóa đơn Bách Hóa Xanh để test không cần hóa đơn giấy.
2. **ML Kit Text Recognition v2 (Bundled Offline) + `ReceiptParser`:** bóc chuẩn `TỔNG CỘNG / TOTAL` (loại bỏ tiền khách đưa, tiền thừa, SĐT/MST), nhận diện **ảnh chụp màn hình chuyển khoản ngân hàng**, và **tách từng dòng món hàng (Line-Item OCR)**.
3. **Bảng xác nhận (`ReceiptConfirmSheet.kt`):** chọn **Lưu gộp 1 giao dịch** hoặc **Tách lưu N giao dịch** theo từng món đã tích chọn (mỗi món tự gán danh mục riêng bằng `TextCNN`), xem văn bản OCR thô, tự nén & tải ảnh hóa đơn lên private bucket `receipts` của Supabase Storage khi có mạng.
4. **Share-to-Log:** chia sẻ ảnh chụp màn hình bill chuyển khoản từ Thư viện ảnh / Zalo / Ngân hàng sang **FinMate** → tự động mở Tab Quét hóa đơn và bóc tách lưu ngay!

---

### 4.5. Tab 4 — Sổ & Mục (5 mục con: Sổ, Ngân sách, Kế hoạch, Sổ nợ, Cài đặt)

1. **Mục con `Sổ`:** tìm kiếm ghi chú, lọc theo Loại / Danh mục / Nguồn (`Thủ công / Chat AI / OCR / Định kỳ / Mục tiêu / Sổ nợ / Ngân hàng`), chuyển chế độ **Danh sách ↔ Lịch chi tiêu theo ngày (Calendar Grid)**, nút **Xuất PDF nhanh**, thêm/sửa/xóa giao dịch + gắn **Thẻ Cảm xúc 1 chạm** + xem ảnh hóa đơn đính kèm.
2. **Mục con `Ngân sách`:** tổng quan hạn mức tháng, thanh tiến độ Xanh/Vàng/Đỏ cho từng danh mục, thêm/sửa/xóa, và nút **Chép tháng trước**.
3. **Mục con `Kế hoạch`:**
   - **Ví & Tài khoản + VietQR gắn trực tiếp vào Ví Ngân hàng (Privacy-First):**
     - Quản lý nhiều ví (*Tiền mặt*, *Ngân hàng*, *Ví điện tử*, *Thẻ tín dụng*), chuyển tiền giữa 2 ví.
     - Khi tạo/sửa ví loại **Ngân hàng** (tự đoán sẵn ngân hàng theo tên ví như *Vietcombank*, *MB Bank*, *Techcombank*, *BIDV*…), có mục tùy chọn gắn **Ngân hàng + STK + Tên chủ TK** lưu **100% cục bộ trên máy theo `walletId`** (không đồng bộ STK lên Cloud, không cần mật khẩu ngân hàng).
     - Ngay trên thẻ Ví Ngân hàng có nút icon **`QR`** mở **`QuickWalletVietQrDialog`**: sinh mã **VietQR nhận tiền chuẩn EMVCo / Napas 247** ngay tức thì — hỗ trợ cả **QR tĩnh** (để trống số tiền) lẫn **QR động** (nhập số tiền hoặc bấm chip nhanh `50k / 100k / 200k / 500k` + nội dung).
   - **Mục tiêu tiết kiệm & AI Goal Coach (`GoalCoachSheet.kt`):**
     - Tạo/sửa mục tiêu (chọn nhanh hạn `1 / 3 / 6 / 12 tháng`), nạp tiền trực tiếp từ ví.
     - Bấm **`AI Lộ trình`** xem đánh giá tiến độ (*Vượt tiến độ / Đúng lộ trình / Cần tăng tốc*), số tiền cần góp **mỗi ngày / tuần / tháng**, gợi ý cắt giảm từ dữ liệu thật kèm số ngày rút ngắn **`-X ngày`**, và nút **Hỏi AI tư vấn sâu**.
   - **Giao dịch định kỳ:** tạo lịch lặp `Hàng ngày / Hàng tuần / Hàng tháng / Hàng năm`, công tắc bật/tắt, tự sinh giao dịch khi đến hạn.
4. **Mục con `Sổ nợ` (Sổ Nợ / Cho vay, Chia tiền nhóm & VietQR Đa ví):**
   - Thẻ tổng quan *Họ nợ mình* vs *Mình nợ họ* + bộ lọc *Đang mở / Đã tất toán / Tất cả*.
   - Thêm khoản nợ đơn lẻ hoặc **Chia tiền nhóm (Split Bill)** (chia đều hoặc tùy chỉnh từng người + tùy chọn ghi phần của mình vào ví).
   - Bấm **`QR`** trên khoản Cho vay mở **`VietQrCollectDialog`**: tự lấy danh sách **Ví Ngân hàng đã gắn STK**, cho phép chuyển nhanh giữa nhiều ngân hàng (VCB / MB / TCB…) bằng dải chip phía trên, điền sẵn đúng số tiền nợ & nội dung chia bill, kèm nút 1 chạm **`Đã thu vào ví [Tên ví]`** để tất toán và cộng tiền thẳng vào đúng ví ngân hàng vừa hiện QR!
5. **Mục con `Cài đặt`:**
   - **Hồ sơ tài khoản:** Đổi họ tên, Đổi mật khẩu, Đăng xuất *(tài khoản `ADMIN` có thêm nút **Mở Admin Portal**; tài khoản `USER` hoàn toàn không thấy mục Admin)*.
   - **Khóa ứng dụng:** thiết lập/tắt **PIN 4 số** + **Vân tay/Khuôn mặt**.
   - **Trạng thái Edge AI:** xem model `finmate_textcnn.tflite` (`1,30 MB`), chạy **Benchmark tốc độ NLP (10 câu)** đo trực tiếp trên chip máy, **Quản lý bộ nhớ tự học cá nhân** (xem/dạy thêm/xóa cụm từ riêng), nạp/gỡ file **Local SLM (`.task`/`.bin`)** qua SAF.
   - **Giao diện & Chủ đề:** 3 chủ đề (**Giáng sinh**, **Sáng Classic**, **Tối Classic**) + bật/tắt **Hiệu ứng tuyết rơi**.
   - **Nhắc nhở & Cảnh báo tự động:** cấp quyền thông báo Android 13+, nhắc ghi chi tiêu mỗi tối (`20:00 / 21:00 / 22:00`), cảnh báo ngân sách `80%/100%`, nhắc lịch định kỳ, nút **Gửi thử thông báo ngay**.
   - **Tự ghi từ Thông báo Ngân hàng (Zero-Tap Auto-Logging):** bật/tắt + mở cấp quyền Notification Access + **4 chip giả lập 1 chạm** (`VCB -55k`, `MB -42k`, `MoMo -65k`, `TCB +12,5tr`).
   - **Tính cách Trợ lý AI (Persona)** & **Quyền riêng tư** (mặc định ẩn số dư).
   - **Dữ liệu tài khoản:** **Xuất báo cáo PDF A4** (KPI, biểu đồ Donut, ngân sách, sổ nợ, sổ chi tiết phân trang), **Xuất CSV / Nhập CSV**, **Nạp dữ liệu mẫu tiếng Việt (Demo)**, và **Xóa toàn bộ dữ liệu tài khoản**.

---

### 4.6. Tiện ích hệ thống Android (Widget, Thông báo nền, Đồng bộ im lặng)

1. **Home Screen Widget (`FinMateBalanceWidgetProvider.kt`):** xem nhanh Tổng số dư + Thu/Chi tháng ngay trên màn hình chính Android, kèm 2 nút 1 chạm mở thẳng **Chat AI** hoặc **Quét hóa đơn**.
2. **Đồng bộ tự động im lặng:** ghi tức thì vào Room SQLite và tự đồng bộ 2 chiều với Supabase Cloud sau ~0,7 giây khi có mạng, khi quay lại app (`ON_RESUME`) và chạy nền qua `WorkManager`.

---

## 5. Bảng Checklist Kiểm thử QA (25 Kịch bản cho bạn cùng nhóm tick test)

> **Hướng dẫn:** Chạy lần lượt từ Nhóm I → Nhóm VII. Nếu có bước nào không đúng mô tả, chụp ảnh màn hình + ghi rõ tài khoản & bước thao tác gửi lại để xử lý ngay.

### Nhóm I — Xác thực, RBAC tách biệt & FinMate Admin Portal
- [ ] **TC-01 · Đăng nhập Demo (`USER` thuần):** Bấm *"Tạo / Dùng tài khoản demo"* → vào thẳng **Tổng quan** tên *Nguyễn Minh Anh*, thấy 3 ví, 35+ GD; vào **Cài đặt** xác nhận **KHÔNG có** bất kỳ nút hay badge nào liên quan đến Admin.
- [ ] **TC-02 · Quên mật khẩu 2 bước:** Đăng xuất → bấm *Quên mật khẩu* → nhập `testmoi@finmate.app` → hiện câu hỏi *"Thành phố bạn sinh ra là ở đâu?"* → nhập `sai gon` + mật khẩu mới → đăng nhập thành công *(nhớ đặt lại `Test@1234` sau khi test)*.
- [ ] **TC-03 · FinMate Admin Portal & Biểu đồ (`admin@finmate.app`):** Đăng nhập `admin@finmate.app` (`Admin@1234`) → mở **thẳng vào Admin Portal**:
  1. Tab **Tổng quan**: thấy 6 KPI, **2 biểu đồ tròn Donut** (Trạng thái & Phân quyền), **Top 5 hoạt động ẩn danh** và thẻ Chỉ số Vận hành.
  2. Tab **Người dùng**: bấm vào `sinhvien@finmate.app` mở BottomSheet chi tiết → bấm **Khóa tài khoản** → xác nhận trên hộp thoại → thử đăng nhập `sinhvien@finmate.app` bị chặn → quay lại Admin xem **Audit Log** có ghi `LOCK_USER` → bấm **Mở khóa** lại.
  3. Bấm nút **`Ví cá nhân`** góc trên để sang giao diện chi tiêu cá nhân, rồi vào Cài đặt bấm **Mở Admin Portal** quay lại; thử nút **Đăng xuất** trực tiếp trên Admin Portal.
- [ ] **TC-04 · Khóa PIN 4 số & Vân tay:** Vào **Cài đặt → Khóa ứng dụng** → đặt PIN `1234` (bật thêm Vân tay nếu dùng máy thật) → tắt hẳn app mở lại → bắt buộc xác thực mới vào được app.

### Nhóm II — Tổng quan, Đa ví, Ngân sách & Lịch sử
- [ ] **TC-05 · Tổng quan & Analytics (`demo@finmate.app`):** Kiểm tra 3 ví, nút **Con mắt** ẩn/hiện số dư, Điểm sức khỏe, Streak, cảnh báo đột biến Z-score `680k`, Donut 6 màu, Cột 6 tháng, thanh ngân sách vàng/đỏ — thanh tiêu đề sạch không còn nút đồng bộ/Offline thừa.
- [ ] **TC-06 · Tìm kiếm, Lọc & Chế độ Lịch:** Vào **Sổ & Mục → Sổ** → tìm `"trà sữa"`, lọc danh mục `Ăn uống`, bật biểu tượng **Lịch** xem từng ngày trong tháng.
- [ ] **TC-07 · Ngân sách & Chép tháng trước:** Vào **Ngân sách** → kiểm tra 2 nút *Thêm hạn mức* / *Chép tháng trước* gọn 1 dòng → chuyển sang `Tháng 01, 2027` → bấm **Chép tháng trước**.

### Nhóm III — Edge AI Fast Path, Action Agent, Tự học, Persona & Bàn phím
- [ ] **TC-08 · Bàn phím Chat không bị che:** Vào Tab **Trợ lý AI** → chạm ô nhập tin nhắn → xác nhận bàn phím mở lên **đẩy khung nhập + nút Mic + nút Gửi + chip gợi ý nằm gọn ngay phía trên bàn phím** không bị che khuất.
- [ ] **TC-09 · Fast Path TextCNN (`< 10 ms`):** Gửi `"sáng ăn bún bò 45k"`, `"do xang 50 canh"`, `"nhận thưởng 1tr5"`, `"tháng này ăn uống hết bao nhiêu?"` → ghi đúng số tiền/danh mục & truy vấn SQL khớp 100% Tổng quan.
- [ ] **TC-10 · Offline Action Agent — Tự tạo Sổ nợ & Hỏi nợ:** Gửi `"cho Minh Khôi vay 200k tiền lẩu"` và `"mình nợ Ngọc Anh 55k trà sữa"`, sau đó hỏi `"ai đang nợ mình?"` → xác nhận tạo thật trong tab **Sổ nợ** và trả lời danh sách nợ chính xác.
- [ ] **TC-11 · Offline Action Agent — Tự đặt Ngân sách, Tạo Mục tiêu, Tạo Định kỳ & Chuyển ví:** Lần lượt gửi:
  1. `"đặt ngân sách ăn uống 2tr"` → kiểm tra mục *Ngân sách* cập nhật `2.000.000 đ`.
  2. `"tạo mục tiêu mua iPad 15tr trong 6 tháng"` → kiểm tra mục *Kế hoạch* có mục tiêu mới kèm hạn 6 tháng.
  3. `"tạo lịch định kỳ tiền trọ 2tr5 hàng tháng"` → kiểm tra *Kế hoạch → Định kỳ* có lịch `2.500.000 đ/tháng`.
  4. `"chuyển 1tr từ ngân hàng sang tiền mặt"` → kiểm tra ví *Ngân hàng* giảm 1tr, *Tiền mặt* tăng 1tr, Tổng số dư không đổi.
- [ ] **TC-12 · Hội thoại tự nhiên & Kiến thức tài chính:** Gửi `"xin chào"`, `"bạn làm được gì?"`, `"quy tắc 50/30/20 là gì?"`, `"quỹ dự phòng là gì?"` → trả lời tự nhiên đúng **Tính cách AI** đang chọn.
- [ ] **TC-13 · Giọng nói `vi-VN`, Tự học cá nhân & Đổi 3 Persona:**
  1. Bấm **Micro** nói `"uống cà phê 35 nghìn"` → tự ghi giao dịch.
  2. Gửi `"quán cô Ba 40k"` → bấm *Chỉnh sửa* đổi sang `Ăn uống` → lần sau gõ `"quán cô Ba 50k"` nhận ngay `Ăn uống` với nhãn **Tự học**.
  3. Đổi **Chuyên gia → Bạn thân Gen Z → Nghiêm khắc** và bấm **AI Tư vấn** → giọng điệu đổi rõ rệt, số liệu chuẩn 100%.
- [ ] **TC-14 · Benchmark tốc độ NLP trên thiết bị thật:** Vào **Cài đặt → Chạy thử Benchmark tốc độ NLP (10 câu)** → ghi nhận độ trễ trung bình (ms/câu) trên máy thật.

### Nhóm IV — Offline OCR, Line-Item Tách món & Share-to-Log
- [ ] **TC-15 · Giao diện Quét hóa đơn & Thử mẫu tách món:** Vào Tab **Quét OCR** → kiểm tra không còn badge `Offline OCR`, nút **`Chụp hóa đơn`** và **`Chọn ảnh`** nằm gọn **1 dòng** → bấm **"Thử ngay"** (Bách Hóa Xanh) → kiểm tra bóc chuẩn `185.000 đ` (lọc tiền thừa `315k`), thử chuyển sang **Tách lưu N món** và lưu thành công.
- [ ] **TC-16 · Camera thật / Chọn ảnh / Share-to-Log:** Chụp 1 hóa đơn thật hoặc từ app Ảnh bấm **Chia sẻ → FinMate** → mở thẳng Tab Quét, nhận diện số tiền & lưu kèm ảnh hóa đơn.

### Nhóm V — Ví Ngân hàng ↔ VietQR Privacy-First & Sổ nợ
- [ ] **TC-17 · Gắn STK cục bộ vào Ví Ngân hàng & QR nhận tiền nhanh:** Vào **Sổ & Mục → Kế hoạch**:
  1. Bấm icon **`QR`** trên thẻ ví *Ngân hàng* (hoặc tạo thêm 1 ví ngân hàng thứ 2 tên `"MB Bank"` và gắn STK) → nhập STK → hiện mã **VietQR tĩnh**.
  2. Bấm chip **`100k`** và nhập nội dung `"An trua"` → mã QR cập nhật động ngay tức thì (thử quét bằng app ngân hàng thật để kiểm chứng tự điền sẵn `100.000 đ`!).
- [ ] **TC-18 · VietQR đa ví trong Sổ nợ & Nút 1 chạm "Đã thu vào ví này":** Vào **Sổ nợ**:
  1. Bấm **`QR`** ở khoản *Hoàng Nam · 170.000 đ* → thấy chip chọn nhanh giữa các Ví Ngân hàng đã gắn STK + mã QR điền sẵn `170.000 đ`.
  2. Bấm **`Đã thu vào ví [Tên ví]`** → khoản nợ tự chuyển sang *Đã tất toán* và ví ngân hàng đó tự cộng `+170.000 đ`!
  3. Thử nút **Chia tiền nhóm** tạo bill chia cho 2 người bạn.

### Nhóm VI — Radar Hành vi, AI Goal Coach & Zero-Tap Bank
- [ ] **TC-19 · Radar Hành vi, Latte Factor, Cảm xúc & Ngày 0 Đồng:** Trên **Tổng quan**, bấm thẻ **Radar Hành vi & Ngày 0 Đồng** → kiểm tra Heatmap 7×4, Latte Factor (quy đổi ×12 tháng), Lịch 28 ngày 0đ; gắn thử thẻ Cảm xúc (`😤 Stress`, `🎯 Thiết yếu`) ở vài giao dịch (hoặc dùng `testmoi@finmate.app` bấm *Nạp dữ liệu mẫu*) để xem mục **Chi tiêu theo Cảm xúc**.
- [ ] **TC-20 · AI Lộ trình đạt Mục tiêu (Goal Coach):** Vào **Kế hoạch → Mục tiêu tiết kiệm** → bấm **`AI Lộ trình`** → kiểm tra mức góp ngày/tuần/tháng, gợi ý cắt giảm `-X ngày`, và bấm **Hỏi AI tư vấn sâu**.
- [ ] **TC-21 · Zero-Tap Tự ghi từ Thông báo Ngân hàng:** Vào **Cài đặt → Tự ghi từ Thông báo Ngân hàng** → bấm 4 nút giả lập (`VCB -55k`, `MB -42k`, `MoMo -65k`, `TCB +12,5tr`) → thông báo bật lên và tiền tự cộng/trừ vào ví + xuất hiện trong Sổ với nhãn **Ngân hàng**.

### Nhóm VII — Airplane Mode Offline, PDF/CSV, Giao diện, Thông báo & Widget
- [ ] **TC-22 · Demo 100% Offline (Chế độ máy bay):** Bật **Airplane Mode** → thực hiện liên tiếp **Chat ghi tiêu + Tạo sổ nợ qua Chat + Quét hóa đơn mẫu + AI Tư vấn + Mở mã VietQR** → mọi thứ hoạt động tức thì không báo lỗi mạng → tắt Airplane Mode chờ vài giây → mở Supabase / máy thứ 2 kiểm tra dữ liệu mới đã tự động đồng bộ lên Cloud!
- [ ] **TC-23 · Xuất PDF A4 & Xuất/Nhập CSV:** Vào **Cài đặt → Xuất báo cáo PDF** kiểm tra đủ KPI, Donut Chart, ngân sách, sổ nợ & bảng chi tiết; thử **Xuất CSV** rồi sang `testmoi@finmate.app` **Nhập CSV**.
- [ ] **TC-24 · Chủ đề Noel / Sáng / Tối & Thông báo:** Đổi 3 chủ đề + công tắc tuyết rơi; bấm **Gửi thử thông báo ngay** trong Cài đặt.
- [ ] **TC-25 · Home Screen Widget:** Thêm **Widget FinMate** ra màn hình chính điện thoại → kiểm tra số dư cập nhật đúng và 2 nút **Chat AI / Quét hóa đơn** mở thẳng đúng tab.
