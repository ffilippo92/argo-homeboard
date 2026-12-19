# Architettura

Questo documento descrive come è costruito argo-lifeboard e, soprattutto, **perché**. Ogni scelta importante riporta le alternative scartate. Le decisioni ancora aperte sono segnate con 🟡.

---

## 1. Contesto e vincoli

| Vincolo | Conseguenza |
|---|---|
| Un solo utente, uso locale | Niente multi-tenancy, autenticazione semplice, nessun requisito di scalabilità orizzontale |
| Dati personali sensibili (conti, salute) | Tutto gira in locale; LLM locale (Ollama), nessuna API esterna per i dati; repo pubblica con soli dati fittizi |
| Progetto anche da portfolio | Pratiche "da produzione": contratto API, migrazioni, test con DB reale, metriche, log centralizzati |
| Sviluppo singolo, tempo limitato | Un solo deployable, niente microservizi |
| Hardware: Ryzen 7 7800X3D, 64 GB RAM, RTX 5070 Ti 16 GB | Sufficiente per app + stack ELK + Ollama insieme (stima: 8-12 GB RAM complessivi) |

## 2. Vista d'insieme

```mermaid
flowchart TB
    subgraph Client
        FE[Angular SPA<br/>:4200]
    end
    subgraph App
        BE[Spring Boot API<br/>:8080]
    end
    subgraph Dati
        PG[(PostgreSQL<br/>:5432)]
        RD[(Redis<br/>:6379)]
    end
    subgraph Osservabilità
        PR[Prometheus :9090] --> GF[Grafana :3000]
        FB[Filebeat] --> ES[(Elasticsearch :9200)] --> KB[Kibana :5601]
    end
    subgraph AI [AI - fase 5]
        OL[Ollama :11434]
    end
    FE -->|REST/JSON| BE
    BE --> PG
    BE --> RD
    BE -.-> OL
    PR -->|scrape /actuator/prometheus| BE
    BE -->|log JSON su file/stdout| FB
```

## 3. Decisioni principali

### 3.1 Monolite modulare, non microservizi

**Scelta:** un solo servizio Spring Boot, con package per dominio.

**Perché:** un utente, un dominio piccolo, un solo sviluppatore. I microservizi porterebbero costi (rete, consistenza distribuita, deploy multipli) senza alcun beneficio reale. I confini tra moduli restano comunque netti: se un modulo dovesse diventare un servizio a parte, l'estrazione sarebbe meccanica.

**Da dire a colloquio:** "Ho scelto i microservizi dove servono, cioè da nessuna parte qui. Però i moduli non si chiamano tra repository: comunicano tramite service pubblici, così il confine è già pronto."

🟡 Valutare **Spring Modulith** per verificare in automatico, con un test, che i moduli non violino i confini.

### 3.2 Organizzazione per dominio (package-by-feature)

```
io.github.<utente>.lifeboard
├── finance
│   ├── account/        # entity, repository, service, controller, dto
│   ├── transaction/
│   ├── category/
│   ├── importer/       # import CSV + adattatori per banca
│   ├── bill/
│   └── wealth/
├── health
│   ├── diet/
│   ├── workout/
│   └── measurement/
├── routine
│   └── habit/
├── summary/            # fase 5: Spring AI
└── shared/             # config, security, errori, utilità comuni
```

**Perché:** tutto ciò che riguarda una funzionalità sta in un posto. Con la struttura a livelli (`controller/`, `service/`, `repository/`) ogni modifica tocca quattro cartelle lontane tra loro.

Dentro ogni feature resta la classica separazione **Controller → Service → Repository**, con DTO al confine HTTP: le entity JPA non escono mai dal livello service.

### 3.3 API-first con OpenAPI

**Scelta:** si scrive prima `api/openapi.yaml`, poi il codice.

🟡 **Da decidere** tra:

| Opzione | Pro | Contro |
|---|---|---|
| A. Contract-first con `openapi-generator` (interfacce Spring + client TypeScript) | Contratto e codice non possono divergere; client Angular generato | Più configurazione Maven; codice generato da capire |
| B. Contratto scritto a mano come specifica, codice scritto a mano, springdoc genera la doc a runtime | Più semplice per Qwen Dev | Contratto e implementazione possono divergere |

Proposta: **A** per il backend (solo interfacce, `interfaceOnly=true`) e client TypeScript generato. È un punto forte da portfolio, ma va confermato.

### 3.4 Errori: Problem Details (RFC 9457)

Tutti gli errori HTTP usano `ProblemDetail` di Spring, gestiti in un unico `@RestControllerAdvice`. Il frontend riceve sempre la stessa forma (`type`, `title`, `status`, `detail`, più `errors` per la validazione).

### 3.5 Persistenza

- **PostgreSQL 18.** La 19 è uscita il 19 novembre 2026: la valuterò dopo aver verificato il supporto di Flyway e Testcontainers. Per un progetto che deve funzionare a gennaio, la stabilità conta più delle novità.
- **Flyway** per lo schema; `ddl-auto=validate` in tutti i profili, così Hibernate non modifica mai lo schema da solo.
- **Importi:** `NUMERIC(19,4)` nel DB e `BigDecimal` in Java, mai `double`. Ogni importo ha la sua valuta (`CHAR(3)`, ISO 4217).
- **Date:** `LocalDate` per le date contabili, `Instant`/`timestamptz` per i timestamp tecnici.
- **ID:** `BIGINT` generati da sequenza (`GenerationType.SEQUENCE`), così Hibernate può fare batch insert durante gli import.
- **Auditing:** `created_at` e `updated_at` tramite Spring Data JPA Auditing.

### 3.6 Import CSV: un adattatore per banca

Ogni banca esporta un CSV diverso (separatore, formato data, segno degli importi, colonne). Si usa il pattern **Strategy**:

```mermaid
classDiagram
    class BankCsvAdapter {
        <<interface>>
        +supports(bankCode) boolean
        +parse(InputStream) List~ParsedTransaction~
    }
    class ImportService {
        +importFile(accountId, bankCode, file) ImportResult
    }
    BankCsvAdapter <|.. BankAAdapter
    BankCsvAdapter <|.. BankBAdapter
    ImportService --> BankCsvAdapter : sceglie per bankCode
```

Flusso: upload → scelta adattatore → parsing in un formato normalizzato → deduplica → categorizzazione → salvataggio in batch → `ImportBatch` con il riepilogo (righe lette, importate, duplicate, scartate).

**Idempotenza:** reimportare lo stesso file non deve creare duplicati. Ogni movimento ha un `fingerprint` SHA-256 calcolato su conto, data, importo, descrizione normalizzata e **indice di occorrenza nel giorno**. L'indice serve perché due caffè identici lo stesso giorno sono due movimenti distinti. Sul `fingerprint` c'è un vincolo `UNIQUE`.

**Categorizzazione:** tabella di regole (`pattern` → categoria, con priorità) applicata all'import; la correzione manuale ha sempre la precedenza e non viene sovrascritta dai reimport.

### 3.7 Sicurezza

App locale con un solo utente, ma Spring Security viene configurato comunque, per buona pratica e per il portfolio:

- utente unico da variabili d'ambiente, password con hash BCrypt;
- autenticazione con sessione e cookie (più semplice e adatta di JWT a una SPA sullo stesso host);
- CSRF attivo con `CookieCsrfTokenRepository`, che Angular legge in automatico (`XSRF-TOKEN`);
- backend in ascolto solo su `127.0.0.1` in sviluppo;
- Actuator: `health` pubblico, il resto solo autenticato o su una porta di management separata.

**Da dire a colloquio:** "JWT non serve: non ho più servizi da attraversare né client mobili. Con sessione e CSRF ho meno superficie d'attacco e niente gestione della scadenza dei token."

### 3.8 Redis

Uso reale ma contenuto, per avere un motivo concreto per cui c'è:

1. **Cache degli aggregati** della dashboard (totali per mese e categoria) con `@Cacheable`, invalidata a ogni import o modifica.
2. **Cache dei riepiloghi LLM** (fase 5): generare un riepilogo costa secondi, quindi va riutilizzato finché i dati sottostanti non cambiano.
3. 🟡 Facoltativo: lock per impedire due import simultanei sullo stesso conto.

Metriche da mostrare in Grafana: hit ratio della cache e latenza con e senza cache, verificate con JMeter.

### 3.9 Frontend

- Angular 22, standalone components, **signals** per lo stato locale, change detection zoneless (default nelle nuove app).
- Una route lazy-loaded per ogni modulo (`/finance`, `/health`, `/routine`).
- Client HTTP generato dall'OpenAPI (se si conferma l'opzione 3.3 A).
- 🟡 Libreria grafici: ECharts (`ngx-echarts`) oppure Chart.js. Da scegliere in Fase 3.

## 4. Modello dati (prima bozza)

```mermaid
erDiagram
    ACCOUNT ||--o{ TRANSACTION : contiene
    CATEGORY ||--o{ TRANSACTION : classifica
    CATEGORY ||--o{ CATEGORY : "padre di"
    CATEGORY ||--o{ CATEGORY_RULE : "assegnata da"
    IMPORT_BATCH ||--o{ TRANSACTION : "importa"
    ACCOUNT ||--o{ IMPORT_BATCH : riceve
    SUPPLIER ||--o{ BILL : emette
    ASSET ||--o{ ASSET_SNAPSHOT : "valorizzato in"
    WORKOUT ||--o{ WORKOUT_SET : comprende
    HABIT ||--o{ HABIT_LOG : registra

    ACCOUNT { bigint id string name string bank_code char3 currency }
    TRANSACTION { bigint id date booking_date date value_date numeric amount char3 currency string description string counterparty string fingerprint boolean category_manual }
    CATEGORY { bigint id string name bigint parent_id string type }
    CATEGORY_RULE { bigint id string pattern int priority }
    IMPORT_BATCH { bigint id string file_name int rows_read int rows_imported int rows_duplicated timestamptz imported_at }
    SUPPLIER { bigint id string name string kind }
    BILL { bigint id date period_start date period_end numeric amount date due_date string status }
    ASSET { bigint id string name string type char3 currency }
    ASSET_SNAPSHOT { bigint id date snapshot_date numeric value }
    BODY_MEASUREMENT { bigint id date measured_on numeric weight_kg numeric waist_cm }
    MEAL_ENTRY { bigint id date eaten_on string meal_type string description int kcal }
    WORKOUT { bigint id date performed_on string type int duration_min }
    WORKOUT_SET { bigint id string exercise int reps numeric load_kg }
    HABIT { bigint id string name string frequency boolean active }
    HABIT_LOG { bigint id date log_date boolean done }
```

Note:
- `CATEGORY.type` distingue entrate, uscite e trasferimenti; i giroconti tra conti propri non devono contare come spese.
- `BILL` resta separata da `TRANSACTION`; più avanti un pagamento potrà essere collegato al movimento corrispondente.
- I campi della parte salute sono un minimo indispensabile; si estendono quando servono.

## 5. Contratto API (convenzioni)

- Prefisso `/api/v1`.
- Risorse al plurale: `/api/v1/transactions`, `/api/v1/accounts/{id}/imports`.
- Paginazione: `page`, `size`, `sort`; risposta con `content` e metadati di pagina.
- Filtri come query param: `?from=2026-01-01&to=2026-01-31&categoryId=5`.
- Upload CSV: `POST /api/v1/accounts/{id}/imports` (`multipart/form-data`) → `201` con il riepilogo `ImportBatch`.
- Aggregati per la dashboard: `GET /api/v1/finance/summary?month=2026-01`.

## 6. Osservabilità

| Segnale | Strumento | Cosa si misura |
|---|---|---|
| Metriche | Micrometer → Prometheus → Grafana | Latenza HTTP (p50/p95/p99), tasso di errore, JVM (heap, GC, thread), pool HikariCP, hit ratio Redis |
| Metriche di dominio | Micrometer custom | `lifeboard.import.rows{result=imported/duplicated/rejected}`, `lifeboard.import.duration` |
| Log | Logging strutturato JSON di Spring Boot → Filebeat → Elasticsearch → Kibana | Log con `traceId`, livello, modulo |
| Health | Actuator | DB, Redis, spazio disco; in seguito Ollama |

**Costo risorse stimato in locale:** Elasticsearch 2-4 GB di RAM (heap limitato a 1-2 GB), Kibana circa 1 GB, Prometheus + Grafana meno di 500 MB. Con 64 GB non è un problema, ma va scritto nel pannello costi: in cloud ELK è la voce più cara dello stack.

### SLO iniziali (da validare con JMeter in Fase 4)

| SLO | Obiettivo |
|---|---|
| Latenza `GET` liste e dashboard | p95 < 200 ms con 20 utenti virtuali |
| Import CSV da 10.000 righe | < 5 s |
| Tasso di errore 5xx | < 0,1 % durante il test di carico |

Valori volutamente modesti: servono a mostrare il metodo (definire, misurare, confrontare), non numeri da record.

## 7. Strategia di test

| Livello | Strumenti | Cosa copre |
|---|---|---|
| Unit | JUnit 5, Mockito | Service, adattatori CSV, regole di categorizzazione, calcolo del fingerprint |
| Slice | `@DataJpaTest`, `@WebMvcTest` | Query dei repository, validazione e serializzazione dei controller |
| Integrazione | `@SpringBootTest` + Testcontainers (PostgreSQL, Redis) | Flussi completi: import → categorizzazione → aggregati |
| Prestazioni | JMeter | SLO del paragrafo 6 |

Obiettivo di copertura: ≥ 80 % sui service e sugli adattatori, senza inseguire il 100 % su DTO e configurazione.

## 8. Decisioni aperte (🟡)

| # | Tema | Opzioni | Quando |
|---|---|---|---|
| 1 | Build tool | Maven (proposta: più diffuso negli annunci in Italia) / Gradle | Fase 0 |
| 2 | OpenAPI | Contract-first con generatore / spec + springdoc | Fase 0 |
| 3 | Lingua di README e documentazione | Italiano / inglese | Fase 0 |
| 4 | Spring Modulith | Sì / no | Fase 1 |
| 5 | Libreria grafici | ECharts / Chart.js | Fase 3 |
| 6 | Logstash nella pipeline | Solo Filebeat → ES / Filebeat → Logstash → ES | Fase 4 |

Ogni decisione presa diventa un ADR in `docs/adr/NNNN-titolo.md`.
