-- ============================================================
-- pekko-persistence-jdbc journal tables (PostgreSQL)
-- Run once against your pekko_cqrs database before starting
-- ============================================================

CREATE TABLE IF NOT EXISTS journal (
  ordering        BIGSERIAL                   PRIMARY KEY,
  persistence_id  VARCHAR(255)  NOT NULL,
  sequence_number BIGINT        NOT NULL,
  deleted         BOOLEAN       NOT NULL DEFAULT FALSE,
  tags            VARCHAR(1024),
  message         BYTEA         NOT NULL,
  CONSTRAINT journal_unique UNIQUE (persistence_id, sequence_number)
);

CREATE INDEX IF NOT EXISTS journal_persistence_id_idx ON journal (persistence_id);
CREATE INDEX IF NOT EXISTS journal_tags_idx            ON journal (tags);

CREATE TABLE IF NOT EXISTS snapshot (
  persistence_id   VARCHAR(255) NOT NULL,
  sequence_number  BIGINT       NOT NULL,
  created          BIGINT       NOT NULL,
  snapshot         BYTEA        NOT NULL,
  PRIMARY KEY (persistence_id, sequence_number)
);

-- ============================================================
-- pekko-projection offset store
-- ============================================================

CREATE TABLE IF NOT EXISTS akka_projection_offset_store (
  projection_name  VARCHAR(255) NOT NULL,
  projection_key   VARCHAR(255) NOT NULL,
  current_offset   VARCHAR(255) NOT NULL,
  manifest         VARCHAR(4)   NOT NULL,
  mergeable        BOOLEAN      NOT NULL,
  last_updated     BIGINT       NOT NULL,
  PRIMARY KEY (projection_name, projection_key)
);

CREATE TABLE IF NOT EXISTS akka_projection_management (
  projection_name  VARCHAR(255) NOT NULL,
  projection_key   VARCHAR(255) NOT NULL,
  paused           BOOLEAN      NOT NULL,
  last_updated     BIGINT       NOT NULL,
  PRIMARY KEY (projection_name, projection_key)
);

-- ============================================================
-- Application read model (account summary view)
-- ============================================================

CREATE TABLE IF NOT EXISTS account_summary (
  account_id   VARCHAR(255)     PRIMARY KEY,
  balance      NUMERIC(19, 4)   NOT NULL,
  is_open      BOOLEAN          NOT NULL DEFAULT FALSE,
  last_updated TIMESTAMPTZ      NOT NULL DEFAULT NOW()
);
