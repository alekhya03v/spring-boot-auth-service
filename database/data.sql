INSERT INTO users (
    id, name, email, password_hash, role, email_verified, provider, two_factor_enabled
) VALUES (
    '00000000-0000-0000-0000-000000000001',
    'Admin',
    'admin@example.com',
    '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
    'ADMIN',
    TRUE,
    'LOCAL',
    FALSE
);
