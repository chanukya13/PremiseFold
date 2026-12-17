# PremiseFold

PremiseFold helps founders choose assumptions to validate before investing time and money. Eight ratings produce an explainable score. The fictional MediQueue demo gives **75.0/100** and **Promising but requires improvement**. The inputs are supplied by a founder. The score does not predict a probability of success.

**Phase III adds PostgreSQL history to the working Spring Boot API.** Each evaluation saves the startup, score and eight original factor rows under a fresh UUID. Retrieving an old evaluation does not rerun the engine.

**Private development only.** Anyone reaching this backend can read or delete any saved evaluation. Use sample data. Keep the HTTP port private and never forward the database port. No authentication, AI service or frontend is included.

[Database setup and SQL](docs/phase-3-database.md) · [Current API contract](docs/phase-2-api.md) · [Architecture and audit](docs/phase-3-architecture.md) · [Code walkthrough](docs/phase-3-code-explanation.md) · [Debugging](docs/phase-3-debugging-guide.md)

## Open the existing project

In GitHub Codespaces use **File → Open Folder** at `/workspaces/PremiseFold`. The Explorer and an existing terminal can point at different folders. In a local checkout substitute your repository root throughout.

```bash
cd /workspaces/PremiseFold
git status -sb
git log -1 --oneline
```

This release continues on **phase-2-spring-boot**. If the status is clean and you are already on that branch, run `git pull --ff-only origin phase-2-spring-boot`. If you are still on the older branch, preserve edits first, fetch with `git fetch origin`, switch with `git switch phase-2-spring-boot` and then pull. An old running Java process needs to be restarted after the update.

## Start the database and API

Use Java 21, Maven, Docker Engine and Docker Compose v2 with `--wait` support. These Bash examples use OpenSSL for initial secret generation and Python 3 for reading a JSON ID. The first run needs network access to download the image and Maven dependencies. Check `mvn -version`, `docker info` and `docker compose version` first.

### Terminal 1

The following preserves an existing private `.env`. Only source a file you trust. On first use it fills the blank password in [.env.example](.env.example) with a generated value. Docker Compose reads its environment file. Java receives the values exported in this terminal.

```bash
cd /workspaces/PremiseFold
umask 077
if [ ! -e .env ]; then
  sed "s/^DB_PASSWORD=$/DB_PASSWORD=$(openssl rand -hex 24)/" .env.example > .env
fi
set -a
. ./.env
set +a
docker compose config --quiet
docker compose up -d --wait premisefold-db
docker compose ps premisefold-db
mvn spring-boot:run
```

Keep the terminal running after `Started PremiseFoldApplication`. Spring listens on 127.0.0.1 port 8080. PostgreSQL listens on the Docker host's loopback port 55432. Change DB_PORT in the private file if occupied and re-export the values before starting both services. Use `PORT=8081 mvn spring-boot:run` for an alternate HTTP port. The [database guide](docs/phase-3-database.md) explains persistent volumes, role passwords and troubleshooting.

### Terminal 2

Run these commands in the same Codespace. Each successful evaluation creates a new snapshot, even for identical inputs.

```bash
cd /workspaces/PremiseFold
BASE=http://127.0.0.1:8080
curl -fsS "$BASE/api/v1/health"
curl -fsS "$BASE/api/v1/validation/criteria"
ROOT="$BASE/api/v1/validation"
example=$(curl -fsS -H 'Content-Type: application/json' \
  --data-binary @src/test/resources/mediqueue.json "$ROOT/evaluate") &&
ID=$(printf '%s' "$example" | python3 -c 'import json,sys,uuid; print(uuid.UUID(json.load(sys.stdin)["id"]))') &&
printf '%s\n' "$example" "$ID"
curl -fsS "$ROOT/$ID"
curl -fsS "$ROOT/history?page=0&size=10"
```

The complete [request fixture](src/test/resources/mediqueue.json) includes the seven required text fields, including industry. The response keeps the original classification string and rows, with a generated id, UTC createdAt and original profile. See the [observed JSON](docs/phase-2-api.md#successful-response). The filename for the API reference and collection is retained for existing links.

To verify the saved factors using the database client inside the container, keep ID set in this terminal.

```bash
set -a
. ./.env
set +a
docker compose exec -T premisefold-db psql -X -v ON_ERROR_STOP=1 \
  -U "$DB_USERNAME" -d "$DB_NAME" -v evaluation_id="${ID:?Save an evaluation first}" <<'SQL'
SELECT count(*) AS factors, sum(weight) AS weight_total, sum(weighted_contribution) AS score
FROM evaluation_breakdowns WHERE validation_result_id = :'evaluation_id';
SQL
```

Expect 8, 100 and 75.0. For a restart check, stop only Spring with Ctrl+C in terminal 1, run `mvn spring-boot:run` again and repeat the GET with the same ID. The [full verification workflow](docs/phase-3-database.md#stop-and-resume-without-losing-data) also covers a database restart. When finished, stop Java and run `docker compose stop premisefold-db`. **Deleting the volume destroys its data.** A Codespace volume is local to that host and needs its own backup.

## API endpoints

| Method | Path | Purpose and success status |
| --- | --- | --- |
| GET | `/api/v1/health` | Application liveness, 200. Use history to check database access. |
| GET | `/api/v1/validation/criteria` | Live factors, limits and bands, 200 |
| POST | `/api/v1/validation/evaluate` | Score and commit a new snapshot, 200 for API compatibility |
| GET | `/api/v1/validation/{id}` | Stored result and original profile, 200 |
| GET | `/api/v1/validation/history?page=0&size=10` | Summary page ordered by time and UUID descending, 200. Maximum size 50. |
| DELETE | `/api/v1/validation/{id}` | Remove one result, its owned profile and factors, 204 with no body |

Send JSON with Content-Type application/json. Errors use status, error, message and fieldErrors. Invalid values return 400, missing resources 404, unsupported methods 405, conflicts 409, unsupported content types 415, unexpected internal errors 500 and temporary database outages 503. Check history before retrying an uncertain POST. There is no deduplication key.

For Postman, import the [Phase III collection](docs/postman/PremiseFold-Phase-II.postman_collection.json) and [local environment](docs/postman/PremiseFold-Local.postman_environment.json). Select PremiseFold Local. Run the entire collection in order on a private server. It retains one fictional evaluation, captures evaluationId and deletes only a separately created disposable copy. See [private forwarding and Postman](docs/phase-2-api.md#postman-and-codespaces).

## Testing

Run the test commands in a fresh terminal at the project root. Maven uses JUnit 5 and MockMvc with a real Spring application and PostgreSQL. The default path creates a throwaway PostgreSQL 17 container on a local Docker engine. The development database is not needed for these commands. Leave PF_TEST_PORT unset for this path.

```bash
mvn clean test
mvn clean verify
```

The verify command runs the same tests and builds an executable JAR. To launch the JAR instead of Maven, first export the development DB settings and ensure PostgreSQL is ready. Stop any existing application on that HTTP port.

```bash
java -jar target/premisefold-0.1.0-SNAPSHOT.jar
```

The core console is still independent. After compilation run `java -cp target/classes com.premisefold.app.Main` for the original report without writing to PostgreSQL.

### Dedicated test PostgreSQL without Docker

If the Docker daemon is unavailable, use a **separate disposable PostgreSQL 17 test database** on loopback. The test class accepts only a database and role both named `premisefold_test`. On a dedicated test server an administrator can use psql to run the following once. The password command prompts privately. Do not grant this role access to development data.

```sql
CREATE ROLE premisefold_test LOGIN;
\password premisefold_test
CREATE DATABASE premisefold_test OWNER premisefold_test;
```

In the test terminal substitute the actual test server port for 55433. Use the dedicated test password.

```bash
export PF_TEST_PORT=55433
read -rs -p "Private test password " PF_TEST_PASSWORD
echo
export PF_TEST_PASSWORD
mvn clean test
mvn clean verify
unset PF_TEST_PORT PF_TEST_PASSWORD
```

The suite overrides both datasource and Flyway settings and creates a new randomly named schema on every test run. The native test server and schemas remain under the operator's control. Use only disposable test storage. There is no H2 or in-memory fallback. The rollback and conflict tests intentionally cause database warnings. Check the Surefire summary.

### Verification results

| Check | Observed outcome |
| --- | --- |
| Before migration | 78 tests passed. Original three endpoints returned 200 and the demo scored 75.0. |
| [Core tests](src/test/java/com/premisefold/ScoringEngineTest.java) and [API tests](src/test/java/com/premisefold/ValidationApiTest.java) | Both clean Maven commands passed 97 tests each, 40 core and 57 API/persistence. Zero failures, errors or skips. |
| Live app on PostgreSQL 17.12 | Both web launchers ran. SQL confirmed eight rows and 75.0. The same UUID survived independent restarts. An outage returned 503 while liveness stayed UP. Deletion left unrelated data untouched. |
| Real failure injection | PostgreSQL rejected the last factor. All three counts were unchanged after rollback. A separate unique conflict produced 409. |
| Postman via Newman | 22 requests, 65 assertions, zero failures. |
| Environment limitations | The Compose model passed validation. A Docker daemon was inaccessible here. Live database checks used isolated native PostgreSQL. Docker startup, actual named volume retention, Testcontainers startup, the desktop Postman UI and the personal Codespace port proxy were not exercised. |

## Implementation and next phase

| Layer | Technology and responsibility |
| --- | --- |
| Phase I | Java 21 scoring and console. The engine, domain models and all original core tests remain unchanged. |
| Phase II | Spring Boot 4.2.0, MVC, Tomcat, Jackson and Jakarta Validation with Apache BVal. Controllers bind JSON and delegate to a service. |
| Phase III | [ValidationService](src/main/java/com/premisefold/service/ValidationService.java) coordinates scoring and a single transaction. [Persistence types](src/main/java/com/premisefold/persistence) keep JPA away from the domain. Spring Data and Hibernate use HikariCP, JDBC and PostgreSQL. |
| Schema | [Flyway V1](src/main/resources/db/migration/V1__create_validation_schema.sql) creates startup_ideas, validation_results and evaluation_breakdowns on first start. Hibernate validates. Add new migrations for later changes. |

The next phase can associate separate structured AI analysis with an evaluation UUID after the scoring transaction commits. It has not started. Public deployment requires identity and ownership controls for saved information first.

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

For the archived Phase I and Phase II code, see the respective [Phase I revision](https://github.com/chanukya13/PremiseFold/tree/05e9987c3b2ad59839f52152a5cffa3f9cb88326) and [Phase II revision](https://github.com/chanukya13/PremiseFold/tree/77abdb4a942e233ec25015506a768b95e9a48f80). Their historical startup instructions and line numbers apply to those revisions.
