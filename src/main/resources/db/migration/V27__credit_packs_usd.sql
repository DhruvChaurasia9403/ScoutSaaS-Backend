-- Move the credit top-up catalogue to USD so the in-app "Top up" modal matches the USD
-- subscription pricing on the landing page. amount_minor is now in cents.
-- The landing's stated top-up anchor is $20 / 200 credits ($0.10/credit); the larger pack
-- carries a volume discount. (No INR payments were ever charged — billing keys aren't wired.)
UPDATE credit_packs SET label = 'Starter', credits = 200, amount_minor = 2000, currency = 'USD'
    WHERE code = 'STARTER_200';
UPDATE credit_packs SET label = 'Growth',  credits = 600, amount_minor = 4500, currency = 'USD'
    WHERE code = 'GROWTH_600';
