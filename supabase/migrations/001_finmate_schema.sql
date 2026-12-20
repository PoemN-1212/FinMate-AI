-- ============================================================================
-- FinMate AI — Production Supabase PostgreSQL Schema (Offline-First + RBAC)
-- Safe to run once (idempotent) in Supabase SQL Editor:
--   https://supabase.com/dashboard/project/xjsthfvrauvkfkxcxpma/sql/new
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA extensions;

-- Non-exposed schema for private security helpers and sensitive hashes
CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC;
GRANT USAGE ON SCHEMA private TO authenticated;

-- ----------------------------------------------------------------------------
-- 1. PROFILES (RBAC: USER / ADMIN, Account Status: ACTIVE / LOCKED)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name TEXT NOT NULL DEFAULT 'Người dùng FinMate',
    email TEXT NOT NULL UNIQUE,
    role TEXT NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'ADMIN')),
    status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'LOCKED')),
    last_login_at BIGINT NOT NULL DEFAULT 0,
    created_at BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT,
    updated_at BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT
);

CREATE INDEX IF NOT EXISTS idx_profiles_role_status ON public.profiles (role, status);
CREATE INDEX IF NOT EXISTS idx_profiles_created_at ON public.profiles (created_at DESC);

-- Sensitive security-question hashes stored outside the exposed public schema
CREATE TABLE IF NOT EXISTS private.user_security (
    user_id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    security_question TEXT NOT NULL,
    security_answer_hash TEXT NOT NULL,
    updated_at BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT
);

-- Helper functions in private schema (not exposed via PostgREST)
CREATE OR REPLACE FUNCTION private.is_active_user()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.profiles
        WHERE id = (SELECT auth.uid())
          AND status = 'ACTIVE'
    );
$$;

CREATE OR REPLACE FUNCTION private.is_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.profiles
        WHERE id = (SELECT auth.uid())
          AND role = 'ADMIN'
          AND status = 'ACTIVE'
    );
$$;

REVOKE ALL ON FUNCTION private.is_active_user() FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION private.is_admin() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.is_active_user() TO authenticated;
GRANT EXECUTE ON FUNCTION private.is_admin() TO authenticated;

-- Auto-create profile when a user registers via Supabase Auth
CREATE OR REPLACE FUNCTION private.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_now BIGINT := (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT;
    v_name TEXT := COALESCE(
        NULLIF(trim(NEW.raw_user_meta_data ->> 'full_name'), ''),
        split_part(COALESCE(NEW.email, 'user'), '@', 1)
    );
BEGIN
    INSERT INTO public.profiles (id, full_name, email, role, status, last_login_at, created_at, updated_at)
    VALUES (NEW.id, v_name, lower(COALESCE(NEW.email, '')), 'USER', 'ACTIVE', v_now, v_now, v_now)
    ON CONFLICT (id) DO UPDATE
        SET email = EXCLUDED.email,
            updated_at = v_now;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION private.handle_new_user();

-- ----------------------------------------------------------------------------
-- 2. WALLETS (Tiền mặt, Ngân hàng, Ví điện tử, Thẻ tín dụng)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.wallets (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    wallet_type TEXT NOT NULL DEFAULT 'CASH' CHECK (wallet_type IN ('CASH', 'BANK', 'E_WALLET', 'CREDIT')),
    initial_balance BIGINT NOT NULL DEFAULT 0,
    color_hex TEXT NOT NULL DEFAULT '#0F766E',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NULL
);

CREATE INDEX IF NOT EXISTS idx_wallets_user_updated ON public.wallets (user_id, updated_at);

-- ----------------------------------------------------------------------------
-- 3. TRANSACTIONS (EXPENSE / INCOME / TRANSFER + Offline Sync UUID)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.transactions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    wallet_id UUID NULL REFERENCES public.wallets(id) ON DELETE SET NULL,
    to_wallet_id UUID NULL REFERENCES public.wallets(id) ON DELETE SET NULL,
    amount BIGINT NOT NULL CHECK (amount > 0),
    type TEXT NOT NULL CHECK (type IN ('EXPENSE', 'INCOME', 'TRANSFER')),
    category TEXT NOT NULL,
    note TEXT NOT NULL DEFAULT '',
    timestamp BIGINT NOT NULL,
    source TEXT NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'CHAT', 'OCR', 'RECURRING', 'GOAL', 'DEBT', 'AUTO_BANK')),
    receipt_url TEXT NULL,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NULL
);

CREATE INDEX IF NOT EXISTS idx_tx_user_updated ON public.transactions (user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_tx_user_timestamp ON public.transactions (user_id, timestamp DESC);
CREATE INDEX IF NOT EXISTS idx_tx_user_category ON public.transactions (user_id, category);
CREATE INDEX IF NOT EXISTS idx_tx_wallet ON public.transactions (wallet_id);
CREATE INDEX IF NOT EXISTS idx_tx_to_wallet ON public.transactions (to_wallet_id);

-- ----------------------------------------------------------------------------
-- 4. BUDGETS (Hạn mức theo danh mục & tháng)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.budgets (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    category TEXT NOT NULL,
    limit_amount BIGINT NOT NULL CHECK (limit_amount > 0),
    month_year CHAR(7) NOT NULL,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NULL
);

CREATE INDEX IF NOT EXISTS idx_budgets_user_updated ON public.budgets (user_id, updated_at);
CREATE UNIQUE INDEX IF NOT EXISTS uk_budgets_active_cat_month
    ON public.budgets (user_id, category, month_year)
    WHERE deleted_at IS NULL;

-- ----------------------------------------------------------------------------
-- 5. SAVING GOALS (Mục tiêu tiết kiệm)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.saving_goals (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    target_amount BIGINT NOT NULL CHECK (target_amount > 0),
    current_amount BIGINT NOT NULL DEFAULT 0 CHECK (current_amount >= 0),
    deadline_timestamp BIGINT NULL,
    color_hex TEXT NOT NULL DEFAULT '#0F766E',
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NULL
);

CREATE INDEX IF NOT EXISTS idx_goals_user_updated ON public.saving_goals (user_id, updated_at);

-- ----------------------------------------------------------------------------
-- 6. RECURRING RULES (Giao dịch định kỳ)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.recurring_rules (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    wallet_id UUID NULL REFERENCES public.wallets(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    amount BIGINT NOT NULL CHECK (amount > 0),
    type TEXT NOT NULL CHECK (type IN ('EXPENSE', 'INCOME')),
    category TEXT NOT NULL,
    frequency TEXT NOT NULL CHECK (frequency IN ('DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY')),
    next_run_timestamp BIGINT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NULL
);

CREATE INDEX IF NOT EXISTS idx_recurring_user_updated ON public.recurring_rules (user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_recurring_wallet ON public.recurring_rules (wallet_id);

-- ----------------------------------------------------------------------------
-- 7. CHAT MESSAGES (Lịch sử Trợ lý AI)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.chat_messages (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    sender TEXT NOT NULL CHECK (sender IN ('USER', 'BOT')),
    text TEXT NOT NULL,
    linked_transaction_id UUID NULL,
    metadata TEXT NULL,
    timestamp BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NULL
);

CREATE INDEX IF NOT EXISTS idx_chat_user_updated ON public.chat_messages (user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_chat_user_timestamp ON public.chat_messages (user_id, timestamp ASC);

-- ----------------------------------------------------------------------------
-- 8. AUDIT LOGS (Nhật ký bảo mật cho Admin Console)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id UUID NULL REFERENCES auth.users(id) ON DELETE SET NULL,
    actor_email TEXT NOT NULL DEFAULT '',
    action TEXT NOT NULL,
    target_info TEXT NOT NULL DEFAULT '',
    created_at BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT
);

CREATE INDEX IF NOT EXISTS idx_audit_created ON public.audit_logs (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_actor ON public.audit_logs (actor_user_id);

-- ----------------------------------------------------------------------------
-- 9. EXPLICIT DATA API GRANTS + ROW LEVEL SECURITY (RLS)
-- ----------------------------------------------------------------------------
GRANT USAGE ON SCHEMA public TO anon, authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON
    public.profiles,
    public.wallets,
    public.transactions,
    public.budgets,
    public.saving_goals,
    public.recurring_rules,
    public.chat_messages
    TO authenticated;
GRANT SELECT, INSERT ON public.audit_logs TO authenticated;

-- Enable RLS on ALL public tables
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.budgets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.saving_goals ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.recurring_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.chat_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.audit_logs ENABLE ROW LEVEL SECURITY;

-- Profiles RLS (users read own profile or admin reads all; users cannot self-escalate role/status)
DROP POLICY IF EXISTS profiles_select_own_or_admin ON public.profiles;
CREATE POLICY profiles_select_own_or_admin ON public.profiles
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = id OR (SELECT private.is_admin()));

DROP POLICY IF EXISTS profiles_update_own ON public.profiles;
CREATE POLICY profiles_update_own ON public.profiles
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = id AND status = 'ACTIVE')
    WITH CHECK (
        (SELECT auth.uid()) = id
        AND role = (SELECT p.role FROM public.profiles p WHERE p.id = (SELECT auth.uid()))
        AND status = 'ACTIVE'
    );

-- Helper macro via explicit per-operation policies on every user-owned table
-- Wallets
DROP POLICY IF EXISTS wallets_select ON public.wallets;
CREATE POLICY wallets_select ON public.wallets
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS wallets_insert ON public.wallets;
CREATE POLICY wallets_insert ON public.wallets
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS wallets_update ON public.wallets;
CREATE POLICY wallets_update ON public.wallets
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()))
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS wallets_delete ON public.wallets;
CREATE POLICY wallets_delete ON public.wallets
    FOR DELETE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

-- Transactions
DROP POLICY IF EXISTS tx_select ON public.transactions;
CREATE POLICY tx_select ON public.transactions
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS tx_insert ON public.transactions;
CREATE POLICY tx_insert ON public.transactions
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS tx_update ON public.transactions;
CREATE POLICY tx_update ON public.transactions
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()))
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS tx_delete ON public.transactions;
CREATE POLICY tx_delete ON public.transactions
    FOR DELETE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

-- Budgets
DROP POLICY IF EXISTS budgets_select ON public.budgets;
CREATE POLICY budgets_select ON public.budgets
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS budgets_insert ON public.budgets;
CREATE POLICY budgets_insert ON public.budgets
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS budgets_update ON public.budgets;
CREATE POLICY budgets_update ON public.budgets
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()))
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS budgets_delete ON public.budgets;
CREATE POLICY budgets_delete ON public.budgets
    FOR DELETE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

-- Saving Goals
DROP POLICY IF EXISTS goals_select ON public.saving_goals;
CREATE POLICY goals_select ON public.saving_goals
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS goals_insert ON public.saving_goals;
CREATE POLICY goals_insert ON public.saving_goals
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS goals_update ON public.saving_goals;
CREATE POLICY goals_update ON public.saving_goals
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()))
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS goals_delete ON public.saving_goals;
CREATE POLICY goals_delete ON public.saving_goals
    FOR DELETE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

-- Recurring Rules
DROP POLICY IF EXISTS recurring_select ON public.recurring_rules;
CREATE POLICY recurring_select ON public.recurring_rules
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS recurring_insert ON public.recurring_rules;
CREATE POLICY recurring_insert ON public.recurring_rules
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS recurring_update ON public.recurring_rules;
CREATE POLICY recurring_update ON public.recurring_rules
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()))
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS recurring_delete ON public.recurring_rules;
CREATE POLICY recurring_delete ON public.recurring_rules
    FOR DELETE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

-- Chat Messages
DROP POLICY IF EXISTS chat_select ON public.chat_messages;
CREATE POLICY chat_select ON public.chat_messages
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS chat_insert ON public.chat_messages;
CREATE POLICY chat_insert ON public.chat_messages
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS chat_update ON public.chat_messages;
CREATE POLICY chat_update ON public.chat_messages
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()))
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS chat_delete ON public.chat_messages;
CREATE POLICY chat_delete ON public.chat_messages
    FOR DELETE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

-- Audit Logs (Admin reads all; authenticated user can only insert own actor row)
DROP POLICY IF EXISTS audit_select_admin ON public.audit_logs;
CREATE POLICY audit_select_admin ON public.audit_logs
    FOR SELECT TO authenticated
    USING ((SELECT private.is_admin()));

DROP POLICY IF EXISTS audit_insert_own ON public.audit_logs;
CREATE POLICY audit_insert_own ON public.audit_logs
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = actor_user_id);

-- ----------------------------------------------------------------------------
-- 10. RPC FUNCTIONS (Security Question + RBAC Admin Console)
-- ----------------------------------------------------------------------------

-- Save hashed security question & answer for current authenticated user
CREATE OR REPLACE FUNCTION public.set_my_security_question(
    p_question TEXT,
    p_answer TEXT
)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := (SELECT auth.uid());
    v_norm TEXT;
    v_now BIGINT := (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'UNAUTHORIZED';
    END IF;
    v_norm := lower(regexp_replace(trim(COALESCE(p_answer, '')), '\s+', ' ', 'g'));
    IF length(trim(COALESCE(p_question, ''))) < 5 OR length(v_norm) < 2 THEN
        RAISE EXCEPTION 'Câu hỏi hoặc câu trả lời bảo mật không hợp lệ.';
    END IF;

    INSERT INTO private.user_security (user_id, security_question, security_answer_hash, updated_at)
    VALUES (
        v_uid,
        trim(p_question),
        extensions.crypt(v_norm, extensions.gen_salt('bf', 10)),
        v_now
    )
    ON CONFLICT (user_id) DO UPDATE
        SET security_question = EXCLUDED.security_question,
            security_answer_hash = EXCLUDED.security_answer_hash,
            updated_at = v_now;
END;
$$;

-- Look up security question by email for Forgot Password flow
CREATE OR REPLACE FUNCTION public.get_security_question(p_email TEXT)
RETURNS TEXT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_question TEXT;
BEGIN
    SELECT s.security_question
      INTO v_question
      FROM public.profiles p
      JOIN private.user_security s ON s.user_id = p.id
     WHERE p.email = lower(trim(COALESCE(p_email, '')))
     LIMIT 1;

    IF v_question IS NULL THEN
        RAISE EXCEPTION 'Không tìm thấy câu hỏi bảo mật cho email này.';
    END IF;
    RETURN v_question;
END;
$$;

-- Verify bcrypt-hashed security answer & reset password in auth.users
CREATE OR REPLACE FUNCTION public.reset_password_with_security_answer(
    p_email TEXT,
    p_answer TEXT,
    p_new_password TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID;
    v_email TEXT := lower(trim(COALESCE(p_email, '')));
    v_hash TEXT;
    v_norm TEXT := lower(regexp_replace(trim(COALESCE(p_answer, '')), '\s+', ' ', 'g'));
    v_now BIGINT := (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT;
BEGIN
    IF length(COALESCE(p_new_password, '')) < 6 THEN
        RAISE EXCEPTION 'Mật khẩu mới phải có ít nhất 6 ký tự.';
    END IF;

    SELECT p.id, s.security_answer_hash
      INTO v_uid, v_hash
      FROM public.profiles p
      JOIN private.user_security s ON s.user_id = p.id
     WHERE p.email = v_email
     LIMIT 1;

    IF v_uid IS NULL OR v_hash IS NULL OR extensions.crypt(v_norm, v_hash) <> v_hash THEN
        RAISE EXCEPTION 'Email hoặc câu trả lời bảo mật không chính xác.';
    END IF;

    UPDATE auth.users
       SET encrypted_password = extensions.crypt(p_new_password, extensions.gen_salt('bf', 10)),
           updated_at = now()
     WHERE id = v_uid;

    DELETE FROM auth.sessions WHERE user_id = v_uid;

    INSERT INTO public.audit_logs (actor_user_id, actor_email, action, target_info, created_at)
    VALUES (v_uid, v_email, 'RESET_PASSWORD', 'Đặt lại mật khẩu qua câu hỏi bảo mật', v_now);

    RETURN TRUE;
END;
$$;

-- Bootstrap: promote caller to ADMIN ONLY if 0 admins exist in the system
CREATE OR REPLACE FUNCTION public.promote_first_admin_if_none()
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := (SELECT auth.uid());
    v_email TEXT;
    v_admin_count INT;
    v_now BIGINT := (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'UNAUTHORIZED';
    END IF;

    SELECT COUNT(*) INTO v_admin_count FROM public.profiles WHERE role = 'ADMIN';
    IF v_admin_count > 0 THEN
        RETURN FALSE;
    END IF;

    UPDATE public.profiles
       SET role = 'ADMIN', updated_at = v_now
     WHERE id = v_uid AND status = 'ACTIVE'
    RETURNING email INTO v_email;

    IF v_email IS NOT NULL THEN
        INSERT INTO public.audit_logs (actor_user_id, actor_email, action, target_info, created_at)
        VALUES (v_uid, v_email, 'BOOTSTRAP_ADMIN', 'Kích hoạt tài khoản Admin đầu tiên', v_now);
        RETURN TRUE;
    END IF;
    RETURN FALSE;
END;
$$;

-- Admin: system-wide aggregated statistics (privacy-preserving, no personal notes)
CREATE OR REPLACE FUNCTION public.admin_get_dashboard_stats()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_seven_days_ago BIGINT := ((EXTRACT(EPOCH FROM now()) - 7 * 86400) * 1000)::BIGINT;
BEGIN
    IF NOT (SELECT private.is_admin()) THEN
        RAISE EXCEPTION 'FORBIDDEN: Chỉ quản trị viên (ADMIN) mới có quyền truy cập.';
    END IF;

    RETURN jsonb_build_object(
        'total_users', (SELECT COUNT(*) FROM public.profiles),
        'active_users', (SELECT COUNT(*) FROM public.profiles WHERE status = 'ACTIVE'),
        'locked_users', (SELECT COUNT(*) FROM public.profiles WHERE status = 'LOCKED'),
        'admin_users', (SELECT COUNT(*) FROM public.profiles WHERE role = 'ADMIN'),
        'new_users_7d', (SELECT COUNT(*) FROM public.profiles WHERE created_at >= v_seven_days_ago),
        'total_transactions', (SELECT COUNT(*) FROM public.transactions WHERE deleted_at IS NULL),
        'total_wallets', (SELECT COUNT(*) FROM public.wallets WHERE deleted_at IS NULL),
        'total_goals', (SELECT COUNT(*) FROM public.saving_goals WHERE deleted_at IS NULL)
    );
END;
$$;

-- Admin: list users with aggregated counts (privacy-preserving)
CREATE OR REPLACE FUNCTION public.admin_list_users()
RETURNS TABLE (
    id UUID,
    full_name TEXT,
    email TEXT,
    role TEXT,
    status TEXT,
    last_login_at BIGINT,
    created_at BIGINT,
    transaction_count BIGINT,
    wallet_count BIGINT
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
    IF NOT (SELECT private.is_admin()) THEN
        RAISE EXCEPTION 'FORBIDDEN: Chỉ quản trị viên (ADMIN) mới có quyền truy cập.';
    END IF;

    RETURN QUERY
    SELECT
        p.id,
        p.full_name,
        p.email,
        p.role,
        p.status,
        p.last_login_at,
        p.created_at,
        COALESCE(t.cnt, 0) AS transaction_count,
        COALESCE(w.cnt, 0) AS wallet_count
    FROM public.profiles p
    LEFT JOIN (
        SELECT user_id, COUNT(*) AS cnt
        FROM public.transactions
        WHERE deleted_at IS NULL
        GROUP BY user_id
    ) t ON t.user_id = p.id
    LEFT JOIN (
        SELECT user_id, COUNT(*) AS cnt
        FROM public.wallets
        WHERE deleted_at IS NULL
        GROUP BY user_id
    ) w ON w.user_id = p.id
    ORDER BY p.created_at DESC;
END;
$$;

-- Admin: lock or unlock a user account (revokes active sessions when locking)
CREATE OR REPLACE FUNCTION public.admin_set_user_status(
    p_target_user_id UUID,
    p_status TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_actor UUID := (SELECT auth.uid());
    v_actor_email TEXT;
    v_target_email TEXT;
    v_now BIGINT := (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT;
BEGIN
    IF NOT (SELECT private.is_admin()) THEN
        RAISE EXCEPTION 'FORBIDDEN: Chỉ quản trị viên mới có quyền này.';
    END IF;
    IF p_status NOT IN ('ACTIVE', 'LOCKED') THEN
        RAISE EXCEPTION 'Trạng thái không hợp lệ.';
    END IF;
    IF p_target_user_id = v_actor AND p_status = 'LOCKED' THEN
        RAISE EXCEPTION 'Không thể tự khóa tài khoản của chính bạn.';
    END IF;

    SELECT email INTO v_actor_email FROM public.profiles WHERE id = v_actor;

    UPDATE public.profiles
       SET status = p_status, updated_at = v_now
     WHERE id = p_target_user_id
    RETURNING email INTO v_target_email;

    IF v_target_email IS NULL THEN
        RAISE EXCEPTION 'Không tìm thấy người dùng.';
    END IF;

    IF p_status = 'LOCKED' THEN
        DELETE FROM auth.sessions WHERE user_id = p_target_user_id;
    END IF;

    INSERT INTO public.audit_logs (actor_user_id, actor_email, action, target_info, created_at)
    VALUES (
        v_actor,
        COALESCE(v_actor_email, ''),
        CASE WHEN p_status = 'LOCKED' THEN 'LOCK_USER' ELSE 'UNLOCK_USER' END,
        v_target_email,
        v_now
    );
    RETURN TRUE;
END;
$$;

-- Admin: change a user's role (USER <-> ADMIN)
CREATE OR REPLACE FUNCTION public.admin_set_user_role(
    p_target_user_id UUID,
    p_role TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_actor UUID := (SELECT auth.uid());
    v_actor_email TEXT;
    v_target_email TEXT;
    v_now BIGINT := (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT;
BEGIN
    IF NOT (SELECT private.is_admin()) THEN
        RAISE EXCEPTION 'FORBIDDEN: Chỉ quản trị viên mới có quyền này.';
    END IF;
    IF p_role NOT IN ('USER', 'ADMIN') THEN
        RAISE EXCEPTION 'Vai trò không hợp lệ.';
    END IF;
    IF p_target_user_id = v_actor AND p_role <> 'ADMIN' THEN
        RAISE EXCEPTION 'Không thể tự hạ quyền quản trị của chính bạn.';
    END IF;

    SELECT email INTO v_actor_email FROM public.profiles WHERE id = v_actor;

    UPDATE public.profiles
       SET role = p_role, updated_at = v_now
     WHERE id = p_target_user_id
    RETURNING email INTO v_target_email;

    IF v_target_email IS NULL THEN
        RAISE EXCEPTION 'Không tìm thấy người dùng.';
    END IF;

    INSERT INTO public.audit_logs (actor_user_id, actor_email, action, target_info, created_at)
    VALUES (
        v_actor,
        COALESCE(v_actor_email, ''),
        'CHANGE_ROLE',
        v_target_email || ' -> ' || p_role,
        v_now
    );
    RETURN TRUE;
END;
$$;

-- Tighten function execution privileges
REVOKE ALL ON FUNCTION public.set_my_security_question(TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.set_my_security_question(TEXT, TEXT) TO authenticated;

REVOKE ALL ON FUNCTION public.get_security_question(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_security_question(TEXT) TO anon, authenticated;

REVOKE ALL ON FUNCTION public.reset_password_with_security_answer(TEXT, TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.reset_password_with_security_answer(TEXT, TEXT, TEXT) TO anon, authenticated;

REVOKE ALL ON FUNCTION public.promote_first_admin_if_none() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.promote_first_admin_if_none() TO authenticated;

REVOKE ALL ON FUNCTION public.admin_get_dashboard_stats() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_get_dashboard_stats() TO authenticated;

REVOKE ALL ON FUNCTION public.admin_list_users() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_list_users() TO authenticated;

REVOKE ALL ON FUNCTION public.admin_set_user_status(UUID, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_set_user_status(UUID, TEXT) TO authenticated;

REVOKE ALL ON FUNCTION public.admin_set_user_role(UUID, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_set_user_role(UUID, TEXT) TO authenticated;

-- ----------------------------------------------------------------------------
-- 11. STORAGE BUCKET: receipts (Private, folder-isolated by auth.uid())
-- ----------------------------------------------------------------------------
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'receipts',
    'receipts',
    FALSE,
    5242880, -- 5 MB
    ARRAY['image/jpeg', 'image/png', 'image/webp']
)
ON CONFLICT (id) DO NOTHING;

DROP POLICY IF EXISTS receipts_select_own ON storage.objects;
CREATE POLICY receipts_select_own ON storage.objects
    FOR SELECT TO authenticated
    USING (bucket_id = 'receipts' AND (storage.foldername(name))[1] = (SELECT auth.uid())::TEXT);

DROP POLICY IF EXISTS receipts_insert_own ON storage.objects;
CREATE POLICY receipts_insert_own ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'receipts' AND (storage.foldername(name))[1] = (SELECT auth.uid())::TEXT);

DROP POLICY IF EXISTS receipts_update_own ON storage.objects;
CREATE POLICY receipts_update_own ON storage.objects
    FOR UPDATE TO authenticated
    USING (bucket_id = 'receipts' AND (storage.foldername(name))[1] = (SELECT auth.uid())::TEXT)
    WITH CHECK (bucket_id = 'receipts' AND (storage.foldername(name))[1] = (SELECT auth.uid())::TEXT);

DROP POLICY IF EXISTS receipts_delete_own ON storage.objects;
CREATE POLICY receipts_delete_own ON storage.objects
    FOR DELETE TO authenticated
    USING (bucket_id = 'receipts' AND (storage.foldername(name))[1] = (SELECT auth.uid())::TEXT);
