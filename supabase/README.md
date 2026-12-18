# FinMate AI — Thiết lập Supabase Cloud (2 bước, ~1 phút)

1. **Chạy SQL Migration:**
   - Mở SQL Editor: https://supabase.com/dashboard/project/xjsthfvrauvkfkxcxpma/sql/new
   - Copy toàn bộ nội dung file `migrations/001_finmate_schema.sql` → dán vào → bấm **Run** (an toàn chạy lại nhiều lần).
2. **Tắt Confirm Email (để đăng ký xong vào app ngay):**
   - Vào **Authentication → Providers → Email** → tắt **Confirm email** → bấm **Save**.
3. **Kích hoạt Admin đầu tiên:**
   - Đăng ký tài khoản của bạn trên app Android → vào **Sổ & Mục → Cài đặt** → bấm **"Kích hoạt quyền Admin đầu tiên"** (hoặc chạy `UPDATE public.profiles SET role = 'ADMIN' WHERE email = 'email-cua-ban';` trong SQL Editor).
