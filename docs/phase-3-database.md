# PostgreSQL setup, schema and verification

PremiseFold stores an independent snapshot for every evaluation. The database belongs to one private development environment. There is no account boundary. Anyone reaching the HTTP server can list, retrieve and delete evaluations. Use fictional data only. Keep HTTP forwarding private and never forward the database port.

## Start in Codespaces

Use the existing repository and branch. Open **File → Open Folder** at `/workspaces/PremiseFold`. Confirm that `git status -sb` shows `phase-2-spring-boot`. A local checkout can substitute its own root. The shell examples assume Bash. Check Java 21 with `mvn -version`, and check the local Docker engine using `docker info` and `docker compose version`. Use Compose v2 with support for `--wait`.

### Terminal 1

Create the private environment once. The guard preserves an existing file. The template contains a blank password. The example fills it with 24 random bytes written as shell-safe hex. Review an existing file before sourcing it. A shell executes its contents. Use only your own trusted assignments.

```bash
cd /workspaces/PremiseFold
umask 077
if [ ! -e .env ]; then
  sed "s/^DB_PASSWORD=$/DB_PASSWORD=$(openssl rand -hex 24)/" .env.example > .env
fi
set -a
. ./.env
set +a
docker compose config --quiet
docker compose up -d --wait premisefold-db
docker compose ps premisefold-db
```

If your existing file has an empty password, supply a private one before starting. Never paste a password, a full `docker compose config` dump or a connection string containing credentials into chat. Check `git check-ignore .env` prints the filename. The example template is safe to track.

| Variable | Default in the template | Consumer |
| --- | --- | --- |
| DB_HOST | 127.0.0.1 | Boot reaches the Compose port on the same machine. |
| DB_PORT | 55432 | The published loopback port and the JDBC URL. PostgreSQL listens on 5432 inside its container. |
| DB_NAME | premisefold | Initial database in the image and JDBC path. |
| DB_USERNAME | premisefold | Initial database role and JDBC login. |
| DB_PASSWORD | empty until set | Required role password. Compose and the application reject a missing value. |
| PORT | optional, 8080 | Spring HTTP port only. |

Compose uses its project environment for interpolation. Exported shell values take precedence over values in the file. Boot reads the environment of its own Java process. It does not automatically read the Compose file or `.env`. The commands above export assignments in terminal 1. Repeat the three export lines in each new terminal that launches Java or uses the SQL commands below. An already running process retains its original environment.

**If the port is occupied**, change DB_PORT in your private file, for example to 55433. Re-export the values, rerun the same Compose up command and restart Java. Do not stop another project's database. The Compose project is named `premisefold`, the service is `premisefold-db` and the volume key is `premisefold_pg17`. Compose normally prefixes the volume with the project name. The internal data directory for the pinned [PostgreSQL 17 image](https://hub.docker.com/_/postgres) is `/var/lib/postgresql/data`. [PostgreSQL's support policy](https://www.postgresql.org/support/versioning/) lists major version 17 as supported through November 2029. The tag allows minor updates within 17.

Check the logs and connect using psql inside the container. The readiness check uses pg_isready. The following query additionally confirms which database the client can access.

```bash
docker compose logs --tail=40 premisefold-db
docker compose exec premisefold-db psql -U "$DB_USERNAME" -d "$DB_NAME" -c 'SELECT current_database(), current_user, version()'
mvn spring-boot:run
```

Wait for `Started PremiseFoldApplication`. The first run creates the tables. The first successful POST creates evaluation rows. The console demo alone does not write to the database.

### Terminal 2

Follow the [API example](phase-2-api.md#save-and-capture-the-id) to create an evaluation and set ID from its response. Then run the SQL checks below in this terminal. A local psql installation or graphical database client is unnecessary.

```bash
cd /workspaces/PremiseFold
set -a
. ./.env
set +a
docker compose exec premisefold-db psql -U "$DB_USERNAME" -d "$DB_NAME"
```

Inside psql, use `\dt` to show tables, `\d validation_results` for a table definition, and `\q` to return to Bash. The next block runs all queries from **Bash** with the ID bound as a quoted psql variable. Keep the ID from your own request.

```bash
docker compose exec -T premisefold-db psql -X -v ON_ERROR_STOP=1 \
  -U "$DB_USERNAME" -d "$DB_NAME" -v evaluation_id="${ID:?Capture ID from the POST first}" <<'SQL'
-- 1. List the application tables and Flyway history in this schema.
SELECT table_name FROM information_schema.tables
WHERE table_schema = current_schema() ORDER BY table_name;

-- 2. Find the latest ten profile snapshots and their countries.
SELECT id, startup_name, target_country, industry, created_at
FROM startup_ideas ORDER BY created_at DESC, id DESC LIMIT 10;

-- 3. Read scores and rubric versions without loading long descriptions.
SELECT id, startup_idea_id, total_score, classification, methodology_version, created_at
FROM validation_results ORDER BY created_at DESC, id DESC LIMIT 10;

-- 4. Inspect a short sample of the actual stored factors.
SELECT validation_result_id, evaluation_factor, rating, weight, weighted_contribution
FROM evaluation_breakdowns ORDER BY validation_result_id, factor_position LIMIT 16;

-- 5. Join the evaluation with its independent founder profile by foreign key.
SELECT r.id, s.startup_name, s.target_country, r.total_score, r.classification
FROM validation_results r JOIN startup_ideas s ON s.id = r.startup_idea_id
WHERE r.id = :'evaluation_id';

-- 6. Reconstruct all factors for the supplied UUID in original order.
SELECT factor_position, evaluation_factor, factor_label, rating, weight, weighted_contribution
FROM evaluation_breakdowns WHERE validation_result_id = :'evaluation_id'
ORDER BY factor_position;

-- 7. Count all saved evaluations, including repeated startup names.
SELECT count(*) AS evaluations FROM validation_results;

-- 8. Inspect the two actual foreign key definitions.
SELECT conrelid::regclass AS child, conname, pg_get_constraintdef(oid) AS definition
FROM pg_constraint WHERE connamespace = current_schema()::regnamespace
AND contype = 'f' ORDER BY conrelid::regclass::text;

-- 9. Verify Flyway's migration order, checksum and successful execution.
SELECT installed_rank, version, description, checksum, installed_on, success
FROM flyway_schema_history ORDER BY installed_rank;

-- 10. Cross-check one saved summary against the stored breakdown.
SELECT r.id, count(*) AS factors, sum(b.weight) AS weight_total,
       sum(b.weighted_contribution) AS point_total, r.total_score
FROM validation_results r JOIN evaluation_breakdowns b ON r.id = b.validation_result_id
WHERE r.id = :'evaluation_id' GROUP BY r.id;
SQL
```

### Stop and resume without losing data

Stop the web server in terminal 1 with Ctrl+C. Leave terminal 2 open to retain ID. Run the following in terminal 1 to stop and start the database while keeping its named volume.

```bash
docker compose stop premisefold-db
docker compose up -d --wait premisefold-db
mvn spring-boot:run
```

Fetch the same UUID in terminal 2. To test the web restart independently, restart only the Maven command and repeat the GET. To restart an already running database directly, use `docker compose restart premisefold-db` and wait for healthy status before retrying a read.

**Removing a volume can permanently delete all saved evaluations.** Avoid volume deletion and volume pruning during normal troubleshooting. An existing database retains the role password it was initialized with. Changing the file alone will not change a role in PostgreSQL. A named volume is tied to one Docker host. Deleting or rebuilding a Codespace can lose local data. Git stores code and migrations only. Arrange a private backup or managed storage before relying on any development data.

## Tables

The [V1 migration](../src/main/resources/db/migration/V1__create_validation_schema.sql) defines a single relational schema. All columns listed below are required. Startup descriptions are nonempty after trimming ordinary spaces. API and domain validation handle additional whitespace and types.

| startup_ideas column | SQL type | Purpose |
| --- | --- | --- |
| id | uuid | Primary key generated by Hibernate. Each evaluation owns a new profile. |
| startup_name | varchar(120) | Founder-supplied display name. Repetition is allowed. |
| problem_statement, proposed_solution | varchar(2000) each | Two separate descriptions. |
| target_customers | varchar(500) | Intended audience. |
| target_country, industry | varchar(100) each | Context only, with no score adjustments. |
| revenue_model | varchar(500) | Intended pricing model. |
| created_at | timestamptz | Snapshot instant. No editing or update timestamp. |

| validation_results column | SQL type | Purpose |
| --- | --- | --- |
| id | uuid | Evaluation primary key returned to the client. |
| startup_idea_id | uuid | Unique foreign key to startup_ideas.id. Only one result can own that profile. |
| total_score | numeric(4,1) | Exact decimal between 0 and 100. |
| classification | varchar(120) | Original full display label. |
| strongest_factor, weakest_factor | varchar(80) each | Stable public keys determined by the engine. |
| ratings_source | varchar(40) | FOUNDER_PROVIDED for version 1.0. |
| methodology_version | varchar(32) | Identifies the rules used at creation. |
| limitations | varchar(500) | Original caution accompanying the score. |
| created_at | timestamptz | Same instant as the new profile. |

| evaluation_breakdowns column | SQL type | Purpose |
| --- | --- | --- |
| validation_result_id | uuid | Foreign key to validation_results.id with ON DELETE CASCADE. |
| evaluation_factor | varchar(80) | Public key. Together with the result ID forms the primary key. |
| factor_label | varchar(120) | Saved user-facing label. |
| factor_position | integer | Nonnegative zero-based order, unique per result. |
| rating | integer | Founder rating, 0 through 10. |
| weight | integer | Original maximum points, 1 through 100. |
| weighted_contribution | numeric(4,1) | Points from 0 through the row's weight. |

Primary and unique constraints provide indexes for IDs, exclusive profiles and per-result factor access. The only additional index, `validation_history_idx`, orders creation time descending and then UUID descending. This lets history select a page deterministically even when two timestamps match.

The engine computes exact integer tenths and converts once. The mapper uses BigDecimal.valueOf and the persisted scale is one decimal. No submitted rating is rounded. The double returned in a detail DTO exactly represents all valid current half-point totals. A future scoring scale with more decimal places needs a new precision migration. The mapper truncates the Java Instant to PostgreSQL microseconds before creating the response so a round trip keeps the same timestamp. Timestamptz stores an instant. Session time zones affect display. API values use UTC with Z.

The service checks the precise factor set and weights through the engine. PostgreSQL enforces keys and per-row ranges. The database does not independently require exactly eight rows or recompute the sum, which leaves room for a future methodology. All supported writes go through a single service transaction. Direct SQL changes can break business invariants and should stay in disposable test databases.

## Schema history

| Version | Purpose | Verification |
| --- | --- | --- |
| 1 | Immutable startup snapshots, result summaries, ordered breakdowns and history index | Applied successfully to fresh PostgreSQL 17.12. Subsequent launches validated the same migration. |

Flyway records version, checksum, installation order and success in its own metadata table. Hibernate validates mappings after migration. To change storage, add a new file such as `V2__describe_the_change.sql`, review compatibility with old snapshots, test a fresh database and an upgrade from V1, and back up before deploying. Preserve the original V1 bytes. Never silence a checksum failure by editing migration history.

## Verification boundary

The development workflow was exercised against a real, isolated PostgreSQL 17.12 server with persistent files. The tested UUID was `f6de635d-d235-4bc3-bd52-3ae57ccfabb3`. SQL returned one joined MediQueue profile and result, eight distinct factors, 100 total weight and 75.0 points. A Spring process restart and a PostgreSQL process restart preserved the same detail JSON. The original row survived deletion of the second, disposable UUID. These IDs exist only in that verification database.

Compose 2.26.1 validated the configuration, rejected the blank template and resolved an alternate local port. Docker Engine access was unavailable in the verification workspace. Starting the Compose container, retaining its actual named volume, the containerized psql wrapper, private Codespaces forwarding and Testcontainers startup remain environment-specific checks. PostgreSQL integration tests used a separate database with restricted credentials and a new randomly named schema. See [test isolation](../README.md#testing).
