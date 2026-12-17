# PremiseFold architecture · Phase II

The web API and the console are two entry points into one Maven application. Both call the same stateless Java engine. [Try the API](phase-2-api.md) or [follow the annotated code](phase-2-code-explanation.md).

## Phase I audit

The migration started from [commit 05e9987](https://github.com/chanukya13/PremiseFold/commit/05e9987c3b2ad59839f52152a5cffa3f9cb88326) on the existing default branch. The verification checkout matched all 15 GitHub file hashes. Its tracked-file diff against the source tree was empty. This audit covers the GitHub snapshot in an isolated build environment. It cannot establish the state of a separate personal Codespace.

| Component | Status and evidence before migration | Finding and action |
| --- | --- | --- |
| Build | OpenJDK 21.0.13.1, Maven 3.9.11. Original POM targeted release 21 and Jupiter 5.13.4. | One dependency download failed after a temporary build proxy stopped. A fresh connection succeeded with the original files. No machine settings were committed. |
| Project | One Maven module with app, model, enums, validation and service packages. The tracked README and both Phase I guides were present. | Keep the module and preserve the original console. The historical guides describe the earlier line numbers. |
| Inputs | `StartupIdea` holds seven strings. `ValidationInput` defensively copies ratings. `InputValidator` checks all seven fields and the complete integer map. | The illustrative API request omitted industry. Include it so a previously required field stays mandatory. |
| Rubric | `EvaluationFactor` defines eight positive weights summing to 100. `ValidationCategory` uses inclusive cutoffs of 80 and 60. | No scoring bug found. Make thresholds and rating bounds available to the criteria response without duplicating them. |
| Engine and result | `ScoringEngine.evaluate` totals integer tenths. `ValidationResult` returns an immutable list, category and rating extremes. | Reuse engine, rows and result unchanged. Map the derived weight explicitly for the web response. |
| Tests | `mvn clean test` and `mvn clean verify` each reported 40 tests, zero failures, errors and skips. | No missing baseline test file. Keep all original tests unchanged. |
| Console | `java -cp target/classes com.premisefold.app.Main` printed 75.0, the promising label and the expected eight contributions. | Preserve output. The packaged web application needs an explicit main class because there are two launchers. |
| HTTP | No server, request DTOs, routing or HTTP error mapping existed in Phase I. | Add these at the edge of the existing module. |

## Layout and responsibilities

All Java names below are relative to `src/main/java/com/premisefold/`. The project is a single application. There is no remote call between its layers.

| Path | Receives and performs | Result and consumers |
| --- | --- | --- |
| `PremiseFoldApplication.java` | Receives startup arguments, launches Boot and provides the plain Java engine bean. | Application context and embedded server. |
| `app/Main.java` | Uses the fixed fictional demo and its own engine instance. | Console output only. |
| `config/JsonConfiguration.java` | Tightens Jackson token and duplicate-key rules at startup. | Shared mapper settings used by HTTP message conversion. |
| `controller/HealthController.java` | Receives the application name during construction. | Two public fields on the health route. |
| `controller/ValidationController.java` | Accepts GET or a validated POST and delegates. | DTO returned to Spring MVC. |
| `dto/StartupValidationRequest.java` | Names seven profile strings and a ratings object with Jakarta constraints. | Validated request passed to the service. |
| `dto/StartupValidationResponse.java` | Holds the score, classification, provenance and a list of nested Row records. | JSON result for the client. |
| `dto/EvaluationCriteriaResponse.java` | Carries limits, formula, nested Factor and Band records. | Consistent ordered criteria for a future form. |
| `dto/ApiErrorResponse.java` | Carries status, title, message and field errors. | Common response shape for handled failures. |
| `service/ValidationService.java` | Resolves camel-case keys, checks membership, maps the profile and calls the engine. | Response DTO or a typed input error. |
| `service/ScoringEngine.java` | Computes rows, running tenths, extrema and classification. | Domain result for either caller. |
| `model/` | StartupIdea, ValidationInput, ScoreBreakdown and ValidationResult store values and snapshots. | Transport-independent objects. |
| `enums/` | EvaluationFactor and ValidationCategory provide the rubric. | Keys, weights, thresholds and labels used by both workflows. |
| `validation/InputValidator.java` | Revalidates domain invariants on every engine entry. | Normal return or typed invalid input. |
| `exception/InvalidInputException.java` | Holds a field and a controlled explanation. Extends IllegalArgumentException. | Java callers retain their existing catch behavior. |
| `exception/GlobalExceptionHandler.java` | Converts input, MVC and unexpected failures to HTTP responses. | JSON error and correct status, retaining headers such as Allow. |

The root `pom.xml` builds the executable JAR. `src/main/resources/application.properties` names the app, binds loopback and sets the port. `src/test/java/com/premisefold/` holds `ScoringEngineTest` and `ValidationApiTest`. The JSON fixture is `src/test/resources/mediqueue.json`. The guides and Postman exports live in `docs/`.

## Backend and package flow

```mermaid
flowchart TB
    Client["curl or Postman"] --> Tomcat["Embedded Tomcat"]
    Tomcat --> MVC["Spring MVC dispatcher"]
    MVC --> Mapping["Route and method lookup"]
    Mapping --> Health["HealthController"]
    Mapping --> Binding["Jackson and Jakarta Validation"]
    Mapping -->|"GET criteria"| Controller["ValidationController"]
    Binding -->|"Valid POST"| Controller
    Controller --> Service["ValidationService"]
    Service -->|"Evaluate"| Engine["ScoringEngine"]
    Engine --> Validator["InputValidator"]
    Engine --> Rubric["Factor and category enums"]
    Service -->|"Read criteria"| Rubric
    Engine --> Result["ValidationResult"]
    Result --> Service
    Binding -->|"Invalid"| Advice["GlobalExceptionHandler"]
    Validator -->|"Input failure"| Advice
    MVC -->|"Routing error"| Advice
    Service -->|"Bad key"| Advice
    Service --> DTO["Response DTO"]
    Health --> Writer["JSON message converter"]
    DTO --> Writer
    Advice --> Writer
    Writer --> Client
```

Solid arrows show data or control flow. The exception paths abbreviate stack unwinding. The validator throws up to MVC and has no knowledge of the advice class. The service constructs DTOs and returns them through the controller. The console bypasses every HTTP component.

## Class relationships

```mermaid
classDiagram
    direction TB
    class PremiseFoldApplication {
        +main(String[] args) void$
        scoringEngine() ScoringEngine
    }
    class ValidationController {
        -ValidationService service
        +criteria() EvaluationCriteriaResponse
        +evaluate(StartupValidationRequest request) StartupValidationResponse
    }
    class ValidationService {
        -ScoringEngine engine
        +criteria() EvaluationCriteriaResponse
        +evaluate(StartupValidationRequest request) StartupValidationResponse
        -toRatings(Map supplied) Map$
        -key(EvaluationFactor factor) String$
    }
    class ScoringEngine {
        +evaluate(ValidationInput input) ValidationResult
    }
    class StartupValidationRequest {
        <<record>>
        -String startupName
        -Map ratings
    }
    class StartupValidationResponse {
        <<record>>
        -double score
        -String classification
        -List breakdown
        -String ratingsSource
    }
    class EvaluationCriteriaResponse {
        <<record>>
        -List factors
        -List classifications
    }
    class EvaluationFactor {
        <<enumeration>>
        +weight() int
        +label() String
    }
    class ValidationCategory {
        <<enumeration>>
        +minimumScore() int
        +fromScore(double score) ValidationCategory$
    }
    class InputValidator {
        +validate(ValidationInput input) void$
    }
    class InvalidInputException {
        -String field
        +field() String
    }
    class GlobalExceptionHandler {
        +invalidInput(InvalidInputException failure) ResponseEntity
        +unexpected(Exception failure) ResponseEntity
    }
    PremiseFoldApplication ..> ScoringEngine : creates
    ValidationController --> ValidationService : constructor
    ValidationController ..> StartupValidationRequest : accepts
    ValidationService --> ScoringEngine : constructor
    ValidationService ..> StartupValidationResponse : returns
    ValidationService ..> EvaluationCriteriaResponse : returns
    ValidationService ..> ValidationInput : creates
    ValidationInput --> StartupIdea
    ValidationService ..> EvaluationFactor : translates keys
    ValidationService ..> ValidationCategory : reads bands
    ScoringEngine ..> InputValidator
    ScoringEngine ..> EvaluationFactor
    ScoringEngine ..> ValidationCategory
    ScoringEngine ..> ValidationResult : returns
    ValidationResult "1" *-- "8" ScoreBreakdown
    InputValidator ..> InvalidInputException : throws
    ValidationService ..> InvalidInputException : throws
    GlobalExceptionHandler ..> InvalidInputException : handles
    GlobalExceptionHandler ..> ApiErrorResponse : creates
```

Solid arrows indicate retained object references. Dotted arrows indicate construction, a call or a type dependency. The health controller has no scoring dependencies. The separate JSON configuration customizes Boot's existing mapper.

## Startup sequence

```mermaid
sequenceDiagram
    participant J as Java launcher
    participant A as PremiseFoldApplication
    participant B as Spring Boot
    participant C as Application context
    participant T as Tomcat
    J->>A: main(args)
    A->>B: SpringApplication.run
    B->>C: Load properties and scan com.premisefold
    C->>T: Initialize embedded web server
    C->>A: Call scoringEngine bean factory
    A-->>C: New ScoringEngine
    C->>C: Wire service and controller constructors
    C->>C: Register validation, JSON, advice and mappings
    C->>T: Start listener on configured port
    T-->>B: Server ready
    B-->>A: Return running application context
```

This is a dependency-level view. Spring may initialize unrelated beans in different orders. Boot builds a context, a registry of managed objects. The `@Bean` method supplies an ordinary Java instance. Spring gives its reference to the service constructor, then passes the service reference to the controller. Those dependencies are normally shared singletons. Spring also resolves the application name for the health controller. Requests have separate DTOs, maps, row lists and engine locals. The first request can trigger dispatcher initialization after the ready log.

## Successful evaluation

```mermaid
sequenceDiagram
    participant P as Client
    participant W as Tomcat and DispatcherServlet
    participant C as ValidationController
    participant S as ValidationService
    participant E as ScoringEngine
    P->>W: POST JSON to evaluate
    W->>W: Match method and path with HandlerMapping
    W->>W: Jackson creates request and Jakarta validates
    W->>C: evaluate(request)
    C->>S: evaluate(same request)
    S->>S: Create StartupIdea and map eight keys
    S->>E: evaluate(ValidationInput)
    E->>E: Validate domain and calculate eight rows
    E->>E: Classify 750 tenths as PROMISING
    E-->>S: ValidationResult
    S->>S: Build response records and provenance
    S-->>C: StartupValidationResponse
    C-->>W: Return DTO
    W->>W: Jackson writes JSON
    W-->>P: HTTP 200
```

## Rejected request

```mermaid
sequenceDiagram
    participant P as Client
    participant W as Spring MVC
    participant C as Controller and service
    participant H as GlobalExceptionHandler
    P->>W: Submit invalid evaluation
    alt Malformed JSON or rating 3.5
        W->>H: HttpMessageNotReadableException
    else Rating 11 or blank country
        W->>H: MethodArgumentNotValidException
    else Missing factor
        W->>C: Invoke evaluate
        C-->>W: InvalidInputException from toRatings
        W->>H: invalidInput
    end
    H-->>W: ResponseEntity with ApiErrorResponse
    W-->>P: HTTP 400 and fieldErrors
```

Spring's exception resolver selects the most specific available handler. The inherited MVC handler handles parsing, constraint and routing exceptions. Our override selects the safe response data. Other domain rejections can escape `ScoringEngine.evaluate` and follow the same typed path as a missing factor. An unrelated programming fault including an ordinary IllegalArgumentException reaches the generic 500 handler.

## MediQueue debugger trace

The [API guide](phase-2-api.md) includes the exact JSON sent to the tested server and captured responses. These are the same values seen at each Java boundary. The steps below are a source-level dry run. Object names explain references, without implying specific JVM memory addresses.

| Calling method | Receiving method and actual arguments | What happens, what comes back and where to continue |
| --- | --- | --- |
| Client sends POST | Tomcat servlet processing receives `/api/v1/validation/evaluate` with application/json | Tomcat passes the request to the dispatcher. Spring looks up its mapped method using the path and HTTP verb. |
| Dispatcher and handler adapter | The request-body argument resolver asks the Jackson message converter to read the JSON | Jackson calls the request record's canonical constructor. The seven strings below and the eight integer values become one object. MVC applies Jakarta constraints before invoking the controller. |
| Handler adapter | `ValidationController.evaluate(request)` | The request contains the profile and eight entries. The controller calls `service.evaluate(request)` using the same reference. |
| `ValidationService.evaluate` | `new StartupIdea(startupName, problem, solution, targetCustomers, country, industry, revenueModel)` | Assigns the seven strings below. The expression returns an immutable profile reference to the service. |
| `ValidationService.evaluate` | `toRatings(request.ratings())` and `key(factor)` | Checks the supplied key set, then looks up each required key. Example conversion is `WILLINGNESS_TO_PAY` to `willingnessToPay`. Returns an EnumMap pairing that constant with 7 and the other seven constants with their ratings. |
| `ValidationService.evaluate` | `new ValidationInput(idea, ratings)` | Its constructor keeps a protected copy of the map and the profile reference. The service passes the input reference to its engine. |
| `ScoringEngine.evaluate(input)` | `InputValidator.validate(input)` | Getter values go into `requireText`. The entire map goes into `validateRatings`. The two checks and the validator return void, so calculation resumes with zero running tenths. |
| `ScoringEngine.evaluate` | `EvaluationFactor.values()`, each `weight()` and `new ScoreBreakdown(factor, rating, points)` | Each iteration appends one immutable row and compares raw ratings. The eight iterations below produce 750 tenths. |
| `ScoringEngine.evaluate` | `ValidationCategory.fromScore(75.0)` | Below 80, at least 60. Returns PROMISING to the engine. |
| `ScoringEngine.evaluate` | `new ValidationResult(idea, rows, 75.0, PROMISING, PROBLEM_SEVERITY, COMPETITIVE_DIFFERENTIATION)` | The constructor takes a read-only list snapshot. The engine returns this object to the service. |
| `ValidationService.evaluate` | `new StartupValidationResponse.Row(...)` eight times and `new StartupValidationResponse(...)` once | Dereferences each factor, rating, weight and contribution. One row is willingnessToPay, Willingness to pay, 7, 15, 10.5. Returns the DTO with the score, label, ranking keys, FOUNDER_PROVIDED, version 1.0 and limitations. |
| `ValidationController.evaluate` | Spring MVC return-value handling and Jackson writer | Controller returns the same response reference. Jackson encodes its record components as a JSON body. Tomcat sends HTTP 200 and the client receives bytes. |

### Profile carried through both layers

| JSON and request component | Domain getter | Actual value |
| --- | --- | --- |
| startupName | getName() | MediQueue |
| problem | getProblem() | Patients experience long waiting times at clinics. |
| solution | getSolution() | A digital appointment booking and queue management platform. |
| targetCustomers | getTargetCustomers() | Small and medium-sized clinics |
| country | getCountry() | India |
| industry | getIndustry() | Healthcare software |
| revenueModel | getRevenueModel() | Monthly subscription paid by clinics. |

### Inside the engine

| Key | Rating | Weight | Product in tenths | Contribution | Running points |
| --- | ---: | ---: | ---: | ---: | ---: |
| problemSeverity | 9 | 20 | 180 | 18.0 | 18.0 |
| marketDemand | 8 | 20 | 160 | 16.0 | 34.0 |
| willingnessToPay | 7 | 15 | 105 | 10.5 | 44.5 |
| competitiveDifferentiation | 6 | 15 | 90 | 9.0 | 53.5 |
| technicalFeasibility | 8 | 10 | 80 | 8.0 | 61.5 |
| businessModelViability | 7 | 10 | 70 | 7.0 | 68.5 |
| customerAccessibility | 6 | 5 | 30 | 3.0 | 71.5 |
| executionReadiness | 7 | 5 | 35 | 3.5 | 75.0 |

Each method receives a copy of the reference value. There is no implicit deep copy. Immutable string values can safely be shared. Only the explicit collection snapshots isolate the domain from subsequent edits. The controller waits for the service, and the service waits for the engine. Models keep data. The service and engine initiate the work.

### The other two calls

| Caller | Callee | What returns |
| --- | --- | --- |
| MVC on GET health | `HealthController.health()` | A map containing UP and the configured application name goes directly to the message converter. No service or engine is invoked. |
| MVC on GET criteria | `ValidationController.criteria()` then `ValidationService.criteria()` | The service reads both enums, maps factors and bands into lists, and returns the limits and method. The controller hands that value back to MVC. No sample idea or score is generated. |

## Integration decisions and evidence

- Spring Boot 4.2.0 is a stable release supporting Java 21. It manages the MVC server, Jackson 3 and most dependency versions. The explicit web launcher resolves the two main methods. See the [system requirements](https://docs.spring.io/spring-boot/4.2/system-requirements.html).
- The chosen Java validation API is Jakarta Bean Validation with Apache BVal 3.1.0. The Boot validation module would otherwise bring Hibernate Validator too. It is explicitly excluded. The packaged libraries contain one provider, no Hibernate, no database driver and no AI SDK.
- The project retains JUnit 5 through the 5.14.5 Jupiter BOM. Spring Framework 7's [SpringExtension requires JUnit 6](https://docs.spring.io/spring-framework/reference/testing/testcontext-framework/support-classes.html). The tests launch the real Boot application on an ephemeral loopback port with JUnit 5 lifecycle callbacks and Boot Test's assertable context, then use MockMvc against that context. This avoids an incompatible annotation-based extension. MockMvc dispatches in process. Independent curl and Newman runs cover the network path.
- `mvn clean test` and `mvn clean verify` each ran 40 unmodified core tests plus 38 API invocations. All 78 passed with no errors or skips. The console output matched the pre-migration capture byte for byte. Maven startup on port 8080 and the executable JAR with PORT=18089 returned equivalent JSON for all 25 curl checks. The Postman collection ran through Newman with 13 requests and 46 passing assertions.
- Test boundaries matter. A dedicated faulting service verifies the generic 500 in isolated MockMvc. The running product has no failure route. GitHub Codespaces forwarding and the desktop Postman app were not exercised in this verification environment. The server stayed private.
- A later persistence phase can coordinate storage in the service after evaluation, with its own repository and storage mapping. This phase has no storage, generated identifiers, sign-in, AI analysis or frontend. No validation result is retained across requests.
