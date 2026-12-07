CREATE TABLE notices (
 id UUID PRIMARY KEY,
 source_name TEXT NOT NULL,
 source_url TEXT NOT NULL,
 content_hash VARCHAR(64) NOT NULL,
 title TEXT NOT NULL,
 kind VARCHAR(20) NOT NULL CHECK (kind IN ('JOB','ADMIT_CARD','RESULT','ANSWER_KEY')),
 details JSONB NOT NULL,
 evidence TEXT NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','PUBLISHED','REJECTED','SUPERSEDED')),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 published_at TIMESTAMPTZ,
 reviewed_at TIMESTAMPTZ,
 reviewed_by TEXT,
 UNIQUE (source_url, content_hash)
);
CREATE UNIQUE INDEX one_live_notice_per_source ON notices(source_url) WHERE status='PUBLISHED';
CREATE INDEX public_notices ON notices(kind,published_at DESC) WHERE status='PUBLISHED';
CREATE INDEX review_queue ON notices(created_at DESC) WHERE status='PENDING';
CREATE TABLE scan_logs (
 id BIGSERIAL PRIMARY KEY, source_name TEXT NOT NULL, message TEXT NOT NULL, created_at TIMESTAMPTZ DEFAULT now()
);
