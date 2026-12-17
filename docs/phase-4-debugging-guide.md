# Debug the analysis without memorizing the code

[Private setup and commands](phase-4-api.md) · [Architecture](phase-4-architecture.md) · [Earlier database troubleshooting](phase-3-debugging-guide.md)

Start with an existing fictional evaluation. Capture its UUID, the HTTP status, the safe error message and the attempt ID if present. Never show an API key, database password, raw model response, private profile, full environment, network header dump or stack trace in a screenshot.

## Find the layer

1. Run `git status -sb` inside `/workspaces/PremiseFold`. Confirm the branch. `mvn -version` should report Java 21. Check `docker compose ps premisefold-db`. A healthy database alone says nothing about Google access.
2. GET `/api/v1/health` tests application liveness. GET `/api/v1/validation/history?page=0&size=1` exercises the database. GET the evaluation by ID next. Fix a failure here before investigating AI.
3. GET the analysis. A 404 before generation is expected. A 200 can contain PROCESSING, FAILED or COMPLETED. Check status before reading report. Never debug by clicking Generate repeatedly.
4. For a safe reproduction with no paid calls, run `mvn -Dtest=GeminiClientTest test` or `mvn -Dtest=AiAnalysisApiTest test`. The second uses PostgreSQL. Breakpoints in the SDK adapter work against the loopback provider.
5. After a fix, use the targeted test, then `mvn clean verify`. Only the explicit live smoke test verifies access to Google. Local tests cannot tell you whether the intended Google project has quota.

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
| Provider 404 or 400 | The model ID is unavailable, retired or incompatible with this structured request. Inspect modelName and generationConfig keys only. | Recheck Google's model page and schema subset. Verify the wire test, then check one live response. |
| Maven cannot resolve google-genai | Wrong artifact, unavailable repository or temporary TLS issue. Inspect the first Maven cause and the POM. | Run `mvn -U test-compile` with trusted repository settings. Verify `mvn dependency:tree -Dincludes=com.google.genai:google-genai`. Do not disable TLS verification. |
| Mockito cannot initialize MockMaker | Runtime self-attachment is restricted on some hosts. | Use the Maven Surefire configuration that loads the managed Mockito agent at JVM startup. Re-run AiAnalysisApiTest. |
| API 429 LIMITED | GenerationLimit has recorded five starts in this process during a rolling minute. | Wait the advertised minute and use GET in the meantime. Verify a rejected attempt left no new row. |
| 503 PROVIDER_LIMIT | Google 429 can indicate a per-minute limit or exhausted allowance shared by the project. | Consult AI Studio's limits and billing. Wait for reset, review budgets and use cached reports. The client test expects one call. |
| 503 UNAVAILABLE, network failure | DNS, connectivity or TLS prevented an exchange. Inspect exception types in a private debugger, never URLs containing credentials. | Check outbound HTTPS and trust configuration. Re-run the loopback client tests. A healthy local test leaves external connectivity unverified. |
| 504 TIMEOUT | Interrupted I/O, provider 408/504 or configured deadline. Compare duration to the limit. | GET the saved state first. Reduce requested detail or use a bounded higher timeout. Reproduce `timeoutStopsWithoutReplaying`. |
| Server errors 5xx | Temporary provider failure. Inspect GeminiRetry.intercept response code and attempt index. | Wait, inspect status and retry deliberately. `boundedRetryBudget` verifies at most three ordinary attempts. Long Retry-After stops the loop. |
| Six calls instead of three | OkHttp can replay a 503 with zero Retry-After below the application counter. | Keep normalizeImmediateHint and one SDK attempt. Run `immediateRetryHintCannotDoubleTheRequestBudget`. |
| 502 EMPTY | No candidate or no usable text after excluding thought parts. | Inspect candidate count and finish reason in GeminiClient.extract. Run `emptyCandidatesAndEmptyText`. Never promote empty JSON. |
| 502 BLOCKED | Prompt feedback blocked generation or the sole candidate did not finish normally. | Review the input using a fictional minimal example. Respect safety decisions and inspect `blocks`. Never bypass provider safeguards. |
| 502 TRUNCATED | MAX_TOKENS means the candidate may be partial. | Check the output budget and shorten the requested report. Verify `rejectsUnfinishedCandidates`. Do not append guessed JSON. |
| 502 INVALID, malformed JSON | Jackson encountered an invalid token, duplicate property or trailing content. | Reproduce `rejectsInvalidReports` with the relevant parameter. Inspect the shape locally using the fixture. Recheck JSON MIME and response schema. |
| 502 INVALID, schema mismatch | A required child, enum, array item or property differs from AiReport. | Compare DTO and schema keys. Keep strict handling. Add a fixture test and version an intentional change. |
| 502 INVALID, unsafe prose | ReportValidator.check found unsupported numbers, currency, controls, links, markup or length. A proposed target may lack a count. | Break on require(false) locally and inspect only the field name. Keep the prompt consistent and retest the rejected category. |
| 502 INVALID, inconsistent rating | A factor appeared twice, went missing or its rating changed. | Watch the remaining map inside parse. Compare with the saved breakdown. Reject instead of updating Java data. |
| Flyway validation failed | An applied migration changed or the current role cannot create the table. | Check version history using the API guide SQL. Restore applied scripts and use a new forward migration. Preserve the volume. |
| JSONB write or read failure | A column type, lifecycle check or saved reader version differs. Check ai_analyses and the first SQLSTATE in a private log. | Verify the V2 column is jsonb, the entity uses SqlTypes.JSON and the typed reader matches schemaVersion. Run the restart test. Do not copy report bodies into logs. |
| 409 BUSY | A first request committed PROCESSING and is still running. | Read by GET. Wait for the 180-second lease before manually reclaiming an abandoned attempt. Verify duplicateIsRejectedWhileConnectionIsFree. |
| 409 SUPERSEDED | A late completion no longer owns the active attempt. | Check both attempt IDs without replaying. Run lateWriterCannotOverwriteANewerAttempt. |
| Unexpected charges or duplicates | New evaluation IDs bypass reuse. Loading a page via POST or enabling collection live mode also costs calls. | Count distinct UUIDs and attempts. Use GET on refresh. Keep Postman aiMode off. Distinguish retries from new jobs using the provider dashboard. |
| Score changed | Compare the UUID first. Repeated POST /evaluate always creates a fresh snapshot. | Compare GET evaluation before and after. Break at ValidationService.find and AiAnalysisStore.finish. No AI write should update validation_results. Run the persistence test. |
| 404 after deletion | A parent was removed while the provider worked. The foreign key cascaded the row. | Check the parent with GET. Verify deletionDuringGenerationCannotReviveAnEvaluation. Never recreate user data while debugging. |

## Follow execution with a debugger

Use the Java test runner in debug mode or attach your IDE to a private local test process. In `AiAnalysisApiTest.persistsOnceAndReadsAfterRestartEvenWhenDisabled` break at the controller, store.begin, prompt.build, client.extract, validator.parse and store.finish. Step into your Java methods, step over Spring proxy code and watch id, attemptId, status, number of critiques and the size of the remaining map. The cache path returns before the breakpoint at client.generate.

For an error run `failedGenerationDoesNotChangeEvaluationAndCanRetry`. Observe INVALID, FAILED, null report and the unchanged evaluation. The second explicit POST gets a new attempt UUID. A database outage may prevent the failure marker itself from committing, so later inspect the lease rather than assuming the call was never sent.

Keep HTTP wire logging, SQL bind logging and environment dumps disabled. Use only synthetic data when stepping through prompts. Even a debugger may display a field that a redacted toString hides. Review server logs privately and share only sanitized status codes, relevant test names and non-sensitive file locations.
