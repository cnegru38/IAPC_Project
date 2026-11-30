REQUIREMENTS:
* Ollama version 0.40.16
* Docker Desktop with "Open Source Management Tool for PostgreSQL"
* Git + Git Bash
* An IDE (IntelliJ, VSCode) (if you want to modify the code)
* Java JDK 21
* Maven

MILESTONES:
* 20.11.2026 - Cosmin - configured base architecture (api gateway, eureka server)
* 21.11.2026 - Cosmin - finalized base project architecture (ingest-static, ingest-dynamic, retrieval-post, retrieval-pre)
* 22.11.2026 - Ingrid - story 3 task1+task2
* 30.11.2026 - Cosmin - STORY 1, TASK 1: added PDF ingestion logic, text cleaner to handle *discovered* issues, chunking properties, chunk filling logic with overlap. PDFs are ingested, chunks carry metadata schema.

TODO:
* Configuring chunk storage (schema.sql)
* Chunk ingestion service + adding chunks to the vector store
* New controller for Ollama
* Add Docker component for ingest-static (after task 1 is done)
