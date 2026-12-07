# EduPulse - RAG Application (for IAPC)

## REQUIREMENTS:
* Ollama version 0.40.16
* Docker Desktop with "Open Source Management Tool for PostgreSQL"
* Git + Git Bash
* An IDE (IntelliJ, VSCode) (if you want to modify the code)
* Java JDK 21
* Maven
* PostgreSQL drivers for IntelliJ (optional)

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
* 07.12.2026 - Ingrid - STORY 3, TASK 1: verified metadata filter validation and actual vector store retrieval using Git Bash and Postman, including AND/OR expressions, invalid filter rejection and the standard retrieval flow without filters.
* 07.12.2026 - Ingrid - STORY 3: successfully executed all 42 automated tests in the retrieval-pre module, with zero failures, errors or skipped tests.
* 07.12.2026 - Ingrid - STORY 3, TASK 1: documented metadata filtering, supported fields and operators, security limits, endpoints and testing instructions in README.md and run.txt.

## INGEST-STATIC - CONFIGURATIONS:
Chunk size: 400
Overlap: 1
Embedding model: ollama nomic-embed-text

## INGEST-STATIC - PIPELINE:
PDF file → PdfExtractor (uses PDFBox instead of Spring AI's document reader - I found better results with the former)
→ TextCleaner (bullets, hyphenation, split URLs)
→ Chunker (sentence-aware, overlap) → ChunkDocumentFactory (mapping chunks to metadata)
→ VectorStore Spring AI bean (adding mapped chunks to vector_store) → DocumentRegistry

## INGEST-STATIC - ENDPOINTS (require API key):
`POST /api/ingest` → ingests every PDF in the files folder: new files are added, changed files replace their previous version, and unchanged files are skipped
`POST /api/ingest/{fileName}` → ingests one PDF 
`GET /api/ingest/{fileName}` → returns the stored chunks (`chunk_index`, `page`, `content`) or 404 if not ingested
Errors: 401 missing/wrong key, 404 unknown file, 409 file name conflicts with the registered source of that `doc_id`

## INGEST-STATIC - STATUSES:
`INGESTED` -> new file: chunks embedded and stored
`UPDATED` -> already processed file with changes; old chunks replaced atomically
`SKIPPED_UNCHANGED` -> already processed file with no changes; skipped
`FAILED` -> only in the bulk response: this file threw an exception; its previous version (if any) is kept

## INGEST-STATIC - CHUNK METADATA:
`doc_id` = file name without extension (pdf1.pdf turns to pdf1)
`version` = document version (currently 1 for everything)
`source` = original PDF filename
`page` = page where the chunk's first sentence starts
`chunk_index` = chunk's position in the document
`checksum` = SHA-256 of the PDF file

## INGEST-STATIC - KNOWN LIMITATIONS:
- original line wraps inside a sentence are kept, so some chunks look choppy
- table rows are kept in one chunk, but the cell separators are lost (plain-text extraction)
- PDFs that are scanned images (no text layer) are not supported.

## INGEST-DYNAMIC - KNOWN LIMITATIONS:
- doc_id uses an 8-character URL hash; a collision is detected and rejected (409), not merged

## OTHER KNOWN LIMITATIONS:
- no registration authentication, Eureka and the internal network are trusted
- one shared key covers all endpoints; there is no separate read-only credential

## TODO:
* Move running instructions from run.txt to the README
* Update README with info about ingest-dynamic (chunk metadata, statuses, endpoints)
