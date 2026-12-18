# Private analysis API and setup

The backend can save an evaluation when Gemini is off. Only an explicit generation request can send its contents to Google. Loading an existing report never needs a key. [Current scoring contract](phase-2-api.md) · [Trace a request](phase-4-architecture.md) · [Troubleshoot](phase-4-debugging-guide.md).

## Choose a model and protect the key

Checked against Google documentation on 17 December 2026. The default [Gemini 3.5 Flash-Lite](https://ai.google.dev/gemini-api/docs/models/gemini-3.5-flash-lite) is a stable text-capable model with structured output and a low-latency focus. It suits short, bounded critiques of a supplied profile. The [deprecation schedule](https://ai.google.dev/gemini-api/docs/deprecations) listed no shutdown date at review. It supports 1,048,576 input and 65,536 output tokens. Our response cap is much lower. This choice is provisional until we assess actual responses against the [five scenarios](phase-4-quality.md). It is not an empirical quality ranking.

The model page listed free-tier standard text input and output and paid standard rates of $0.30 per million input and $2.50 per million output tokens, including thinking for billing. Terms, prices, region eligibility and quotas can change. Review [pricing and data use](https://ai.google.dev/gemini-api/docs/pricing), [project limits](https://ai.google.dev/gemini-api/docs/rate-limits) and [your available limits](https://aistudio.google.com/rate-limit). Per-minute request and input-token limits, daily limits and project spending restrictions vary. A different key on the same project does not create a new quota. A failed or retried call can still incur usage.

1. Open [AI Studio API keys](https://aistudio.google.com/apikey), sign in and select or import the desired Google Cloud project. Create a dedicated Gemini key. Follow [the current key requirements](https://ai.google.dev/gemini-api/docs/api-key). If access fails, check the project and permissions before enabling billing. Allow a new key time to activate.
2. Open [GitHub account Codespaces settings](https://github.com/settings/codespaces), choose **New secret**, enter `GEMINI_API_KEY`, store its value there and select only `chanukya13/PremiseFold`. Save, stop and restart the Codespace. See [GitHub secret scope](https://docs.github.com/en/codespaces/managing-your-codespaces/managing-your-account-specific-secrets-for-github-codespaces). The actual Codespace repository controls access. A separate clone in a Codespace owned by another project may not receive this secret.
3. For that case use a hidden prompt in a private Bash terminal. Disable shell tracing. Never paste a key as part of a command or into chat, Git, an API client or screenshots. If exposed, revoke and rotate it. Do not share the device while secrets are available.

```bash
cd /workspaces/PremiseFold
set +x
set -a
source .env
set +a
if [ -z "${GEMINI_API_KEY:-}" ]; then
  read -r -s -p "Gemini key (hidden) " GEMINI_API_KEY
  echo
  export GEMINI_API_KEY
fi
test -n "${GEMINI_API_KEY:-}" && echo "Key present"
export GEMINI_ENABLED=true
export GEMINI_MODEL=gemini-3.5-flash-lite
export GEMINI_TIMEOUT_SECONDS=60
export GEMINI_MAX_OUTPUT_TOKENS=6144
docker compose up -d --wait premisefold-db
mvn spring-boot:run
```

First-time database users should use the [environment setup](../README.md#start-the-database-and-api) before this block. Spring reads the exported process environment at startup. Compose reads its own file and supplies only the database settings to PostgreSQL. Preserve the existing DB password. Do not place a blank key assignment in `.env` that overrides a Codespaces secret. To disable generation stop Java with Ctrl+C, run `unset GEMINI_API_KEY` in that terminal and restart with `GEMINI_ENABLED=false mvn spring-boot:run`. For shared hardware also stop the Codespace and sign out.

| Name | Default | Behavior |
| --- | --- | --- |
| GEMINI_ENABLED | false | Only true enables a new request. Missing configuration does not stop Java scoring. |
| GEMINI_API_KEY | empty | Server only. Required for a new generation. The SDK uses it for Google authentication. |
| GEMINI_MODEL | gemini-3.5-flash-lite | Use a supported Gemini Developer API model identifier without path separators. Check structured output support before changing it. |
| GEMINI_TIMEOUT_SECONDS | 60 | Accept 1–90. The HTTP call has a total deadline and per-attempt bounds. |
| GEMINI_MAX_OUTPUT_TOKENS | 6144 | Accept 1024–8192. Very low settings can truncate a full report. |

Read the [Java SDK release](https://github.com/googleapis/java-genai/releases/tag/v2.10.0), [generateContent API](https://ai.google.dev/gemini-api/docs/generate-content) and [structured output guide](https://ai.google.dev/gemini-api/docs/structured-output). We use Google's official `com.google.genai:google-genai:2.10.0` and directly reference its OkHttp 4.12.0 transport API for deadlines, redirect and retry control. Boot manages the rest of the existing stack. We leave thinking and sampling at the model defaults. No search, tool declarations, raw provider body storage or automatic continuation is enabled.

## Generate or read

Use **terminal 2** in the same Codespace. Here the demo first saves fictional data. For an already saved idea use its UUID instead of submitting again. Each new evaluation has its own possible AI cost.

```bash
cd /workspaces/PremiseFold
ROOT=http://127.0.0.1:8080/api/v1/validation
ID=$(curl -fsS -H "Content-Type: application/json" --data-binary @src/test/resources/mediqueue.json "$ROOT/evaluate" |
  python3 -c 'import json,sys,uuid;print(uuid.UUID(json.load(sys.stdin)["id"]))')
AI="$ROOT/${ID:?Save failed}/ai-analysis"
curl -i "$AI"
curl -i -X POST "$AI"
curl -fsS "$AI" | python3 -m json.tool
curl -fsS "$ROOT/$ID" | python3 -m json.tool
```

The first GET on a fresh ID returns 404. Run the POST only when you intend to transmit this profile to Google. On a disabled server it returns 503 and the following GET is still 404. Running the optional smoke test instead of these commands avoids paying for a second example. Do not resend blindly after a browser timeout.

| Operation | Input and success | Failure or other state |
| --- | --- | --- |
| POST `/api/v1/validation/{id}/ai-analysis` | No body. Use a canonical UUID. 201 and Location for a new completed result. 200 for a saved result including while disabled. | 400 invalid UUID, 404 missing evaluation, 409 current attempt, 429 local limit, 502 unusable output, 503 configuration/quota/outage, 504 deadline. A storage error can return 409, 503 or 500. |
| GET `/api/v1/validation/{id}/ai-analysis` | No body. 200 with PROCESSING, FAILED or COMPLETED. No remote generation. | 400 invalid UUID. 404 if no row exists, including after cascade deletion. |
| DELETE `/api/v1/validation/{id}` | Existing 204 response. The owned report is removed in the same database operation. | A missing ID yields 404. Never delete a real evaluation just to regenerate. |

There is no regeneration endpoint in this MVP. A later explicit POST after a failed attempt reserves a new attempt on the same row. A processing attempt can be reclaimed by POST after 180 seconds. GET only observes state. There is no hidden polling worker.

### Request version and failure codes

New attempts use [prompt v3](../src/main/resources/prompts/startup-analysis-v3.txt) and [schema v2](../src/main/resources/prompts/startup-analysis-schema-v2.json). The JSON keys and all thirteen sections are unchanged. The backend enforces list lengths and exact founder ratings in Java. Previously completed reports keep their original versions and load without a new generation.

If the POST returns 502 with "Gemini returned an invalid analysis.", read fieldErrors in that response. A check can identify the report as a whole or a known field. For example, the local test with a missing experiment count returns the following hint.

```json
{
  "status": 502,
  "error": "Bad Gateway",
  "message": "Gemini returned an invalid analysis.",
  "fieldErrors": {
    "report.validationRoadmap.firstWeek.experimentTarget": "Give a measurable proposed count for the experiment."
  }
}
```

The saved GET response contains FAILED, errorCode INVALID and a null report. The hint is only returned with the POST. Rejected content is discarded. See [diagnosing a rejected report](phase-4-debugging-guide.md#diagnose-a-rejected-report).

A failed POST can return 503 with a safe message. Read the saved attempt with GET. HTTP 400 from Google can map to CREDENTIALS, REGION_UNAVAILABLE, PROJECT_PRECONDITION, SCHEMA_REJECTED or REQUEST_REJECTED. A Google 404 maps to MODEL_UNAVAILABLE. The classifications use provider status and selected message markers and never store the original error body. Local settings errors can prevent a new attempt, leaving the previous record untouched. See [retrying v1](phase-4-debugging-guide.md#retry-a-saved-v1-configuration-failure).

### Example response

The following is **historical v1 automated test data**, captured from the SDK talking to a local stand-in. It is neither a Google response nor an assessment of model quality. The IDs belong to the isolated database. The JSON can be used to build a view. The provider field records the configured integration. Null token fields mean that the stand-in supplied no usage counters.

```json
{
  "evaluationId": "515b4d59-7663-4d7c-9e02-9ff832a1876a",
  "attemptId": "54ef1dda-827b-4599-9aea-9fc3b629634e",
  "status": "COMPLETED",
  "provider": "GEMINI",
  "modelName": "gemini-3.5-flash-lite",
  "promptVersion": "startup-analysis-v1",
  "schemaVersion": "startup-analysis-schema-v1",
  "createdAt": "2026-12-17T06:37:22.529729Z",
  "finishedAt": "2026-12-17T06:37:23.040731Z",
  "processingDurationMs": 498,
  "inputTokens": null,
  "outputTokens": null,
  "thinkingTokens": null,
  "errorCode": null,
  "report": {
    "executiveSummary": {
      "summary": "MediQueue would let Indian clinics coordinate appointments and walk-ins.",
      "mainOpportunity": "Shorten reception queues without replacing the clinic register.",
      "mainConcern": "Owners may see delays as a staffing issue.",
      "validationReadiness": "Ready for observation at a willing clinic."
    },
    "problemAnalysis": "Patients may wait often at peak periods. Compare register entries with observed delays and ask receptionists which delays they can control.",
    "marketAnalysis": "Interview local clinic associations in India about digital workflows. Estimate reachable practices using directories after verifying which clinics have reliable connectivity.",
    "customerAnalysis": "A small urban clinic owner may pay, while a receptionist handles changes. Confirm whether busy staff can switch from paper and who approves fees.",
    "competitiveAnalysis": "Booking tools compete directly and phone lists indirectly. Test a mixed queue for walk-ins because existing systems could copy reminders.",
    "revenueModelAnalysis": "A subscription needs repeat use. Compare paid pilot interest against onboarding and support costs per clinic.",
    "swotAnalysis": {
      "strengths": [
        "A shared queue can serve walk-ins."
      ],
      "weaknesses": [
        "Reception staff must keep the list current."
      ],
      "opportunities": [
        "Pilot at clinics with frequent afternoon delays."
      ],
      "threats": [
        "Existing practice software can add a queue view."
      ]
    },
    "risks": [
      {
        "category": "ADOPTION",
        "severity": "HIGH",
        "description": "Dual data entry",
        "reason": "A second list may slow staff.",
        "mitigation": "Test a paper replacement on one shift."
      },
      {
        "category": "REGULATORY",
        "severity": "HIGH",
        "description": "Patient privacy",
        "reason": "A visible queue may expose names.",
        "mitigation": "Use anonymous tickets and review local obligations."
      },
      {
        "category": "FINANCIAL",
        "severity": "MEDIUM",
        "description": "Costly support",
        "reason": "Small clinics may need onsite training.",
        "mitigation": "Measure staff setup time during a pilot."
      }
    ],
    "scoringCritique": [
      {
        "factor": "problemSeverity",
        "founderRating": 9,
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "potentialOverconfidence": "The longest wait may be atypical.",
        "missingInformation": "Peak and normal wait logs.",
        "validationMethod": "Observe clinic queues across shifts."
      },
      {
        "factor": "marketDemand",
        "founderRating": 8,
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "potentialOverconfidence": "Frustration may not drive demand.",
        "missingInformation": "Requests for a different workflow.",
        "validationMethod": "Ask clinic managers about past solution searches."
      },
      {
        "factor": "willingnessToPay",
        "founderRating": 7,
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "potentialOverconfidence": "Patient interest may not mean clinic budgets.",
        "missingInformation": "Spending authority.",
        "validationMethod": "Offer a paid trial to the owner."
      },
      {
        "factor": "competitiveDifferentiation",
        "founderRating": 6,
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "potentialOverconfidence": "A shared queue may be common.",
        "missingInformation": "Comparison against current tools.",
        "validationMethod": "Compare the receptionist workflow with a phone list."
      },
      {
        "factor": "technicalFeasibility",
        "founderRating": 8,
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "potentialOverconfidence": "WiFi may be unreliable.",
        "missingInformation": "Connectivity at the desk.",
        "validationMethod": "Prototype an offline ticket."
      },
      {
        "factor": "businessModelViability",
        "founderRating": 7,
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "potentialOverconfidence": "Support costs could dominate fees.",
        "missingInformation": "Onboarding time per site.",
        "validationMethod": "Track staff hours during a clinic pilot."
      },
      {
        "factor": "customerAccessibility",
        "founderRating": 6,
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "potentialOverconfidence": "Owners may be hard to reach.",
        "missingInformation": "Warm clinic introductions.",
        "validationMethod": "Measure replies to direct outreach."
      },
      {
        "factor": "executionReadiness",
        "founderRating": 7,
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "potentialOverconfidence": "The team may lack support capacity.",
        "missingInformation": "Owner for incident handling.",
        "validationMethod": "Rehearse a busy shift."
      }
    ],
    "assumptions": [
      {
        "statement": "Clinics would pay monthly.",
        "whyItMatters": "Fees fund support.",
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "evidenceMissing": "Owner commitment.",
        "validationExperiment": "Offer a paid trial.",
        "priority": "HIGH"
      },
      {
        "statement": "Staff can update a queue during rush hour.",
        "whyItMatters": "Delays break the experience.",
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "evidenceMissing": "A live trial.",
        "validationExperiment": "Observe a paper simulation.",
        "priority": "HIGH"
      },
      {
        "statement": "Patients will use ticket numbers.",
        "whyItMatters": "They must follow queue changes.",
        "evidenceAvailable": "FOUNDER_INPUT_ONLY",
        "evidenceMissing": "Comprehension tests.",
        "validationExperiment": "Test anonymous ticket signs.",
        "priority": "MEDIUM"
      }
    ],
    "validationRoadmap": {
      "immediate": {
        "action": "Interview receptionists about peak hours.",
        "experimentTarget": "Collect 5 recent incidents."
      },
      "firstWeek": {
        "action": "Pilot a manual queue.",
        "experimentTarget": "Finish 2 shifts without a missed ticket."
      },
      "firstMonth": {
        "action": "Offer a paid clinic trial.",
        "experimentTarget": "Seek 1 signed pilot."
      }
    },
    "aiVerdict": {
      "recommendation": "Validate clinic willingness to pay before building.",
      "reasoning": "A queue problem alone does not establish a paying buyer."
    },
    "limitations": [
      "Only founder input is available. No local market research has been performed."
    ]
  }
}
```

When processing, report, duration, finish time, error and usage are null. On failure the status becomes FAILED with a safe `errorCode` such as INVALID, TIMEOUT, BLOCKED or PROVIDER_LIMIT, and `report` stays null. Missing configuration fails before reservation. A representative actual response follows.

```json
{"status":503,"error":"Service Unavailable","message":"AI generation is disabled.","fieldErrors":{}}
```

A 429 from the **local** limit includes `Retry-After: 60`. A shared provider quota maps to 503. A saved analysis is always tied to the original rating source. There are no externally verified sources in this phase.

## Verify storage and reuse

Use the same terminal with the ID variable still set. These commands are read-only.

```bash
set -a
source .env
set +a
docker compose exec -T premisefold-db psql -X -v ON_ERROR_STOP=1 \
  -U "$DB_USERNAME" -d "$DB_NAME" -v id="${ID:?Set the evaluation UUID}" <<'SQL'
SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;
SELECT r.total_score, a.status, a.attempt_id, a.model_name, a.processing_duration_ms,
       jsonb_array_length(a.analysis_json->'scoringCritique') AS critiques
FROM validation_results r LEFT JOIN ai_analyses a ON r.id=a.validation_result_id
WHERE r.id=:'id';
SQL
```

A successful MediQueue result should show 75.0, COMPLETED and eight critiques. Record the attempt ID. Stop Java, then restart privately with AI disabled and repeat the GET. It must return the same attempt and sections. The automated wire test also counts calls. A GET alone cannot prove provider billing behavior.

## Postman

Use the [collection](postman/PremiseFold-Phase-II.postman_collection.json) and [environment](postman/PremiseFold-Local.postman_environment.json). The names preserve earlier import paths. Set `baseUrl` to the private backend, select PremiseFold Local and run in order. The saved evaluation populates `evaluationId`. The missing-ID test uses the disposable copy deleted earlier.

| aiMode | Instructions |
| --- | --- |
| off | Default. Exercises malformed and missing IDs and GET before generation. Skips successful-ID generation. |
| disabled | Only use against a server confirmed to have generation disabled. Expects a 503 for the main sample. |
| live | Explicitly authorizes sending the fictional sample to Gemini on an enabled server. Expects 201, GET 200 and replay 200 with the same attempt. One new generation job per collection run. |

Use a current runner supporting `pm.execution.skipRequest()`. Never add a Gemini key to Postman. Keep forwarding private. See [Codespaces connection steps](phase-2-api.md#postman-and-codespaces). The URL `127.0.0.1` on a different device refers to that device.

## Phase V handoff

1. Use `POST /evaluate` for a score view and keep `id`. Render the founder ratings, stored breakdown, deterministic score and classification immediately. Label them as heuristic.
2. GET the analysis on detail-page load. On 404 offer an explicit analyze action, showing what will be shared externally. Do not auto-POST on page load.
3. Disable repeated clicks during a POST. On 409 or a client timeout use a bounded series of GETs. Display an in-progress state for PROCESSING. Stop polling after a short interval and offer manual refresh. Stale work may require an explicit retry after the lease.
4. For FAILED show a safe error and a manual retry if appropriate. Leave scoring and history active on 429 or provider failure. Retry only after quota or configuration is resolved.
5. For COMPLETED label the report as saved AI interpretation, include its date and model, and render the summary and five analysis fields as text. Render SWOT lists, risk cards, eight critiques, assumptions, roadmap phases, verdict and limitations separately. Escape all data. Never inject HTML. The AI verdict cannot change the Java classification.
6. Before public deployment add authentication, per-evaluation ownership for every read/write/delete, server-side spending limits, shared per-user controls, consent and retention rules, HTTPS and appropriate browser request protections. Keep private ports until these exist.
