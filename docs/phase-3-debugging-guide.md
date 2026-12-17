# Debugging PremiseFold with PostgreSQL

The fastest way to find a problem is to identify the last successful step. Work on fictional data in a private development environment. Keep credentials, full connection settings and founder input out of screenshots. The examples below are representative errors unless a result is explicitly described as observed.

## Fresh terminal checks

[The local launcher](../scripts/start-local.sh) is optional. A new Bash terminal does not inherit variables from a different running terminal. Docker Compose reading a private file does not make those settings visible to a separate Maven process. The launcher's shell exports them directly to the process it starts.

| Script lines | What happens |
| --- | --- |
| 1–14 | Bash disables tracing, stops on a failure, moves to the project root and checks the optional flag. Run it as a separate script so a failure leaves your own terminal open. |
| 16–27 | Save any requested port and credentials. Load trusted assignments from the private file, if present. Export the database password explicitly. A nonempty file password takes precedence over an inherited password. The requested HTTP port takes precedence over the file setting. |
| 28–35 | Reject a missing or blank password before contacting Docker. Validate the port number and check the local TCP listener. If the port is busy, locate the previous server in the terminal list. The script never stops a process. |
| 37–38 | Wait for the existing Compose database service to become healthy. This checks readiness. A login error may still indicate an incorrect password for an existing volume. |
| 40–48 | With the Gemini flag, reuse an inherited key, fall back to the private file value or ask in a terminal with input echo disabled. The key is never a command argument. If the variable was only set by this prompt, it disappears when the launcher stops. |
| 50–51 | Replace the launcher with Maven in the same environment. Spring uses the password from that process. A successful startup and a health check confirm the server is listening. |

If a private file is missing in a new checkout, first check the original Codespace and project path. A safe presence check is `test -s .env && echo "Private file found"`. Do not print the file, paste credentials into chat or reset a volume to address a missing environment variable.

## Triage in Codespaces

First check that the terminal and Explorer point at the correct checkout. Use **File → Open Folder** at `/workspaces/PremiseFold` if the Explorer still shows codespaces-blank. Keep any local edits.

```bash
cd /workspaces/PremiseFold
git status -sb
git log -1 --oneline
mvn -version
docker info
docker compose version
```

Use the [environment setup](phase-3-database.md#terminal-1) first. Then in the same Bash shell use this sequence. It checks whether the password exists without printing it.

```bash
test -n "${DB_PASSWORD:-}" && echo 'DB_PASSWORD is set'
docker compose config --quiet
docker compose ps premisefold-db
docker compose logs --tail=40 premisefold-db
docker compose exec premisefold-db pg_isready -U "$DB_USERNAME" -d "$DB_NAME"
docker compose exec premisefold-db psql -U "$DB_USERNAME" -d "$DB_NAME" -c 'SELECT current_database(), current_user, current_schema()'
```

Read logs privately. Find the first concrete cause under `APPLICATION FAILED TO START` or the lowest relevant `Caused by`. If Spring started, use a second terminal for the following checks.

```bash
curl -i http://127.0.0.1:8080/api/v1/health
curl -i 'http://127.0.0.1:8080/api/v1/validation/history?page=0&size=1'
```

Health 200 confirms the application is listening. History 200 exercises the database read path. Health can remain UP during a database outage. For a 400 inspect fieldErrors first. A 404 after a successful deletion is expected. A 503 does not prove a write failed to commit. Before repeating a POST, inspect recent history. Two identical valid submissions intentionally receive different UUIDs.

## Environment and networking

| Example symptom | Likely cause and location | Safe investigation and fix | Verify |
| --- | --- | --- | --- |
| Cannot connect to the Docker daemon | No local Docker service or authorized socket. Compose needs a daemon. | Run docker info. Check the current Codespace's Docker support. Use an environment with Docker access or a dedicated real PostgreSQL instance. Avoid changing global socket permissions. | Docker info lists the server and the project service can start. |
| Container exits or remains unhealthy | Wrong initial variables, an incompatible data directory or a startup problem in compose.yaml. | Read only the premisefold-db service logs. Check required names, disk space, image major and the existing volume. Restore the correct image major if it changed. | Compose ps reports healthy. Use both pg_isready and the SQL identity query. |
| Port is already allocated or web server port already in use | DB_PORT controls the database binding. PORT controls Spring HTTP. | Check the exact occupied port and identify the owner. Set DB_PORT=55433 in the private file, re-export, run Compose up again and restart Spring. For an HTTP conflict use PORT=8081 in the Maven shell. | Query PostgreSQL and call health at the port you selected. |
| Set DB_PASSWORD in the server environment before starting PremiseFold | DatabaseConfiguration.dataSource rejected a blank value. The server was started in a different terminal or from an unfilled template. | Confirm the file exists and contains your local assignments. Export as described in the setup guide. Stop and relaunch the Java process. | The explicit error disappears and Flyway reaches PostgreSQL. |
| Password authentication failed or SQLSTATE 28P01 | Boot's datasource login differs from the role initialized in the volume. | Check the database name, role and secret source, without printing the password. Restore the correct private secret. If authorized to rotate a local role, use the interactive psql password command with that role, then update the private file and restart. | Spring successfully connects and a history request returns 200. A local socket check alone may bypass password authentication. |
| Connection refused or SQLSTATE 08001 | Database stopped or the JDBC host and published port disagree. | Confirm the Compose health check and host port. Compare DB_HOST and DB_PORT in the same shell used to launch Spring. Start only premisefold-db and wait for health. | The application completes startup. During an outage repeat a GET when the database is healthy. |
| Driver does not accept jdbcUrl, unknown host or database does not exist | A malformed spring.datasource.url, wrong database or stale override. | Inspect [application.properties](../src/main/resources/application.properties). Match the PostgreSQL URL template to the host, port and initialized name. Remove accidental overrides only from the current shell. | Check the SQL identity query and a history GET. |
| GitHub login page, 401 or a forwarded URL that fails | The client is outside the authenticated private proxy or the wrong port is forwarded. | Check health inside Codespaces first. In Ports forward only the HTTP port privately. Copy the current forwarded origin. Follow the [Postman guide](phase-2-api.md#postman-and-codespaces). | A signed-in client sees the health JSON. Keep PostgreSQL unforwarded. |

## Migrations and entity mappings

| Example symptom | Likely cause and location | Safe investigation and fix | Verify |
| --- | --- | --- | --- |
| Flyway migration failed | Invalid SQL, missing schema privileges or an object already exists. | Find the exact version, statement and SQLSTATE. Check the schema name, permissions and history. Reproduce with the same PostgreSQL major on an isolated database. Restore the released migration and use a new reviewed migration for a schema correction. | A fresh install and an upgrade both succeed. The history query shows success for each expected version. |
| Migration checksum mismatch for version 1 | A previously applied migration differs from the file on disk. | Compare [V1](../src/main/resources/db/migration/V1__create_validation_schema.sql) against the exact deployed revision. Restore the original bytes. Add a later version for intended changes. Investigate drift before any metadata repair. | Restart and confirm validation succeeds without bypassing the check. |
| Relation validation_results does not exist | The application reached the wrong database, schema or an incomplete migration. | Inspect current_database(), current_schema(), tables and history using the [SQL checks](phase-3-database.md#terminal-2). Remove unintended Flyway overrides. Correct the target before applying migrations. | All three application tables and Flyway history are present in the expected schema. |
| Schema-validation missing column or wrong column type | Hibernate compares entity metadata with a different schema version. | Match the reported column with V1 and the entity annotations for name, length or decimal precision. Correct the mapping or use a forward migration. Keep ddl-auto=validate. | Hibernate starts and the round-trip test succeeds. |
| Unknown path in JPQL, mapping exception or missing profile | ValidationResultRepository.history uses a column name where JPQL expects a Java field, or a join is mapped incorrectly. | Compare r.idea.name with ValidationResultEntity.idea and StartupIdeaEntity.name. Inspect JoinColumn and the DTO constructor order. | Verify context startup, detail JSON and history names. |
| LazyInitializationException | The service returned an entity or read an unloaded collection outside the transaction. | Break at ValidationService.find. Ensure findById fetches idea and breakdown and that EvaluationMapper.response runs before returning. Keep open-in-view disabled. | GET after restarting Java returns all eight rows. |
| Data missing after restart | Running another database, changed DB_NAME, wrong branch, or the original POST failed. | Inspect the saved UUID, initial status, active database name, creation time and Flyway history. Query the same UUID directly before assuming deletion. | Compare the original JSON and retrieved document after each independent restart. |
| A new, empty volume appears or PostgreSQL initializes again | Compose project name, host or mount destination changed. | Inspect docker volume ls and the project service's mount information. Confirm the original named volume on the same Docker host points to /var/lib/postgresql/data for major 17. Preserve both volumes and back up before reconnecting the verified original. | Confirm the original UUID and stored total using SQL. A volume does not follow a different Codespace. |

## Write errors and tests

| Example symptom | Likely cause and location | Safe investigation and fix | Verify |
| --- | --- | --- | --- |
| Foreign key violation 23503 | A result references an absent idea, or a factor's result was removed. | Inspect the two FK definitions, entity owners and cascading operations. Use EvaluationMapper.snapshot and the aggregate repository. Preserve constraints. | The foreign key test rejects invalid links and a normal POST persists all ten rows. |
| Duplicate key 23505 or two records with the same startup name | A repeated factor or profile ID violates uniqueness. A repeated name alone is valid. | Read the private constraint name. Review the mapper loop, positions and generated IDs. Check the saved UUID before resubmitting after a timeout. | Two normal submissions get distinct IDs. The synthetic unique conflict test returns 409. |
| Transaction rolled back, 23514 or UnexpectedRollbackException | A later SQL write failed during saveAndFlush or commit. | Inspect the first SQLSTATE before rollback and the three table counts. Look for a provider error or bad mapped value. Fix the earliest cause. Never catch the failure and return a success response. | Run the dedicated rollback test below. All counts must remain unchanged. |
| 500 Unable to complete the storage operation | An unexpected persistence error occurred while the database still responds. | Break at GlobalExceptionHandler.persistence. Inspect the outer type and nested SQLSTATE locally. Capture only sanitized details. Check the query, migration and mapper. | Confirm the correction with a regression test and a read or write on disposable data. |
| 503 Storage is temporarily unavailable | Database unreachable, pool exhaustion, or a connection lost during rollback. | Check server state and pool limits. The handler checks connection causes and probes once for an obscured failure. Stop automated retries. Restore connectivity and inspect history before resending a write. | Verify history and the known UUID after recovery. Health alone is insufficient. |
| Could not find a valid Docker environment or Testcontainers startup timeout | TestDatabase.arguments could not reach Docker or pull postgres:17. | Check docker info, local permissions, image availability and free disk space. Use the [dedicated native test option](../README.md#testing) if supported. Never point tests at the development database. | Both clean Maven runs include ValidationApiTest and ScoringEngineTest without skips. |

## Debug two real paths

Stop the other Java process before starting the debugger. In VS Code with Java debugging available, use the application launcher with the same private environment as your server shell. For an alternative, choose **Debug Test** above a test method with Docker access configured. In the editor, click the left gutter beside an executable statement. Inspect variables in the current call frame. Step Over runs the line, Step Into follows a called method, Step Out returns, and Continue resumes until the next breakpoint. A paused HTTP request waits for the debugger.

**Success path**

1. Submit [MediQueue](phase-2-api.md#save-and-capture-the-id). At ValidationController line 41 inspect request.startupName() and request.ratings().get("marketDemand"). Expect MediQueue and 8.
2. At ValidationService lines 58–63 step over construction. Inspect idea, input and result. At ScoringEngine lines 25–40 watch totalTenths progress to 750. The total becomes 75.0.
3. At EvaluationMapper lines 27–60 inspect now, saved.idea and eight positions 0–7. The result ID is null before JPA persistence. At mapper line 64 after saveAndFlush inspect the generated UUID. The transaction still needs to commit.
4. Continue. Capture the response ID. Run the database checks in a separate terminal. A new transaction can now see the saved result. Set a breakpoint in ValidationService.requireSaved at line 91 and retrieve that UUID. The scoring breakpoint should stay untouched.

**Failure path**

1. Debug the isolated test below. It installs a test-only check at ValidationApiTest line 416. PostgreSQL rejects the last factor during the service flush. Never add this constraint to development.
2. At GlobalExceptionHandler lines 91–112 look for state 23514. SQL errors in the local test logs are expected here. The returned 500 contains no SQL or private constraint name.
3. Inspect before and totals() at test line 421. Every count is unchanged. The finally block removes the temporary constraint. Read the test summary to determine success.

```bash
mvn -Dtest=ValidationApiTest#rollsBackTheEntireWriteWhenTheEighthFactorFails test
mvn clean verify
```

A separate live outage check stopped the isolated PostgreSQL process. Two detail GETs returned 503 while health remained UP. Starting PostgreSQL on the same data directory restored the original response. Do not recreate this outage on a shared database.
