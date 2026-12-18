# FinMate AI — Quản lý Tài chính Cá nhân Offline-First & Edge AI

Ứng dụng Android (Kotlin + Jetpack Compose + Material 3) xây dựng theo kiến trúc **Offline-First (Room SQLite)** kết hợp **Supabase Cloud Sync (PostgreSQL + Auth + RLS + Storage)**, phân quyền **RBAC (`USER` / `ADMIN`)**, và lộ trình **Edge AI đa tầng** chạy cục bộ trên thiết bị.

## Kiến trúc & Công nghệ
- **UI:** Kotlin, Jetpack Compose (Material Design 3), Navigation Compose.
- **Offline-First Local DB:** Room Database (`UUID` + `syncStatus` + `updatedAt` + xóa mềm `deletedAt`) + `WorkManager` đồng bộ nền (Last-Write-Wins).
- **Cloud Backend:** Supabase (Auth `bcrypt`, PostgreSQL + Row Level Security, Private `user_security` schema, Audit Logs, Storage `receipts`).
- **Bảo mật thiết bị:** Khóa ứng dụng bằng mã PIN 4 số (`PBKDF2WithHmacSHA256` + salt ngẫu nhiên) & `BiometricPrompt`.

## Tính năng Đợt 1 (Đã hoàn thành)
- **Xác thực & Bảo mật:** Đăng nhập, Đăng ký (kèm câu hỏi bảo mật), Quên mật khẩu, Nhớ phiên (mở được app khi mất mạng), Tài khoản Demo (`demo@finmate.app` / `Demo@1234`), Khóa PIN & Sinh trắc học.
- **Quản lý Tài chính cá nhân:** Đa ví (`Tiền mặt`, `Ngân hàng`, `Ví điện tử` + chuyển tiền giữa 2 ví), Giao dịch (`Thu` / `Chi` / `Chuyển ví`), Ngân sách theo tháng & cảnh báo `>= 80%`, Mục tiêu tiết kiệm, Giao dịch định kỳ, Chế độ Lịch (Calendar View), Xuất/Nhập CSV UTF-8 BOM.
- **Phân tích thông minh trên thiết bị:** Điểm Sức khỏe Tài chính (0–100), Dự báo Burn-Rate, Phát hiện chi tiêu đột biến & trùng lặp, Chuỗi ngày ghi chép (Streak).
- **Admin Console (RBAC):** Khi đăng nhập tài khoản `ADMIN`, quản trị viên xem thống kê toàn hệ thống, tìm/lọc người dùng, khóa/mở khóa tài khoản, đổi vai trò (`USER` ↔ `ADMIN`) và xem `audit_logs`.

## Hướng dẫn chạy cho thành viên nhóm
1. Clone repository:
   ```bash
   git clone https://github.com/PoemN-1212/FinMate-AI.git
   ```
2. Mở thư mục bằng **Android Studio** và chờ **Gradle Sync** hoàn tất (`local.properties` sẽ tự sinh theo đường dẫn Android SDK trên máy bạn).
3. Bấm **Run** lên máy ảo hoặc điện thoại Android (`minSdk = 24`).
   - Kết nối Supabase (`SUPABASE_URL` và `Publishable Key`) đã cấu hình sẵn trong `app/build.gradle.kts`.
   - Chi tiết SQL migration xem tại [supabase/README.md](supabase/README.md) và [supabase/migrations/001_finmate_schema.sql](supabase/migrations/001_finmate_schema.sql).

## Quy trình làm việc Git
- Luôn `git pull origin main` trước khi tạo nhánh mới:
  ```bash
  git checkout -b feat/ten-tinh-nang
  ```
- Hoàn thành tính năng, chạy `.\gradlew.bat assembleDebug testDebugUnitTest`, push nhánh lên GitHub và tạo Pull Request vào `main`.
