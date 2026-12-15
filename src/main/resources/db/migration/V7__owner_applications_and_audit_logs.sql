-- P5 (D3): becoming an OWNER goes through an application that an admin approves.
CREATE TABLE owner_applications (
    id                  UUID PRIMARY KEY,
    applicant_id        UUID         NOT NULL REFERENCES profiles (id) ON DELETE CASCADE,
    status              VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    company_name        VARCHAR(255) NOT NULL,
    tax_code            VARCHAR(20)  NOT NULL,
    bank_name           VARCHAR(100) NOT NULL,
    bank_account_number VARCHAR(30)  NOT NULL,
    bank_account_owner  VARCHAR(255) NOT NULL,
    note                VARCHAR(1000),
    reviewer_id         UUID REFERENCES profiles (id) ON DELETE SET NULL,
    review_note         VARCHAR(1000),
    reviewed_at         TIMESTAMP(6),
    created_at          TIMESTAMP(6) NOT NULL
);
CREATE INDEX idx_owner_applications_status ON owner_applications (status, created_at);
-- at most one open application per user
CREATE UNIQUE INDEX ux_owner_applications_one_pending ON owner_applications (applicant_id) WHERE status = 'PENDING';

-- Who did what: admin actions and money-state changes. Append-only from the application.
CREATE TABLE audit_logs (
    id          UUID PRIMARY KEY,
    actor_id    UUID,
    actor_label VARCHAR(50)  NOT NULL,
    action      VARCHAR(50)  NOT NULL,
    target_type VARCHAR(50)  NOT NULL,
    target_id   VARCHAR(64)  NOT NULL,
    details     VARCHAR(2000),
    created_at  TIMESTAMP(6) NOT NULL
);
CREATE INDEX idx_audit_logs_target ON audit_logs (target_type, target_id, created_at);
CREATE INDEX idx_audit_logs_created ON audit_logs (created_at);
