SELECT setseed(0.42);   -- optional: makes the "random" sample repeatable in this session

SELECT metadata->>'doc_id'              AS doc,
    (metadata->>'chunk_index')::int  AS idx,
    metadata->>'page'                AS page,
    length(content)                  AS len,
    content
FROM vector_store
ORDER BY random()
    LIMIT 20;