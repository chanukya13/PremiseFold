# Learn the AI layer using MediQueue

[Code walkthrough](phase-4-code-explanation.md) · [Debugger trace](phase-4-architecture.md#debugger-trace-of-mediqueue) · [Run a private test](phase-4-api.md)

Imagine the founder rates willingness to pay at seven. Java gives this 10.5 points because its weight is fifteen. That calculation says nothing about whether a clinic owner has offered to pay. A useful AI critique identifies the buyer, asks what budget they control and proposes a paid pilot. Only a real experiment can produce that evidence.

## Where information comes from

| Concept | Meaning and purpose | How it applies to PremiseFold |
| --- | --- | --- |
| Artificial intelligence | Systems infer patterns or suggest actions from input. Use them for judgments that are expensive to express as exhaustive rules. | The optional analysis surfaces hypotheses. The arithmetic in ScoringEngine remains ordinary Java. |
| Generative AI | A trained model generates new content from context. | Gemini writes a proposed critique and experiments. A generation is a draft to check, not independent evidence. |
| Large language model | A model learns relationships among tokens. At inference it predicts a continuation subject to context and constraints. | The provider handles language generation. We run no model or training process on the Java host. |
| Gemini | Google's family of models and APIs. A model ID selects one variant. | GeminiSettings selects `gemini-3.5-flash-lite` by default for bounded text analysis. An account may lack access. |
| Model versus application | A model supplies candidate content. An application controls the workflow, trusted data, permissions and persistence. | PremiseFold owns the saved UUID, approved ratings, validation, decisions to call Google and response layout. Gemini has no database tools. |
| Model inference | Running trained weights to produce an answer without changing the weights. | Generating a new report requests inference. Retrieving the stored JSONB does not train or query the model. |
| API-based inference | A network call lets another system host the model. It adds latency, cost and availability risks. | GeminiClient sends selected fields to Google. AiAnalysisStore releases the database connection during that wait. |
| API key | A credential identifies an authorized project to the provider. Its use may consume quota or money. | The backend gets GEMINI_API_KEY from its environment. A browser or Postman calls our server without receiving that credential. |
| SDK | A library wraps protocol details in Java methods and types. | The Google Gen AI SDK builds a generateContent request and exposes candidates, finish reasons and usage. Our code still checks failures and validates content. |

## What a request contains

| Concept | Meaning and purpose | Project decision |
| --- | --- | --- |
| System instructions | Higher-priority directions set the task, content boundaries and output style. | The versioned [template](../src/main/resources/prompts/startup-analysis-v2.txt) asks for a skeptical review. It never interpolates a founder's instructions. |
| User prompt | Data supplied for this particular request. | StartupAnalysisPrompt.build creates one user-role JSON string containing the profile, scoring snapshot and an explicit missing-evidence marker. |
| Prompt engineering | Design and test directions and examples that elicit the intended work. | Ask about payer versus end user, indirect alternatives, adoption and measurable experiments. Bump the template version when meaning changes. |
| Context window | The model can consider a finite amount of information at a time. More text also consumes budget. | Send only one saved evaluation, not the database history, server logs or conversations. The existing request DTO limits each founder field. |
| Input tokens | Tokenized pieces of instructions and input. Token counts are not character counts. | Use promptTokenCount from usageMetadata when available. The absence of a counter is different from zero cost. |
| Output tokens | Generated pieces of text. Some models also report internal thinking usage. | Bound generation with maxOutputTokens, store candidate and thinking counts separately, and reject MAX_TOKENS finishes. |
| Temperature | A sampling control that changes the distribution used for the next token, when supported. | The client deliberately leaves it unset. Adjusting sampling would not make a score authoritative or guarantee reproducibility. |
| Structured output | Constrained generation asks the model to emit data in a machine-readable shape. | GenerateContentConfig sets application/json and a JSON schema. This reduces parsing ambiguity while local validation remains necessary. |
| JSON Schema | A contract lists properties, required fields, types and choices. A provider can reject a very complex contract. | The [v2 contract](../src/main/resources/prompts/startup-analysis-schema-v2.json) requires thirteen sections. Local Java validation enforces array lengths and compares all eight critiques with the stored ratings. |

## Trust and quality

| Concept | Meaning and purpose | Project decision |
| --- | --- | --- |
| Hallucination | Plausible text can assert unsupported facts. | The prompt forbids invented research. ReportValidator rejects links, obvious numeric claims and markup. Plausible false prose can pass, so human review is essential. |
| Prompt injection | Untrusted text tries to change the task or leak information. | A fake instruction in problem stays in a JSON value. No secrets, system actions or tools are available to the model. Separation protects structure but cannot prove that the model ignores every instruction. |
| Model limitations | The provider may be wrong, incomplete, biased, blocked or unavailable. | Clearly label limitations and keep scoring and cached reads available. Local regulations and purchasing practices require verification. |
| Grounding | Tie claims to explicit sources so the reader can check them. | We anchor critiques to saved founder inputs. There is no web grounding, live competitor research, market dataset or citation service. Treat all market claims as hypotheses. |
| AI response validation | Check shape and business invariants before accepting generated content. | Check candidate status, strict Jackson parsing, list sizes, unsafe text, exact rating pairs and measurable roadmap targets. The report cannot write to validation_results. |
| AI evaluation | Compare outputs against criteria on representative examples. | Use the [quality worksheet](phase-4-quality.md) to assess usefulness and factual restraint. Contract tests alone cannot establish quality. |
| Deterministic versus probabilistic systems | Fixed arithmetic yields the same score on the same inputs. Generated interpretations can differ. | MediQueue consistently gets 75.0. UUIDs and timestamps differ per submission. Cache the first validated analysis for a given ID so a refresh is stable. |

## Reliability and deferred techniques

| Concept | Meaning and purpose | Project decision |
| --- | --- | --- |
| Rate limits | Bound the frequency of requests or tokens over an interval. | GenerationLimit admits five new attempts per rolling minute per process. Provider limits are separate and shared by the Google project. |
| API quotas | Account or project allowances may be time-, usage- or billing-dependent. | A provider 429 maps to an unavailable service for the user. An immediate retry could spend or fail again. Review AI Studio. |
| Retry mechanism | Repeat a failed request when a temporary fault is likely to clear. | GeminiRetry permits two additional tries only for selected upstream errors. Invalid credentials and validation failures require a corrective action. |
| Exponential backoff and jitter | Increase the delay between attempts and add randomness to avoid synchronized bursts. | Wait 250 then 500 ms plus a small random delay, honoring short provider hints. Long hints end the request. Test the actual HTTP count, including retries hidden by libraries. |
| Retrieval-augmented generation | Search a curated collection for material relevant to a question, then supply the selected material to the model. | No vetted corpus exists here. Fetching the exact evaluation by primary key is sufficient. Adding search without trustworthy documents would add cost with no verified information. |
| Vector database | Index representations of meaning for similarity search across large collections. | The caller knows the evaluation ID. A PostgreSQL primary key gives an exact lookup without embeddings or extra infrastructure. |
| Fine-tuning | Update model weights from curated examples to specialize behavior. | There are no labeled outcomes or training data. Improve the template, schema and evaluation set before considering training. |
| AI agent | A model steers a loop that chooses actions or tools to accomplish a goal. | Java owns a single predefined workflow. HTTP retries and input checks are ordinary control flow. No autonomous tools, agent framework or queue are needed. |

## How to study this later

Start with a single rating and follow its value. In ValidationService.find inspect the saved breakdown. In StartupAnalysisPrompt.build find willingnessToPay. In ReportValidator.parse watch the map entry disappear only after a matching rating. In AiAnalysisStore.finish inspect the report and the attempt ID. A changed Java score, a misleading interpretation and a missing HTTP response lead to three different places to debug.
