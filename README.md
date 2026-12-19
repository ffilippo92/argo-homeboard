# argo-homeboard
A self-hosted personal dashboard for finances, health and daily routine. Spring Boot, Angular, PostgreSQL, local LLM via Ollama, full observability.


README intro:
Argo Lifeboard is a self-hosted web app
that brings personal finances, health,
diet, training and daily routine into a
single dashboard. It imports bank CSVs
and utility bills, tracks net worth, and
uses a local LLM (Ollama, via Spring AI)
to generate summaries without sending
personal data to the cloud.

Built with Java, Spring Boot, Angular,
PostgreSQL and Redis. It ships with a
Docker Compose observability stack
(Prometheus, Grafana, ELK) and load tests
with JMeter. This repository contains
synthetic demo data only.


# argo-homeboard

> Dashboard personale locale per finanze, salute e routine quotidiana, con riepiloghi generati da un LLM locale.

<!-- Badge da attivare quando esisterà la CI
![Build](https://img.shields.io/github/actions/workflow/status/<utente>/argo-lifeboard/ci.yml)
![Quality Gate](https://img.shields.io/badge/SonarQube-quality%20gate-lightgrey)
![License](https://img.shields.io/badge/license-MIT-blue)
-->

**Stato:** 🚧 in sviluppo, Fase 0 (Design). Vedi [ROADMAP.md](ROADMAP.md).

> ⚠️ **Dati fittizi.** Questa repository contiene solo dati di esempio generati a mano o in modo sintetico. Nessun movimento bancario, bolletta o dato sanitario reale viene mai versionato.

---

## Indice

- [Panoramica](#panoramica)
- [Funzionalità](#funzionalità)
- [Stack tecnologico](#stack-tecnologico)
- [Architettura](#architettura)
- [Struttura della repository](#struttura-della-repository)
- [Prerequisiti](#prerequisiti)
- [Avvio rapido](#avvio-rapido)
- [Configurazione](#configurazione)
- [Test e qualità](#test-e-qualità)
- [Osservabilità](#osservabilità)
- [Convenzioni](#convenzioni)
- [Roadmap](#roadmap)
- [Licenza](#licenza)

---

## Panoramica

argo-lifeboard riunisce in un'unica applicazione web, eseguita in locale, i dati che di solito restano sparsi tra home banking, PDF delle bollette, app di allenamento e note sparse:

- **Finanze:** movimenti bancari importati da CSV, bollette, patrimonio e investimenti, categorie di spesa.
- **Salute:** dieta, allenamenti, misure corporee.
- **Routine:** attività e abitudini giornaliere.
- **Riepiloghi intelligenti** (fase successiva): sintesi settimanali e mensili generate da un LLM che gira sulla macchina locale tramite Ollama, quindi senza inviare dati a servizi esterni.

Il progetto ha due scopi: è uno strumento che uso davvero ed è una vetrina tecnica di un backend Spring "production-like", con test, metriche, log centralizzati e infrastruttura come codice.

## Funzionalità

| Modulo | Funzionalità | Stato |
|---|---|---|
| Finanze | Import CSV movimenti (un adattatore per banca) | ⏳ pianificato |
| Finanze | Categorizzazione automatica a regole, con correzione manuale | ⏳ pianificato |
| Finanze | Bollette (inserimento manuale, poi parsing PDF) | ⏳ pianificato |
| Finanze | Patrimonio e investimenti (snapshot periodici) | ⏳ pianificato |
| Salute | Diario alimentare, allenamenti, misure corporee | ⏳ pianificato |
| Routine | Abitudini giornaliere e storico di completamento | ⏳ pianificato |
| Integrazioni | Google Calendar / Google Tasks | 🔮 futuro |
| AI | Riepiloghi con Spring AI + Ollama | 🔮 futuro |

## Stack tecnologico

Versioni verificate a dicembre 2026.

| Area | Tecnologia |
|---|---|
| Linguaggio | Java 25 (LTS) |
| Backend | Spring Boot 4.2 · Spring Web · Spring Data JPA · Bean Validation · Spring Security · Actuator · Micrometer |
| Migrazioni DB | Flyway |
| Frontend | Angular 22 (standalone components, signals) |
| Database | PostgreSQL 18 |
| Cache | Redis |
| Contratto API | OpenAPI 3 |
| Test | JUnit 5 · Mockito · Testcontainers |
| Qualità | SonarQube |
| Container | Docker · Docker Compose |
| Metriche | Prometheus · Grafana |
| Log | Elasticsearch · Filebeat · Kibana (ELK) |
| Carico | Apache JMeter |
| AI (futuro) | Spring AI · Ollama (modello locale) |
| Cloud (opzionale) | AWS · Terraform |

## Architettura

Monolite modulare: un solo deployable Spring Boot, con i package organizzati per dominio (`finance`, `health`, `routine`) invece che per livello tecnico. Il frontend Angular comunica con il backend solo tramite API REST descritte nel contratto OpenAPI.

```mermaid
flowchart LR
    U[Utente / Browser] --> FE[Angular SPA]
    FE -->|REST + JSON| BE[Spring Boot API]
    BE --> PG[(PostgreSQL)]
    BE --> RD[(Redis)]
    BE -.->|fase 5| OL[Ollama LLM locale]
    BE -->|/actuator/prometheus| PR[Prometheus] --> GF[Grafana]
    BE -->|log JSON| FB[Filebeat] --> ES[(Elasticsearch)] --> KB[Kibana]
```

Dettagli e motivazioni delle scelte in [ARCHITECTURE.md](ARCHITECTURE.md).

## Struttura della repository

Struttura prevista:

```
argo-lifeboard/
├── backend/              # Spring Boot (API, dominio, persistenza)
├── frontend/             # Angular
├── api/
│   └── openapi.yaml      # contratto API
├── infra/
│   ├── docker-compose.yml
│   ├── prometheus/
│   ├── grafana/
│   └── elk/
├── sample-data/          # CSV e dati di esempio FITTIZI
├── perf/                 # piani JMeter
├── docs/
│   └── adr/              # Architecture Decision Records
├── ARCHITECTURE.md
├── ROADMAP.md
└── README.md
```

## Prerequisiti

- JDK 25
- Node.js LTS e Angular CLI 22
- Docker Desktop (oppure Docker Engine con Compose v2)
- Facoltativo: Ollama, per i riepiloghi AI

## Avvio rapido

> I comandi qui sotto descrivono il flusso previsto e saranno validi dalla Fase 4.

```bash
# 1. Clona la repository
git clone https://github.com/<utente>/argo-lifeboard.git
cd argo-lifeboard

# 2. Copia la configurazione di esempio
cp .env.example .env

# 3. Avvia infrastruttura e applicazione
docker compose -f infra/docker-compose.yml up -d

# 4. (sviluppo) backend e frontend fuori da Docker
cd backend && ./mvnw spring-boot:run
cd frontend && npm install && ng serve
```

| Servizio | URL |
|---|---|
| Frontend | http://localhost:4200 |
| API | http://localhost:8080/api |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Grafana | http://localhost:3000 |
| Kibana | http://localhost:5601 |
| Prometheus | http://localhost:9090 |

## Configurazione

La configurazione arriva da variabili d'ambiente (file `.env`, mai versionato). Nella repo c'è solo `.env.example` con valori fittizi.

| Variabile | Descrizione | Esempio |
|---|---|---|
| `DB_URL` | URL JDBC PostgreSQL | `jdbc:postgresql://localhost:5432/lifeboard` |
| `DB_USER` / `DB_PASSWORD` | Credenziali DB | `lifeboard` / `changeme` |
| `REDIS_HOST` | Host Redis | `localhost` |
| `APP_USER` / `APP_PASSWORD` | Utente unico dell'app | `demo` / `changeme` |
| `OLLAMA_BASE_URL` | Endpoint Ollama (fase 5) | `http://localhost:11434` |

## Test e qualità

```bash
cd backend
./mvnw test      # unit test
./mvnw verify    # integration test con Testcontainers (richiede Docker)
```

- Unit test su service e logica di dominio (JUnit 5 + Mockito).
- Integration test su repository e API con un PostgreSQL vero, avviato da Testcontainers.
- Analisi statica e copertura con SonarQube.

## Osservabilità

- **Metriche:** Actuator + Micrometer espongono `/actuator/prometheus`; Grafana mostra dashboard su latenza, errori, JVM e metriche di dominio (per esempio righe importate e durata degli import).
- **Log:** log strutturati in JSON, raccolti da Filebeat e indicizzati in Elasticsearch, consultabili da Kibana.
- **Prestazioni:** piani JMeter in `perf/`, con SLO dichiarati in [ARCHITECTURE.md](ARCHITECTURE.md).

## Convenzioni

- **Commit:** [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`), piccoli e frequenti.
- **Branch:** `main` sempre funzionante; branch `feat/<nome>` per le funzionalità.
- **Decisioni architetturali:** documentate come ADR in `docs/adr/`.
- **Dati:** mai dati reali nella repo.

## Roadmap

Sei fasi, dal design all'integrazione con LLM e cloud. Dettagli e stato in [ROADMAP.md](ROADMAP.md).

## Licenza

Distribuito con licenza MIT. Vedi `LICENSE`.

