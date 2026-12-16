# PremiseFold

PremiseFold helps founders identify assumptions to test before investing in a startup. A founder can believe that demand is strong while having little evidence of willingness to pay. The breakdown shows how much each rating affects the result.

**Phase II is a working Spring Boot REST API.** The Phase I console and the API call one Java scoring engine. Both return **75.0/100** for the fictional MediQueue example, classified as **Promising but requires improvement**. The score reflects founder inputs. It does not estimate a probability of success.

[API reference](docs/phase-2-api.md) · [Architecture and Phase I audit](docs/phase-2-architecture.md) · [Debugging guide](docs/phase-2-debugging-guide.md) · [Code walkthrough](docs/phase-2-code-explanation.md)

## Open the existing project

In the existing Codespace, use **File → Open Folder** and select `/workspaces/PremiseFold`. Check the terminal path too. On another computer, use the root of your authenticated checkout.

```bash
cd /workspaces/PremiseFold
git status -sb
git log -1 --oneline
```

If you are still on the Phase I branch and the working tree is clean, fetch the Phase II branch once. Preserve any local edits before switching. Skip this block if you already have this revision open.

```bash
git fetch origin
git switch phase-2-spring-boot
```

### Build and run

Use JDK 21 and Maven. This revision was verified with OpenJDK 21.0.13.1 and Maven 3.9.11. The first build downloads dependencies. Maven's Java version must also be 21. No application secrets, database or external AI service are needed.

```bash
java -version
javac -version
mvn -version
mvn clean test
mvn clean verify
mvn spring-boot:run
```

Both clean commands run the tests. The verify command also builds the executable JAR. For subsequent launches you can use just `mvn spring-boot:run`. Wait for `Started PremiseFoldApplication`. Keep this terminal running and open a **second terminal** in the same project for the API calls.

The server listens on 127.0.0.1, port 8080 by default. To choose another port run `PORT=8081 mvn spring-boot:run` and change the client URL. To use the packaged backend, stop the Maven server with Ctrl+C and run the following from the same directory.

```bash
java -jar target/premisefold-0.1.0-SNAPSHOT.jar
```

The original Phase I demo is still available after compilation. This command prints the report and exits.

```bash
java -cp target/classes com.premisefold.app.Main
```

## Try the API

| Method | Path | Expected result |
| --- | --- | --- |
| GET | `/api/v1/health` | 200 with UP and the application name |
| GET | `/api/v1/validation/criteria` | 200 with eight ordered factors, limits, weights, scoring formula and bands |
| POST | `/api/v1/validation/evaluate` | 200 with an evaluation. The server keeps no record of the request. |

Run this in the second terminal from the repository root.

```bash
BASE=http://127.0.0.1:8080
curl -i -H 'Accept: application/json' "$BASE/api/v1/health"
curl -i -H 'Accept: application/json' "$BASE/api/v1/validation/criteria"
curl -i -H 'Accept: application/json' -H 'Content-Type: application/json' \
  --data-binary @src/test/resources/mediqueue.json "$BASE/api/v1/validation/evaluate"
```

The last request posts [mediqueue.json](src/test/resources/mediqueue.json). Include **industry**, a required Phase I field. Use all eight exact rating keys and integer JSON values from 0 through 10. A missing factor or malformed input returns 400. Paths, methods and media types can produce 404, 405 and 415 respectively. The [API guide](docs/phase-2-api.md#error-contract) gives examples and the structured error format.

<details>
<summary>View the complete MediQueue request</summary>

```json
{
  "startupName": "MediQueue",
  "problem": "Patients experience long waiting times at clinics.",
  "solution": "A digital appointment booking and queue management platform.",
  "targetCustomers": "Small and medium-sized clinics",
  "country": "India",
  "industry": "Healthcare software",
  "revenueModel": "Monthly subscription paid by clinics.",
  "ratings": {
    "problemSeverity": 9,
    "marketDemand": 8,
    "willingnessToPay": 7,
    "competitiveDifferentiation": 6,
    "technicalFeasibility": 8,
    "businessModelViability": 7,
    "customerAccessibility": 6,
    "executionReadiness": 7
  }
}
```

</details>

<details>
<summary>View the successful JSON response</summary>

```json
{
  "startupName": "MediQueue",
  "score": 75.0,
  "classification": "Promising but requires improvement",
  "breakdown": [
    {"key": "problemSeverity", "label": "Problem severity", "rating": 9, "weight": 20, "contribution": 18.0},
    {"key": "marketDemand", "label": "Market demand", "rating": 8, "weight": 20, "contribution": 16.0},
    {"key": "willingnessToPay", "label": "Willingness to pay", "rating": 7, "weight": 15, "contribution": 10.5},
    {"key": "competitiveDifferentiation", "label": "Competitive differentiation", "rating": 6, "weight": 15, "contribution": 9.0},
    {"key": "technicalFeasibility", "label": "Technical feasibility", "rating": 8, "weight": 10, "contribution": 8.0},
    {"key": "businessModelViability", "label": "Business model viability", "rating": 7, "weight": 10, "contribution": 7.0},
    {"key": "customerAccessibility", "label": "Customer accessibility", "rating": 6, "weight": 5, "contribution": 3.0},
    {"key": "executionReadiness", "label": "Execution readiness", "rating": 7, "weight": 5, "contribution": 3.5}
  ],
  "strongestFactor": "problemSeverity",
  "weakestFactor": "competitiveDifferentiation",
  "ratingsSource": "FOUNDER_PROVIDED",
  "methodologyVersion": "1.0",
  "limitations": "Founder ratings are unverified. This heuristic does not predict startup success."
}
```

</details>

### Postman and private Codespaces access

Import [the Postman collection](docs/postman/PremiseFold-Phase-II.postman_collection.json) and [the local environment](docs/postman/PremiseFold-Local.postman_environment.json). Select **PremiseFold Local**, check `baseUrl` and send **Health check** first. Use the Codespace terminal for direct access. For a browser, forward the server port from **Ports**, keep visibility **Private** and open the forwarded origin followed by `/api/v1/health`. Remote Postman access needs authorization at the private proxy. Follow the [private port instructions](docs/phase-2-api.md#postman-and-codespaces). Keep secrets out of exports and Git.

## Architecture and tests

The [Maven build](pom.xml) uses Java 21, Spring Boot 4.2.0, Spring Web MVC, embedded Tomcat, Jackson 3, Jakarta Bean Validation with Apache BVal, JUnit 5, Spring Boot Test and MockMvc. One Spring application serves the three endpoints.

| Component | Role |
| --- | --- |
| [PremiseFoldApplication](src/main/java/com/premisefold/PremiseFoldApplication.java) | Starts the server and provides the existing plain Java scoring engine as a bean. |
| [Controllers](src/main/java/com/premisefold/controller) and [DTOs](src/main/java/com/premisefold/dto) | Route requests and describe public JSON. [Jackson configuration](src/main/java/com/premisefold/config/JsonConfiguration.java) prevents silent input conversion. |
| [ValidationService](src/main/java/com/premisefold/service/ValidationService.java) | Converts the request to domain objects and maps the result back. Reads criteria from the same enums used by the engine. |
| [ScoringEngine](src/main/java/com/premisefold/service/ScoringEngine.java) | Checks domain rules and calculates scores without HTTP, JSON or framework dependencies. |
| [GlobalExceptionHandler](src/main/java/com/premisefold/exception/GlobalExceptionHandler.java) | Converts known input failures and routing errors to structured responses. Unexpected failures produce a generic 500. |

The [architecture guide](docs/phase-2-architecture.md#layout-and-responsibilities) lists every package and traces startup, success and rejection through five diagrams.

| Verified check | Result |
| --- | --- |
| [Phase I audit](docs/phase-2-architecture.md#phase-i-audit) | 40 original tests passed before migration. The console output stayed identical after migration. |
| `mvn clean test` and `mvn clean verify` | Each ran [40 core tests](src/test/java/com/premisefold/ScoringEngineTest.java) and [38 API cases](src/test/java/com/premisefold/ValidationApiTest.java). All 78 passed with zero failures, errors or skips. |
| Running server | 25 curl checks passed on each of the Maven and executable JAR launches. The isolated 500 test uses a test-only failing service. |
| Postman collection | Newman executed 13 requests and 46 assertions with zero failures. The Postman desktop UI and the private Codespaces proxy still need a check in the user's own environment. |

To narrow a failure, use `mvn -Dtest=ScoringEngineTest test` or `mvn -Dtest=ValidationApiTest test`. For a walkthrough with actual values and breakpoints, see [trace a successful evaluation](docs/phase-2-debugging-guide.md#trace-a-successful-evaluation).

## Input and scoring

The [demo](src/main/java/com/premisefold/app/Main.java) constructs the following profile. Phase I requires meaningful text in all seven existing fields, including industry.

| Field | Fictional value |
| --- | --- |
| Name | MediQueue |
| Problem | Patients experience long waiting times at clinics. |
| Solution | A digital appointment booking and queue management platform. |
| Target customers | Small and medium-sized clinics |
| Country | India |
| Industry | Healthcare software |
| Revenue model | Monthly subscription paid by clinics. |

Supply a complete map of **whole numbers from 0 through 10** keyed by [EvaluationFactor](src/main/java/com/premisefold/enums/EvaluationFactor.java). That enum is the only executable definition of the weights. It verifies that every weight is positive and that they total 100. The table below is a worked example.

| Factor | Weight | Founder rating | Contribution |
| --- | ---: | ---: | ---: |
| Problem severity | 20% | 9 | 18.0 |
| Market demand | 20% | 8 | 16.0 |
| Willingness to pay | 15% | 7 | 10.5 |
| Competitive differentiation | 15% | 6 | 9.0 |
| Technical feasibility | 10% | 8 | 8.0 |
| Business model viability | 10% | 7 | 7.0 |
| Customer accessibility | 5% | 6 | 3.0 |
| Execution readiness | 5% | 7 | 3.5 |
| **Total** | **100%** | | **75.0** |

For each row, `points = (rating / 10.0) × weight`. The engine accumulates the equivalent integer products in tenths. For instance, 7 × 15 gives 105 tenths, or 10.5 points. The eight products sum to 750 tenths. Converting once yields 75.0 with no floating-point accumulation error. With this rubric, valid totals move in half-point steps.

[ValidationCategory](src/main/java/com/premisefold/enums/ValidationCategory.java) compares the unrounded total. Only the console formats numbers to one decimal place using a decimal point.

| Raw points | Classification |
| --- | --- |
| 80 through 100 | Strong candidate for further market validation |
| At least 60 and below 80 | Promising but requires improvement |
| 0 to below 60 | Reconsider key assumptions |

The strongest and weakest factors use raw ratings. A tie keeps the earliest factor in enum order. Differentiation and accessibility both have 6, so differentiation is displayed. If all ratings tie, both extremes identify the first factor. A weight describes how much a rating affects the total.

**Limits.** The weights are heuristics. The founder supplies the ratings and the program does not verify market evidence. Country, sector and other profile text give context and never adjust the score. Repeated inputs give the same breakdown and classification. No AI recommendations are generated.

## Actual console output

```text
PremiseFold | MediQueue
Problem       Patients experience long waiting times at clinics.
Solution      A digital appointment booking and queue management platform.
Customers     Small and medium-sized clinics
Country       India
Industry      Healthcare software
Revenue       Monthly subscription paid by clinics.

Fictional founder-provided ratings. No independent market evidence.
Factor                          Rating  Weight   Points
Problem severity                  9/10     20%     18.0
Market demand                     8/10     20%     16.0
Willingness to pay                7/10     15%     10.5
Competitive differentiation       6/10     15%      9.0
Technical feasibility             8/10     10%      8.0
Business model viability          7/10     10%      7.0
Customer accessibility            6/10      5%      3.0
Execution readiness               7/10      5%      3.5

Score         75.0/100
Category      Promising but requires improvement
Strongest     Problem severity
Weakest       Competitive differentiation
This heuristic does not estimate the probability of startup success.
```

## Core Java files

The console and web service share the classes under `src/main/java/com/premisefold/`. The scoring path only uses Java standard library types and project classes.

| Path | Role |
| --- | --- |
| [app/Main.java](src/main/java/com/premisefold/app/Main.java) | Constructs the fictional data, calls the engine and prints the report or an input error. |
| [model/StartupIdea.java](src/main/java/com/premisefold/model/StartupIdea.java) | Existing immutable startup profile. |
| [model/ValidationInput.java](src/main/java/com/premisefold/model/ValidationInput.java) | Pairs a profile with a protected snapshot of submitted ratings. |
| [enums/EvaluationFactor.java](src/main/java/com/premisefold/enums/EvaluationFactor.java) | Defines the valid keys, labels, order and weights. |
| [validation/InputValidator.java](src/main/java/com/premisefold/validation/InputValidator.java) | Checks the complete request before calculation and names the first invalid field. |
| [service/ScoringEngine.java](src/main/java/com/premisefold/service/ScoringEngine.java) | Stateless `evaluate(ValidationInput)` orchestrates validation, arithmetic and ranking. |
| [model/ScoreBreakdown.java](src/main/java/com/premisefold/model/ScoreBreakdown.java) | Stores one rating and its contribution. Reads its weight from the factor. |
| [enums/ValidationCategory.java](src/main/java/com/premisefold/enums/ValidationCategory.java) | Maps raw points to one of the three descriptions. |
| [model/ValidationResult.java](src/main/java/com/premisefold/model/ValidationResult.java) | Returns the original profile, ordered read-only rows, score, band and extremes. |
| [src/test/java/com/premisefold/ScoringEngineTest.java](src/test/java/com/premisefold/ScoringEngineTest.java) | JUnit 5 regression and console tests. |
| [pom.xml](pom.xml) · [.gitignore](.gitignore) | Maven build and exclusions for generated or private files. |

The validator rejects null inputs, empty or whitespace-only required text, missing, null or unsupported keys, and null or invalid values. Ratings are never filled in, clipped or silently converted. On rejection, `InvalidInputException` (a subclass of `IllegalArgumentException`) reaches the caller before scoring. The demo reports the reason on standard error and exits with status 1. The engine performs no console operations.

## Status and next phase

This version is stateless. It has no persistence, authentication, public deployment, AI recommendations or frontend. Country and sector provide context only. The server runs locally and requires no external services.

Phase III can add persistence behind the application service while leaving the engine independent. Stored results will need the input ratings and methodology version for reproducibility. Later phases can add evidence tracking, contextual AI analysis, what-if comparisons, a validation roadmap, the frontend and deployment. Those features have not been started here.

For learning, start with the [Phase II code walkthrough](docs/phase-2-code-explanation.md) and [debugging guide](docs/phase-2-debugging-guide.md). The original [Phase I explanations](https://github.com/chanukya13/PremiseFold/blob/05e9987c3b2ad59839f52152a5cffa3f9cb88326/docs/phase-1-code-explanation.md) and [Phase I debugging guide](https://github.com/chanukya13/PremiseFold/blob/05e9987c3b2ad59839f52152a5cffa3f9cb88326/docs/phase-1-debugging-guide.md) are linked at the exact revision their line numbers and packaging instructions describe.
