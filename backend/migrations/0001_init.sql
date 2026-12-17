-- Anonieme accounts: alleen de SHA-256-hash van de sleutel wordt bewaard.
CREATE TABLE users (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  token_hash TEXT NOT NULL UNIQUE,
  created_at INTEGER NOT NULL
);

CREATE TABLE devices (
  push_token TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users (id),
  platform TEXT NOT NULL,
  environment TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX devices_user_id ON devices (user_id);

CREATE TABLE dogs (
  id TEXT PRIMARY KEY,
  profile TEXT NOT NULL,
  version INTEGER NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE TABLE members (
  dog_id TEXT NOT NULL REFERENCES dogs (id),
  user_id TEXT NOT NULL REFERENCES users (id),
  role TEXT NOT NULL CHECK (role IN ('owner', 'member')),
  joined_at INTEGER NOT NULL,
  PRIMARY KEY (dog_id, user_id)
);
CREATE INDEX members_user_id ON members (user_id);

CREATE TABLE invites (
  code TEXT PRIMARY KEY,
  dog_id TEXT NOT NULL REFERENCES dogs (id),
  created_by TEXT NOT NULL REFERENCES users (id),
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  uses INTEGER NOT NULL DEFAULT 0,
  max_uses INTEGER NOT NULL DEFAULT 20
);
CREATE INDEX invites_dog_id ON invites (dog_id);

CREATE TABLE events (
  seq INTEGER PRIMARY KEY AUTOINCREMENT,
  dog_id TEXT NOT NULL REFERENCES dogs (id),
  id TEXT NOT NULL,
  kind TEXT NOT NULL,
  at INTEGER NOT NULL,
  payload TEXT NOT NULL,
  user_id TEXT NOT NULL REFERENCES users (id),
  created_at INTEGER NOT NULL,
  UNIQUE (dog_id, id)
);
CREATE INDEX events_dog_created_at ON events (dog_id, created_at);

-- Gehashte IP-adressen van nieuwe accounts, voor de limiet per uur.
CREATE TABLE signups (
  ip_hash TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE INDEX signups_ip_created_at ON signups (ip_hash, created_at);
CREATE INDEX signups_created_at ON signups (created_at);
