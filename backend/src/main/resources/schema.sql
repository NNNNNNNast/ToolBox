CREATE TABLE IF NOT EXISTS category (
  code        TEXT PRIMARY KEY,
  name        TEXT NOT NULL,
  description TEXT,
  sort_order  INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS tool (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  code        TEXT NOT NULL UNIQUE,
  name        TEXT NOT NULL,
  category    TEXT NOT NULL,
  description TEXT,
  icon        TEXT,
  route       TEXT NOT NULL,
  tags        TEXT,
  enabled     INTEGER NOT NULL DEFAULT 1,
  sort_order  INTEGER NOT NULL DEFAULT 0,
  use_count   INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_tool_category ON tool(category);
CREATE INDEX IF NOT EXISTS idx_tool_enabled_sort ON tool(enabled, sort_order);

CREATE TABLE IF NOT EXISTS voice_message (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  nickname    TEXT NOT NULL,
  file_name   TEXT NOT NULL,
  mime_type   TEXT NOT NULL,
  size_bytes  INTEGER NOT NULL,
  duration_ms INTEGER NOT NULL DEFAULT 0,
  peaks       TEXT,
  token       TEXT NOT NULL,
  created_at  INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_voice_created ON voice_message(created_at DESC);

CREATE TABLE IF NOT EXISTS game_score (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  game_code   TEXT NOT NULL,
  player      TEXT NOT NULL,
  score       INTEGER NOT NULL,
  created_at  INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_game_score_top ON game_score(game_code, score DESC, created_at ASC);
