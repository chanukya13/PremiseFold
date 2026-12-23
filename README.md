# PremiseFold

PremiseFold helps founders choose assumptions to validate before investing time and money. Eight ratings produce an explainable score. The fictional MediQueue demo gives **75.0/100** and **Promising but requires improvement**. The inputs are supplied by a founder. The score does not predict a probability of success.

## Vercel demo

This branch opens directly in the browser. Select **Validate your idea → Try MediQueue** to fill the sample. Scoring and history use local browser storage. Each browser profile has its own evaluations. Optional Gemini reports use a server-side Vercel Function after confirmation. No private workspace password or database connection is required.

Read the [Vercel setup, testing and privacy guide](docs/vercel.md) for deployment instructions. Choose the **vercel** branch and the repository root.

## Original Spring Boot workspace

The rest of this README describes the original Java and PostgreSQL application. Its deployment and credentials are independent of the Vercel demo.

**Phase V adds [the private React workspace](docs/phase-5-frontend.md).** Validate an idea, inspect the saved score, open a Gemini report, review critical assumptions and experiments, and revisit paginated history. All eight weights and the sample score come from Java.

**Gemini analysis is optional.** A separate POST uses a saved evaluation to request a critical business report. The original Java score remains authoritative. PostgreSQL stores one report per evaluation so revisiting a report consumes no additional model tokens. The automated tests use an HTTP stand-in. The development database also contains a completed Gemini report for the fictional MediQueue evaluation. It survived a restart with all 13 sections and eight critiques.

**Open PremiseFold without Codespaces.** [Set up a password-protected site on Render and Neon](docs/standalone.md). The hosted build serves React and Spring Boot at one URL. It uses one owner account for all reports.

**Local development.** Anyone who can reach the local API can read or delete saved evaluations and, when enabled, trigger billable generation. Keep Spring and frontend ports private. Do not forward PostgreSQL. Use fictional, non-confidential profiles. A generation request transmits the seven profile fields, ratings, weights, points, score, classification, rating source, limits of the assessment and methodology version to Google. Remove personal data before submitting a profile. There are no separate user accounts or per-person records.

[Phase IV setup and API](docs/phase-4-api.md) · [Audit and diagrams](docs/phase-4-architecture.md) · [AI concepts](docs/phase-4-ai-concepts.md) · [Code walkthrough](docs/phase-4-code-explanation.md) · [Debugging](docs/phase-4-debugging-guide.md) · [Quality review](docs/phase-4-quality.md)

[Database setup and SQL](docs/phase-3-database.md) · [Core API](docs/phase-2-api.md) · [Persistence architecture](docs/phase-3-architecture.md) · [Database code](docs/phase-3-code-explanation.md) · [Database troubleshooting](docs/phase-3-debugging-guide.md)

## Open the existing project

In GitHub Codespaces use **File → Open Folder** at `/workspaces/PremiseFold`. The Explorer and an existing terminal can point at different folders. In a local checkout substitute your repository root throughout.

```bash
cd /workspaces/PremiseFold
git status -sb
git log -1 --oneline
```

This release continues on **phase-2-spring-boot**. If the status is clean and you are already on that branch, run `git pull --ff-only origin phase-2-spring-boot`. If you are still on the older branch, preserve edits first, fetch with `git fetch origin`, switch with `git switch phase-2-spring-boot` and then pull. An old running Java process needs to be restarted after the update.

## Run the website in the existing Codespace

Use the repository root with the original private database settings. A fresh installation needs the [setup below](#start-the-database-and-api) first. Use Java 21, Node 24 and npm 11.

If the shell reports `scripts/website.sh: No such file or directory`, update your existing `phase-2-spring-boot` checkout first. The launcher was added in `6293aad`. From the project root run `git fetch origin phase-2-spring-boot && git merge --ff-only FETCH_HEAD`. If Git reports conflicting edits, preserve them before continuing.

In a Linux Codespace the launcher installs the locked frontend dependencies if Vite is missing. Run `npm --prefix frontend ci` when the lockfile changes. To switch from the older two-terminal setup, press Ctrl+C in the Vite and Spring terminals once. Leave PostgreSQL and the private `.env` intact.

```bash
cd /workspaces/PremiseFold
bash scripts/website.sh --gemini
```

If prompted, enter the key privately in the terminal or press Enter to continue without new AI reports. Omit `--gemini` to start with just scoring, history and saved reports. The [launcher](scripts/website.sh) starts missing services, checks the website, Spring Boot, a real history query and sample scoring, and reports Gemini configuration without sending an idea. Open the site when the checks pass. **Settings → Workspace status** rechecks the backend, database and local Gemini configuration without using provider quota.

Servers started by the launcher keep running after the terminal closes. Run the same command after the Codespace stops and resumes. The launcher reuses healthy servers without changing their configuration. If it reports that an existing foreground process was reused, keep its terminal open.

| Command from the project root | Effect |
| --- | --- |
| `bash scripts/website.sh status` | Check the running services without starting them. |
| `bash scripts/website.sh stop` | Stop only the two background processes this launcher owns. PostgreSQL stays up. |
| `bash scripts/website.sh --gemini` | Start or recover the workspace. To change Gemini mode or pick up new Java code, stop the existing servers first. |

For foreground development, run `PORT=8081 bash scripts/start-local.sh --gemini` and `npm --prefix frontend run dev` in separate terminals and leave them open. The background launcher uses API port 8081 unless you set `API_PORT` or `PORT` in the shell. Keep credentials in the backend only.

Open **Ports → 5173 → Open in Browser** with **Private** visibility. Use **Dashboard → Validation history → MediQueue → View AI analysis** for a saved demo without a new provider request. **Validate your idea** starts a fresh evaluation. The sample report on the landing page makes a read-only request to `GET /api/v1/validation/example` and does not add a history entry.

Run `npm --prefix frontend test` and `npm --prefix frontend run build` to check the UI. The [Phase V guide](docs/phase-5-frontend.md) explains the proxy, data flow, privacy, troubleshooting, integration tests and disposable browser test database.

## Start the database and API

### Restart in a fresh Codespaces terminal

When you already have the original private `.env`, the [local launcher](scripts/start-local.sh) handles the database and Java environment in one process. Use your own trusted file containing Bash assignments. The launcher sources it, which means the shell executes its contents. Keep the file private and out of Git.

```bash
cd /workspaces/PremiseFold
PORT=8081 bash scripts/start-local.sh --gemini
```

The launcher and the Vite proxy both default to port 8081. An explicit `PORT` takes priority over the root `.env`. If you change the backend port, set the same `API_PORT` when starting Vite. Keep the terminal running. If asked, enter the key at the hidden prompt. Spring starts after that step. You can omit `--gemini` to use history and scoring without generating a report. Starting the server never submits an idea for AI analysis.

In another terminal use `curl -fsS http://127.0.0.1:8081/api/v1/health` and look for UP. Use 8081 for every request to this instance. The manual examples below use 8080.

If the history page cannot connect, wait for `Started PremiseFoldApplication`. In a second terminal check both paths through the frontend without printing any saved ideas.

```bash
curl -sS -o /dev/null -w 'API HTTP %{http_code}\n' http://127.0.0.1:5173/api/v1/health
curl -sS -o /dev/null -w 'History HTTP %{http_code}\n' 'http://127.0.0.1:5173/api/v1/validation/history?size=1'
```

Expect 200 for both. A 502 from Vite points to the connection to Spring. Compare the port in the message with the Spring startup log. If health returns 200 and history reports 503 with a storage error, run `docker compose ps -a premisefold-db` in the same terminal to see stopped containers too. Run `bash scripts/website.sh --gemini` to recover the workspace.

If Docker reports `runc create failed: container with given ID already exists`, the launcher checks the stopped container's data mount. It attempts one replacement of the database container only when the project's expected named volume exists and no running container is using it. If those checks fail, it stops. Keep your existing password and volume. Never use `docker compose down -v` to fix a startup problem. Run `bash scripts/tests/database-start.sh` to test these decisions with simulated Docker responses.

If you see **Missing DB_PASSWORD**, restore the original local `.env` or provide the existing password through a private environment variable. A new password in a file cannot change the password of a previously initialized PostgreSQL role. Preserve the volume and your existing evaluations. See the [startup checks](docs/phase-3-debugging-guide.md#fresh-terminal-checks).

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

## Try Gemini in Codespaces

Scoring and history work with the default `GEMINI_ENABLED=false`. Existing Phase III users can keep their private database file. Flyway adds V2 on startup. The [complete setup](docs/phase-4-api.md) covers project-specific quotas and a hidden prompt for a shared or differently named Codespace.

1. Create a key in [Google AI Studio](https://aistudio.google.com/apikey). Select the intended project and check that it has model access and quota. Never paste the key into chat, source, logs, screenshots or Postman.
2. In [GitHub Codespaces secrets](https://github.com/settings/codespaces) create `GEMINI_API_KEY` with access only to PremiseFold. Stop and resume that Codespace. Opening another folder inside an unrelated Codespace does not change its repository permissions.
3. Stop an old Spring process first. In terminal 1 run the commands below after completing the database setup above. Enable AI **after** sourcing the file. An existing `.env` is never overwritten.

```bash
cd /workspaces/PremiseFold
set -a
source .env
set +a
docker compose up -d --wait premisefold-db
export GEMINI_ENABLED=true
export GEMINI_MODEL=gemini-3.5-flash-lite
export GEMINI_TIMEOUT_SECONDS=60
export GEMINI_MAX_OUTPUT_TOKENS=6144
mvn spring-boot:run
```

In terminal 2 use the saved `ID` from the MediQueue example above. The first POST may incur charges. A repeat returns the stored result. A GET only reads the database.

```bash
AI="http://127.0.0.1:8080/api/v1/validation/${ID:?First save an evaluation}/ai-analysis"
curl -i -X POST "$AI"
curl -fsS "$AI" | python3 -m json.tool
```

If a saved attempt says FAILED with CONFIGURATION, read [how to retry a failed v1 analysis](docs/phase-4-debugging-guide.md#retry-a-saved-v1-configuration-failure). New attempts use prompt v3 and response schema v2. If a POST returns 502 with the invalid analysis message, read the [safe hint in fieldErrors](docs/phase-4-debugging-guide.md#diagnose-a-rejected-report). They keep all thirteen report sections while Java checks list lengths and all eight original founder ratings. The API distinguishes model, project and request failures without exposing raw provider errors.

An illustrative subset of the response follows. The report includes separate opportunity, market, customer, competition and revenue analysis, SWOT, ranked risks, critiques of the eight ratings, unverified assumptions, a three-stage roadmap, a verdict and limitations. Critiques are tied to original ratings. Experiment targets are suggestions. The model can be wrong or miss local context and has no live research tools.

```json
{
  "status": "COMPLETED",
  "provider": "GEMINI",
  "report": {
    "aiVerdict": {
      "recommendation": "Validate clinic willingness to pay before building.",
      "reasoning": "A queue problem alone does not establish a paying buyer."
    }
  }
}
```

[Optional smoke test](scripts/gemini-smoke.sh) creates a new fictional evaluation and requests one generation. Use `RUN_GEMINI_SMOKE=true GEMINI_ENABLED=true bash scripts/gemini-smoke.sh` only with the key configured in that shell and the running backend. It checks the returned sections, ratings, stored GET and original score. External calls are excluded from both default Maven commands. Never assume free access. Check [current limits](https://aistudio.google.com/rate-limit) and [pricing](https://ai.google.dev/gemini-api/docs/pricing) before a demo. The application limits new starts to five per minute per server instance and can make up to three provider attempts per generation. Avoid repeated fresh evaluations for the same demo.

## API endpoints

| Method | Path | Purpose and success status |
| --- | --- | --- |
| GET | `/api/v1/health` | Spring Boot liveness only. |
| GET | `/api/v1/health/ready` | Checks PostgreSQL and returns local Gemini configuration status. No idea, key or provider call is involved. |
| GET | `/api/v1/validation/criteria` | Live factors, limits and bands, 200 |
| POST | `/api/v1/validation/evaluate` | Score and commit a new snapshot, 200 for API compatibility |
| GET | `/api/v1/validation/{id}` | Stored result and original profile, 200 |
| GET | `/api/v1/validation/history?page=0&size=10` | Summary page ordered by time and UUID descending, 200. Maximum size 50. |
| DELETE | `/api/v1/validation/{id}` | Remove one result, its owned profile, factors and AI report, 204 with no body |
| POST | `/api/v1/validation/{id}/ai-analysis` | Generate with Gemini (201) or reuse (200) |
| GET | `/api/v1/validation/{id}/ai-analysis` | Stored status and report (200), absent (404) |

Send JSON with Content-Type application/json. Errors use status, error, message and fieldErrors. Invalid values return 400, missing resources 404, unsupported methods 405, conflicts 409, unsupported content types 415, unexpected internal errors 500 and temporary database outages 503. Check history before retrying an uncertain POST. There is no deduplication key.

For Postman, import the [Phase IV collection](docs/postman/PremiseFold-Phase-II.postman_collection.json) and [local environment](docs/postman/PremiseFold-Local.postman_environment.json). Select PremiseFold Local. Leave `aiMode=off` for the first run. See [the opt-in modes](docs/phase-4-api.md#postman). Run the entire collection in order on a private server. It retains one fictional evaluation, captures evaluationId and deletes only a separately created disposable copy. See [private forwarding and Postman](docs/phase-2-api.md#postman-and-codespaces).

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

### Phase IV verification and Phase V follow-up

These are separate runs of the same suite. A fixture exercises the real SDK on loopback. No synthetic provider is included in the application JAR.

| Check | Observed result |
| --- | --- |
| Pre-change audit | 97 passed. The stored MediQueue result had 8 rows, 100 total weight and a 75.0 score. It was unchanged after applying V2. |
| Maven on Java 21 with isolated native PostgreSQL 17.12 | `mvn clean test` and `mvn clean verify` each passed 177 tests. 40 scoring, 57 existing API/persistence, 31 Gemini client and 49 AI workflow cases. Zero failures, errors or skips. |
| Retry a stored v1 failure | The real SDK, a local test endpoint and PostgreSQL exercised a v3 prompt retry on the original evaluation, one simulated generation and an unchanged saved score. |
| Postman via Newman (v1) | Default mode 25 requests and 71 assertions. Disabled mode 26 and 73. Against an automated local provider stand-in 28 and 82. No failures. |
| Restart check | PostgreSQL retained JSONB. Reloading after both server restarts with AI disabled returned the same report. No extra provider call. |
| Saved Gemini report | A read-only check after restart found a completed MediQueue Gemini report with 1,024 input tokens, 2,152 output tokens, 13 fields and eight rating critiques. No repeat generation was needed. This single sample does not establish reliability or business accuracy. |

The PostgreSQL, rollback and conflict verification from Phase III remains in [the persistence guide](docs/phase-3-database.md).

## Implementation and next phase

| Layer | Technology and responsibility |
| --- | --- |
| Phase I | Java 21 scoring and console. The engine, domain models and all original core tests remain unchanged. |
| Phase II | Spring Boot 4.2.0, MVC, Tomcat, Jackson and Jakarta Validation with Apache BVal. Controllers bind JSON and delegate to a service. |
| Phase III | [ValidationService](src/main/java/com/premisefold/service/ValidationService.java) coordinates scoring and a single transaction. [Persistence types](src/main/java/com/premisefold/persistence) keep JPA away from the domain. Spring Data and Hibernate use HikariCP, JDBC and PostgreSQL. |
| Schema | [Flyway V1](src/main/resources/db/migration/V1__create_validation_schema.sql) creates startup_ideas, validation_results and evaluation_breakdowns on first start. Hibernate validates. Add new migrations for later changes. |
| Phase IV | [Analysis service](src/main/java/com/premisefold/ai/AiAnalysisService.java), Google Gen AI Java SDK 2.10.0, OkHttp 4.12.0, Jackson, Jakarta Validation and PostgreSQL JSONB via [Flyway V2](src/main/resources/db/migration/V2__create_ai_analyses.sql). |
| Phase V | [React and TypeScript](frontend/src) via Vite, React Router, TanStack Query, React Hook Form, Zod, Tailwind CSS and Recharts. Tests use Vitest, Testing Library and Playwright. |

See the [Phase V guide](docs/phase-5-frontend.md) for the end-to-end demonstration. Authentication, per-user ownership and abuse controls are prerequisites for public deployment.

## Input and scoring

The [console](src/main/java/com/premisefold/app/Main.java) and the new example route share [the same fictional input](src/main/java/com/premisefold/model/MediQueue.java) and use the following profile. Phase I requires meaningful text in all seven existing fields, including industry.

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
