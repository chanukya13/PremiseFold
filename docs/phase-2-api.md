# PremiseFold HTTP API · v1

A founder supplies a startup profile and eight self-ratings. The service returns a repeatable, explainable assessment. Data lives only for the request. No API key, database or external AI service is used. The examples below are fictional.

## Connect

In the project root run `mvn spring-boot:run`. Leave that terminal open. In another Bash terminal at the project root set the base URL once.

```bash
BASE=http://127.0.0.1:8080
```

The server binds to loopback. A different `PORT` value requires the same change to `BASE`. Use `Accept: application/json` for JSON responses. GET requests need no body or Content-Type. For POST send `Content-Type: application/json` and a single UTF-8 JSON object. Curl's data option selects POST. The `-i` flag includes the status and headers.

The URL version covers the public contract. The separate `methodologyVersion` identifies the scoring rubric. Use the criteria keys verbatim and keep input order independent of display order.

## GET /api/v1/health

Checks that the web process can serve JSON. A successful response is HTTP 200. No credentials, machine details or dependency reports are included. An unsupported POST returns 405. A mistyped path returns 404.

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

Computes one evaluation synchronously. HTTP 200 returns the result. The API creates no stored resource. Validation and parsing failures return 400. An unsupported content type returns 415. A GET on this route returns 405 with an `Allow` header.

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

```bash
curl -i -H 'Accept: application/json' -H 'Content-Type: application/json' \
  --data-binary @src/test/resources/mediqueue.json "$BASE/api/v1/validation/evaluate"
```

### Successful response

The following object was captured from the running service and formatted for readability.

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

Each breakdown row contains the stable input key, a display label, the founder's rating, the maximum point weight and the earned points. The two extreme keys rank raw ratings. The category is a display string. Keep the source and limitations visible alongside the score in future screens.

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
| Unexpected implementation failure | 500 | Generic error with empty field details. Investigate server logs. |

```bash
curl -i "$BASE/api/v1/absent"
curl -i "$BASE/api/v1/validation/evaluate"
curl -i -H 'Content-Type: text/plain' --data '{}' "$BASE/api/v1/validation/evaluate"
```

The 500 contract is verified through an isolated test failure. Production code contains no failure-triggering route.

```json
{
  "status": 500,
  "error": "Internal Server Error",
  "message": "Unable to process this request.",
  "fieldErrors": {}
}
```

## Postman and Codespaces

1. Import [the collection](postman/PremiseFold-Phase-II.postman_collection.json) and [the local environment](postman/PremiseFold-Local.postman_environment.json). Select **PremiseFold Local**. The only environment value is `baseUrl`, with no trailing slash.
2. Start with **Health check**, press **Send** and inspect the status, time, JSON and test results. Then run the criteria and MediQueue requests. The collection also checks expected failures. The invalid cases succeed as tests when their response matches the expected error.
3. In Codespaces, curl inside the same machine works directly with the loopback address. For a browser open the **Ports** tab, choose **Forward a Port** if 8080 is absent, enter the running port, keep **Visibility** set to **Private** and copy the forwarded address. No public access is required.
4. On a desktop with local port forwarding, use the actual forwarded localhost port. For a remote Postman client, use the forwarded HTTPS origin as `baseUrl` only when authorized. GitHub's private port proxy requires authentication outside the signed-in browser. Follow [GitHub's private port instructions](https://docs.github.com/en/codespaces/developing-in-a-codespace/forwarding-ports-in-your-codespace#using-postman-to-access-a-forwarded-port) for the `X-GitHub-Token` header. Limit it to the verified private forwarded host and keep it in a local secret store. Never save a token to this collection, the shared environment or Git. The Codespaces session token changes after restart. When in doubt use the Codespaces terminal.
5. Use a future frontend on the same origin or plan explicit cross-origin rules in a later phase. There is no broad CORS policy or end-user authentication in this version.
