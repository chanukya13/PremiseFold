# Open PremiseFold without Codespaces

Bookmark the HTTPS address Render assigns to the service. The site continues to work after you stop the Codespace. You can also bookmark `/history` or a saved report. New commits to the linked branch trigger a deployment. No daily pull or terminal command is needed.

The Docker build packages the React production files in the Spring Boot application. One service handles both pages and API requests. This is for one owner. Everyone with the password can read and delete all saved ideas and, when enabled, use your Gemini quota. Keep the password private. Use **Settings → Sign out** before leaving a shared device. Signing out ends the server session. The free service can also lose a session after an idle shutdown or a redeploy.

## One-time setup

1. Create a [Neon Free](https://neon.com/pricing) PostgreSQL project. Choose Singapore if available, close to the app. In **Connect**, select the direct connection with pooling off. Keep the connection details private.
2. In the [Render dashboard](https://dashboard.render.com/), choose **New → Blueprint**. Connect GitHub, grant access to the PremiseFold repository, and select the branch containing [render.yaml](../render.yaml) and [Dockerfile](../Dockerfile). On the preparation branch that is `deploy/standalone`. The Blueprint follows the branch you select.
3. Check that the preview lists one **Free** Docker web service and no other resources. Supply the four database values below in Render. Use the individual fields shown by Neon, with the original password. Keep all secrets out of Git, the frontend and chat.
4. Apply the Blueprint. Once the service is live, open its HTTPS URL. On the PremiseFold sign-in page paste the value of `WORKSPACE_PASSWORD` from the service's **Environment** page. The form selects the owner account automatically. Use your password manager to save it. Rotate this value and redeploy if someone else gets access.

| Render variable | Neon value |
| --- | --- |
| `DB_HOST` | Direct hostname only, without a scheme, port or path |
| `DB_NAME` | Database name |
| `DB_USERNAME` | Database role |
| `DB_PASSWORD` | Role password |

The app uses port 5432, verifies the PostgreSQL server certificate and hostname, and lets idle database connections close. Flyway creates the tables on the first start. A new database starts empty. Existing Codespace history and AI reports stay in the original PostgreSQL volume. Keep that volume if you want to transfer the data later. Never commit a database dump.

## Gemini is optional

Scoring and history work without Google credentials. To create reports, set `GEMINI_API_KEY` and `GEMINI_ENABLED=true` in the Render service environment and redeploy. Keep the key on the server. **Settings → Workspace status** checks local configuration without sending a prompt. Sending a report uses the Google project's quota and may incur charges. Review [Gemini pricing](https://ai.google.dev/gemini-api/docs/pricing) before enabling it.

## Check the deployment

- Open `/history` in a private browser window. It should show the PremiseFold sign-in page and return to history after sign-in. The sign-in page and its assets are public. The only public API route is `GET /api/v1/health`.
- If the password is rejected, copy the full value using Render’s copy button. Allow first-party cookies for the site. Reload the page if your session has expired. Private API requests return 401 without a browser challenge.
- Log in and check **Settings → Workspace status**. Confirm that the backend and database are connected. Save a fictional evaluation, refresh its page, then open and refresh **Validation history**. The record should still be there.
- After 15 minutes of inactivity, [Render Free](https://render.com/docs/free) can take a minute or more to wake up. Leave the tab open while it starts. [Neon Free](https://neon.com/pricing) has compute, storage and transfer limits. Check the providers’ usage dashboards if service stops.
- Open the sign-in page successfully once in each browser. It installs a service worker that can show a waiting screen on subsequent page visits if the gateway times out or returns 502, 503 or 504. While the page is open it checks the public health route for up to two minutes and reloads once when the server responds. It never caches private pages or resubmits forms. A first visit, a private window or a browser with service workers disabled may still show Render’s own error page. In that case, wait a minute or two and reopen the sign-in link.
- If the service never starts, check the Render logs and the database fields. The app refuses to start without a strong workspace password. Keep the generated value or replace it with 20–72 random printable ASCII characters without spaces. Keep secrets out of screenshots.
