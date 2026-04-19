ALTER TABLE sessions
  ADD COLUMN IF NOT EXISTS device_id_hash TEXT,
  ADD COLUMN IF NOT EXISTS device_public_key TEXT,
  ADD COLUMN IF NOT EXISTS absolute_expires_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_sessions_token_id ON sessions(token_id);
CREATE INDEX IF NOT EXISTS idx_sessions_device_id_hash ON sessions(device_id_hash);
