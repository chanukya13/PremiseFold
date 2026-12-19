# Phase IV architecture and audit

[Setup and contracts](phase-4-api.md) · [Code by line](phase-4-code-explanation.md) · [AI concepts](phase-4-ai-concepts.md) · [Debugging](phase-4-debugging-guide.md)

## Before changing the code

The private GitHub branch `phase-2-spring-boot` matched [ee461a4](https://github.com/chanukya13/PremiseFold/commit/ee461a402c91d689791743f3cd01598681b10784). All 52 tracked files in the build snapshot matched Git tree `de52631ac9a2723d253b0bf41827b8d85201a69d`. There was no diff or unrelated new file. This audit covers that branch, not uncommitted Codespace changes.

| Area | Observed behavior and decision |
| --- | --- |
| Build | OpenJDK 21.0.13.1, Maven 3.9.11, Spring Boot 4.2.0 and JUnit 5.14.5. The original `mvn clean verify` passed 97 tests with zero failures, errors or skips. Keep the original stack. |
| Core | ScoringEngine reads eight enum weights 20, 20, 15, 15, 10, 10, 5 and 5. Integer tenths prevent drift. Classification thresholds are 60 and 80. Keep this code independent of persistence and AI. |
| HTTP | The JAR started on loopback. Health was UP and criteria contained eight factors. Evaluation, GET and history returned the same UUID. The existing MockMvc suite also exercises DELETE, input errors, rollback and pagination. |
| Database | Compose configuration passed validation. The daemon socket was unavailable here. PostgreSQL 17.12 ran on loopback with a separate database, test login and random test schema. Flyway created V1, Hibernate validated it. SQL for `72b89ba4-5b5e-471c-a8a7-3dde777592ab` showed 8 factors, weight 100 and score 75.0. Its JSON before V2 and after V2 was byte-identical. |
| Connections | ValidationController delegates to ValidationService. Its transactional find uses ValidationResultRepository with the idea and breakdown loaded. EvaluationMapper projects the saved values into StartupValidationResponse. We reuse that method rather than rescoring or exposing the entity to Google. |
| Documentation | Kept the existing Java, Spring and PostgreSQL guides. Updated the API index, README, Postman environment and collection. |

## Request compatibility

Current attempts use [system instructions v3](../src/main/resources/prompts/startup-analysis-v3.txt) and [provider schema v2](../src/main/resources/prompts/startup-analysis-schema-v2.json). Google documents how [array counts and numerical bounds](https://ai.google.dev/gemini-api/docs/structured-output#simplifying-complex-schemas) can increase grammar size. The request keeps the original field names, types, choices and required sections. AiReport enforces list sizes and ReportValidator checks every rating against the saved evaluation. No schema migration or new scoring logic is required. The v1 trace below describes the earlier captured request.

ReportValidator binds the JSON to the fixed report type before constructing diagnostic paths. This keeps unknown property names out of errors. It checks list sizes and all eight saved pairs, then examines each text value in context. For example, a proposed interview count and the label B2B can be useful. A claim about an existing market size still fails the digit check. These checks cannot verify facts. The validator inspects a temporary copy and returns the original typed report only on success.

An invalid report raises AnalysisFailure with a fixed rule and a known path. GlobalExceptionHandler returns that hint in the POST response. PostgreSQL stores only the failure code and attempt metadata for that rejection. Previously rejected content cannot be reconstructed.

## Overall application

```mermaid
flowchart TD
    U["Private API client"] --> V["Validation controller"]
    U --> A["Analysis controller"]
    V --> S["Validation service"]
    S --> E["Core scoring engine"]
    S --> P[("PostgreSQL")]
    A --> O["Analysis service"]
    O --> B["Analysis store"]
    B --> S
    B --> P
    O --> T["Versioned prompt"]
    T --> C["Google SDK client"]
    C --> G["Gemini Developer API"]
    G --> J["Jackson and report checks"]
    J --> B
```

The arrows show the path of data. The service coordinates prompt construction, client invocation and validation. Neither the prompt nor a data record initiates an HTTP request. One Spring application handles all six prior operations and the two analysis operations.

## Class relationships

```mermaid
classDiagram
    direction TB
    class AiAnalysisController {
        generate(id)
        get(id)
    }
    class AiAnalysisService {
        generate(evaluationId)
        get(evaluationId)
    }
    class AiAnalysisStore {
        begin(id)
        finish(attempt, reply, report, error, durationMs)
        get(id)
    }
    class AiAnalysisRepository {
        lockEvaluation(id)
        findById(id)
    }
    class AiAnalysisEntity {
        UUID evaluationId
        UUID attemptId
        Long revision
        String analysisJson
    }
    class GeminiClient {
        generate(request)
        connect()
        extract(response)
    }
    class AiReport {
        Summary executiveSummary
        Roadmap validationRoadmap
        Verdict aiVerdict
    }
    AiAnalysisController --> AiAnalysisService
    AiAnalysisService --> AiAnalysisStore
    AiAnalysisService --> StartupAnalysisPrompt
    AiAnalysisService --> GeminiClient
    AiAnalysisService --> ReportValidator
    GeminiClient --> GeminiSettings
    GeminiClient --> GeminiRetry
    ReportValidator --> AiReport
    AiAnalysisStore --> ValidationService
    AiAnalysisStore --> GenerationLimit
    AiAnalysisStore --> AiAnalysisRepository
    AiAnalysisRepository --> AiAnalysisEntity
    AiAnalysisStore --> AiAnalysisResponse
    AiAnalysisResponse --> AiReport
```

Spring supplies shared service references through constructors. Records such as Request and Reply are values passed between those services. Only GeminiClient constructs an SDK client. GenerationLimit is shared by one application instance. The controller constructs an HTTP Location only on creation.

## Relational ownership

```mermaid
erDiagram
    STARTUP_IDEAS ||--o| VALIDATION_RESULTS : describes
    VALIDATION_RESULTS ||--|{ EVALUATION_BREAKDOWNS : owns
    VALIDATION_RESULTS ||--o| AI_ANALYSES : owns
    STARTUP_IDEAS {
        uuid id PK
        varchar startup_name
    }
    VALIDATION_RESULTS {
        uuid id PK
        uuid startup_idea_id FK,UK
        numeric total_score
        varchar methodology_version
    }
    EVALUATION_BREAKDOWNS {
        uuid validation_result_id PK,FK
        varchar evaluation_factor PK
        int rating
        int weight
        numeric weighted_contribution
    }
    AI_ANALYSES {
        uuid validation_result_id PK,FK
        uuid attempt_id
        bigint revision
        varchar status
        varchar model_name
        varchar prompt_version
        varchar schema_version
        jsonb analysis_json
    }
```

[Flyway V2](../src/main/resources/db/migration/V2__create_ai_analyses.sql) adds one table. The primary key is also a foreign key and provides the index for every lookup. There is no name matching. One private snapshot gets at most one current report. Failure and timing fields remain relational for easy inspection. JSONB keeps a validated hierarchy together and permits checks such as counting critiques with SQL. It does not preserve whitespace or property order. We do not query across paragraphs or need a JSON index. Schema and prompt identifiers describe saved data. A future incompatible schema needs a versioned reader or migration before rollout.

Deleting the parent cascades to the analysis. Deleting during a request means its later write finds no parent and cannot recreate it. No extra startup or result rows are inserted by generation. A failed attempt can be replaced, so this table is not a billing ledger or audit history of every call.

## Successful generation

```mermaid
sequenceDiagram
    participant H as HTTP controller
    participant S as Analysis service
    participant D as Store and PostgreSQL
    participant C as SDK client
    participant G as Gemini
    H->>S: generate(id)
    S->>D: begin and lock evaluation
    D-->>S: Commit PROCESSING or return cache
    alt Saved report
        S-->>H: 200 existing
    else New attempt
        S->>S: Build isolated system and data parts
        S->>C: generate(request)
        C->>G: generateContent with JSON schema
        G-->>C: Candidate and optional metadata
        C-->>S: Reply
        S->>S: Parse and verify eight ratings
        S->>D: finish with attempt ID and report
        D-->>S: Commit COMPLETED
        S-->>H: 201 with saved result
    end
```

**Transaction one.** Spring intercepts `AiAnalysisStore.begin`. The native SELECT FOR UPDATE serializes attempts against the existing evaluation even before an analysis row exists. The service loads the saved result, checks completion, rejects a fresh in-progress attempt, checks settings, then admits at most five starts in a rolling minute. The lock is released at commit before the prompt and provider call. A rejected request consumes no provider operation. Reuse does not consume a slot. Failed generations count toward the local budget.

**Outside a transaction.** A user thread waits synchronously. SDK retries and automatic continuation are disabled. The application retries only 500, 502, 503, 504 and 529 with two delays based on 250 and 500 ms plus 0–149 ms jitter. A longer Retry-After than two seconds or an unreadable value stops retries. A zero-delay 503 is normalized so OkHttp cannot replay it behind the counter. Quota failures, credentials, malformed output, transport exceptions and timeouts get no application replay. A timeout leaves upstream processing uncertain. HTTP deadlines and the local generation limit do not guarantee a specific bill.

**Transaction two.** The store locks the parent again and checks both the attempt UUID and status. Hibernate uses a separate revision field for optimistic conflict detection. A valid typed report is serialized into JSONB. Flush sends SQL, and transaction commit completes before a success response. Input, candidate and thinking counters are optional. Duration uses a monotonic clock from prompt construction through validation, excluding database work.

## Retrieval

```mermaid
sequenceDiagram
    participant U as Client
    participant C as Controller
    participant S as Service
    participant R as Analysis store
    participant D as PostgreSQL
    U->>C: GET analysis UUID
    C->>S: get(id)
    S->>R: get(id) read only
    R->>D: findById
    alt Found
        D-->>R: Metadata and nullable JSONB
        R-->>S: Typed response
        S-->>C: Same response
        C-->>U: 200 status and optional report
    else Absent
        D-->>R: Empty
        R-->>C: MISSING via exception advice
        C-->>U: 404
    end
```

## Failure and recovery

```mermaid
sequenceDiagram
    participant U as Client
    participant A as API and advice
    participant S as Analysis service
    participant D as Store and PostgreSQL
    participant C as Gemini client
    U->>A: POST analysis UUID
    A->>S: generate
    S->>D: begin
    alt Disabled or unavailable locally
        D-->>A: No row reserved
        A-->>U: 503 or local limit 429
    else Reserved
        D-->>S: Commit PROCESSING
        S->>C: Call without a database connection
        C-->>S: Provider error or malformed report
        S->>D: finish with safe failure code
        D-->>S: Commit FAILED and null JSON
        S-->>A: Throw mapped failure
        A-->>U: 502, 503 or 504
    end
```

A second POST during an active attempt returns 409. A crash or a failed database commit can leave PROCESSING behind. A later explicit POST after 180 seconds can reclaim that row. An old response cannot overwrite the newer attempt. A subsequent POST can retry a FAILED row immediately if limits allow. No PENDING queue, worker or regeneration operation is needed. Saved reports are reused even if credentials disappear or the configured model changes. An outage of PostgreSQL itself can still block retrieval.

## Boundaries of the score

```mermaid
flowchart TD
    A["Founder profile and ratings"] --> V["Core input validation"]
    V --> E["Weighted calculation"]
    E --> R["Stored score and classification"]
    R --> U["Score view"]
    R --> P["Read-only prompt input"]
    P --> C["Critiques and experiments"]
    C --> M{"Matches all original ratings?"}
    M -->|Yes| J["Separate AI report"]
    M -->|No| F["Failure with no report"]
```

For MediQueue the eight points are 18, 16, 10.5, 9, 8, 7, 3 and 3.5. Their sum is 75.0. The approved classification is **Promising but requires improvement**. An interview recommendation is not a revision of that category. A new founder submission is required to score different ratings.

## Debugger trace of MediQueue

This is an observed automated rehearsal on isolated PostgreSQL, using the real SDK with its HTTP destination replaced only in the test process. The text was the [handwritten test fixture](../src/test/resources/ai/mock-mediqueue-report.json). No Google inference, usage or external latency is implied.

| Caller and method | Receiver and method | Data and work | Return and continuation |
| --- | --- | --- | --- |
| Private smoke client | ValidationController.evaluate → ValidationService.evaluate | [Seven profile values and eight ratings](../src/test/resources/mediqueue.json) | Engine returns 75.0. Database commit returns `515b4d59-7663-4d7c-9e02-9ff832a1876a` to the client. |
| Client POST | AiAnalysisController.generate → ValidationController.parseId | The same UUID text from the path | Java UUID goes to AiAnalysisService.generate. |
| Service.generate | AiAnalysisStore.begin → AiAnalysisRepository.lockEvaluation | Lock by UUID. ValidationService.find loads the stored graph and EvaluationMapper.response makes the DTO. | The store saves PROCESSING with attempt `54ef1dda-827b-4599-9aea-9fc3b629634e` and returns a Claim after commit. |
| Service.generate | StartupAnalysisPrompt.build | Saved DTO including country India and methodology 1.0 | Jackson serializes the allowlisted object below. Request holds system text, data and schema separately. |
| Service.generate | GeminiClient.generate → SDK models.generateContent | Model `gemini-3.5-flash-lite`, timeout 60 seconds and output cap 6144 | SDK serializes the request and performs an HTTP exchange. The test endpoint answered STOP. |
| GeminiClient.extract | GenerateContentResponse.candidates and usageMetadata | One text candidate. No usage metadata in this rehearsal. | Reply text returns to the service with null counters. |
| Service.generate | ReportValidator.parse → Jackson and Jakarta Validator | Read the JSON, check shape, text, numbers, enums and sizes. Remove each matching key and rating from a temporary map. | Parsed AiReport has problemSeverity 9, evidence FOUNDER_INPUT_ONLY and a queue observation experiment. All eight pairs matched. |
| Service.generate | AiAnalysisStore.finish → repository.flush | Same attempt ID, duration 498 ms from this local test only, error null | Hibernate updates JSONB, status and timing. After commit the service returns Generation with created true. |
| Service.generate returns | AiAnalysisController.generate → Spring MVC | Controller passes a typed body and Location to ResponseEntity. | Jackson renders [the captured response](phase-4-api.md#example-response). HTTP 201 returns to the client. |
| Client GET and repeat POST | AnalysisService.get or generate → store.view | After both database and application restarts with AI disabled | Both returned byte-identical JSON. The original evaluation remained identical. |

### Request on the wire

The SDK emitted POST `/v1beta/models/gemini-3.5-flash-lite:generateContent`. In production the fixed host is `generativelanguage.googleapis.com`. In tests the host is loopback. Authentication headers are deliberately excluded. The real body has three parts.

| JSON path | Value |
| --- | --- |
| systemInstruction.parts[0].text | [Full v1 system text](../src/main/resources/prompts/startup-analysis-v1.txt) |
| contents[0] | Role `user` with the following object encoded as a JSON string in parts[0].text |
| generationConfig | maxOutputTokens 6144, responseMimeType application/json and the complete [responseJsonSchema](../src/main/resources/prompts/startup-analysis-schema-v1.json) |

```json
{
  "deterministic": {
    "methodologyVersion": "1.0",
    "score": 75,
    "ratingsSource": "FOUNDER_PROVIDED",
    "classification": "Promising but requires improvement",
    "breakdown": [
      {
        "key": "problemSeverity",
        "label": "Problem severity",
        "rating": 9,
        "weight": 20,
        "contribution": 18
      },
      {
        "key": "marketDemand",
        "label": "Market demand",
        "rating": 8,
        "weight": 20,
        "contribution": 16
      },
      {
        "key": "willingnessToPay",
        "label": "Willingness to pay",
        "rating": 7,
        "weight": 15,
        "contribution": 10.5
      },
      {
        "key": "competitiveDifferentiation",
        "label": "Competitive differentiation",
        "rating": 6,
        "weight": 15,
        "contribution": 9
      },
      {
        "key": "technicalFeasibility",
        "label": "Technical feasibility",
        "rating": 8,
        "weight": 10,
        "contribution": 8
      },
      {
        "key": "businessModelViability",
        "label": "Business model viability",
        "rating": 7,
        "weight": 10,
        "contribution": 7
      },
      {
        "key": "customerAccessibility",
        "label": "Customer accessibility",
        "rating": 6,
        "weight": 5,
        "contribution": 3
      },
      {
        "key": "executionReadiness",
        "label": "Execution readiness",
        "rating": 7,
        "weight": 5,
        "contribution": 3.5
      }
    ],
    "limitations": "Founder ratings are unverified. This heuristic does not predict startup success."
  },
  "founder": {
    "country": "India",
    "industry": "Healthcare software",
    "solution": "A digital appointment booking and queue management platform.",
    "problem": "Patients experience long waiting times at clinics.",
    "startupName": "MediQueue",
    "targetCustomers": "Small and medium-sized clinics",
    "revenueModel": "Monthly subscription paid by clinics."
  },
  "independentEvidence": "NOT_PROVIDED"
}
```

An ordinary Java call passes a copy of a reference to a local object. Jackson converts that object to bytes before an HTTP call. The external service can return different content or fail, and shares no Java references or database connection with us. The SDK converts its envelope back to local candidate objects. Only our validator turns the candidate text into a trusted application shape. This validates structure and specific invariants, never the truth of the prose.
