# Roadmap

Legenda: ✅ fatto · 🔄 in corso · ⏳ da fare · 🔮 facoltativo

Le stime sono in **giorni di lavoro effettivo** (6-7 ore al giorno). Sono la prima stima, da rivedere a fine di ogni fase confrontandole con il tempo reale.

| Fase | Contenuto | Stima | Stato |
|---|---|---|---|
| 0 | Design | 2-3 gg | 🔄 |
| 1 | Backend core | 7-9 gg | ⏳ |
| 2 | Affinamento e documentazione | 2-3 gg | ⏳ |
| 3 | Frontend Angular | 7-9 gg | ⏳ |
| 4 | Container, test, osservabilità | 6-8 gg | ⏳ |
| 5 | Integrazioni e AI | 6-10 gg | ⏳ / 🔮 |
| | **Totale** | **30-42 gg** | |

**Lettura onesta delle stime:** da oggi (19 dicembre 2026) al 31 gennaio 2027 ci sono circa 38-40 giorni lavorativi, al netto delle festività. Le fasi 0-4 (24-32 giorni) ci stanno con margine. La Fase 5 completa ci sta solo nello scenario ottimista: conviene considerare il deploy AWS e Calendar/Tasks come "dopo gennaio" e non come requisito per i colloqui.

---

## Fase 0: Design 🔄

**Obiettivo:** sapere cosa costruire prima di generare codice.

- [x] Nome progetto e struttura repo
- [ ] README, ARCHITECTURE.md, ROADMAP.md (prima versione)
- [ ] Chiudere le decisioni aperte di ARCHITECTURE.md §8 (build tool, OpenAPI, lingua della documentazione)
- [ ] Modello dati definitivo per il modulo Finanze
- [ ] `api/openapi.yaml` per il modulo Finanze (account, transazioni, categorie, import, summary)
- [ ] 2-3 CSV fittizi in `sample-data/`, uno per ciascun formato bancario da supportare
- [ ] Primi ADR in `docs/adr/`

**Definition of Done:** l'OpenAPI della parte Finanze è valido (lint verde) e ogni entity del modello ha una tabella Flyway pianificata.

---

## Fase 1: Backend core ⏳

**Obiettivo:** API funzionanti per tutti i moduli, con l'import CSV completo.

- [ ] Scheletro Spring Boot 4.2 / Java 25 con le dipendenze dello stack
- [ ] Migrazioni Flyway `V1__...` per tutte le tabelle
- [ ] Entity, repository, service, DTO, mapper, controller: **Finanze**
- [ ] Import CSV: interfaccia adattatore, 2 adattatori, deduplica con fingerprint, `ImportBatch`
- [ ] Regole di categorizzazione e correzione manuale
- [ ] Endpoint aggregati (`/finance/summary`)
- [ ] Entity → controller per **Salute** e **Routine**
- [ ] Gestione errori centralizzata con `ProblemDetail`
- [ ] Spring Security: utente unico, sessione, CSRF
- [ ] Unit test su service e adattatori, scritti insieme al codice

**Definition of Done:** importando due volte lo stesso CSV fittizio si ottengono 0 duplicati; tutti gli endpoint dell'OpenAPI rispondono; `./mvnw test` passa.

**Flusso di lavoro:** per ogni modulo, specifica e prompt → generazione con Qwen Dev → code review → commit piccoli (`feat(finance): ...`).

---

## Fase 2: Affinamento ⏳

**Obiettivo:** codice che regge una revisione esterna.

- [ ] SonarQube in locale (Docker), quality gate di base
- [ ] Correzione di code smell, duplicazioni e problemi di sicurezza segnalati
- [ ] Refactoring dove la review della Fase 1 ha lasciato debiti
- [ ] README e ARCHITECTURE.md aggiornati allo stato reale
- [ ] Collection Postman esportata in `docs/postman/` (con environment fittizio)

**Definition of Done:** quality gate verde, nessuna issue Sonar di gravità Blocker o Critical.

---

## Fase 3: Frontend Angular ⏳

**Obiettivo:** interfaccia usabile per tutti i moduli.

- [ ] Progetto Angular 22, routing lazy per modulo, layout e navigazione
- [ ] Client API (generato dall'OpenAPI o scritto a mano, secondo la decisione della Fase 0)
- [ ] Login e gestione sessione/CSRF
- [ ] Finanze: lista movimenti con filtri, upload CSV con riepilogo, gestione categorie e regole
- [ ] Dashboard: grafici spese per categoria e andamento mensile
- [ ] Salute: inserimento e storico di pasti, allenamenti e misure
- [ ] Routine: abitudini e check giornaliero
- [ ] Gestione errori uniforme (lettura dei `ProblemDetail`)

**Definition of Done:** flusso completo da browser: login → import CSV → dashboard aggiornata.

---

## Fase 4: Container, test, osservabilità ⏳

**Obiettivo:** l'app si avvia con un comando ed è misurabile.

- [ ] Dockerfile multi-stage per backend e frontend
- [ ] `docker-compose.yml`: app, PostgreSQL, Redis
- [ ] Integration test con Testcontainers (PostgreSQL, Redis)
- [ ] Redis: cache degli aggregati con invalidazione
- [ ] Prometheus + Grafana: dashboard tecnica e dashboard di dominio
- [ ] Log JSON → Filebeat → Elasticsearch → Kibana
- [ ] Piano JMeter e verifica degli SLO (ARCHITECTURE.md §6), risultati documentati
- [ ] Pannello costi: risorse consumate in locale e stima equivalente su AWS
- [ ] Pipeline CI su GitHub Actions (build + test)

**Definition of Done:** `docker compose up` porta su tutto lo stack; gli SLO sono misurati e documentati, anche se non tutti rispettati.

---

## Fase 5: Integrazioni ⏳ / 🔮

**Obiettivo:** funzionalità che distinguono il progetto.

- [ ] Parsing PDF bollette (Apache PDFBox) per 2-3 fornitori, provato prima sui PDF reali in locale e mai committati
- [ ] Spring AI + Ollama: riepilogo settimanale e mensile, con cache su Redis
- [ ] 🔮 Google Calendar / Tasks (OAuth2, sola lettura all'inizio)
- [ ] 🔮 Deploy AWS con Terraform, entro i crediti gratuiti, da distruggere dopo la demo
- [ ] 🔮 OCR per bollette scansionate

**Definition of Done:** almeno parsing PDF e riepilogo LLM funzionanti in demo.

---

## Registro avanzamento

| Data | Fase | Nota |
|---|---|---|
| 2026-12-19 | 0 | Prima bozza di README, ARCHITECTURE e ROADMAP |
