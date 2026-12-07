CREATE TABLE notice_sources (
 source_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 source_url TEXT NOT NULL
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4;

CREATE TABLE notices (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 source_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 source_name VARCHAR(255) NOT NULL,
 source_url TEXT NOT NULL,
 content_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 title VARCHAR(250) NOT NULL,
 kind VARCHAR(20) NOT NULL CHECK (kind IN ('JOB','ADMIT_CARD','RESULT','ANSWER_KEY')),
 details JSON NOT NULL,
 evidence MEDIUMTEXT NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','PUBLISHED','REJECTED','SUPERSEDED')),
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 published_at TIMESTAMP(6) NULL DEFAULT NULL,
 reviewed_at TIMESTAMP(6) NULL DEFAULT NULL,
 reviewed_by VARCHAR(255),
 published_source_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin
   GENERATED ALWAYS AS (CASE WHEN status='PUBLISHED' THEN source_key ELSE NULL END) STORED,
 CONSTRAINT fk_notice_source FOREIGN KEY (source_key) REFERENCES notice_sources(source_key),
 UNIQUE KEY unique_source_document (source_key,content_hash),
 UNIQUE KEY one_live_notice_per_source (published_source_key),
 KEY public_notices (status,kind,published_at DESC,id),
 KEY review_queue (status,created_at DESC,id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4;

CREATE TABLE scan_logs (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 source_name VARCHAR(255) NOT NULL,
 message TEXT NOT NULL,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4;
