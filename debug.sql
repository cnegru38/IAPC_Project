-- should return the six metadata keys, in any order
SELECT DISTINCT jsonb_object_keys(metadata::jsonb) FROM vector_store;

-- chunk_index should run 0..N-1 with no gaps, and pages should look sensible
SELECT metadata->>'chunk_index' AS idx, metadata->>'page' AS page, length(content)
FROM vector_store
WHERE metadata->>'doc_id' = 'pdf1' -- or any other valid doc id
ORDER BY (metadata->>'chunk_index')::int;

-- to check if debug.sql (this file) is connected to the right database
SELECT current_database(), inet_server_port();

-- database check (after all files have been ingested)

-- number of chunks per document
SELECT metadata->>'doc_id' AS doc, count(*) FROM vector_store GROUP BY 1 ORDER BY 1;

-- all ingested files
SELECT doc_id, source FROM documents ORDER BY 1;

-- ingest-dynamic: metadata check
SELECT metadata->>'source' AS source, metadata->>'fetched_at' AS fetched_at, count(*)
FROM vector_store GROUP BY 1, 2;

-- ingest-dynamic: versioning check: corrupts the most recent stored checksum of the Wikipedia article
UPDATE documents SET checksum = 'old' WHERE source = 'https://en.wikipedia.org/wiki/Tomato';

-- ingest-dynamic: manual edit of a chunk
UPDATE vector_store SET content = 'OLD VERSION TEXT'
WHERE metadata->>'source' = 'https://en.wikipedia.org/wiki/Tomato'
  AND metadata->>'version' = '1' AND metadata->>'chunk_index' = '0';

-- database clear
DELETE FROM vector_store WHERE metadata->>'fetched_at' IS NOT NULL;
DELETE FROM documents WHERE source LIKE 'http%';