# PremiseFold · Phase V frontend

The private React workspace lives in [frontend](../frontend). Spring Boot still owns scoring, persistence and calls to Gemini. The browser uses a relative API path so the same code works when you open a forwarded Codespaces address on a phone.

## Start or resume

Use the existing checkout of `phase-2-spring-boot`. Open **File → Open Folder → /workspaces/PremiseFold** in VS Code. A terminal and the Explorer can point at different folders. A separate `codespaces-blank` checkout may show unrelated changes. Leave those alone.

Use JDK 21, Maven, Docker Compose, Node 24 and npm 11. Keep your existing private repository-root `.env`. For a first database, follow [the database instructions](../README.md#start-the-database-and-api). The frontend has no secrets.

For a Linux Codespace with dependencies installed, use [the workspace launcher](../README.md#run-the-website-in-the-existing-codespace). Run `bash scripts/website.sh --gemini` from the project root when starting or resuming. The launcher waits for PostgreSQL and Spring, then checks history through Vite. Its private logs are in `${XDG_CACHE_HOME:-$HOME/.cache}/premisefold/`. Use `bash scripts/website.sh status` to check service availability. To change the backend mode, stop the background servers with `bash scripts/website.sh stop` first.

### Optional foreground development

**Terminal 1** runs Spring with retrieval and scoring available even when generation is disabled.

```bash
cd /workspaces/PremiseFold
git status -sb
node --version
PORT=8081 bash scripts/start-local.sh
```

Wait for `Started PremiseFoldApplication`. To enable new Gemini requests, stop that process in its terminal with Ctrl+C and use `PORT=8081 bash scripts/start-local.sh --gemini`. Use the hidden prompt if the key is absent. Never paste a secret as part of a command, in chat or in a frontend variable. Both startup modes can retrieve a previously saved report.

**Terminal 2** runs the browser app.

```bash
cd /workspaces/PremiseFold
curl -fsS http://127.0.0.1:8081/api/v1/health
npm --prefix frontend ci
npm --prefix frontend run dev
```

In **Ports**, locate 5173, check **Private** and choose **Open in Browser**. A phone can use the forwarded HTTPS URL while signed into the owning GitHub account. On a local development machine the address is http://127.0.0.1:5173. Leave the two terminals running. To restart after a stop, repeat the launcher and dev commands. Only repeat `npm ci` after the lockfile changes or when dependencies are absent. The lockfile pins the dependency graph.

If the backend is already listening on a different port, check its health first, then set `API_PORT=8080 npm --prefix frontend run dev` for port 8080. Alternatively copy [frontend/.env.example](../frontend/.env.example) to `frontend/.env` and set only `API_PORT`. Restart Vite after a change. Keep Spring and PostgreSQL private. Opening the private website is enough.

## Quick demonstration

1. Open the landing page. **Sample report** shows a fictional clinic startup. Opening the page scores the sample without creating an evaluation. **Explore methodology** shows the weights, classification boundaries and worked example.
2. Open **Dashboard → Validation history** and choose an existing MediQueue evaluation with a completed report. The charts and score use the stored snapshot. **View AI analysis** retrieves the saved report. Navigate to Assumptions, Risks, Experiments and Verdict. Reloading is safe.
3. To demonstrate a new evaluation, choose **New validation**. Use [the sample founder input](../src/test/resources/mediqueue.json) or a different fictional idea. Complete all seven fields and eight ratings. Selecting zero counts. Review and edit an answer. **Submit validation** creates one new database record. The MediQueue example scores 75/100 and falls in “Promising but requires improvement”.
4. A new evaluation gets its own UUID, even if you use the same startup name. AI history is specific to that UUID. **Generate AI analysis** opens the disclosure. **Cancel** sends nothing. **Send to Gemini** can use provider quota and requires server configuration. Use the existing report to demonstrate analysis without another generation.
5. Open **Settings** to switch between system, light and dark modes and reduce motion. Only these preferences persist on the device. **Reset preferences** removes them. Unsaved form edits survive the wizard's Back and Edit buttons but disappear if you leave the page or reload it.

## Design and dependencies

| Choice | Purpose |
| --- | --- |
| React and TypeScript | Reusable views with checked component and API types. Vite and its React plugin provide the dev server and production build. |
| React Router | Deep links carry the saved evaluation ID. Query parameter `page` preserves the current history page. |
| Fetch and TanStack Query | Same-origin HTTP, cancellation of stale reads, in-memory query caching, refresh and scoped mutation state. No second API server. |
| React Hook Form, Zod and the resolver | Preserve form fields between steps, validate the Java DTO constraints, parse server responses and surface errors. Spring is the final authority. |
| Tailwind CSS and its Vite plugin, local CSS tokens | Layout utilities and a consistent theme, with semantic colors, responsive breakpoints, focus styles and reduced motion. Native radio groups, dialogs and disclosure elements keep keyboard interactions straightforward. |
| Inter variable and Lucide React | Self-hosted typography and one icon family. No remote fonts or analytics. |
| Recharts and its React peer react-is | Lazy-loaded radar chart. The score ring uses SVG and the contribution bars use the table's numbers. |
| Vitest, jsdom, Testing Library and Playwright | Component behavior, user interaction tests and actual Chromium navigation through the private proxy. |

## Request flow

```mermaid
sequenceDiagram
    actor F as Founder
    participant W as React
    participant S as Spring
    participant D as PostgreSQL
    participant G as Gemini
    W->>S: GET criteria and example
    S-->>W: Java rules and sample
    F->>W: Review and submit
    W->>S: POST evaluate
    S->>D: Save score and rows
    S-->>W: UUID and result
    W->>S: GET evaluation and AI state
    S->>D: Read saved data
    D-->>S: Result and optional report
    S-->>W: Saved state
    alt Report exists
        W-->>F: View saved analysis
    else Founder confirms sharing
        W->>S: Recheck then POST if needed
        S->>D: Claim attempt
        S->>G: Request business analysis
        G-->>S: Candidate
        S->>D: Save validated report or failure
        S-->>W: Report or safe error
    end
```

The [Vite configuration](../frontend/vite.config.ts) proxies `/api/v1/` to loopback and limits additional hosts to the active Codespaces address. The Java API binds to 127.0.0.1. A deployed build would need a private same-origin reverse proxy routing the API to Spring and other routes to the static files, falling back to `index.html` for deep links. Vite preview is for local checks. Authentication, record ownership and abuse controls must precede a public release.

| Under /api/v1 | View and behavior |
| --- | --- |
| GET /health | Dashboard liveness status. |
| GET /health/ready | Settings checks the database connection and local Gemini configuration. It cannot verify provider availability, credentials or remaining quota. |
| GET /validation/criteria | Questionnaire, landing factors and methodology. Server key, label, weight, range and ordered bands are authoritative. |
| GET /validation/example | New read-only worked example. Uses [MediQueue.example](../src/main/java/com/premisefold/model/MediQueue.java) and the unchanged engine. No ID, timestamp, write, AI call or lookup of a user's data. |
| POST /validation/evaluate | Receives the seven text fields and integer ratings keyed by factor. Returns the saved UUID and snapshot. |
| GET /validation/{id} | Restores the profile, raw ratings, weights, contributions, score, category, strongest and weakest factors, limitations and methodology version. |
| GET /validation/history?page=0&size=6 | Six rows per page. The dashboard asks for four rows and uses totalElements and the first saved evaluation. No global AI count, filtering or search is inferred from partial data. |
| DELETE /validation/{id} | Permanent deletion after explicit confirmation. On 204 remove related cached details and reload history. |
| GET /validation/{id}/ai-analysis | Read-only retrieval. A 404 on an otherwise valid saved evaluation means no analysis. Other errors show a retry for the read. |
| POST /validation/{id}/ai-analysis | Optional explicit request after disclosure. Spring handles provider configuration, quotas, validation and storage. |

## Where to debug

- [App.tsx](../frontend/src/App.tsx) selects the page. [Shell.tsx](../frontend/src/layouts/Shell.tsx) owns navigation. [Preferences.tsx](../frontend/src/components/Preferences.tsx) manages theme, device motion and local storage fallback. Text returned by Spring is rendered as React text. There is no HTML injection path for model output.
- [contracts.ts](../frontend/src/api/contracts.ts) defines Zod boundaries and inferred types. [client.ts](../frontend/src/api/client.ts) checks UUIDs, rejects mismatched report IDs and parses the safe API envelope. [queries.ts](../frontend/src/api/queries.ts) defines query keys, freshness and retry policy. Reads have a 15-second timeout. The app retries transient connection errors with backoff and checks failed queries again on window focus. Mutations are never replayed automatically.
- [Wizard.tsx](../frontend/src/pages/Wizard.tsx) validates each step, keeps zero distinct from missing and locks submission. [factors.ts](../frontend/src/features/factors.ts) holds short labels and founder guidance. It stores no weights. Submitting again after a lost response may duplicate an evaluation. Check history before a manual retry because the evaluation API has no idempotency key.
- [Results.tsx](../frontend/src/pages/Results.tsx) renders the saved score and limitations even when AI is unavailable. [Charts.tsx](../frontend/src/components/Charts.tsx) scales each bar against the largest factor weight. [ProfileChart.tsx](../frontend/src/components/ProfileChart.tsx) shows the eight raw ratings on a common 0–10 scale. No browser code computes the authoritative score.
- [AnalysisAction.tsx](../frontend/src/features/AnalysisAction.tsx) checks the evaluation UUID again after consent and opens the finished report automatically if the founder stays on the results page. Revisiting a score still shows a link to its saved report. The browser retries transient status reads twice and checks for a saved result if the POST response is lost. It never automatically repeats the POST. A processing record triggers a status GET every 3.5 seconds during the 180-second server lease. The [backend](phase-4-debugging-guide.md#follow-execution-with-a-debugger) handles brief provider outages. A failed or expired attempt requires fresh consent to start a new generation.
- [AnalysisPage.tsx](../frontend/src/pages/AnalysisPage.tsx) renders 13 report sections. High priority assumptions and high severity risks appear first. Executive, problem, customer, market, competition, revenue, SWOT, rating critiques, experiments, verdict and limitations use the structured fields. Proposed targets are experiments. Founder input alone cannot independently establish market demand.
- [Dashboard.tsx](../frontend/src/pages/Dashboard.tsx) handles recent evaluations, pagination and confirmed deletion. [Information.tsx](../frontend/src/pages/Information.tsx) explains the scoring rules and provides settings.

| Symptom | Check |
| --- | --- |
| Browser shows a 404 on the forwarded address before PremiseFold loads | In a Linux Codespace run `bash scripts/website.sh` at the project root. It checks the local history page and starts missing services in the background. Use `--gemini` for new reports. When it reports that the website is serving, use **Ports → 5173 → Open in Browser**. If the port is missing, add 5173 with HTTP protocol and Private visibility. |
| Website stops after closing its terminal | Stop the foreground Vite command with Ctrl+C and run `bash scripts/website.sh`. Check with `bash scripts/website.sh status`. To stop the background website and API, run `bash scripts/website.sh stop`. After the Codespace itself stops, rerun the launcher to start both services. |
| Server already running | Use `curl -fsS http://127.0.0.1:8081/api/v1/health` in a second terminal. Use the existing server if correct. Set a different PORT and matching API_PORT if needed. |
| Landing sample fails | Check `/api/v1/validation/example` on Spring and the frontend port. A running older Java process must be restarted after updating the branch. Check Ports visibility, the proxy port and the response content type. |
| 400 or invalid form | Inspect the field name, blank text, whole ratings and all eight criterion keys. The first field error is displayed. Avoid logging request bodies. |
| History appears empty | Confirm the folder, Spring port, database name and Docker volume. Never reset the volume to troubleshoot. |
| AI is disabled, limited or slow | Saved reports still open. For 503 inspect the safe message for disabled generation, missing key, provider limits or availability. Wait for local 429 limits. Check status after 409 or 504. A 502 may mean rejected provider content. See the [AI guide](phase-4-debugging-guide.md). |
| A report is missing | Check the UUID. A new evaluation for the same idea will not inherit the old AI report. Reopen the original through history. |

## Verification

### Phase V checks on December 18, 2026

| Check | Observed result |
| --- | --- |
| Existing branch before UI changes | Clean branch at `8437198`. All 177 tests passed against PostgreSQL. The Codespace's stored MediQueue report remained COMPLETED with all 13 fields and eight critiques after restart. |
| Updated Java application | The Java 21 Maven verification passed 178 tests with no failures, errors or skips on isolated PostgreSQL 17.12. The added test compares the read-only example against a saved result, including every contribution. |
| HTTP checks | Health, criteria, the worked example, evaluation creation and retrieval, paginated history, absent analysis, disabled generation and disposable record deletion were exercised against Spring. |
| React build and tests | Clean npm install, TypeScript check, Vite production build and 23 Vitest checks passed. |
| Browser | Four Chromium tests passed with a production build. They cover the sample, mobile form, duplicate click, reload, generation consent, failure handling, history, pagination, deletion, dark mode and a test-only report. |
| Limits | The test suite uses an isolated database and prevents live generation requests. Only the existing Codespace record provides evidence of a successful external generation. Physical phone and cross-browser testing remain open. |

### Repeat the checks

At the repository root run the following checks. Java tests require a disposable PostgreSQL instance. See [the root README](../README.md) for Docker and native test options.

```bash
mvn clean verify
npm --prefix frontend ci
npm --prefix frontend test
npm --prefix frontend run build
```

For a browser test, use a fresh disposable database and a separate Spring instance. The following Bash subshell creates its own disposable PostgreSQL container with a random password and removes only that container when the launcher exits. Use free ports. Leave the development database alone.

```bash
(
  set -e
  export DB_USERNAME=pf_test DB_NAME=pf_test DB_HOST=127.0.0.1 DB_PORT=55433 PORT=8091
  DB_PASSWORD=$(openssl rand -hex 24)
  export DB_PASSWORD POSTGRES_PASSWORD="$DB_PASSWORD"
  cid=$(docker run -d --rm -p 127.0.0.1:55433:5432 -e POSTGRES_USER=pf_test -e POSTGRES_DB=pf_test -e POSTGRES_PASSWORD postgres:17)
  trap 'docker stop "$cid" >/dev/null' EXIT
  until docker exec "$cid" pg_isready -U pf_test -d pf_test >/dev/null 2>&1
  do
    docker inspect --format '{{.State.Running}}' "$cid" | grep -qx true
    sleep 1
  done
  GEMINI_ENABLED=false mvn spring-boot:run
)
```

After Spring starts, use a second terminal at the repo root.

```bash
cd frontend
npx playwright install chromium
API_PORT=8091 PF_E2E=1 npm run test:e2e
```

The suite serves the production build on 4173. It writes and cleans up only the evaluation IDs created during the run. It intercepts generation to protect quota. A test-only JSON fixture exercises the structured report. A compatible installed Chromium can be selected using `CHROMIUM_PATH`. Stop the disposable launcher after testing. Automated tests do not measure real model quality.

To check a saved report without printing startup content, open its result in the browser, copy the UUID and run the following in a separate terminal. This command uses GET only.

```bash
read -r -p 'Saved evaluation UUID ' ID
curl -fsS "http://127.0.0.1:8081/api/v1/validation/$ID/ai-analysis" |
  python3 -c 'import json,sys; d=json.load(sys.stdin); r=d.get("report") or {}; print(d["status"], d["provider"], len(r), len(r.get("scoringCritique", [])))'
```

A completed current-format report should show `COMPLETED GEMINI 13 8`. Do not commit exported reports, private data, access tokens or screenshots of secrets.
