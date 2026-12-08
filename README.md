# EduPulse - RAG Application (for IAPC)

## REQUIREMENTS:
* Ollama version 0.40.16
* Docker Desktop with "Open Source Management Tool for PostgreSQL"
* Git + Git Bash
* An IDE (IntelliJ, VSCode) (if you want to modify the code)
* Java JDK 21
* Maven
* PostgreSQL drivers for IntelliJ (optional)
* Python 3 (required only for local reranker evaluation)
* Internet connection for the initial cross-encoder model and tokenizer download

## RUNNING INSTRUCTIONS:
1. Open the "IAPC_Project" folder in Git Bash and pull the correct Ollama model:

ollama pull llama3.2
ollama pull nomic-embed-text

2. If you have access to the ".env" file, add it *unchanged* to these three locations:<br>
   a. in root, next to docker-compose.yml, .gitignore, etc.<br>
   b. in ingest-static/src/main/resources, next to application.yaml<br>
   c. in ingest-dynamic/src/main/resources, next to application.yaml

NOTE: the file has not been commited as per project rule "No secrets in the repository, and configuration is documented."

3. Create database and Docker components:<br>
In Git Bash, run the following command:<br>
```
docker compose up -d --build
```

Wait about 2-3 minutes for everything to be created, then run:
```
docker compose ps
```

and everything should say "Healthy"

4. Check for yourself
With Docker Engine running, open http://localhost:8761/ - under "Instances currently registered with Eureka", all four services + the API Gateway should appear with status "UP"<br>
If they don't all appear instantly, wait 1-2 minutes.

To health check the API Gateway, run this command in Git Bash:
```
curl http://localhost:8080/actuator/health
```

You should get {"groups":["liveness","readiness"],"status":"UP"}

## PORT TABLE:
| Service    | Port |
| -------- | ------- |
| API Gateway  | 8080    |
| Eureka server | 8761     |
| ingest-static    | 8081    |
| ingest-dynamic    | 8083    |
| retrieval-pre    | 8082    |
| retrieval-post    | 8084    |
| cross-encoder (retrieval-post) | 8001 |

## MILESTONES:
* 20.11.2026 - Cosmin - configured base architecture (api gateway, eureka server)
* 21.11.2026 - Cosmin - finalized base project architecture (ingest-static, ingest-dynamic, retrieval-post, retrieval-pre)
* 22.11.2026 - Ingrid - story 3 task1+task2
* 30.11.2026 - Cosmin - STORY 1, TASK 1: added PDF ingestion logic, text cleaner to handle *discovered* issues, chunking properties, chunk filling logic with overlap. PDFs are ingested, chunks carry metadata schema.
* 01.12.2026 - Cosmin - STORY 1, TASK 1: added chunks to vector store + re-running file creates no duplicates + skip check (chunks aren't re-embedded) ← last one's optional but it saves time
* 01.12.2026 - Cosmin - STORY 1, TASK 1: added ingestion controller with GET and POST endpoints, unit tests no longer alter database directly, 20 chunk test passes
* 04.12.2026 - Cosmin - STORY 1: added Docker container to ingest-static, finalized task 2
* 05.12.2026 - Cosmin - STORY 2: tasks 1 and 2 finalized
* 06.12.2026 - Ingrid - Completed STORY 3, TASK 1
* 06.12.2026 - Ingrid - Wired Docker component for retrieval-pre to eureka server
* 06.12.2026 - Cosmin - added docker container to ingest-dynamic
* 07.12.2026 - Ingrid - STORY 3, TASK 1: verified metadata filter validation and actual vector store retrieval using Git Bash and Postman, including AND/OR expressions, invalid filter rejection and the standard retrieval flow without filters.
* 07.12.2026 - Ingrid - STORY 3: successfully executed all 42 automated tests in the retrieval-pre module, with zero failures, errors or skipped tests.
* 07.12.2026 - Ingrid - STORY 3, TASK 1: documented metadata filtering, supported fields and operators, security limits, endpoints and testing instructions in README.md and run.txt.
* 07.12.2026 - Ingrid - STORY 3, TASK 2: integrated query normalization into the retrieval pipeline, improved idempotence and ReDoS protection, added invalid query handling and verified original query logging.
* 07.12.2026 - Ingrid - STORY 3: completed Tasks 1 and 2, successfully passed 48 automated tests and all Postman tests.
* 07.12.2026 - Ingrid - STORY 4, TASK 1: implemented cross-encoder reranking, top-N to top-K selection, fallback mechanism, model version pinning, latency measurement and evaluation scripts.
* 07.12.2026 - Ingrid - STORY 4, TASK 2: implemented neighbor stitching, overlap removal, document and version isolation, metadata filter preservation and global token budget enforcement.
* 07.12.2026 - Ingrid - STORY 4: added Docker components for retrieval-post and cross-encoder, registered retrieval-post with Eureka and configured API Gateway routes for both retrieval services.
* 07.12.2026 - Ingrid - STORY 4: added Postman collections and successfully passed all 26 automated Java tests.
* 07.12.2026 - Ingrid - STORY 4, TASK 1: verified real cross-encoder inference and reranking from 20 to 5 candidates.
* 07.12.2026 - Ingrid - updated README.md and run.txt with Story 3 and Story 4 documentation.
* 08.12.2026 - Cosmin - finalized documentation

## INGEST-STATIC - CONFIGURATIONS:
- Port: 8081
- Chunk size: 400
- Overlap: 1
- Embedding model: ollama nomic-embed-text

## INGEST-STATIC - PIPELINE:
PDF file → PdfExtractor (uses PDFBox instead of Spring AI's document reader - I found better results with the former)<br>
→ TextCleaner (bullets, hyphenation, split URLs)<br>
→ Chunker (sentence-aware, overlap) → ChunkDocumentFactory (mapping chunks to metadata)<br>
→ VectorStore Spring AI bean (adding mapped chunks to vector_store) → DocumentRegistry

## INGEST-STATIC - ENDPOINTS (require API key):
`POST /api/ingest` → ingests every PDF in the files folder: new files are added, changed files replace their previous version, and unchanged files are skipped <br>
`POST /api/ingest/{fileName}` → ingests one PDF <br>
`GET /api/ingest/{fileName}` → returns the stored chunks (`chunk_index`, `page`, `content`) or 404 if not ingested <br>
Errors: 401 missing/wrong key, 404 unknown file, 409 file name conflicts with the registered source of that `doc_id`

## INGEST-STATIC - STATUSES:
`INGESTED` -> new file: chunks embedded and stored <br>
`UPDATED` -> already processed file with changes; old chunks replaced atomically <br>
`SKIPPED_UNCHANGED` -> already processed file with no changes; skipped <br>
`FAILED` -> only in the bulk response: this file threw an exception; its previous version (if any) is kept

## INGEST-STATIC - CHUNK METADATA:
`doc_id` = file name without extension (pdf1.pdf turns to pdf1) <br>
`version` = document version <br>
`source` = original PDF filename <br>
`page` = page where the chunk's first sentence starts <br>
`chunk_index` = chunk's position in the document <br>
`checksum` = SHA-256 of the PDF file

## INGEST-STATIC - HOW TO RUN:
To ingest a PDF: <br>
1. Make sure you have a PDF file in "ingest-static/src/main/resources/edupulse/files" 
2. Run these commands from the project root, replacing the API key with the one from .env:
```
   curl -X POST -H "X-Api-Key: (the api key from .env)" http://localhost:8080/api/ingest/{your_pdf}.pdf
```
   or to ingest all non-ingested PDFs from the folder at once:
```
   curl -X POST -H "X-Api-Key: (the api key from .env)" http://localhost:8080/api/ingest
```

Then, to see how the PDF was split into chunks:
```
curl -H "X-Api-Key: (the api key from .env)" http://localhost:8080/api/ingest/{your_pdf}.pdf
```

## INGEST-STATIC - TESTING:
* 27 total tests
* The test in EdupulseApplicationTests only works with Docker Engine running (context loads)
* No tests alter the actual database in any way

## INGEST-STATIC - KNOWN LIMITATIONS:
- original line wraps inside a sentence are kept, so some chunks look choppy
- table rows are kept in one chunk, but the cell separators are lost (plain-text extraction)
- PDFs that are scanned images (no text layer) are not supported.

## INGEST-DYNAMIC - CONFIGURATIONS:
- Port: 8083
- Chunk size: 400 (same as ingest-static)
- Overlap: 1 (same as ingest-static)
- Embedding model: ollama nomic-embed-text
- Fetch limits: 10 MB, 15 second timeout, 5 redirects

## INGEST-DYNAMIC - PIPELINE:
URL → UrlFetcher → HtmlTextExtractor (Jsoup) / PdfExtractor / MarkdownTextExtractor (by content type) <br>
→ TextCleaner → Chunker → ChunkDocumentFactory → VectorStore → DocumentRegistry

## INGEST-DYNAMIC - ENDPOINTS (require API key):
`POST /api/dynamic with {"url": …}` -> sends one URL through the ingestion pipeline <br> 
`POST /api/dynamic/batch with {"urls": […]}` -> sends multiple URLs through the ingestion pipeline (max 20) <br>
`GET /api/dynamic/search?q=&topK=&version=` -> search for a specific phrase in a specific version of a chunk (default is latest version) <br>
`GET /api/dynamic/chunks?url=&version=` -> returns stored chunks for a specific version of the ingested URL (default is latest version)

## INGEST-DYNAMIC - ERRORS:

| Error    | Case / Description |
| -------- | ------- |
| 400 | Bad Request (bad/blocked URL) |
| 401, 404, 409 | doc_id conflict |
| 413 | Too large |
| 415 | Unsupported type |
| 422 | No text |

## INGEST-DYNAMIC - STATUSES:
`INGESTED` -> new URL: chunks embedded and stored <br>
`UPDATED` -> already processed URL with changes; old chunks replaced atomically <br>
`SKIPPED_UNCHANGED` -> already processed URL with no changes; skipped <br>
`FAILED` -> only in batch ingestion: this URL threw an exception; its previous version (if any) is kept

## INGEST-DYNAMIC - CHUNK METADATA:
`doc_id` = slug + 8 hash characters <br>
`version` = ingested file version (increments upon modification) <br>
`source` = the URL <br>
`page` = here always 1 <br>
`chunk_index` = chunk position <br>
`checksum` = SHA-256 of the file

## INGEST-DYNAMIC - VERSIONING:
Every change in a file's content makes a new version. Old chunks stay with `is_latest=false`, and an unchanged page is skipped.

## INGEST-DYNAMIC - REFERENCE SOURCES:
HTML website - https://en.wikipedia.org/wiki/Tomato <br>
PDF - https://www.extension.purdue.edu/extmedia/ho/ho-32-w.pdf <br>
GitHub repo - https://github.com/danielbrendel/hortusfox-web (just README.md)

## INGEST-DYNAMIC - HOW TO RUN:
To ingest an HTML page (here the Wikipedia page for "tomato" is used as an example):
```
curl -X POST http://localhost:8080/api/dynamic -H "X-Api-Key: (the api key from .env)" -H "Content-Type: application/json" \
-d '{"url":"https://en.wikipedia.org/wiki/Tomato"}'
```

To ingest a remote PDF (here Purdue's "Home Gardener's Guide" is used as an example):
```
curl -X POST http://localhost:8080/api/dynamic -H "X-Api-Key: (the api key from .env)" -H "Content-Type: application/json" \
-d '{"url":"https://www.extension.purdue.edu/extmedia/ho/ho-32-w.pdf"}'
```

To ingest a Markdown README directly from a GitHub repository (here the README from hortusfox is used as an example):
```
curl -X POST http://localhost:8080/api/dynamic -H "X-Api-Key: (the api key from .env)" -H "Content-Type: application/json" \
-d '{"url":"https://raw.githubusercontent.com/danielbrendel/hortusfox-web/main/README.md"}'
```

GET endpoints:
to see how each file was split into chunks:
```
curl -H "X-Api-Key: (the api key from .env)" "http://localhost:8080/api/dynamic/chunks?url=https://en.wikipedia.org/wiki/Tomato"
```
(adjust each URL accordingly!)

Search endpoint:
- latest version only (the default)
  ```
  curl -H "X-Api-Key: (the api key from .env)" \
  "http://localhost:8080/api/dynamic/search?q=where+were+tomatoes+first+domesticated&topK=3"
   ```
- specific older version
```
  curl -H "X-Api-Key: (the api key from .env)" \
  "http://localhost:8080/api/dynamic/search?q=where+were+tomatoes+first+domesticated&topK=3&version=1"
```

## INGEST-DYNAMIC - TESTING:
* 40 total tests, none of which modify the actual database in any way

## INGEST-DYNAMIC - KNOWN LIMITATIONS:
- doc_id uses an 8-character URL hash; a collision is detected and rejected (409), not merged
- pages built by JavaScript return no text; only server-rendered HTML works
- no total time limit on reading a response body

## RETRIEVAL-PRE - CONFIGURATIONS:

- Port: 8082  
- Embedding model: Ollama nomic-embed-text  
- Embedding dimensions: 768  
- Top-N: 20  
- Similarity threshold: 0.0  
- Vector database: PostgreSQL/pgvector

## RETRIEVAL-PRE - STORY 3, TASK 1: SAFE METADATA FILTERING

Validates JSON metadata filters and converts them into typed Spring AI Filter.Expression objects before vector store retrieval.

- Allowed fields: doc_id, version, source, page, chunk_index, checksum.
- Allowed operators: eq, ne, gt, gte, lt, lte.
- Supports logical AND, OR and nested expressions.
- Validates metadata types and filter complexity.
- Invalid filters return HTTP 400 with descriptive error messages.
- Missing filters preserve the standard retrieval flow.

## RETRIEVAL-PRE - STORY 3, TASK 2: QUERY NORMALIZATION

Preprocesses user queries before semantic similarity search.

- Ordered and precompiled regex rules.
- English and Romanian polite prefix removal.
- Whitespace normalization.
- Trailing question mark removal.
- Internal question mark preservation.
- Idempotence and ReDoS protection.
- Original query logging.
- Empty normalized queries return HTTP 400.

Example:  
Would you please explain tomatoes??? → explain tomatoes

## RETRIEVAL-PRE - PIPELINE:

User query + optional metadata filter → MetadataFilterService → QueryNormalizationService → SearchRequest → VectorStore → Retrieved candidates

## RETRIEVAL-PRE - ENDPOINTS:

- `GET /api/retrieval-pre/filter/validate` → validates metadata filters.
- `GET /api/retrieval-pre/search` → performs semantic similarity search using the normalized query and optional metadata filter.

The search response includes the original query, normalized query, filtering status, retrieved candidates, metadata and similarity scores.

## RETRIEVAL-PRE - TESTING:

- Postman collection: retrieval-pre/docs/Story3Task1Postman.json
- Automated tests: 48 passed, 0 failures, 0 errors, 0 skipped.
- Metadata filtering, query normalization and original query logging verified.

## RETRIEVAL-PRE - KNOWN LIMITATIONS:

- Only whitelisted metadata fields and operators are supported.
- Query normalization supports predefined English and Romanian polite prefixes.
- A similarity threshold of 0.0 may allow irrelevant candidates to be retrieved.

## RETRIEVAL-POST - CONFIGURATIONS:

- Port: 8084  
- Cross-encoder port: 8001  
- Top-N: 20  
- Top-K: 5  
- Reranker timeout: 5000 ms  
- Neighbor window: 1  
- Global token budget: 2000

Cross-encoder model: cross-encoder/ms-marco-MiniLM-L6-v2  <br>
Model revision: f130f2b05c9b70e021b4833afe43c6993e2c7563  <br>
Context tokenizer: Xenova/llama3-tokenizer

The cross-encoder runs in a separate Python/FastAPI Docker container. Model files are stored in the reranker-cache Docker volume.

## RETRIEVAL-POST - STORY 4, TASK 1: RERANKER

Reorders retrieved candidates using a cross-encoder model to improve relevance.

- Retrieves up to 20 candidates from retrieval-pre.
- Calculates relevance scores for query-passage pairs.
- Sorts candidates by descending rerankScore.
- Selects the top 5 candidates.
- Preserves the original ranking if the cross-encoder fails.
- Records model version and reranking latency.
- Provides golden set evaluation scripts for MRR@5 and Recall@5.

## RETRIEVAL-POST - STORY 4, TASK 2: NEIGHBOR STITCHING

Extends selected candidates with adjacent document chunks.

- Retrieves neighbors using chunk_index.
- Combines consecutive chunks in document order.
- Removes overlapping text.
- Prevents merging chunks from different documents or versions.
- Preserves metadata filtering constraints.
- Enforces a global token budget of 2000 tokens.
- Uses a conservative UTF-8 byte upper bound if the tokenizer is unavailable.

## RETRIEVAL-POST - PIPELINE:

Retrieval-pre → Retrieved candidates (top 20) → Cross-encoder reranking (top 5) → Neighbor stitching → Overlap removal → Token budget enforcement → Final context

## RETRIEVAL-POST - ENDPOINTS:

- `GET /api/retrieval-post/rerank` → returns reranked candidates.
- `GET /api/retrieval-post/search` → performs reranking and neighbor stitching.
- `GET http://localhost:8001/health` → verifies cross-encoder availability and model version.

Retrieval endpoints accept a required query and an optional metadata filter.

Java services are accessible through the API Gateway on port 8080 when running in Docker.

## RETRIEVAL-POST - TESTING:

Postman collections:
- retrieval-post/docs/Story4Task1Postman.json
- retrieval-post/docs/Story4Task2Postman.json

Automated tests: 26 passed, 0 failures, 0 errors, 0 skipped.

Tests cover reranking, fallback, overlap removal, document isolation, token budget enforcement and first/last/single-chunk stitching.

Real reranking test:
- Retrieved candidates: 20
- Reranked candidates: 5
- Reranking applied: true
- Fallback used: false
- Measured reranking latency: 429 ms for the query "How to grow tomatoes?"

## RETRIEVAL-POST - EVALUATION:

Evaluation scripts are located in retrieval-post/eval.

The golden set evaluation compares MRR@5 and Recall@5 before and after reranking and records the added reranking latency.

Evaluation results are saved in evaluation-report.json.

## RETRIEVAL-POST - KNOWN LIMITATIONS:

- The cross-encoder is primarily optimized for English.
- Reranking introduces additional processing latency.
- Reranking cannot recover relevant chunks missing from the initial candidate pool.
- The token budget applies to context text, not the complete LLM prompt.
- Golden set evaluation requires manually verified relevance labels.

## OTHER KNOWN LIMITATIONS - GENERAL:
- no registration authentication, Eureka and the internal network are trusted
- one shared key covers all endpoints; there is no separate read-only credential
