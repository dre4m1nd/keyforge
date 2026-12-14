ALTER TABLE audit_event ADD COLUMN event_id UUID;
CREATE UNIQUE INDEX uq_audit_event_event_id ON audit_event (event_id);
