# PremiseFold Phase III architecture

A request produces a new snapshot every time. The console remains independent. The web service persists the exact result it calculated and uses the saved values on later reads. [Try the API](phase-2-api.md) · [Inspect the database](phase-3-database.md) · [Source walkthrough](phase-3-code-explanation.md) · [Debug a failure](phase-3-debugging-guide.md).

## Audit before the change

The starting point was [77abdb4 on phase-2-spring-boot](https://github.com/chanukya13/PremiseFold/commit/77abdb4a942e233ec25015506a768b95e9a48f80). The 35-file verification snapshot had an empty diff against its recorded Git tree `2cc90f359397d7809d076624cf66844a2f3a194e`. This was a local build of the GitHub files. It did not inspect uncommitted work in anyone's personal Codespace.

| Area | Evidence from this audit | Decision |
| --- | --- | --- |
| Maven and Java | OpenJDK 21, Maven 3.9.11 and the existing Boot 4.2.0 parent. After configuring the verification environment's download proxy, `mvn clean verify` passed 78 tests, including all 40 original core cases. | Keep the versions and JUnit 5 startup strategy. No build proxy or machine path belongs in the POM. |
| Domain | The existing enum supplies eight weights totaling 100. The Java console printed 75.0 and the expected category. | Keep all core models, the engine, validator, categories and weights unchanged. |
| Web | Started the original JAR. Health, criteria and the MediQueue POST all returned 200. The eight contributions summed to 75.0. | Preserve the paths, request including industry, response labels and 200. Keep the HTTP and JSON checks. |
| Services and errors | Controllers delegate to ValidationService. GlobalExceptionHandler already provides a safe four-field error envelope. Stored evaluation operations were absent. | Inject a repository into the service and extend the advice. Exclude reserved path segments from UUID routes to preserve 405 responses. |
| Tests and docs | The 38 API cases used a real Boot context. One compared entire responses. The two prior sets of guides and Postman files were present. | Compare all business fields on repeat, verify distinct IDs and isolate tests from development data. Preserve earlier guides as historical material. |
| Infrastructure | There was no persistence, Docker project or schema. The build environment could run Compose config checks, but could not access a Docker daemon or list existing containers. | Use isolated PostgreSQL 17.12 with a private data directory and separate test login here. Provide Compose and a default Testcontainers path for a local Docker engine. No unrelated Docker objects were touched. |

## Overall application

```mermaid
flowchart TD
    C["Private client"] --> MVC["Tomcat and Spring MVC"]
    MVC --> DTO["Jackson and Jakarta validation"]
    DTO --> VC["ValidationController"]
    MVC --> HC["HealthController"]
    VC --> VS["ValidationService"]
    VS --> E["Core Java scoring engine"]
    E --> VS
    VS --> M["EvaluationMapper"]
    M --> VS
    VS --> R["Spring Data repository"]
    R --> H["Hibernate and JDBC"]
    H --> P[("PostgreSQL 17")]
    F["Flyway at startup"] --> P
    DTO -. invalid .-> EH["GlobalExceptionHandler"]
    VS -. failure .-> EH
    EH --> MVC
```

The framework creates and injects one service, one stateless engine bean and a repository proxy at startup. The controller receives a reference to the service proxy. The proxy opens and closes a transaction around a public annotated service method. The static mapper has no dependencies to inject. Health checks the web application only. Criteria reads the live enums without reading stored data. All six routes are for private use. Anyone with direct HTTP access can read or delete saved evaluations.

## Data model

```mermaid
erDiagram
    STARTUP_IDEAS ||--o| VALIDATION_RESULTS : describes
    VALIDATION_RESULTS ||--o{ EVALUATION_BREAKDOWNS : contains
    STARTUP_IDEAS {
        uuid id PK
        varchar startup_name
        varchar target_country
        timestamptz created_at
    }
    VALIDATION_RESULTS {
        uuid id PK
        uuid startup_idea_id FK,UK
        numeric total_score
        varchar classification
        varchar methodology_version
        timestamptz created_at
    }
    EVALUATION_BREAKDOWNS {
        uuid validation_result_id PK,FK
        varchar evaluation_factor PK
        int factor_position
        int rating
        int weight
        numeric weighted_contribution
    }
```

Three tables keep long descriptions in one place and provide a searchable result table plus a variable-length ordered breakdown. The diagram shows database cardinality. The application always creates one profile, one result and the eight current factors together. A unique foreign key prevents sharing a snapshot. Names are deliberately non-unique. Two founders can use the same name. Factor keys, labels, order, ratings, weights, points, extremes, source, category, limitations and version are copied at write time. This avoids recomputing history when an enum changes. See [all columns and constraints](phase-3-database.md#tables).

## Class relationships

```mermaid
classDiagram
    direction TB
    class ValidationController {
        +evaluate(request)
        +find(id)
        +history(page,size)
        +delete(id)
    }
    class ValidationService {
        -ScoringEngine engine
        -ValidationResultRepository repository
        +evaluate(request)
        -requireSaved(id)
    }
    class EvaluationMapper {
        +snapshot(result,version,limitations)
        +response(saved)
        +key(factor)
    }
    class ValidationResultRepository {
        <<interface>>
        +findById(id)
        +history(pageable)
    }
    class ValidationResultEntity {
        UUID id
        BigDecimal score
        String classification
        Instant createdAt
    }
    class StartupIdeaEntity {
        UUID id
        String name
        String country
    }
    class FactorSnapshot {
        String key
        int position
        int weight
        int rating
        BigDecimal contribution
    }
    ValidationController --> ValidationService
    ValidationService --> ScoringEngine
    ValidationService --> EvaluationMapper
    ValidationService --> ValidationResultRepository
    EvaluationMapper ..> ValidationResultEntity
    ValidationResultRepository ..> ValidationResultEntity
    ValidationResultEntity "1" *-- "1" StartupIdeaEntity : private snapshot
    ValidationResultEntity "1" *-- "*" FactorSnapshot : ordered values
    ValidationController ..> StartupValidationResponse
    ValidationController ..> ValidationHistory
    ValidationHistory "1" *-- "*" ValidationHistoryItem
```

The package `persistence` contains the only repository, two entities, an embeddable factor and the mapper. A factor has no independent edit or lookup endpoint. It belongs to a result, so a separate entity ID, CRUD repository and standalone transaction would add no value. The result owns the idea foreign key. The list owns the factor collection. No entity has a reference back to a controller or to a response object. MVC serializes DTO records only.

## Startup and connection lifecycle

1. The JVM enters `PremiseFoldApplication.main`. Boot reads environment-backed settings, scans the root package and registers the plain Java engine via its existing bean factory.
2. `DatabaseConfiguration.dataSource` receives bound connection properties. A blank password stops startup. It builds a Hikari datasource with the PostgreSQL driver. The pool opens connections as required, up to five in this development configuration.
3. Flyway connects, checks `flyway_schema_history`, validates checksums and applies any new versioned SQL. On a fresh schema it applies V1. An inconsistent history stops startup before normal service.
4. Hibernate builds mappings and validates the existing tables. It does not manage schema changes. Spring Data creates a runtime proxy for `ValidationResultRepository` bound to an EntityManager. Standard calls delegate to the JPA repository implementation. Spring parses the history JPQL and binds method arguments. No handwritten implementation is needed.
5. During a service transaction the persistence context tracks managed instances and changes. Hibernate obtains a pooled connection, creates prepared SQL and binds parameters. The PostgreSQL JDBC driver sends statements and values to the server. PostgreSQL plans the operation, checks keys and constraints and returns rows or update counts. Transaction completion releases resources to the pool. Open Session in View is disabled, so DTO mapping finishes in the service.
6. On shutdown the pool closes connections. The server's filesystem or named Docker volume owns the data. Restarting Java does not rebuild the schema.

## Evaluate and save

```mermaid
sequenceDiagram
    participant C as Client
    participant W as MVC and controller
    participant S as Service transaction
    participant E as Java engine
    participant P as JPA and PostgreSQL
    C->>W: POST MediQueue
    W->>W: Decode and validate request
    W->>S: evaluate(request)
    S->>E: evaluate(ValidationInput)
    E-->>S: ValidationResult with 75.0
    S->>S: Snapshot values and UTC time
    S->>P: saveAndFlush(snapshot)
    P->>P: Insert profile, result and eight factors
    P-->>S: Managed entity with UUID
    S->>S: Build response DTO
    S->>P: Commit on successful method return
    P-->>S: Success
    S-->>W: StartupValidationResponse
    W-->>C: 200 and JSON
```

### MediQueue debugger trace

The following values come from an isolated PostgreSQL run. [Request and response bodies](phase-2-api.md#request) contain the full profile. A new submission will have its own identifiers and time. These ratings are fictional founder estimates.

| Caller → callee | Argument and operation | Return and next execution point |
| --- | --- | --- |
| Client → Tomcat → DispatcherServlet | POST JSON for MediQueue in India, small and medium-sized clinics, Healthcare software and monthly subscriptions. | Handler mapping selects `ValidationController.evaluate`. The converter reads the body before invocation. |
| MVC converter → request record constructor → Jakarta validator | Seven strings plus the ratings map. Numbers must be whole and within 0–10. | MVC supplies one validated request reference to the controller. Malformed or out-of-range data reaches advice instead. |
| Controller → injected service proxy → `ValidationService.evaluate` | Same request instance. The proxy establishes the transaction. | Service constructs `StartupIdea` and calls `toRatings`. |
| `toRatings` → `EvaluationMapper.key` → `ValidationInput` constructor | Maps problemSeverity to PROBLEM_SEVERITY and the seven other keys to their enum constants. The input takes a defensive copy. | The service receives an input containing the profile reference and ratings 9, 8, 7, 6, 8, 7, 6, 7. |
| Service → `ScoringEngine.evaluate` → `InputValidator.validate` | The framework-independent validator checks required text and the complete typed map. | It returns normally. The engine enters its factor loop. |
| Engine → `ScoreBreakdown` constructors → `ValidationCategory.fromScore` | Running tenths are 180, 340, 445, 535, 615, 685, 715, 750. Points are 18, 16, 10.5, 9, 8, 7, 3, 3.5. Compare 75.0 with 80 and 60. | A new `ValidationResult` returns PROMISING, strongest problem severity and weakest competitive differentiation, first in the tie at 6. |
| Service → `EvaluationMapper.snapshot` | Result, version 1.0 and limitations. Copies profile, eight rows and the displayed classification. Uses 2026-12-17T05:09:08.751969Z for both timestamps. | A new transient result references one new idea and eight value objects. IDs are still null. |
| Service → repository proxy → `saveAndFlush` | New entity with null ID. JPA persists it, cascades to its idea, allocates UUIDs and flushes the pending writes. | JDBC gets successful updates. The managed entity has result ID `f6de635d-d235-4bc3-bd52-3ae57ccfabb3`. The database transaction remains open. |
| Service → `EvaluationMapper.response` | Reads the newly saved state and builds eight immutable row records from the persisted values. | Service returns the response to the transaction proxy. It commits before returning to the controller. |
| Controller → MVC → Jackson → client | Serializes ID, UTC timestamp, profile, score, label, version and complete breakdown. | HTTP 200. The client uses the ID for future operations. No entity is serialized. |

Java passes reference values by value. Passing a request does not copy the object. Each explicit constructor creates a distinct instance. The mapper copies values into a different type so later web or storage changes do not change the scoring engine.

### What the database saw

These INSERT statements were observed in the Hibernate SQL log during verification. JDBC placeholders are shown as logged. Parameter logging stays off. The third statement appeared eight times.

```sql
insert into startup_ideas (target_country,created_at,industry,startup_name,problem_statement,revenue_model,proposed_solution,target_customers,id) values (?,?,?,?,?,?,?,?,?);
insert into validation_results (classification,created_at,startup_idea_id,limitations,methodology_version,ratings_source,total_score,strongest_factor,weakest_factor,id) values (?,?,?,?,?,?,?,?,?,?);
insert into evaluation_breakdowns (validation_result_id,weighted_contribution,evaluation_factor,factor_label,factor_position,rating,weight) values (?,?,?,?,?,?,?);
```

**Save** registers a new object for persistence. A provider may issue SQL at different times. **Flush** synchronizes queued work with PostgreSQL inside the transaction and can expose a constraint failure early. **Commit** makes the work durable and visible to subsequent transactions. Calling `saveAndFlush` does not independently commit the surrounding service transaction. A commit failure still prevents success reaching the controller. A lost network response after a successful commit can leave a client unsure whether a POST was saved. There is no idempotency key in this phase.

## Retrieve and list

```mermaid
sequenceDiagram
    participant C as Client
    participant W as Controller
    participant S as Service
    participant R as Repository
    participant P as PostgreSQL
    C->>W: GET by saved UUID
    W->>W: Parse canonical UUID
    W->>S: find(id)
    S->>R: requireSaved calls findById
    R->>P: Select profile and ordered factors
    P-->>R: Eight joined rows
    R-->>S: Optional of one result
    S->>S: Map inside read-only transaction
    S-->>W: Response record
    W-->>C: HTTP 200 or 404 if absent
```

- **Detail.** `ValidationController.find` passes the parsed UUID to `ValidationService.find`. Its helper unwraps the repository result or throws `EvaluationNotFoundException`. The entity graph fetched the snapshot and collection in a single observed query. Hibernate reconstructed one result from eight rows. The mapper only reads saved values. It never calls the engine or looks up new weights. The same response was recovered after both restarts.
- **History.** `ValidationController.history` passes page 0 and size 1 in the verification request. `ValidationService.history` validates the range and builds a PageRequest. The repository constructs five-field `ValidationHistoryItem` records using one ordered query, plus a count if needed. No individual breakdown lists are fetched. The first page contained MediQueue, score 75.0, one item and one total page in that run. The service wraps page metadata and hands it to MVC. The UUID breaks timestamp ties. Offset pages may move if new writes occur between requests.
- **Delete.** `ValidationController.delete` validates `29db0b08-25f3-4320-899c-d226a2b4cfe2`, the separate disposable sample. `ValidationService.delete` loads the complete entity and calls `delete` and `flush` on the repository. Hibernate removes the owned collection and result, then the exclusive profile via REMOVE. The factor FK also enforces cascading removal at SQL level. The profile FK and uniqueness rule prevent a shared profile. The transaction commits, then MVC returns 204. A second read returned 404. The original evaluation remained identical. A direct database DELETE of just a result would leave a profile, so use the service.

## Failure and rollback

```mermaid
sequenceDiagram
    participant W as Controller
    participant T as Transaction proxy
    participant S as Service
    participant P as Hibernate and PostgreSQL
    participant A as Error advice
    W->>T: evaluate(request)
    T->>S: Begin transaction
    S->>P: Flush profile, result and rows
    P--xS: Eighth row violates test constraint
    S--xT: Persistence exception
    T->>P: Roll back all writes
    T--xW: Exception reaches MVC
    W->>A: MVC resolves exception
    A-->>W: Safe error response
```

An isolated test added a temporary check rejecting factor position 7. PostgreSQL reported SQLSTATE 23514. All three table counts after the failure matched their pre-call counts. The test removed its constraint in a finally block. An intentional unique conflict produced 409. An invalid UUID is rejected before the service. A malformed body fails before controller invocation. A database outage can also cause a rollback error that obscures the original error. For an ambiguous persistence failure the handler checks one connection without repeating a write. Unavailable storage produces 503. Other unexpected errors stay 500. There is no automatic POST retry.

## Phase IV handoff

Later, an analysis service can load an evaluation by UUID after its transaction has committed, request structured recommendations from a Gemini client and validate the returned fields. A future migration could relate analysis status, model identity, generation time and structured output to the result UUID. Decide retention and ownership before adding that schema. Keep remote calls outside scoring transactions and handle failures independently. An analysis must never replace founder ratings or silently change historical scores. No AI service, table or credentials are part of this revision.
