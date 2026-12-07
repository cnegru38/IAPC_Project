COPY (
SELECT
    metadata->>'doc_id' AS doc_id,
    metadata->>'source' AS source,
    metadata->>'version' AS version,
    metadata->>'checksum' AS checksum,
    metadata->>'chunk_index' AS chunk_index,
    content
FROM vector_store
ORDER BY
    source,
    version,
    (metadata->>'chunk_index')::int
    ) TO STDOUT WITH (
    FORMAT CSV,
    HEADER true
    );