# PremiseFold HTTP API · v1 · Phase IV

A founder supplies a startup profile and eight self-ratings. The service returns a repeatable, explainable assessment. Each successful evaluation POST stores a private evaluation in PostgreSQL. There is no user authentication or ownership check. Restrict access to the developer. The examples below are fictional.

See the [AI analysis API](phase-4-api.md) for `POST` and `GET /api/v1/validation/{id}/ai-analysis`, safe retry behavior, private setup and the client contract. No Gemini request occurs during scoring.

## Connect

Start [PostgreSQL and export the environment](phase-3-database.md#terminal-1). In the project root run `mvn spring-boot:run`. Leave that terminal open. In another Bash terminal at the project root set the base URL once.

```bash
BASE=http://127.0.0.1:8080
```

The server binds to loopback. A different `PORT` value requires the same change to `BASE`. Use `Accept: application/json` for JSON responses. GET requests need no body or Content-Type. For POST send `Content-Type: application/json` and a single UTF-8 JSON object. Curl's data option selects POST. The `-i` flag includes the status and headers.

The URL version covers the public contract. The separate `methodologyVersion` identifies the scoring rubric. Use the criteria keys verbatim and keep input order independent of display order.

## GET /api/v1/health

Checks that the web process can serve JSON. A successful response is HTTP 200. It does not probe the database. During an observed database outage health still returned 200 while a saved evaluation returned 503. A successful history query exercises the database. An unsupported POST returns 405. A mistyped path returns 404.

```bash
curl -i -H 'Accept: application/json' "$BASE/api/v1/health"
```

```json
{
  "status": "UP",
  "application": "PremiseFold"
}
```

## GET /api/v1/validation/criteria

Use this response to construct the eight rating controls. It reads the same factor definitions, limits and ordered classification cutoffs used by the Java domain. HTTP 200 returns the object below. Wrong paths and verbs return 404 and 405 respectively.

```bash
curl -i -H 'Accept: application/json' "$BASE/api/v1/validation/criteria"
```

```json
{
  "methodologyVersion": "1.0",
  "minRating": 0,
  "maxRating": 10,
  "formula": "Sum (whole rating / 10.0) x weight for all factors.",
  "classificationRule": "Select the first minimumScore at or below the unrounded score.",
  "factors": [
    {"key": "problemSeverity", "label": "Problem severity", "weight": 20},
    {"key": "marketDemand", "label": "Market demand", "weight": 20},
    {"key": "willingnessToPay", "label": "Willingness to pay", "weight": 15},
    {"key": "competitiveDifferentiation", "label": "Competitive differentiation", "weight": 15},
    {"key": "technicalFeasibility", "label": "Technical feasibility", "weight": 10},
    {"key": "businessModelViability", "label": "Business model viability", "weight": 10},
    {"key": "customerAccessibility", "label": "Customer accessibility", "weight": 5},
    {"key": "executionReadiness", "label": "Execution readiness", "weight": 5}
  ],
  "classifications": [
    {
      "minimumScore": 80,
      "classification": "Strong candidate for further market validation"
    },
    {
      "minimumScore": 60,
      "classification": "Promising but requires improvement"
    },
    {
      "minimumScore": 0,
      "classification": "Reconsider key assumptions"
    }
  ],
  "limitations": "Founder ratings are unverified. This heuristic does not predict startup success."
}
```

The first factor contributes up to 20 points. A 9 earns 18. Weights are percentages and sum to 100. The engine accumulates integer tenths, divides once and classifies the unrounded score. Scores of 80 and 60 enter the higher of their adjacent bands. Two factors with equal raw ratings keep the earlier factor in this list for the strongest or weakest label.

## POST /api/v1/validation/evaluate

Computes and saves a new evaluation synchronously. HTTP 200 retains Phase II compatibility. Each successful submission gets a new UUID, even when the name and ratings are identical. A retry after an uncertain network result may create another snapshot. Check history first. Validation and parsing failures return 400. An unsupported content type returns 415. A GET on this route returns 405 with an `Allow` header.

### Request

The [exact test fixture](../src/test/resources/mediqueue.json) includes the industry required by the existing model. Every field below is mandatory. Country is context only. The system does not infer ratings from descriptions.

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

| Field | Accepted value |
| --- | --- |
| `startupName` | Nonblank string up to 120 characters |
| `problem`, `solution` | Each a nonblank string up to 2,000 characters |
| `targetCustomers`, `revenueModel` | Each a nonblank string up to 500 characters |
| `country`, `industry` | Each a nonblank string up to 100 characters |
| `ratings` | Object containing exactly the eight case-sensitive keys shown above |
| Each rating | A whole JSON number, 0 to 10 inclusive. Zero is a real answer. Strings, booleans, null, fractions, decimal tokens such as 7.0 and scientific notation are rejected. |

String lengths follow Java string length in UTF-16 code units. Omitted, null, blank or whitespace-only required fields fail validation. Unknown fields, duplicate keys, additional JSON documents and non-finite input are invalid. Rejected values are never replaced with defaults.

### Save and capture the ID

Use Bash, curl and Python 3 for these examples. Keep all commands in the same terminal. The command sets ROOT and ID and prints the response. The initial BASE assignment is in [Connect](#connect). Check that the command succeeds before continuing.

```bash
ROOT="$BASE/api/v1/validation"
example=$(curl -fsS -H 'Content-Type: application/json' \
  --data-binary @src/test/resources/mediqueue.json "$ROOT/evaluate") &&
ID=$(printf '%s' "$example" | python3 -c 'import json,sys,uuid; print(uuid.UUID(json.load(sys.stdin)["id"]))') &&
printf '%s\n' "$example" "$ID"
```

### Successful response

This example came from a live request to the isolated verification server. Use your own ID and timestamp.

```json
{
  "id": "f6de635d-d235-4bc3-bd52-3ae57ccfabb3",
  "createdAt": "2026-12-17T05:09:08.751969Z",
  "startupName": "MediQueue",
  "problem": "Patients experience long waiting times at clinics.",
  "solution": "A digital appointment booking and queue management platform.",
  "targetCustomers": "Small and medium-sized clinics",
  "country": "India",
  "industry": "Healthcare software",
  "revenueModel": "Monthly subscription paid by clinics.",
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

The existing fields retain their types and meanings. New fields are the UUID `id`, UTC ISO 8601 `createdAt`, and the original problem, solution, targetCustomers, country, industry and revenueModel. The startup name stays at the top level. The original full classification string stays intact. Render each row's key, label, whole rating, maximum weight and earned points in order. Display the unverified source and limitations alongside the score. Never treat a self-rating as independent evidence.

## GET /api/v1/validation/{id}

Supply a canonical 8-4-4-4-12 UUID from the POST. No body is needed. HTTP 200 returns the [same full response](#successful-response), including the stored breakdown and methodology. Invalid UUIDs return 400 with `fieldErrors.id`. A valid UUID with no matching snapshot returns 404. Fetching does not rescore.

```bash
curl -i -H 'Accept: application/json' "$ROOT/$ID"
```

## GET /api/v1/validation/history

Pass optional `page` (zero-based integer, default 0) and `size` (1 through 50, default 10) in the query string. No body is needed. The offset must fit a signed 32-bit integer. Sort order is creation instant descending, then UUID descending. Use HTTP 200, including empty pages with an empty items array. Invalid ranges or nonnumeric values produce 400 with the affected field. Pagination metadata describes the matching dataset. Page contents can shift between requests if another evaluation arrives.

```bash
curl -i -H 'Accept: application/json' "$ROOT/history?page=0&size=1"
```

The first page in an isolated run with one saved evaluation was as follows.

```json
{
  "items": [
    {
      "id": "f6de635d-d235-4bc3-bd52-3ae57ccfabb3",
      "startupName": "MediQueue",
      "score": 75.0,
      "classification": "Promising but requires improvement",
      "createdAt": "2026-12-17T05:09:08.751969Z"
    }
  ],
  "page": 0,
  "size": 1,
  "totalElements": 1,
  "totalPages": 1
}
```

The summary contains no profile descriptions or breakdown. Use its ID to request full details.

## DELETE /api/v1/validation/{id}

This destructive operation removes a result, its factors, its AI analysis if present and its exclusive startup snapshot. No body is required. Success returns 204 with an empty body. Do not parse JSON for a 204. Invalid IDs return 400. A missing or already deleted UUID returns 404. Never use a real evaluation as a deletion test.

The following block creates a separate disposable record and checks that its ID differs from the first. The last two GETs should produce 404 and 200 respectively. The first evaluation is retained.

```bash
copy=$(curl -fsS -H 'Content-Type: application/json' \
  --data-binary @src/test/resources/mediqueue.json "$ROOT/evaluate") &&
DISPOSABLE=$(printf '%s' "$copy" | python3 -c 'import json,sys,uuid; print(uuid.UUID(json.load(sys.stdin)["id"]))') &&
test -n "$ID" && test "$DISPOSABLE" != "$ID" &&
curl -i -X DELETE "$ROOT/$DISPOSABLE"
curl -i "$ROOT/$DISPOSABLE"
curl -i "$ROOT/$ID"
```

### Invalid identifiers and pagination

```bash
curl -i "$ROOT/invalid-id"
curl -i "$ROOT/history?page=-1&size=10"
curl -i "$ROOT/history?page=0&size=51"
```

Example for a deleted evaluation

```json
{"status":404,"error":"Not Found","message":"Saved evaluation not found.","fieldErrors":{}}
```

Example for an oversized page

```json
{"status":400,"error":"Bad Request","message":"Request validation failed.","fieldErrors":{"size":"Choose a size from 1 to 50."}}
```

## Error contract

Every handled error has a numeric HTTP `status`, a short `error` title, a human-readable `message` and a `fieldErrors` object. Render errors by key, such as `ratings.marketDemand`. Use the `body` key or a form-level message when no input can be isolated. Some failures stop at the first offending value. The examples use the server's English messages. Clients should use status and keys for decisions.

### Invalid rating

The following Bash command sends a modified copy of the fixture. It leaves the source file unchanged.

```bash
sed 's/"marketDemand": 8/"marketDemand": 11/' src/test/resources/mediqueue.json | \
  curl -i -H 'Content-Type: application/json' --data-binary @- "$BASE/api/v1/validation/evaluate"
```

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Request validation failed.",
  "fieldErrors": {
    "ratings.marketDemand": "must be less than or equal to 10"
  }
}
```

### Malformed body

```bash
curl -i -H 'Content-Type: application/json' --data-binary '{"startupName":' \
  "$BASE/api/v1/validation/evaluate"
```

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Request validation failed.",
  "fieldErrors": {
    "body": "Check the JSON syntax, field names and value types."
  }
}
```

### Other errors

| Scenario | HTTP status | Example correction or response |
| --- | ---: | --- |
| Body missing or null | 400 | `body` asks for a JSON request body. |
| Fraction, e.g. 3.5 | 400 | `ratings.marketDemand` asks for a whole JSON number. |
| Required factor omitted | 400 | A key such as `ratings.executionReadiness` identifies the missing input. |
| Extra factor | 400 | `ratings.virality` identifies the unknown key. |
| `GET /api/v1/absent` | 404 | Check the path and version. |
| `GET /api/v1/validation/evaluate` | 405 | Use POST. |
| Nonempty JSON submitted as plain text or without a media type | 415 | Send `Content-Type: application/json`. |
| Stored key or reference conflict | 409 | The operation conflicts with stored data. Repeated startup names are allowed. |
| Storage connection unavailable | 503 | Storage is temporarily unavailable. Check PostgreSQL before retrying a read. |
| Unexpected persistence failure | 500 | Unable to complete the storage operation. Check private logs. |
| Unexpected implementation failure | 500 | Generic error with empty field details. Investigate server logs. |

```bash
curl -i "$BASE/api/v1/absent"
curl -i "$BASE/api/v1/validation/evaluate"
curl -i -H 'Content-Type: text/plain' --data '{}' "$BASE/api/v1/validation/evaluate"
```

The 500 contract was verified with both an isolated service failure and a real test-only database check violation. A stopped PostgreSQL process returned the following 503 body. A write can fail after a network interruption without a definitive client-side outcome. Avoid blind retries.

```json
{
  "status": 503,
  "error": "Service Unavailable",
  "message": "Storage is temporarily unavailable.",
  "fieldErrors": {}
}
```

Example for an unexpected programming error

```json
{
  "status": 500,
  "error": "Internal Server Error",
  "message": "Unable to process this request.",
  "fieldErrors": {}
}
```

## Postman and Codespaces

1. Keep `aiMode` at `off` for routine testing. Import [the collection](postman/PremiseFold-Phase-II.postman_collection.json) and [the local environment](postman/PremiseFold-Local.postman_environment.json). Select **PremiseFold Local**. The imported Phase IV collection keeps its previous filename. Set `baseUrl` with no trailing slash and leave `evaluationId` empty until the first successful POST.
2. Start with **Health check**, press **Send** and inspect the status, time, JSON and test results. Then run the criteria and MediQueue requests. Run the full collection in order. It saves the main evaluationId, checks history, creates a second disposable copy and deletes only that copy using a run-local ID. The original remains in history after the run. To exercise deletion, use the collection runner. The collection also checks expected failures. The invalid cases succeed as tests when their response matches the expected error.
3. In Codespaces, curl inside the same machine works directly with the loopback address. For a browser open the **Ports** tab, choose **Forward a Port** if 8080 is absent, enter the running port, keep **Visibility** set to **Private** and copy the forwarded address. No public access is required.
4. On a desktop with local port forwarding, use the actual forwarded localhost port. For a remote Postman client, use the forwarded HTTPS origin as `baseUrl` only when authorized. GitHub's private port proxy requires authentication outside the signed-in browser. Follow [GitHub's private port instructions](https://docs.github.com/en/codespaces/developing-in-a-codespace/forwarding-ports-in-your-codespace#using-postman-to-access-a-forwarded-port) for the `X-GitHub-Token` header. Limit it to the verified private forwarded host and keep it in a local secret store. Never save a token to this collection, the shared environment or Git. The Codespaces session token changes after restart. When in doubt use the Codespaces terminal.
5. Use a future frontend on the same origin or plan explicit cross-origin rules in a later phase. There is no broad CORS policy or end-user authentication in this version.
