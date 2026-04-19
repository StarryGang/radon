CREATE TABLE IF NOT EXISTS users (
  id UUID PRIMARY KEY,
  username TEXT NOT NULL,
  discord_id TEXT UNIQUE,
  discord_tag TEXT,
  license_key TEXT,
  hwid TEXT UNIQUE,
  hwid_prefix TEXT,
  rank TEXT NOT NULL,
  key_type TEXT NOT NULL DEFAULT 'MONTHLY',
  expiry TIMESTAMPTZ NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  last_login TIMESTAMPTZ NULL,
  login_count INTEGER NOT NULL DEFAULT 0,
  is_banned BOOLEAN NOT NULL DEFAULT FALSE,
  ban_reason TEXT,
  banned_at TIMESTAMPTZ NULL,
  banned_by TEXT,
  hwid_reset_count INTEGER NOT NULL DEFAULT 0,
  max_hwid_resets INTEGER NOT NULL DEFAULT 3,
  notes TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
  features TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
  ip_last TEXT,
  ip_last_prefix_hash TEXT,
  hwid_bound_at TIMESTAMPTZ NULL
);

CREATE TABLE IF NOT EXISTS license_keys (
  id UUID PRIMARY KEY,
  key_hash TEXT NOT NULL UNIQUE,
  rank TEXT NOT NULL,
  key_type TEXT NOT NULL DEFAULT 'MONTHLY',
  duration_days INTEGER NULL,
  created_by_discord_id TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  activated_at TIMESTAMPTZ NULL,
  activated_by_user_id UUID NULL REFERENCES users(id) ON DELETE SET NULL,
  assigned_discord_id TEXT NULL,
  assigned_username TEXT NULL,
  is_used BOOLEAN NOT NULL DEFAULT FALSE,
  is_revoked BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS auth_logs (
  id UUID PRIMARY KEY,
  user_id UUID NULL REFERENCES users(id) ON DELETE SET NULL,
  hwid_hash TEXT NOT NULL,
  ip_hash TEXT NOT NULL,
  ip_prefix_hash TEXT NULL,
  action TEXT NOT NULL,
  result TEXT NOT NULL,
  reason TEXT NOT NULL,
  timestamp TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS sessions (
  session_id UUID PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_id TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  expires_at TIMESTAMPTZ NOT NULL,
  last_seen TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  ip_hash TEXT NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS hwid_reset_requests (
  id UUID PRIMARY KEY,
  user_id UUID NULL REFERENCES users(id) ON DELETE SET NULL,
  discord_id TEXT NOT NULL,
  verification_code TEXT NOT NULL,
  status TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  reviewed_at TIMESTAMPTZ NULL,
  reviewed_by TEXT NULL,
  denial_reason TEXT NULL
);

CREATE INDEX IF NOT EXISTS idx_users_discord_id ON users(discord_id);
CREATE INDEX IF NOT EXISTS idx_users_hwid_prefix ON users(hwid_prefix);
CREATE INDEX IF NOT EXISTS idx_users_ip_prefix_hash ON users(ip_last_prefix_hash);
CREATE INDEX IF NOT EXISTS idx_license_keys_assigned_discord_id ON license_keys(assigned_discord_id);
CREATE INDEX IF NOT EXISTS idx_auth_logs_user_id ON auth_logs(user_id);
CREATE INDEX IF NOT EXISTS idx_auth_logs_hwid_hash ON auth_logs(hwid_hash);
CREATE INDEX IF NOT EXISTS idx_sessions_user_id ON sessions(user_id);
