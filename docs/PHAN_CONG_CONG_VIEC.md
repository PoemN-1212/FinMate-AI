# BẢN PHÂN CÔNG CÔNG VIỆC ĐỒ ÁN — FINMATE AI

> **Tên đề tài:** FinMate AI — Ứng dụng Quản lý Tài chính Cá nhân Tích hợp Edge AI Đa Tầng (100% Offline-First & Cloud Sync)  
> **Quy mô nhóm:** 02 thành viên (tỷ lệ đóng góp đều **50% – 50%**)

---

## 1. Bảng Tóm tắt Phân công (Dùng dán trực tiếp vào Báo cáo / Slide Mở đầu)

| Họ và tên | MSSV | Phân công | Đánh giá |
| :--- | :---: | :--- | :---: |
| **Nguyễn Thành Khang** | `23520698` | **Android Core, UI/UX, Offline OCR, Cloud Sync, Viết Báo cáo & Slide (50%):** Kiến trúc MVVM + Jetpack Compose (4 tab, 5 mục con, 3 chủ đề Noel/Sáng/Tối, Logo); Room SQLite v5 & đồng bộ 2 chiều Supabase Cloud (Auth, RLS, RBAC Admin Console, Storage, WorkManager); CameraX + Google ML Kit OCR v2 (Line-Item tách món & Share-to-Log); Sổ nợ/Split Bill + VietQR Offline, Đa ví, Ngân sách, Lịch, PIN/Biometric, PDF/CSV, Notifications & Home Widget; Kiểm thử QA 22 kịch bản; Viết Chương 1, 2, 4 (UI/OCR/Sync) & thiết kế Slide phần Hệ thống + Demo OCR/Offline Sync. | **100% (Hoàn thành tốt)** |
| **Lê Vĩnh Thái** | `23521417` | **Edge AI (NLP, Knowledge Distillation, RAG), Behavioral Analytics, Viết Báo cáo & Slide (50%):** Thiết kế bộ dữ liệu tiếng Việt (2.600+ có nhãn + 20.000 không nhãn) & huấn luyện Kaggle Knowledge Distillation (`XLM-RoBERTa-base` → `TextCNN .tflite` 1,30 MB); Bộ bóc tiền/thời gian `VietnameseAmountParser`, `TfliteIntentClassifier`, Giọng nói `vi-VN` & Bộ nhớ AI tự học cá nhân; Slow-Path Local SLM (MediaPipe) + On-Device RAG JSON + 3 Tính cách AI; Zero-Tap Bank Auto-Logging; Radar Hành vi (Heatmap 7×4, Latte Factor, Cảm xúc, Ngày 0 Đồng), Điểm sức khỏe, Z-score & AI Goal Coach; Benchmark thực nghiệm & 78 Unit Tests; Viết Chương 3, 4 (AI/KD/RAG), 5 (Thực nghiệm) & thiết kế Slide phần Edge AI + Demo Chat/Tư vấn. | **100% (Hoàn thành tốt)** |

---

## 2. Phân công Chi tiết theo Hạng mục (Cân bằng 50% – 50%)

### A. Phát triển Sản phẩm (Code & Hạ tầng)

| Mảng công việc | **Nguyễn Thành Khang (`23520698`)** | **Lê Vĩnh Thái (`23521417`)** |
| :--- | :--- | :--- |
| **Kiến trúc & Dữ liệu** | • Thiết kế Room SQLite v5 (8 bảng, migration `v2→v5`), Repository Pattern & DI.<br>• Dựng Supabase Cloud (`001` & `002` SQL): Auth, câu hỏi bảo mật `bcrypt`, RLS, RBAC Admin Console, Storage bucket `receipts`.<br>• Xây dựng `SyncEngine` (Delta Sync UUID + Last-Write-Wins) & `FinMateSyncWorker`. | • Thiết kế hợp đồng dữ liệu AI (`vocab.json`, Input/Output Contract 4 intent × 9 category, schema `nlp_corrections`).<br>• Xây dựng các UseCase điều phối nghiệp vụ (`ProcessChatInputUseCase`, `QueryFinancialSummaryUseCase`, `BuildRagContextUseCase`, `ScanReceiptUseCase`). |
| **Giao diện (UI/UX)** | • Toàn bộ khung 4 Tab & 5 mục con bằng Jetpack Compose + Material 3 (Tổng quan, Sổ + Lịch, Ngân sách, Kế hoạch Đa ví/Định kỳ, Sổ nợ, Cài đặt, Admin Console, Đăng nhập/Đăng ký/Quên mật khẩu, App Lock PIN/Vân tay).<br>• Hệ thống 3 chủ đề (Giáng sinh / Sáng / Tối), hiệu ứng tuyết rơi & Logo Ngọc Trai (Pearl Wallet). | • Giao diện Chat AI (`ChatScreen`, dải 3 Tính cách AI, badge độ trễ TFLite, nút Mic giọng nói).<br>• Giao diện phân tích thông minh: `BehavioralInsightsSheet` (Heatmap 7×4, Latte Factor, Cảm xúc, Lịch 28 ngày 0đ) và `GoalCoachSheet` (AI Lộ trình Mục tiêu). |
| **AI & Tính năng Đột phá** | • **Module 1 (Offline OCR):** CameraX + ML Kit v2 Bundled + `ReceiptParser` (lọc tiền thừa/khách đưa, **Line-Item tách từng món**) + **Share-to-Log** ảnh bill.<br>• **Tiện ích thương mại:** Sổ nợ & Chia tiền nhóm + **VietQR Offline EMVCo/Napas 247**, Xuất báo cáo **PDF A4**, Xuất/Nhập CSV, **Notifications + WorkManager**, **Home Screen Widget**. | • **Module 2 (Fast Path KD):** Pipeline Kaggle (`dataset_generator.py`, `finmate_kd_train.ipynb`), chưng cất `XLM-RoBERTa → TextCNN .tflite` (`1,30 MB`), `VietnameseAmountParser`, **Bộ nhớ AI tự học cá nhân**.<br>• **Module 3 (Slow Path RAG):** MediaPipe Local SLM + On-Device RAG JSON + Fallback 0% bịa số + 3 Tính cách AI.<br>• **Zero-Tap Bank Auto-Logging** (`NotificationListenerService` + 4 nút demo) & **On-Device Analytics** (Sức khỏe, Z-score, Heatmap, Latte Factor, Mood, Ngày 0đ, **AI Goal Coach**). |
| **Kiểm thử & Đóng gói** | • Kiểm thử toàn bộ **22 kịch bản QA** trên máy ảo & điện thoại Android thật (Airplane Mode, đồng bộ 2 máy, Admin khóa/mở khóa, OCR, VietQR, PDF, Widget).<br>• Kiểm thử nén **Release APK (R8)** & xử lý quyền Android 13–17. | • Viết & duy trì bộ **78 Unit Tests** (NLP, OCR Parser, RAG, VietQR, Bank Parser, Behavioral Coach, Sync/JSON).<br>• Chạy thực nghiệm Benchmark so sánh 3 mô hình (Teacher vs Student chay vs Student KD) về Macro-F1, kích thước MB & độ trễ trên thiết bị thật. |

---

### B. Viết Báo cáo Đồ án (Document — Chia đều 50% – 50%)

| Chương / Phần báo cáo | Người phụ trách chính | Nội dung cụ thể cần viết |
| :--- | :--- | :--- |
| **Mở đầu, Chương 1 (Tổng quan) & Chương 2 (Cơ sở lý thuyết phần Mobile/Cloud)** | **Nguyễn Thành Khang** | • Bối cảnh, mục tiêu, phạm vi đề tài, khảo sát ứng dụng thị trường (Money Lover, MISA, MoMo).<br>• Kiến trúc Android (Jetpack Compose, MVVM, Room SQLite, Offline-First Dual-DB), Supabase PostgreSQL + RLS/RBAC, CameraX + ML Kit OCR, chuẩn EMVCo VietQR.<br>• Sơ đồ Use Case, ERD 8 bảng CSDL, Sequence Diagram luồng Đồng bộ & Quét hóa đơn. |
| **Chương 2 (Cơ sở lý thuyết AI) & Chương 3 (Thiết kế Edge AI Đa tầng)** | **Lê Vĩnh Thái** | • Kiến trúc Edge AI 2 tốc độ (Fast/Slow Routing), Knowledge Distillation (KL Divergence + Temperature Scaling), `XLM-RoBERTa` Teacher vs `TextCNN` Student.<br>• Cơ chế Semi-Supervised KD với 20.000 câu không nhãn, thuật toán Regex bóc tiền/thời gian VN, Bộ nhớ tự học cá nhân.<br>• Kiến trúc On-Device RAG (chống ảo giác số liệu) + MediaPipe Local SLM + thuật toán Analytics (Z-score, Heatmap, Latte Factor, AI Goal Coach). |
| **Chương 4 (Hiện thực & Giao diện — Phần A)** | **Nguyễn Thành Khang** | • Hiện thực UI 4 tab, luồng Auth/PIN/Biometric/Admin Console, Offline OCR tách món, Share-to-Log, Sổ nợ & VietQR Offline, PDF/CSV, Widget, Notifications.<br>• Chụp ảnh minh họa giao diện thực tế, tổng hợp kết quả kiểm thử QA 22 kịch bản. |
| **Chương 4 (Hiện thực AI — Phần B) & Chương 5 (Thực nghiệm & Kết luận)** | **Lê Vĩnh Thái** | • Hiện thực triển khai `.tflite` trên Android (`TfliteIntentClassifier`), `LocalSlmEngine`, Zero-Tap Bank Auto-Logging.<br>• Bảng số liệu & biểu đồ so sánh 3 mô hình (Teacher `1.060 MB` vs Student chay `1,3 MB` vs Student KD `1,3 MB`), đo độ trễ CPU/Android (`3,5–6,4 ms`), phân tích R8 Release APK.<br>• Đánh giá ưu/nhược điểm & Hướng phát triển tương lai *(cả 2 cùng rà soát và chốt định dạng cuối)*. |

---

### C. Làm Slide & Kịch bản Thuyết trình Bảo vệ (Dự kiến ~16–18 Slide, 12–15 phút)

| Phần Slide | Số Slide | Người làm & Trình bày | Nội dung chính |
| :--- | :---: | :--- | :--- |
| **1. Mở đầu & Bài toán** | Slide 1–3 | **Nguyễn Thành Khang** | Giới thiệu nhóm, vấn đề thực tế (nhập tay lười / AI cloud tốn phí & lộ dữ liệu), giải pháp FinMate AI Offline-First. |
| **2. Kiến trúc hệ thống & Cloud Sync** | Slide 4–6 | **Nguyễn Thành Khang** | Tech stack, kiến trúc Dual-DB Room + Supabase RLS/RBAC, sơ đồ đồng bộ Offline-First, thiết kế UI/UX & các tính năng thương mại (Đa ví, Sổ nợ, VietQR, PDF, Widget). |
| **3. Kiến trúc Edge AI Đa tầng & KD** | Slide 7–10 | **Lê Vĩnh Thái** | Fast/Slow Routing, quy trình Semi-Supervised Knowledge Distillation (20k không nhãn), `TextCNN` 1,3 MB + Bộ nhớ tự học cá nhân, On-Device RAG + Local SLM 0% bịa số, Zero-Tap Bank & AI Goal Coach. |
| **4. Kết quả Thực nghiệm & Benchmark** | Slide 11–13 | **Lê Vĩnh Thái** | Bảng & biểu đồ Macro-F1 / Dung lượng (nén **~815×** từ `1.060 MB` → `1,30 MB`) / Độ trễ `< 10 ms`, 78 Unit Tests, phân tích tối ưu R8 APK. |
| **5. Demo Live (Bật Chế độ Máy bay)** | Slide 14–15 | **Cả 2 phối hợp** | • **Khang** demo: Bật Airplane Mode → Quét hóa đơn tách món (OCR) → Tạo mã VietQR đòi nợ → Tắt Airplane Mode đồng bộ thẳng lên Supabase & mở Admin Console.<br>• **Thái** demo: Chat ghi tiêu tiếng Việt lóng (`3–6 ms`) → Dạy AI tự học → Hỏi SQL & bấm AI Tư vấn (đổi Tính cách AI) → Mở Radar Hành vi (Heatmap/Latte Factor) & AI Lộ trình Mục tiêu + giả lập Zero-Tap Bank. |
| **6. Tổng kết & Hỏi đáp (Q&A)** | Slide 16–17 | **Cả 2 cùng trả lời** | Đóng góp chính, hướng phát triển (Google Sign-In, đa tiền tệ, đồng bộ Mood) & trả lời hội đồng đúng mảng mỗi bạn phụ trách. |

---

## 3. Kế hoạch Tiến độ 4 Tuần (Đưa vào mục Quản lý Dự án trong Báo cáo)

| Giai đoạn | Công việc chính | Phụ trách | Trạng thái |
| :--- | :--- | :--- | :---: |
| **Tuần 1** | Khởi tạo Android Compose, Room SQLite, Supabase Auth/RLS/Admin, 4 màn hình cơ bản & Đa ví/Ngân sách/Kế hoạch. | Khang (chính), Thái (hỗ trợ Domain/Test) | Hoàn thành (100%) |
| **Tuần 2** | Sinh dataset 20k+ câu, train Kaggle KD (`XLM-RoBERTa → TextCNN .tflite`), Regex VN, Chat AI Fast Path & Giọng nói. | Thái (chính), Khang (hỗ trợ UI/Sync) | Hoàn thành (100%) |
| **Tuần 3** | Tích hợp CameraX + ML Kit OCR tách món, Share-to-Log, Local SLM MediaPipe + On-Device RAG, Sổ nợ + VietQR, PDF/Widget/Thông báo. | Khang (OCR, Sổ nợ, VietQR, PDF, Widget) & Thái (SLM, RAG, Tự học AI) | Hoàn thành (100%) |
| **Tuần 4** | Zero-Tap Bank Auto-Logging, Radar Hành vi & AI Goal Coach, Benchmark thực nghiệm, Test QA 22 kịch bản trên máy thật, viết Báo cáo & Slide. | Cả 2 (50% – 50%) | Đang hoàn thiện Báo cáo & Slide |
