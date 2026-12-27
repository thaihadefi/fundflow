-- Demo accounts, all with the password "demo1234". Safe to run again: existing rows are kept.
INSERT INTO app_user (id, email, password_hash, role, created_at) VALUES
    ('00000000-0000-0000-0000-000000000001', 'manager@demo.example',    '{bcrypt}$2y$10$1h0yBoxWDM5ji.tIVUCeo.fzVlOSX9PCnSyoDPWfgUjt9CjixBF46', 'FUND_MANAGER', now()),
    ('00000000-0000-0000-0000-000000000002', 'compliance@demo.example', '{bcrypt}$2y$10$1h0yBoxWDM5ji.tIVUCeo.fzVlOSX9PCnSyoDPWfgUjt9CjixBF46', 'COMPLIANCE',   now()),
    ('00000000-0000-0000-0000-000000000003', 'an@demo.example',         '{bcrypt}$2y$10$1h0yBoxWDM5ji.tIVUCeo.fzVlOSX9PCnSyoDPWfgUjt9CjixBF46', 'INVESTOR',     now()),
    ('00000000-0000-0000-0000-000000000004', 'lotus@demo.example',      '{bcrypt}$2y$10$1h0yBoxWDM5ji.tIVUCeo.fzVlOSX9PCnSyoDPWfgUjt9CjixBF46', 'INVESTOR',     now()),
    ('00000000-0000-0000-0000-000000000005', 'new@demo.example',        '{bcrypt}$2y$10$1h0yBoxWDM5ji.tIVUCeo.fzVlOSX9PCnSyoDPWfgUjt9CjixBF46', 'INVESTOR',     now())
ON CONFLICT DO NOTHING;

INSERT INTO investor (id, user_id, legal_name, country, investor_type, details, kyc_status, confirmed_checklist, version, created_at) VALUES
    ('00000000-0000-0000-0001-000000000003', '00000000-0000-0000-0000-000000000003', 'An Nguyen', 'VN', 'INDIVIDUAL',
     '{"dateOfBirth": "1985-04-12", "occupation": "Business owner", "sourceOfFunds": "Sale of a company"}',
     'APPROVED', '["IDENTITY", "SANCTIONS", "SOURCE_OF_FUNDS"]', 1, now()),
    ('00000000-0000-0000-0001-000000000004', '00000000-0000-0000-0000-000000000004', 'Lotus Capital', 'SG', 'INSTITUTION',
     '{"registrationNumber": "SG-2010-0042", "incorporationDate": "2010-05-01", "beneficialOwners": "Binh Tran, Chi Le", "authorisedSignatory": "Binh Tran"}',
     'APPROVED', '["BENEFICIAL_OWNERS", "REGISTRATION", "SANCTIONS", "SIGNATORY"]', 1, now())
ON CONFLICT DO NOTHING;

INSERT INTO fund (id, manager_id, name, currency, hard_cap, min_ticket, status, created_at) VALUES
    ('00000000-0000-0000-0002-000000000001', '00000000-0000-0000-0000-000000000001', 'Mekong Growth Fund I', 'USD', 100000000, 1000000, 'OPEN', now()),
    ('00000000-0000-0000-0002-000000000002', '00000000-0000-0000-0000-000000000001', 'Saigon Infrastructure Fund', 'VND', 500000000000, 1000000000, 'OPEN', now())
ON CONFLICT DO NOTHING;

-- Two 80M subscriptions waiting for the manager of a 100M fund.
INSERT INTO subscription (id, fund_id, investor_id, requested_amount, status, idempotency_key, created_at, updated_at) VALUES
    ('00000000-0000-0000-0003-000000000001', '00000000-0000-0000-0002-000000000001', '00000000-0000-0000-0001-000000000003', 80000000, 'COMPLIANCE_APPROVED', 'demo', now(), now()),
    ('00000000-0000-0000-0003-000000000002', '00000000-0000-0000-0002-000000000001', '00000000-0000-0000-0001-000000000004', 80000000, 'COMPLIANCE_APPROVED', 'demo', now(), now())
ON CONFLICT DO NOTHING;

INSERT INTO activity (subject_type, subject_id, action, actor_id, created_at)
SELECT entry.subject_type, entry.subject_id::uuid, entry.action, entry.actor_id::uuid, now()
FROM (VALUES
    ('INVESTOR',     '00000000-0000-0000-0001-000000000003', 'SUBMITTED',           '00000000-0000-0000-0000-000000000003'),
    ('INVESTOR',     '00000000-0000-0000-0001-000000000003', 'APPROVED',            '00000000-0000-0000-0000-000000000002'),
    ('INVESTOR',     '00000000-0000-0000-0001-000000000004', 'SUBMITTED',           '00000000-0000-0000-0000-000000000004'),
    ('INVESTOR',     '00000000-0000-0000-0001-000000000004', 'APPROVED',            '00000000-0000-0000-0000-000000000002'),
    ('SUBSCRIPTION', '00000000-0000-0000-0003-000000000001', 'SUBMITTED',           '00000000-0000-0000-0000-000000000003'),
    ('SUBSCRIPTION', '00000000-0000-0000-0003-000000000001', 'COMPLIANCE_APPROVED', '00000000-0000-0000-0000-000000000002'),
    ('SUBSCRIPTION', '00000000-0000-0000-0003-000000000002', 'SUBMITTED',           '00000000-0000-0000-0000-000000000004'),
    ('SUBSCRIPTION', '00000000-0000-0000-0003-000000000002', 'COMPLIANCE_APPROVED', '00000000-0000-0000-0000-000000000002')
) AS entry (subject_type, subject_id, action, actor_id)
WHERE NOT EXISTS (SELECT 1 FROM activity);
