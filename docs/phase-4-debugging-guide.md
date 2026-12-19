# Debug the analysis without memorizing the code

[Private setup and commands](phase-4-api.md) · [Architecture](phase-4-architecture.md) · [Earlier database troubleshooting](phase-3-debugging-guide.md)

Start with an existing fictional evaluation. Capture its UUID, the HTTP status, the safe error message and the attempt ID if present. Never show an API key, database password, raw model response, private profile, full environment, network header dump or stack trace in a screenshot.

## Find the layer

1. Run `git status -sb` inside `/workspaces/PremiseFold`. Confirm the branch. `mvn -version` should report Java 21. Check `docker compose ps premisefold-db`. A healthy database alone says nothing about Google access.
2. GET `/api/v1/health` tests application liveness. GET `/api/v1/validation/history?page=0&size=1` exercises the database. GET the evaluation by ID next. Fix a failure here before investigating AI.
3. GET the analysis. A 404 before generation is expected. A 200 can contain PROCESSING, FAILED or COMPLETED. Check status before reading report. Never debug by clicking Generate repeatedly.
4. For a safe reproduction with no paid calls, run `mvn -Dtest=GeminiClientTest test` or `mvn -Dtest=AiAnalysisApiTest test`. The second uses PostgreSQL. Breakpoints in the SDK adapter work against the loopback provider.
5. After a fix, use the targeted test, then `mvn clean verify`. Only the explicit live smoke test verifies access to Google. Local tests cannot tell you whether the intended Google project has quota.

## Diagnose a rejected report

The message "Gemini returned an invalid analysis." means the application received text and rejected it in ReportValidator. Inspect the POST response once. A GET retrieves only the saved status and error code. Earlier builds sent empty fieldErrors and discarded the candidate. A specific historical cause cannot be recovered.

| Key in fieldErrors | What to check |
| --- | --- |
| report | JSON syntax, unexpected fields, missing fields, value types or enum spelling. Only a fixed message is returned. |
| report.risks or another list | Check the array bounds in AiReport and look for null entries in a test fixture. |
| report.scoringCritique | Compare all eight factor keys and integer ratings with the saved breakdown. |
| A path ending in experimentTarget | Each proposed test needs a measurable count. A label such as B2B alone does not supply one. |
| A specific paragraph | Read the rule next to the path. Check for unsupported numerical claims, formatting, links or excessive length. |

To reproduce safely, run `mvn -Dtest=AiAnalysisApiTest test` against the test database. Break in ReportValidator.checkText or AnalysisFailure.invalid and inspect the path and rule with synthetic inputs. A report that mentions B2B can pass. Adding a made-up customer count to the same market paragraph must still return 502. Run the test again after any changes.

To retry a failed attempt after pulling an update, keep the same evaluation and database. In the server terminal press Ctrl+C, run `PORT=8081 bash scripts/start-local.sh --gemini` and wait for startup. In a second terminal, use [the POST command](phase-4-api.md#generate-or-read) once with the existing ID and the same port. A new attempt may use Gemini quota. If the response is still invalid, retain only the safe rule and path for debugging.

## Retry a saved v1 configuration failure

A GET showing FAILED with errorCode CONFIGURATION and a v1 prompt is a historical result. That version grouped several provider HTTP 400 responses and HTTP 404 under one label. The old record cannot identify the exact rejection. A stored attempt had already passed the initial local settings check. Empty usage fields do not establish the billing outcome.

1. In the same terminal that started Spring, stop the server with Ctrl+C. Keep the shell open so its exported variables survive. Confirm the working folder is /workspaces/PremiseFold, the branch is phase-2-spring-boot and the working tree is clean. Run `git pull --ff-only origin phase-2-spring-boot`.
2. Use `test -n "${GEMINI_API_KEY:-}" && echo present` to check for a value without printing it. For an empty value use the [hidden prompt](phase-4-api.md#choose-a-model-and-protect-the-key). Keep the original database and evaluation. Run `mvn spring-boot:run` and wait for startup.
3. Only if you intend to make a potentially billable request, use the existing ID in [the POST command](phase-4-api.md#generate-or-read) once. Never paste the key into curl. GET alone cannot start a retry. A fresh attempt gets a new attemptId, prompt v3 and schema v2. A completed result is reused.
4. Check the POST status and a GET on the same URL. A 201 and COMPLETED indicate a newly saved report. For a failure, review the code below. An unchanged attemptId means no new attempt was saved. Check the POST response and server version before doing anything else.

The test `retriesLegacyConfigurationFailureWithoutRecreatingTheEvaluation` reproduces the old database state on isolated PostgreSQL with the local SDK stand-in. The stand-in does not establish which requests Google accepts for a particular project.

## Failure map

Symptoms below are examples. Error text intentionally omits provider bodies. Check the stored errorCode on a reserved attempt. Configuration failures before the reservation have no new row.

| Symptom or code | Likely cause and inspection point | Safe fix and verification |
| --- | --- | --- |
| 503 DISABLED | GeminiSettings.requireReady sees generation turned off. Check whether sourcing the file reset the flag. | Set GEMINI_ENABLED=true after loading the file and restart Java. Test with the private sample. |
| 503 MISSING_KEY | The backend shell did not inherit the secret. A different Codespace repository may own this environment. | In the start terminal run `test -n "${GEMINI_API_KEY:-}" && echo present`. Scope the secret correctly, resume or use the hidden prompt, then restart. |
| 503 CREDENTIALS, invalid key | GeminiClient.generate maps a rejected key without echoing it. The key may be expired, revoked or from the wrong project. | Inspect project status privately, rotate if needed and allow activation. Test `invalidKeyReportedAsBadRequest` before one authorized retry. |
| 401 from a private forwarded URL | The Codespaces proxy can reject the caller before Java. Compare with curl on loopback. | Use the signed-in private proxy or terminal. Confirm a breakpoint in the controller is hit. Do not make the port public. |
| Google 403, API 503 | The credential lacks permission or project access. Compare GeminiClient's code switch and the Google project settings. | Check project, region eligibility and approved key restrictions. Re-test with a permitted key. Do not disable protections to work around denial. |
| 503 CONFIGURATION before HTTP | Settings reject path characters, non-numeric limits, bad ranges or a malformed key. | Use a bare supported model ID, 60 seconds and 6144 tokens. Re-run `rejectsUnsafeConfiguration`. |
| MODEL_UNAVAILABLE | Gemini returned HTTP 404 on the generation call. | Verify the model identifier, API version, operation and model access in the same project. A missing local evaluation returns 404 before this call. |
| REGION_UNAVAILABLE | A Google 400 described an unsupported location. | Check [regional availability](https://ai.google.dev/gemini-api/docs/available-regions) for the server as well as project eligibility. |
| PROJECT_PRECONDITION | Google reported FAILED_PRECONDITION. | Review the selected project, eligibility and any setup requirements in AI Studio. This code alone does not establish a payment requirement. |
| SCHEMA_REJECTED | A provider 400 referred to the schema or the number of output states. | Verify that the new attempt uses startup-analysis-schema-v2. Reproduce with the wire test and check [Google's schema limits](https://ai.google.dev/gemini-api/docs/structured-output#simplifying-complex-schemas). |
| REQUEST_REJECTED | Other HTTP 400 from the provider. | Inspect supported parameters, API version and the provider console privately. Do not publish headers or raw logs. |
| Maven cannot resolve google-genai | Wrong artifact, unavailable repository or temporary TLS issue. Inspect the first Maven cause and the POM. | Run `mvn -U test-compile` with trusted repository settings. Verify `mvn dependency:tree -Dincludes=com.google.genai:google-genai`. Do not disable TLS verification. |
| Mockito cannot initialize MockMaker | Runtime self-attachment is restricted on some hosts. | Use the Maven Surefire configuration that loads the managed Mockito agent at JVM startup. Re-run AiAnalysisApiTest. |
| API 429 LIMITED | GenerationLimit has recorded five starts in this process during a rolling minute. | Wait the advertised minute and use GET in the meantime. Verify a rejected attempt left no new row. |
| 503 PROVIDER_LIMIT | Google 429 can indicate a per-minute limit or exhausted allowance shared by the project. | Consult AI Studio's limits and billing. Wait for reset, review budgets and use cached reports. The client test expects one call. |
| 503 NETWORK or TLS | The backend lost contact with Gemini or could not establish a secure connection. | Check server connectivity and certificate trust. A lost response can mean the request reached Google. Check the saved status before retrying. |
| 502 CLIENT_ERROR | The Gemini client encountered an unexpected error. | Check the SDK setup and run the local client tests. Keep credentials and response bodies private. |
| 504 TIMEOUT | Interrupted I/O, provider 408/504 or configured deadline. Compare duration to the limit. | GET the saved state first. Reduce requested detail or use a bounded higher timeout. Reproduce `timeoutStopsWithoutReplaying`. |
| 503 UNAVAILABLE | Gemini returned a server error. Older records also used this code for connection and client failures. | Allow the current request to finish. If it still fails, check status and retry the same evaluation later. |
| Six calls instead of three | OkHttp can replay a 503 with zero Retry-After below the application counter. | Keep normalizeImmediateHint and one SDK attempt. Run `immediateRetryHintCannotDoubleTheRequestBudget`. |
| 502 EMPTY | No candidate or no usable text after excluding thought parts. | Inspect candidate count and finish reason in GeminiClient.extract. Run `emptyCandidatesAndEmptyText`. Never promote empty JSON. |
| 502 BLOCKED | Prompt feedback blocked generation or the sole candidate did not finish normally. | Review the input using a fictional minimal example. Respect safety decisions and inspect `blocks`. Never bypass provider safeguards. |
| 502 TRUNCATED | MAX_TOKENS means the candidate may be partial. | Check the output budget and shorten the requested report. Verify `rejectsUnfinishedCandidates`. Do not append guessed JSON. |
| 502 INVALID, malformed JSON | Jackson encountered an invalid token, duplicate property or trailing content. | Reproduce `rejectsInvalidReports` with the relevant parameter. Inspect the shape locally using the fixture. Recheck JSON MIME and response schema. |
| 502 INVALID, schema mismatch | A required child, enum, array item or property differs from AiReport. | Compare DTO and schema keys. Keep strict handling. Add a fixture test and version an intentional change. |
| 502 INVALID, unsafe prose | ReportValidator.check or checkText rejected unsupported numbers, currency, controls, links, markup or length. A proposed target may lack a count. | Break on AnalysisFailure.invalid in a test and inspect the field name and rule. Keep the prompt consistent and retest the rejected category. |
| 502 INVALID, inconsistent rating | A factor appeared twice, went missing or its rating changed. | Watch the remaining map inside parse. Compare with the saved breakdown. Reject instead of updating Java data. |
| Flyway validation failed | An applied migration changed or the current role cannot create the table. | Check version history using the API guide SQL. Restore applied scripts and use a new forward migration. Preserve the volume. |
| JSONB write or read failure | A column type, lifecycle check or saved reader version differs. Check ai_analyses and the first SQLSTATE in a private log. | Verify the V2 column is jsonb, the entity uses SqlTypes.JSON and the typed reader matches schemaVersion. Run the restart test. Do not copy report bodies into logs. |
| 409 BUSY | A first request committed PROCESSING and is still running. | Read by GET. Wait for the 180-second lease before manually reclaiming an abandoned attempt. Verify duplicateIsRejectedWhileConnectionIsFree. |
| 409 SUPERSEDED | A late completion no longer owns the active attempt. | Check both attempt IDs without replaying. Run lateWriterCannotOverwriteANewerAttempt. |
| Unexpected charges or duplicates | New evaluation IDs bypass reuse. Loading a page via POST or enabling collection live mode also costs calls. | Count distinct UUIDs and attempts. Use GET on refresh. Keep Postman aiMode off. Distinguish retries from new jobs using the provider dashboard. |
| Score changed | Compare the UUID first. Repeated POST /evaluate always creates a fresh snapshot. | Compare GET evaluation before and after. Break at ValidationService.find and AiAnalysisStore.finish. No AI write should update validation_results. Run the persistence test. |
| 404 after deletion | A parent was removed while the provider worked. The foreign key cascaded the row. | Check the parent with GET. Verify deletionDuringGenerationCannotReviveAnEvaluation. Never recreate user data while debugging. |

## Follow execution with a debugger

One confirmation allows up to three provider attempts within the original timeout. For HTTP 500, 502, 503, 504 or 529, or a failure to resolve or connect to the host, the backend waits about one second and then three seconds, with jitter. It honors longer Retry-After hints up to ten seconds if the time budget permits. Longer or invalid hints stop retries. A dropped response, socket timeout, TLS failure, quota limit or credential error does not trigger another automatic generation request.

Use the Java test runner in debug mode or attach your IDE to a private local test process. In `AiAnalysisApiTest.persistsOnceAndReadsAfterRestartEvenWhenDisabled` break at the controller, store.begin, prompt.build, client.extract, validator.parse and store.finish. Step into your Java methods, step over Spring proxy code and watch id, attemptId, status, number of critiques and the size of the remaining map. The cache path returns before the breakpoint at client.generate.

For an error run `failedGenerationDoesNotChangeEvaluationAndCanRetry`. Observe INVALID, FAILED, null report and the unchanged evaluation. The second explicit POST gets a new attempt UUID. A database outage may prevent the failure marker itself from committing, so later inspect the lease rather than assuming the call was never sent.

Keep HTTP wire logging, SQL bind logging and environment dumps disabled. Use only synthetic data when stepping through prompts. Even a debugger may display a field that a redacted toString hides. Review server logs privately and share only sanitized status codes, relevant test names and non-sensitive file locations.
