# PremiseFold on Vercel

Use the `vercel` branch at the repository root. The site opens without a workspace login. The homepage, form, scoring, report, history and methodology run in the browser. Only optional Gemini analysis calls a Vercel Function. No request goes to Render or the private PostgreSQL workspace.

## Try a validation

1. Open **Validate your idea** and choose **Try MediQueue** to fill the fictional example. You can edit the inputs.
2. Select **Continue to ratings**, **Review validation**, then **Submit validation**. The unchanged example scores 75/100.
3. Refresh the report and check **Validation history**. Users of a different browser or device start with their own empty history. Report links only work in the browser profile and origin that saved the evaluation.
4. For a shared computer, delete each report from history when done. Clearing site data or closing a private browsing session can erase the history. Use fictional information.

## Deploy from the repository root

Use a personal Vercel Hobby project for an eligible noncommercial demo. Deploy the `vercel` branch. When importing from GitHub, check the selected production branch before publishing. The repository's older default branch uses a different build. For a manual deployment, use Node.js 24 and run these commands in a fresh folder.

```sh
git clone --single-branch --branch vercel https://github.com/chanukya13/PremiseFold.git
cd PremiseFold
npx vercel login
npx vercel deploy --prod
```

Select a new project and keep the root directory at `./`. The repository's `vercel.json` installs the dependencies, builds the Vite app in Vercel mode, sends page refreshes to the React router and bundles the optional Node.js function. Deploying just the frontend directory would leave out the function and the Vercel configuration.

## Optional Gemini analysis

The default site works without secrets. To allow live analysis, configure `GEMINI_API_KEY` as a secret and `GEMINI_ENABLED=true` in the Vercel project’s production environment and redeploy. The optional `GEMINI_MODEL` overrides the default `gemini-3.5-flash-lite`. Keep keys out of client variables, source control, screenshots and chat.

Public visitors can consume provider quota once you enable generation. Check the Google project's free quota and billing status before enabling it. The per-instance cooldown is best effort. Set provider-side limits and additional rate controls before opening AI access to a wider audience.

**Settings → Workspace status** checks configuration without sending an idea. On explicit confirmation, the browser submits the startup profile and ratings to the same-origin function. It recalculates the score, uses the versioned prompt and schema from the Java project, and passes the input to Google. The returned analysis is checked against the eight original ratings before being saved in this browser. A completed report reopens without another generation call.

## Build and test

```sh
npm ci
npm --prefix frontend ci --include=dev
npm run build
npm test
cd frontend
npx playwright install chromium
npm run test:vercel
```

The browser tests exercise isolated sessions, refresh, deletion and permission before generation. AI responses in automated tests are fixtures. A real Gemini test needs a configured deployment and uses provider quota.

The original Spring Boot application, private database and local development instructions remain available on the [standalone branch](https://github.com/chanukya13/PremiseFold/tree/deploy/standalone). There is no automatic transfer of private reports into the public site.
