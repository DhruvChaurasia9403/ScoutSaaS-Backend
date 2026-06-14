-- =====================================================================
-- V21  Referral program (share-for-credits)
-- =====================================================================
-- Each user gets a shareable referral code. When a newly-signed-up user applies
-- a code, the referrer earns credits (capped per day) and the new user gets a bonus.

ALTER TABLE users ADD COLUMN referral_code VARCHAR(16) UNIQUE;

-- Allow a REFERRAL credit source.
ALTER TABLE credit_lots DROP CONSTRAINT IF EXISTS credit_lots_source_check;
ALTER TABLE credit_lots ADD CONSTRAINT credit_lots_source_check
    CHECK (source IN ('SIGNUP_BONUS', 'PURCHASE', 'SUBSCRIPTION', 'ADMIN', 'REFERRAL'));

-- One row per successful attribution (referred_user_id is unique => rewarded once).
CREATE TABLE referrals (
    id               UUID PRIMARY KEY,
    referrer_user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    referred_user_id UUID NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    credits_awarded  INT  NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_referrals_referrer ON referrals (referrer_user_id, created_at DESC);
