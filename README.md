REQUIREMENTS:
* Ollama version 0.40.16
* Docker Desktop with "Open Source Management Tool for PostgreSQL"
* Git + Git Bash
* An IDE (IntelliJ, VSCode) (if you want to modify the code)
* Java JDK 21
* Maven
* PostgreSQL drivers for IntelliJ (optional)

MILESTONES:
* 20.11.2026 - Cosmin - configured base architecture (api gateway, eureka server)
* 21.11.2026 - Cosmin - finalized base project architecture (ingest-static, ingest-dynamic, retrieval-post, retrieval-pre)
* 22.11.2026 - Ingrid - story 3 task1+task2
* 30.11.2026 - Cosmin - STORY 1, TASK 1: added PDF ingestion logic, text cleaner to handle *discovered* issues, chunking properties, chunk filling logic with overlap. PDFs are ingested, chunks carry metadata schema.
* 01.12.2026 - Cosmin - STORY 1, TASK 1, added chunks to vector store + re-running file creates no duplicates + skip check (chunks aren't re-embedded) ← last one's optional but it saves time

TODO:
* Ingest PDFs 2 and 3
* New controller for Ollama
* 20 manual chunk check
* Add Docker component for ingest-static (after task 1 is done)
