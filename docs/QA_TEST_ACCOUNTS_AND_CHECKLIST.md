# Báo cáo Release APK (R8), Danh sách Tài khoản Mẫu & Kịch bản Test FinMate AI

> **Ngày cập nhật:** 24/12/2026  
> **Dự án:** FinMate (`com.example.pjmobile`) · Supabase Project `finmate-ai`  
> **Trạng thái kiểm chứng:** `assembleRelease` (R8 + `lintVitalRelease`) **BUILD SUCCESSFUL** · **85/85 Unit Tests Pass**  
> **Tài liệu hướng dẫn chi tiết toàn bộ chức năng & 25 kịch bản QA cho bạn cùng nhóm:** xem [FINMATE_AI_FULL_FEATURE_AND_QA_GUIDE.md](FINMATE_AI_FULL_FEATURE_AND_QA_GUIDE.md)

---

## 1. Phân tích Dung lượng Release APK (Nén R8 + ShrinkResources)

| Thành phần bên trong APK | Debug APK (`app-debug.apk`) | Release APK (`app-release-unsigned.apk`) | Nhận xét |
| :--- | :---: | :---: | :--- |
| **Mã nguồn Kotlin/Java (`dex`)** | `23.22 MB` *(21 files DEX · 73.49 MB giải nén)* | **`2.72 MB`** *(1 file DEX · 5.64 MB giải nén)* | **R8 nén giảm 88.3% (nhẹ hơn 8.5×)** |
| **Tài nguyên UI (`res`)** | `1.49 MB` *(415 files)* | **`1.14 MB`** *(339 files)* | Xóa 76 tài nguyên thừa |
| **Model Edge AI (`assets`)** | `2.53 MB` | `2.53 MB` | `finmate_textcnn.tflite` (`1.30 MB`) + `vocab.json` + ML Kit assets |
| **Thư viện C++ Native (`lib/` — cả 4 CPU)** | `109.33 MB` | `109.33 MB` | `arm64-v8a` (27.1 MB) + `armeabi-v7a` (17.0 MB) + `x86` (33.8 MB) + `x86_64` (31.5 MB) |
| **TỔNG APK UNIVERSAL** | **`138.72 MB`** | **`116.73 MB`** *(giảm `21.98 MB`)* | Khi phát hành `.aab` cho 1 máy `arm64-v8a` chỉ còn **~34 MB** |

---

## 2. Danh sách 4 Tài khoản Test Thật trên Supabase Cloud

| # | Vai trò | Email | Mật khẩu | Họ tên | Câu hỏi bảo mật → Đáp án | Dữ liệu & Mục đích test |
| :-: | :---: | :--- | :--- | :--- | :--- | :--- |
| **1** | **`ADMIN`** | `admin@finmate.app` | `Admin@1234` | Quản Trị Viên FinMate | *Tên trường đại học của bạn là gì?* → **`finmate`** | **Quản trị chuyên biệt:** đăng nhập mở thẳng **FinMate Admin Portal** (2 biểu đồ Donut, Top 5 hoạt động ẩn danh, Chi tiết User, Khóa/Đổi quyền có xác nhận, Audit Log + nút *Ví cá nhân*). Dữ liệu cá nhân: 3 ví, 31 GD, 4 ngân sách, 3 mục tiêu, 2 định kỳ, 4 Sổ nợ, 3 AI tự học |
| **2** | **`USER`** | `sinhvien@finmate.app` | `User@1234` | Trần Bảo Ngọc | *Món ăn yêu thích của bạn là gì?* → **`bun bo`** | **User đầy đủ dữ liệu (ẩn sạch Admin):** 3 ví, 31 GD, 4 ngân sách, 3 mục tiêu, 2 định kỳ, 4 Sổ nợ, 3 AI tự học — test góc nhìn User thường & test bị Admin khóa/mở khóa |
| **3** | **`USER`** | `testmoi@finmate.app` | `Test@1234` | Lê Minh Khoa | *Thành phố bạn sinh ra là ở đâu?* → **`sai gon`** | **Tài khoản sạch (Cold-Start, 0 GD):** test Quên mật khẩu 2 bước (`sai gon`), Nhập CSV, Airplane Mode sync, bấm **"Nạp dữ liệu mẫu"** (có sẵn đủ 4 thẻ Cảm xúc Mood) |
| **4** | **`USER`** | `demo@finmate.app` | `Demo@1234` | Nguyễn Minh Anh | *(Nút 1 chạm màn Đăng nhập)* | **Demo User tổng hợp đầy đủ nhất (ẩn sạch Admin):** 3 ví, **35+ GD** (T10–T12/2026, đủ 9 danh mục + Latte Factor + Heatmap T6–T7 + đột biến `680k`), **5 ngân sách**, **3 mục tiêu**, **3 định kỳ**, **4 Sổ nợ**, **3 AI tự học**, **15+ tin chat** |

---

## 3. Tóm tắt 8 Kịch bản Kiểm thử (QA & Demo Bảo vệ)

1. **Tổng quan & Analytics (`admin@finmate.app`):** Kiểm tra 3 ví, ẩn/hiện số dư, Điểm sức khỏe, Streak, cảnh báo đột biến Z-score `680k`, biểu đồ Donut + Cột 6 tháng, cảnh báo vượt ngân sách `Mua sắm`.
2. **Edge AI Fast Path (`TextCNN .tflite`):** Chat `"cf highland 45k"`, `"do xang 50 canh"`, `"nhận thưởng dự án 1tr5"`, `"tháng này ăn uống hết bao nhiêu?"`, `"hôm nay tiêu bao nhiêu?"`, và bấm nút **Mic** giọng nói `vi-VN`.
3. **Offline Receipt OCR:** Tab **Quét OCR** → bấm **"Thử ngay"** mẫu Bách Hóa Xanh (lọc tiền thừa 315k, bóc đúng 185k + `Ăn uống` bằng TextCNN) hoặc chọn ảnh hóa đơn thật → lưu → xem lại ảnh trong chi tiết giao dịch.
4. **Slow Path On-Device RAG & Benchmark:** Bấm **"AI Tư vấn"** hoặc gõ `"Lập kế hoạch tiết kiệm với 800k còn lại"`; vào Cài đặt chạy **Benchmark tốc độ NLP (10 câu)** (hoặc chọn file `.task` Local SLM nếu máy RAM ≥ 6 GB).
5. **Chế độ máy bay (Airplane Mode):** Tắt mạng → thực hiện cả Chat + Quét OCR + AI Tư vấn → kiểm tra badge `Chờ (x)` → bật lại mạng → xác nhận đồng bộ lên bảng `transactions` trên Supabase.
6. **Admin Console (RBAC):** Dùng `admin@finmate.app` khóa `sinhvien@finmate.app`, thử đăng nhập bị chặn, kiểm tra tab `Audit Log`, rồi mở khóa lại.
7. **Quên mật khẩu & Khóa PIN:** Test Quên mật khẩu 2 bước với `testmoi@finmate.app` (đáp án `sai gon`); bật PIN 4 số + Vân tay trong Cài đặt.
8. **Lịch, Kế hoạch, CSV & Chế độ Giáng sinh ❄️:** Xem Lịch trong tab Sổ, nạp tiền mục tiêu tiết kiệm, Xuất CSV, bật/tắt Chế độ Giáng sinh.
