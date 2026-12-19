-- ============================================================================
-- FinMate AI — Migration 002: Phase 6 Cloud Sync (Debts, Personal NLP & DEBT Source)
-- Safe & idempotent — paste and Run in Supabase SQL Editor:
--   https://supabase.com/dashboard/project/xjsthfvrauvkfkxcxpma/sql/new
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Allow 'DEBT' and 'AUTO_BANK' transaction sources (for Split Bill & Bank Auto-Log)
-- ----------------------------------------------------------------------------
ALTER TABLE public.transactions
    DROP CONSTRAINT IF EXISTS transactions_source_check;

ALTER TABLE public.transactions
    ADD CONSTRAINT transactions_source_check
    CHECK (source IN ('MANUAL', 'CHAT', 'OCR', 'RECURRING', 'GOAL', 'DEBT', 'AUTO_BANK'));

-- ----------------------------------------------------------------------------
-- 2. DEBTS (Sổ Nợ / Cho vay & Chia tiền nhóm Split Bill)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.debts (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    person_name TEXT NOT NULL,
    amount BIGINT NOT NULL CHECK (amount > 0),
    type TEXT NOT NULL CHECK (type IN ('LEND', 'BORROW')),
    note TEXT NOT NULL DEFAULT '',
    group_title TEXT NULL,
    due_date BIGINT NULL,
    is_settled BOOLEAN NOT NULL DEFAULT FALSE,
    settled_at BIGINT NULL,
    linked_transaction_id UUID NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NULL
);

CREATE INDEX IF NOT EXISTS idx_debts_user_updated
    ON public.debts (user_id, updated_at);

CREATE INDEX IF NOT EXISTS idx_debts_user_active_settled
    ON public.debts (user_id, is_settled, created_at DESC)
    WHERE deleted_at IS NULL;

-- ----------------------------------------------------------------------------
-- 3. NLP CORRECTIONS (Bộ nhớ Tự học Edge AI cá nhân — On-Device Personalization)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.nlp_corrections (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    normalized_phrase TEXT NOT NULL,
    display_phrase TEXT NOT NULL,
    intent TEXT NOT NULL CHECK (intent IN ('LOG_EXPENSE', 'LOG_INCOME')),
    category TEXT NOT NULL,
    hit_count INTEGER NOT NULL DEFAULT 1 CHECK (hit_count >= 1),
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NULL
);

CREATE INDEX IF NOT EXISTS idx_nlp_corr_user_updated
    ON public.nlp_corrections (user_id, updated_at);

CREATE UNIQUE INDEX IF NOT EXISTS uk_nlp_corr_active_phrase
    ON public.nlp_corrections (user_id, normalized_phrase)
    WHERE deleted_at IS NULL;

-- ----------------------------------------------------------------------------
-- 4. EXPLICIT DATA API GRANTS + ROW LEVEL SECURITY (RLS)
-- ----------------------------------------------------------------------------
GRANT SELECT, INSERT, UPDATE, DELETE ON
    public.debts,
    public.nlp_corrections
    TO authenticated;

ALTER TABLE public.debts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.nlp_corrections ENABLE ROW LEVEL SECURITY;

-- Debts RLS
DROP POLICY IF EXISTS debts_select ON public.debts;
CREATE POLICY debts_select ON public.debts
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS debts_insert ON public.debts;
CREATE POLICY debts_insert ON public.debts
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS debts_update ON public.debts;
CREATE POLICY debts_update ON public.debts
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()))
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS debts_delete ON public.debts;
CREATE POLICY debts_delete ON public.debts
    FOR DELETE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

-- NLP Corrections RLS
DROP POLICY IF EXISTS nlp_corr_select ON public.nlp_corrections;
CREATE POLICY nlp_corr_select ON public.nlp_corrections
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS nlp_corr_insert ON public.nlp_corrections;
CREATE POLICY nlp_corr_insert ON public.nlp_corrections
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS nlp_corr_update ON public.nlp_corrections;
CREATE POLICY nlp_corr_update ON public.nlp_corrections
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()))
    WITH CHECK ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

DROP POLICY IF EXISTS nlp_corr_delete ON public.nlp_corrections;
CREATE POLICY nlp_corr_delete ON public.nlp_corrections
    FOR DELETE TO authenticated
    USING ((SELECT auth.uid()) = user_id AND (SELECT private.is_active_user()));

-- Reload PostgREST schema cache so new tables are immediately available via REST API
NOTIFY pgrst, 'reload schema';
