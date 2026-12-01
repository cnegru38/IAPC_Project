CREATE TABLE IF NOT EXISTS documents (
                                         doc_id      TEXT PRIMARY KEY,
                                         version     INT         NOT NULL,
                                         checksum    TEXT        NOT NULL,
                                         source      TEXT        NOT NULL,
                                         ingested_at TIMESTAMPTZ NOT NULL DEFAULT now()
    );