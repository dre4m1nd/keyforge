-- Allow the BANNED account state introduced in v0.4.

ALTER TABLE app_user DROP CONSTRAINT app_user_state_check;
ALTER TABLE app_user ADD CONSTRAINT app_user_state_check
    CHECK (state IN ('ACTIVE', 'LOCKED', 'DISABLED', 'BANNED'));
