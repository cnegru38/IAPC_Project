-- should show only pdf1, ~12 rows
SELECT metadata->>'doc_id' AS doc, count(*) FROM vector_store GROUP BY 1;

-- should return the six keys, in any order
SELECT DISTINCT jsonb_object_keys(metadata::jsonb) FROM vector_store;

-- chunk_index should run 0..N-1 with no gaps, and pages should look sensible
SELECT metadata->>'chunk_index' AS idx, metadata->>'page' AS page, length(content)
FROM vector_store
WHERE metadata->>'doc_id' = 'pdf1'
ORDER BY (metadata->>'chunk_index')::int;

SELECT current_database(), inet_server_port();

-- should be 12 --
SELECT count(*) FROM vector_store;

-- should show pdf1, the checksum, pdf1.pdf --
SELECT doc_id, checksum, source FROM documents;