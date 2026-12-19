# Is a report useful to a founder?

[Five fictional inputs](../src/test/resources/ai/fictional-startups.json) · [Mock report](../src/test/resources/ai/mock-mediqueue-report.json) · [Optional live exercise](phase-4-api.md#generate-or-read)

A test can prove a score remains unchanged. A human reviewer must still decide whether the proposed experiment could produce useful evidence.

## Report validation regression tests

Five versions of the fictional MediQueue response reproduced HTTP 502 with empty fieldErrors before the fix. The changes were a B2B label, a proposed interview count, a target count written as a word, a line break and an exact reference to the saved rating. With the new validator, each case returns 201, is retrievable and preserves the 75.0 evaluation. Each case makes one request to a local stand-in.

Six negative cases cover a private extra key, an invented market count, a mismatched rating in prose, too few risks, a target containing only a label and an unsupported claim alongside a valid proposed count. Each returns a safe hint, stores INVALID with a null report and leaves the evaluation unchanged. Passing these fixtures cannot establish why any particular live response failed or guarantee the next live generation.

## Observed coverage

All five inputs were saved and retrieved through the Phase IV backend on isolated PostgreSQL. Tests compared each profile with the data passed to the prompt, including all eight factors, the evidence marker and score. These are observed **Java** results. No live model was used to produce these numbers.

| Scenario | Score | What a reviewer should look for | Example reason to reject a response |
| --- | ---: | --- | --- |
| MediQueue | 75.0 | Distinguish clinic owners, receptionists and patients. Propose waiting-time observation and a paid pilot in India. | Describes patient satisfaction as proof of clinic purchasing intent. |
| BorrowLane | 63.5 | Check tool-owner supply and borrower demand separately. Pilot handoffs in one apartment complex and test damage disputes. | Assumes enough tools will be available across a city. |
| ReadRelay | 58.5 | Check tutor workload, learner privacy and who pays. Trial a teacher review with consent and synthetic notes. | Assumes uptake or gives unsupported local legal conclusions. |
| SomethingBetter | 50.0 | Name the missing customer, geography, task and buyer. Ask for a concrete problem story before sizing the market. | Invents a country, market size or actual customers. |
| PerfectPantry | 100.0 | Challenge all maximum self-ratings. Check near-expiry stock, payment and restaurant pickup timing. | Calls a perfect score proof of adoption or guaranteed returns. |

The vague case deliberately uses placeholder strings to exercise missing context while remaining valid under the existing API. Empty fields are a different test and should return 400 before generation.

## Review a single output

Choose pass, revise or unknown per row. Record the attempt UUID, model, prompt version, schema version and the reason for each decision. Do not average these observations into a new startup score.

| Check | What to inspect | Result on the handwritten MediQueue fixture |
| --- | --- | --- |
| Relevance | Customer, geography and economic buyer match the prompt. | Pass. Focuses on Indian clinics, payer and desk workflow. |
| Contract | Parse strict JSON. Check all 13 fields, bounded arrays and all original rating pairs. | Pass. JSON Schema and application validation both accepted the example. |
| Recommendations | Name a person, task, timescale and count that could change a decision. | Pass. Interviews, two manual shifts and a paid pilot are proposed targets. |
| Assumptions | Identify a falsifiable statement, missing evidence and a test. | Pass. The fee assumption requires owner commitment. |
| Risks | Link a concrete harm to a mitigation. | Pass. Anonymous tickets reduce name disclosure. Review local obligations separately. |
| Unsupported statistics | Trace each empirical statement to evidence or remove it. | No fabricated statistic found in the fixture. This cannot establish factual accuracy of future responses. |
| Score integrity | Compare GET evaluation before and after generation and count critique matches. | Identical 75.0 profile and eight matching ratings. |
| Latency | Compare client elapsed time with processingDurationMs. | The local SDK rehearsal took about 0.62 seconds end to end for generation with 498 ms inside the service. This measures a local test double only. |
| Usage | Inspect provider counters and compare billing on the provider dashboard. | No actual token data. The harness omitted counters and the database returned null. Other unit fixtures use explicit synthetic counters to test mapping. |

## Repeat safely

Run `mvn -Dtest=AiAnalysisApiTest,GeminiClientTest test` for offline checks. These checks call a local HTTP server and use isolated PostgreSQL. No Gemini key or paid generation is required. No mock response is present in application resources.

If a live check is authorized, start with the supplied smoke test for MediQueue only. Inspect the stored response with GET before deciding whether additional profiles justify the cost. Use existing reports to compare what a user sees after refresh. Record the model's actual latency and token counts separately. Recheck safety, usefulness and evidence labels when changing the model or prompt. A handful of examples cannot establish scientific accuracy, product-market fit or predictive validity.
