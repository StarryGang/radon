CREATE TABLE IF NOT EXISTS auth_challenges (
  id UUID PRIMARY KEY,
  action TEXT NOT NULL,
  device_id_hash TEXT NOT NULL,
  challenge_hash TEXT NOT NULL,
  ip_prefix_hash TEXT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  expires_at TIMESTAMPTZ NOT NULL,
  consumed_at TIMESTAMPTZ NULL
);

CREATE INDEX IF NOT EXISTS idx_auth_challenges_device_action
  ON auth_challenges(device_id_hash, action, expires_at);

CREATE INDEX IF NOT EXISTS idx_auth_challenges_expires_at
  ON auth_challenges(expires_at);
