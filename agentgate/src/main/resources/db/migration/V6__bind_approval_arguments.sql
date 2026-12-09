ALTER TABLE approval_requests
ADD COLUMN arguments_sha256 VARCHAR(64);

ALTER TABLE approval_requests
ADD CONSTRAINT chk_approval_arguments_sha256
CHECK (
    arguments_sha256 IS NULL
    OR arguments_sha256 ~ '^[0-9a-f]{64}$'
);
