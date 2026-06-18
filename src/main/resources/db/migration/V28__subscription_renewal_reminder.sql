-- Tracks whether the "your plan renews in N days" reminder has been sent for the current
-- period, so the daily reminder sweep emails each org at most once per cycle. Reset to false
-- whenever the period rolls forward (see Subscription.setPeriod).
ALTER TABLE subscriptions ADD COLUMN renewal_reminded BOOLEAN NOT NULL DEFAULT FALSE;
