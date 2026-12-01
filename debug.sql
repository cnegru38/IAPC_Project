-- should return the six metadata keys, in any order
SELECT DISTINCT jsonb_object_keys(metadata::jsonb) FROM vector_store;

-- chunk_index should run 0..N-1 with no gaps, and pages should look sensible
SELECT metadata->>'chunk_index' AS idx, metadata->>'page' AS page, length(content)
FROM vector_store
WHERE metadata->>'doc_id' = 'pdf1' -- or 'pdf2' or 'pdf3'
ORDER BY (metadata->>'chunk_index')::int;

-- to check if debug.sql (this file) is connected to the right database
SELECT current_database(), inet_server_port();

-- database check (after all pdfs have been ingested)

-- number of chunks per document
SELECT metadata->>'doc_id' AS doc, count(*) FROM vector_store GROUP BY 1 ORDER BY 1;

-- all ingested pdfs
SELECT doc_id, source FROM documents ORDER BY 1;