# Read the Phase III code by following a request

Start with a question. **Why did this idea receive 75.0?** Follow [the service](#validationservice) to the [existing engine](../src/main/java/com/premisefold/service/ScoringEngine.java). **Why did I get two IDs?** Follow [the mapper](#evaluationmapper) into [the entity identity](#validationresultentity). **Why did the last submission disappear?** Inspect the [transaction trace](phase-3-architecture.md#failure-and-rollback) and [debugging guide](phase-3-debugging-guide.md). For a direct database check use [the SQL commands](phase-3-database.md#terminal-2).

## How the pieces fit

These concepts use one example. A founder evaluates MediQueue twice with the same ratings. The service stores two different evaluations even though both have the same score.

| Concept | Purpose in this application |
| --- | --- |
| Database and PostgreSQL | A database retains organized records when Java exits. PostgreSQL is the running server that owns our tables, constraints, transaction log and data files. Hikari connects to the named database on that server. |
| Relational database | A saved result links to a profile by UUID. A query combines them by that relationship without copying the entire profile into every rating. |
| SQL and schema | SQL is the language sent to PostgreSQL. V1 contains data definition statements. Hibernate generates ordinary inserts and selects. A schema is the namespace containing the tables. The development setup uses public by default, while tests use a fresh generated name. |
| Table, row and column | A table defines a record shape. One row of evaluation_breakdowns describes willingnessToPay for one saved evaluation. The rating column has value 7 and weighted_contribution has 10.5. |
| UUID and primary key | A UUID is a 128-bit identifier. Hibernate creates one for the result, which PostgreSQL enforces as its unique non-null primary key. A UUID identifies data and grants no ownership rights. The factor table uses a two-column primary key. |
| Foreign key and relationships | A result references an existing startup. Its unique profile link implements exclusive one-to-one ownership from the application. One result can have many factor rows through their foreign key. |
| Constraints | NOT NULL, CHECK, UNIQUE and references enforce local integrity even if SQL comes from outside Java. The engine additionally requires the complete approved set. |
| Normalization | Separate profile, summary and factor rows reduce repetition. Historical factor labels and weights are intentional copies of values that may change, so past responses remain faithful. |
| Indexes | Primary and unique keys create lookup indexes. A further index supports newest-first history with UUID tie breaking. Each extra index also costs storage and work during writes. |
| JDBC | The PostgreSQL Java driver exposes the database through Java connections, prepared statements and result sets. Hibernate and the test JdbcTemplate share this boundary. |
| ORM, JPA and Hibernate | Object-relational mapping connects objects with rows. Jakarta Persistence, also called JPA, defines the annotations and APIs. Hibernate ORM implements them, resolves the joins and generates SQL. Bean Validation uses Apache BVal separately. |
| Entity and embeddable | An entity has independent identity. The two entity classes have generated IDs. FactorSnapshot is an owned value whose key exists as a database constraint in the collection table. |
| Spring Data JPA and repository | Spring Data creates a runtime implementation of the repository interface. A proxy dispatches inherited CRUD calls to standard JPA behavior, and the history method to the declared JPQL query. Methods accept parameters instead of concatenating user strings into SQL. |
| EntityManager and persistence context | The EntityManager is the JPA interface used by that implementation. Its persistence context tracks managed entities and pending change operations within a transaction. A freshly constructed object is transient. It becomes managed on persist and cannot rely on lazy loading once detached. |
| Database transaction | External calls to annotated service methods pass through Spring transaction advice. A write includes the entire graph. The service builds a DTO before the proxy completes the transaction and releases it to the controller. The [observed SQL](phase-3-architecture.md#what-the-database-saw) shows the actual writes. |
| ACID | Atomicity means all ten inserted rows succeed together. Consistency includes range checks and foreign keys. Isolation prevents a different normal reader seeing an uncommitted partial evaluation. Durability allows a committed result to survive a process restart when storage is preserved. None of this replaces backups. |
| Save, flush, commit and rollback | Save registers a graph. Flush sends pending changes while the transaction is active. Commit makes successful work durable. Rollback abandons the attempted writes, including earlier flushed rows. The eighth-factor failure test proves this by counting rows before and after. |
| Lazy and eager loading | Lazy associations can be deferred until needed. Eager loading requests related values up front. Our detail query specifies an entity graph for both relations. History instead projects only required columns so a page does not load every factor list. |
| Cascading | JPA propagates persist and remove from a result to its own idea. Hibernate handles its element collection. PostgreSQL's separate ON DELETE CASCADE also removes factor rows when their result is deleted. A direct SQL deletion of a result does not remove its parent profile. |
| Connection pooling | DatabaseConfiguration creates a Hikari pool. A service borrows a connection for the transaction. Closing a borrowed handle normally returns it for reuse. The development limits are five connections and four seconds of acquisition wait. |
| Database migrations and Flyway | A versioned script changes the schema predictably. Flyway checks its recorded checksum and applies pending scripts on startup. Hibernate then validates mappings. Change an existing schema with another migration after testing an upgrade. |
| Docker container, image and volume | The image contains PostgreSQL 17. A container is a running instance. The named volume keeps the database directory outside the disposable container layer on that Docker host. |
| Docker Compose | The service definition groups the image, environment, port binding, mount and readiness probe. It only manages PostgreSQL in this project. Java runs separately. |
| Environment variables | Bash exports the DB settings to Maven and Java. Compose separately interpolates its YAML before creating the container. Changing one terminal's environment cannot reconfigure another running process. |

## How to read the source tables

The tables use the committed file paths and physical line numbers. A range combines a statement that spans lines, an annotation with its field, or tightly connected declarations. Blank lines, closing braces, structural punctuation and comments have no separate runtime action. Identical syntax follows the rules below.

- **Import rule.** An import resolves a short type or static member name at compile time. It neither creates an object nor sends SQL. The import row gives the exact package and the reason for the name. Removing a required import without fully qualifying the reference breaks compilation. Package declarations establish which package-private members the mapper and test code can use.
- **Access and objects.** Public members are available across packages. Private limits access to the declaring class. Protected also permits subclasses and package peers. An omitted access modifier grants package access. A final reference cannot be reassigned. Static members belong to the type. A constructor creates initialized state and has no declared return type. A void method returns control without a value. `new` creates an object. An assignment copies the value of a variable, including a reference when the value refers to an object. A method receives a copy of each argument value. No automatic deep copy occurs.
- **Records and flow.** A record generates a constructor in declaration order and one accessor per component. Generic types describe what collections hold. A stream maps each input to another value, a lambda is the operation supplied to it, and toList creates an unmodifiable result. For a condition, only the selected branch runs. A throw interrupts normal return until a matching handler handles it. A finally block also runs after an assertion fails.
- **Spring annotations.** The annotation's import names its provider. Spring scans controller, service, configuration and advice classes during startup. It injects constructor arguments and creates transaction proxies. Web annotations select routes, bind values and invoke validation. Jackson works on DTOs only. JUnit lifecycle annotations control the test runner, independently of the HTTP stack.
- **JPA annotations.** Jakarta supplies the mapping declarations. Hibernate reads them at startup. The placement of Id on fields instructs Hibernate to access fields. Entity and Table identify each SQL target. Column identifies the bind or select column, nullability, length or numeric precision. Flyway's database constraints are the actual SQL enforcement. GeneratedValue with UUID gives the primary key before insert. OneToOne and JoinColumn supply the foreign key and join. Cascade operations affect additional writes. ElementCollection, Embeddable and CollectionTable generate collection-table operations keyed by result ID. OrderBy translates the Java position property to SQL ordering. The Spring Data EntityGraph changes the detail fetch plan. No enum ordinal is persisted.
- **Testing.** Arrange the fixture, act through MockMvc or the repository and assert via the returned JSON or independent SQL. A parameterized method is invoked once per source argument. Distinguish the expected 500 under an injected fault from a failing test in the final Surefire summary.

## File index

1. [.env.example](#envexample)
2. [compose.yaml](#composeyaml)
3. [.gitignore](#gitignore)
4. [pom.xml](#pomxml)
5. [application.properties](#applicationproperties)
6. [DatabaseConfiguration.java](#databaseconfiguration)
7. [V1__create_validation_schema.sql](#v1__create_validation_schemasql)
8. [StartupIdeaEntity.java](#startupideaentity)
9. [FactorSnapshot.java](#factorsnapshot)
10. [ValidationResultEntity.java](#validationresultentity)
11. [ValidationResultRepository.java](#validationresultrepository)
12. [EvaluationMapper.java](#evaluationmapper)
13. [StartupValidationResponse.java](#startupvalidationresponse)
14. [ValidationHistoryItem.java](#validationhistoryitem)
15. [ValidationHistory.java](#validationhistory)
16. [ValidationService.java](#validationservice)
17. [ValidationController.java](#validationcontroller)
18. [EvaluationNotFoundException.java](#evaluationnotfoundexception)
19. [GlobalExceptionHandler.java](#globalexceptionhandler)
20. [TestDatabase.java](#testdatabase)
21. [ValidationApiTest.java](#validationapitest)

## .env.example

[.env.example](../.env.example)

The template contains only settings and a blank secret. Compose reads the local copy for interpolation. Boot reads exported variables at process start. A value in another terminal does not update an already started Java process.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `DB_HOST=127.0.0.1` | Target this machine's loopback from the JDBC URL. | Another host can point at the wrong server. |
| 2 | `DB_PORT=55432` | Publish PostgreSQL on a project-specific host port. | A port mismatch prevents connections. |
| 3 | `DB_NAME=premisefold` | Select the database to initialize and then open. | An existing volume may not contain a renamed database. |
| 4 | `DB_USERNAME=premisefold` | Choose the initial login and pass it to both processes. | An unknown role cannot sign in. |
| 6 | `DB_PASSWORD=` | Leave the credential unset in Git. The private setup step generates a password for the local copy. | Both Compose interpolation and the Java factory reject a blank password. |

## compose.yaml

[compose.yaml](../compose.yaml)

Docker Compose interprets this development configuration. The service runs PostgreSQL only. Spring Boot runs in the Codespaces terminal. The nested YAML keys belong to the setting directly above them.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `name: premisefold` | Name the project to group network and volume resources. | A different project name can select an empty volume. |
| 2–3 | `services: premisefold-db:` | Define the one service selected by the documented commands. | A renamed service breaks start, logs and psql commands. |
| 4 | `image: postgres:17` | Pull the official PostgreSQL 17 tag. Minor releases can advance within this major. | An unintended major upgrade can make stored files incompatible. |
| 5 | `environment:` | Begin the variables supplied to the container. | Host variables alone do not initialize roles. |
| 6 | `POSTGRES_DB: ${DB_NAME:?Set DB_NAME}` | Require a database name and pass it to the image entrypoint. | An empty value stops interpolation. |
| 7 | `POSTGRES_USER: ${DB_USERNAME:?Set DB_USERNAME}` | Set the initial PostgreSQL role from DB_USERNAME. | JDBC must use the same role. |
| 8 | `POSTGRES_PASSWORD: ${DB_PASSWORD:?Set a private DB_PASSWORD}` | Require a nonempty private password. Initialization variables apply to an empty volume. | Changing only this value on an existing volume does not rotate the password. |
| 9–10 | `ports: - "127.0.0.1:${DB_PORT:-55432}:5432"` | Bind host loopback and the configured port to TCP 5432 inside the container. | Removing the loopback restriction may expose the database. |
| 11–12 | `volumes: - premisefold_pg17:/var/lib/postgresql/data` | Mount the named volume at the PostgreSQL 17 data directory. | A missing mount can strand data in an anonymous volume. |
| 13–14 | `healthcheck: test: ["CMD-SHELL", "pg_isready -h 127.0.0.1 -U \"$$POSTGRES_USER\" -d \"$$POSTGRES_DB\""]` | Probe pg_isready inside the container. Double dollar signs let the container shell expand the role and database. | The probe checks acceptance of connections. It cannot verify the schema or application credentials. |
| 15–17 | `interval: 5s timeout: 3s retries: 12` | Run at five-second intervals with a three-second timeout and twelve attempts. | A short startup budget can mark slow initialization unhealthy. |
| 19–20 | `volumes: premisefold_pg17: {}` | Declare a project-scoped persistent volume with standard driver settings. | An undeclared volume makes the Compose model invalid. |

## .gitignore

[.gitignore](../.gitignore)

Git uses these patterns to exclude untracked files. Ignore rules do not remove previously tracked data. Use git check-ignore and review staged paths.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 2–4 | `target/ *.class dependency-reduced-pom.xml` | Exclude Maven output, bytecode and a generated dependency descriptor. | A generated binary can mask the source revision. |
| 7–12 | `.idea/ *.iml .vscode/ .project .classpath .settings/` | Exclude editor settings for IntelliJ, VS Code and Eclipse. | Developer-specific workspace paths could leak into commits. |
| 13–17 | `.DS_Store Thumbs.db *.log hs_err_pid* *.hprof` | Exclude platform metadata, logs, crash reports and memory dumps. | These can include private runtime values. |
| 20–22 | `.env .env.* !.env.example` | Ignore local environment files, then re-include the blank template. | Reversing the order hides the example or exposes a real file. |
| 23–28 | `*.pem *.key *.p12 *.pfx *.jks *.keystore` | Ignore private keys, certificates and Java keystores. | Including credentials in Git compromises the service. |
| 29–32 | `credentials.json service-account*.json secrets.properties application-local.properties` | Keep local credential files and Spring overrides out of Git. | Developer credentials must stay outside the project history. |
| 35–36 | `pgdata/ postgres-data/` | Exclude local database directory names. Compose normally stores its volume outside the checkout. | Data files are machine-specific and may contain founder data. |
| 37–39 | `*.dump *.pgpass .pgpass` | Exclude database dumps and psql password files. | Backups and database credentials require separate private storage. |

## pom.xml

[pom.xml](../pom.xml)

Maven reads this file at the root of the same application. Repeated dependency blocks specify coordinates and an optional scope. Boot manages versions unless a value is explicit. Runtime scope includes a dependency when running and packaging. Test scope keeps a dependency out of the application JAR.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1–2 | `<project xmlns="http://maven.apache.org/POM/4.0.0"> <modelVersion>4.0.0</modelVersion>` | Declare Maven's XML vocabulary and POM model version. | Malformed XML prevents Maven from reading the build. |
| 4–9 | `<parent> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-starter-parent</artifactId> <version>4.2.0</version> <relativePath/> </parent>` | Use the Spring Boot starter parent 4.2.0. The empty relative path selects repository resolution. It supplies compatible plugin and dependency versions. | A mismatched parent can resolve incompatible Spring modules. |
| 11–13 | `<groupId>com.premisefold</groupId> <artifactId>premisefold</artifactId> <version>0.1.0-SNAPSHOT</version>` | Keep the group, artifact name and project version that identify this JAR. | Changing the coordinates breaks documented commands. |
| 15–18 | `<properties> <java.version>21</java.version> <junit-jupiter.version>5.14.5</junit-jupiter.version> </properties>` | Target Java 21 and select the Jupiter 5.14.5 line used by the existing test harness. | The chosen JUnit 5 lifecycle would drift with Boot's newer default. |
| 20 | `<dependencies>` | Open the library list for this application. | Libraries outside this section will not resolve as dependencies. |
| 21–24 | `<dependency> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-starter-webmvc</artifactId> </dependency>` | Bring in MVC, the embedded web stack and Jackson so the controller can exchange JSON. | The backend could not handle requests. |
| 25–34 | `<dependency> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-validation</artifactId> <exclusions> <exclusion> <groupId>org.hibernate.validator</groupId> <artifactId>hibernate-validator</artifactId> </exclusion> </exclusions> </dependency>` | Add Boot's validation infrastructure while excluding the alternate Hibernate Validator provider. | Multiple validation providers can produce different error messages. Hibernate ORM is separately present for JPA. |
| 35–38 | `<dependency> <groupId>jakarta.validation</groupId> <artifactId>jakarta.validation-api</artifactId> </dependency>` | Compile the Jakarta validation annotations on StartupValidationRequest. | Constraints would fail to compile without the API. |
| 39–43 | `<dependency> <groupId>org.apache.bval</groupId> <artifactId>bval-jsr</artifactId> <version>3.1.0</version> </dependency>` | Keep Apache BVal 3.1.0 as the implementation that enforces field and map-value constraints. | Requests could bypass validation if no provider is available. |
| 44–47 | `<dependency> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-starter-data-jpa</artifactId> </dependency>` | Add the JPA starter, which brings repository integration, Hibernate ORM, transactions, JDBC and pooling. | No JPA repository or managed EntityManager would be created. |
| 48–52 | `<dependency> <groupId>org.postgresql</groupId> <artifactId>postgresql</artifactId> <scope>runtime</scope> </dependency>` | Include the PostgreSQL JDBC driver on the runtime path. Boot selects it from the URL. | Pool initialization would fail to find the driver. |
| 53–56 | `<dependency> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-starter-flyway</artifactId> </dependency>` | Load Flyway's Boot starter so startup checks migration history before Hibernate validation. | A fresh database would have no application tables. |
| 57–61 | `<dependency> <groupId>org.flywaydb</groupId> <artifactId>flyway-database-postgresql</artifactId> <scope>runtime</scope> </dependency>` | Supply Flyway's PostgreSQL engine support for the runtime server. | Flyway could report an unsupported database. |
| 62–66 | `<dependency> <groupId>org.testcontainers</groupId> <artifactId>testcontainers-postgresql</artifactId> <scope>test</scope> </dependency>` | Use PostgreSQL Testcontainers only for tests. The code calls it directly through JUnit 5 lifecycle methods. | The default disposable test server would be unavailable. |
| 67–72 | `<dependency> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-starter-test</artifactId> <scope>test</scope> </dependency> </dependencies>` | Add Boot test helpers, Jupiter and Spring Test, including MockMvc, then close dependencies. | The web suite needs test framework classes. |
| 74–78 | `<build> <plugins> <plugin> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-maven-plugin</artifactId>` | Register the Boot Maven plugin for execution and executable packaging. | The packaged server would lack its Boot launcher. |
| 79–85 | `<configuration> <mainClass>com.premisefold.PremiseFoldApplication</mainClass> </configuration> </plugin> </plugins> </build> </project>` | Select PremiseFoldApplication explicitly, leaving Main as a separate classpath demo. Close the plugin and project. | Packaging could pick the wrong launcher or reject two main methods. |

## application.properties

[src/main/resources/application.properties](../src/main/resources/application.properties)

The same application remains private. Spring resolves placeholders like `${DB_PORT:55432}` using the environment and the fallback after the colon. The test harness supplies higher-priority datasource and Flyway settings.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `spring.application.name=PremiseFold` | The application name is injected into the health controller. | A missing value can leave its placeholder unresolved. |
| 2 | `server.port=${PORT:8080}` | Resolve the PORT environment variable or use 8080. The integration test passes server.port=0 to request an available port. | A busy or nonnumeric configured port prevents normal startup. |
| 3 | `server.address=127.0.0.1` | Listen only on the machine's IPv4 loopback interface. Codespaces can forward that internal port privately. | Binding a wider interface would change who can connect. |
| 5 | `spring.datasource.url=jdbc:postgresql://${DB_HOST:127.0.0.1}:${DB_PORT:55432}/${DB_NAME:premisefold}` | Build a PostgreSQL JDBC URL from the host, port and database. Hikari passes it to the driver. | A mismatch can target another server or generate a connection error. |
| 6 | `spring.datasource.username=${DB_USERNAME:premisefold}` | Bind the login used by the pool. | Wrong roles fail authentication or lack schema permissions. |
| 7 | `spring.datasource.password=${DB_PASSWORD:}` | Read a private password. An empty default flows into DatabaseConfiguration's early validation. | A missing credential must stop startup. |
| 8 | `spring.datasource.hikari.connection-timeout=4000` | Wait up to 4000 milliseconds to borrow a pooled connection. | An excessively long wait delays outage reporting. |
| 9 | `spring.datasource.hikari.maximum-pool-size=5` | Keep this development pool to five physical connections at most. | An oversized pool can overwhelm a small PostgreSQL instance. |
| 10 | `spring.flyway.enabled=true` | Enable Boot's Flyway migration step. | Fresh databases need their first schema before validation. |
| 11 | `spring.flyway.clean-disabled=true` | Disable Flyway's destructive clean operation in this application. | This reduces accidental loss, though it does not prevent manual SQL or volume deletion. |
| 12 | `spring.jpa.hibernate.ddl-auto=validate` | Let Hibernate check existing mappings against the migrated schema. | Update or create modes could hide a missing migration or change data. |
| 13 | `spring.jpa.open-in-view=false` | Close the web persistence context at the service boundary. Map entities to DTOs there. | A lazy relation read later can throw LazyInitializationException. |
| 14 | `spring.jpa.properties.hibernate.jdbc.time_zone=UTC` | Use UTC for Hibernate JDBC time handling. Instant and timestamptz keep the same instant on round trips. | Mixed local conversions can shift timestamps. |

## DatabaseConfiguration

[src/main/java/com/premisefold/config/DatabaseConfiguration.java](../src/main/java/com/premisefold/config/DatabaseConfiguration.java)

Spring creates this class through its implicit no-argument constructor during startup. Its package-private factory returns the one pool. Hikari exposes the standard DataSource interface to Flyway and JPA.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.config;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `import com.zaxxer.hikari.HikariDataSource;` | The concrete pool shared by Hibernate, Flyway in normal use and the failure probe. | See the import rule above. |
| 4 | `import org.springframework.boot.context.properties.ConfigurationProperties;` | Boot's binder for pool properties on the factory return value. | See the import rule above. |
| 5 | `import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;` | Boot's bound driver, URL, user and password settings. | See the import rule above. |
| 6 | `import org.springframework.context.annotation.Bean;` | Spring's factory marker for the datasource. | See the import rule above. |
| 7 | `import org.springframework.context.annotation.Configuration;` | Spring's container configuration marker. | See the import rule above. |
| 9–10 | `@Configuration(proxyBeanMethods = false) public class DatabaseConfiguration {` | Register a configuration class without interception of calls between bean methods. This class has no such calls. | If scanning misses it, the explicit credential guard is lost. |
| 11 | `@Bean` | Tell Spring to register the method result for injection. | Consumers need one shared pool. |
| 12 | `@ConfigurationProperties("spring.datasource.hikari")` | Bind the Hikari-specific timeout and pool size after the factory creates the object. | Hikari would use its library defaults. |
| 13 | `HikariDataSource dataSource(DataSourceProperties properties) {` | Inject Boot's resolved datasource properties into the package-level factory. | Missing binding prevents the pool from locating its database. |
| 14 | `if (properties.getPassword() == null \|\| properties.getPassword().isBlank()) {` | Test for null first, then for an empty or whitespace password. | A null dereference would hide the actionable cause. |
| 15 | `throw new IllegalStateException("Set DB_PASSWORD in the server environment before starting PremiseFold.");` | Stop bean creation with the setting name only. No credential is printed. | A blank credential would otherwise reach the driver. |
| 17 | `return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();` | Build HikariDataSource from Boot's URL, username, password and driver selection. Return it to Spring. | A wrong type or invalid URL prevents the migration connection. |

## V1__create_validation_schema.sql

[src/main/resources/db/migration/V1__create_validation_schema.sql](../src/main/resources/db/migration/V1__create_validation_schema.sql)

Flyway runs these statements once per new schema. Column declarations become PostgreSQL rules for every writer. NOT NULL blocks SQL null, CHECK rejects false conditions and btrim removes ordinary spaces. The API also checks Unicode whitespace. Numeric precision 4 and scale 1 allow up to three integer digits and one fractional digit. A closing parenthesis and semicolon finish each table.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `CREATE TABLE startup_ideas (` | Create the independent table for original founder profiles. | The results table needs this parent before its foreign key can be created. |
| 2 | `id uuid PRIMARY KEY,` | Require a unique UUID supplied by the profile entity. | Same-name submissions need separate identities. |
| 3 | `startup_name varchar(120) NOT NULL CHECK (btrim(startup_name) <> ''),` | Store the public startup name, required and limited to 120 characters. | A unique name constraint would merge unrelated founders. |
| 4 | `problem_statement varchar(2000) NOT NULL CHECK (btrim(problem_statement) <> ''),` | Keep the founder's problem text with the request's 2000 limit. | The GET would lose the reason for the idea. |
| 5 | `proposed_solution varchar(2000) NOT NULL CHECK (btrim(proposed_solution) <> ''),` | Use an independent 2000-character solution field. | Combining it with the problem prevents faithful retrieval. |
| 6 | `target_customers varchar(500) NOT NULL CHECK (btrim(target_customers) <> ''),` | Save up to 500 characters describing the customers. | The target market could be lost or truncated. |
| 7 | `target_country varchar(100) NOT NULL CHECK (btrim(target_country) <> ''),` | Preserve country as text limited to 100 characters. | The history would lose geographic context. |
| 8 | `industry varchar(100) NOT NULL CHECK (btrim(industry) <> ''),` | Enforce industry, already required by the domain model. | Making it optional breaks consistency with earlier inputs. |
| 9 | `revenue_model varchar(500) NOT NULL CHECK (btrim(revenue_model) <> ''),` | Keep the founder's revenue model up to 500 characters. | The subscription detail would be lost on a read. |
| 10 | `created_at timestamptz NOT NULL` | Record the original profile Instant including its time-zone-independent meaning. | A zone-free wall time is ambiguous across environments. |
| 13 | `CREATE TABLE validation_results (` | Create a result row for one call to evaluate. | Without it there is no durable summary or public address. |
| 14 | `id uuid PRIMARY KEY,` | Use a separate UUID as the externally returned evaluation ID. | Clients must distinguish the evaluation ID from the internal profile ID. |
| 15 | `startup_idea_id uuid NOT NULL UNIQUE REFERENCES startup_ideas(id),` | Require an existing startup and make the link exclusive. A profile can belong to at most one result. | Delete cascading at the entity layer relies on that exclusivity. |
| 16 | `total_score numeric(4,1) NOT NULL CHECK (total_score BETWEEN 0 AND 100),` | Store the exact score and reject values outside 0–100. | A floating database type or missing bounds could allow misleading values. |
| 17 | `classification varchar(120) NOT NULL,` | Save the category label used at scoring time. | Reclassifying on read could silently rewrite history. |
| 18 | `strongest_factor varchar(80) NOT NULL,` | Persist the engine's strongest factor key. | A future tie rule might choose a different key. |
| 19 | `weakest_factor varchar(80) NOT NULL,` | Persist the engine's weakest factor key. | Deriving it later from weight would confuse importance with a rating. |
| 20 | `ratings_source varchar(40) NOT NULL,` | Keep the origin of ratings with the result. | Self-assessment could be mistaken for verified evidence. |
| 21 | `methodology_version varchar(32) NOT NULL,` | Record the rubric version distinct from the URL version. | Without it a future report cannot identify its rubric. |
| 22 | `limitations varchar(500) NOT NULL,` | Keep the caution shown when the score was calculated. | Historical disclaimers could drift. |
| 23 | `created_at timestamptz NOT NULL` | Store UTC creation instant for pagination and API display. | History needs a consistent time reference. |
| 26 | `CREATE INDEX validation_history_idx ON validation_results (created_at DESC, id DESC);` | Index creation instant then UUID in descending order, matching the JPQL history query. | Large pages could require additional sorting. The explicit query order still determines correctness. |
| 28 | `CREATE TABLE evaluation_breakdowns (` | Create rows for each factor, separate from the summary. | Repeating the profile once per factor would duplicate long text. |
| 29 | `validation_result_id uuid NOT NULL REFERENCES validation_results(id) ON DELETE CASCADE,` | Require a result parent and cascade child deletion in PostgreSQL. | A dangling breakdown would no longer describe a saved score. |
| 30 | `evaluation_factor varchar(80) NOT NULL,` | Save the public factor key used to address the input. | Current enum names may change independently. |
| 31 | `factor_label varchar(120) NOT NULL,` | Store the original human-readable title. | Renaming a factor later could change an old response. |
| 32 | `factor_position integer NOT NULL CHECK (factor_position >= 0),` | Preserve nonnegative order independent of table storage order. | A query without an order has no stable display sequence. |
| 33 | `rating integer NOT NULL CHECK (rating BETWEEN 0 AND 10),` | Restrict integer rating values to 0–10. | Out-of-range data could bypass Java through another client. |
| 34 | `weight integer NOT NULL CHECK (weight BETWEEN 1 AND 100),` | Accept positive integer weights up to 100. | The per-row maximum must be meaningful. |
| 35 | `weighted_contribution numeric(4,1) NOT NULL CHECK (weighted_contribution BETWEEN 0 AND weight),` | Store one-decimal points between zero and the row weight. | A corrupt contribution could exceed the factor maximum. |
| 36 | `PRIMARY KEY (validation_result_id, evaluation_factor),` | Make parent ID and factor key the composite primary key. | A duplicated rating for the same factor must fail. |
| 37 | `UNIQUE (validation_result_id, factor_position)` | Require different positions within the same result. | Tied positions would make ordered reconstruction ambiguous. |

## StartupIdeaEntity

[src/main/java/com/premisefold/persistence/StartupIdeaEntity.java](../src/main/java/com/premisefold/persistence/StartupIdeaEntity.java)

The mapper builds one profile per evaluation. Field access keeps SQL details in the persistence package and leaves StartupIdea untouched. This type has no independent update or delete API.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.persistence;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `import jakarta.persistence.Column;` | Jakarta column metadata for a field. | See the import rule above. |
| 4 | `import jakarta.persistence.Entity;` | Jakarta marker for a persistent class with identity. | See the import rule above. |
| 5 | `import jakarta.persistence.GeneratedValue;` | Declares generated primary keys. | See the import rule above. |
| 6 | `import jakarta.persistence.GenerationType;` | Includes the UUID generation strategy. | See the import rule above. |
| 7 | `import jakarta.persistence.Id;` | Declares the persistent identity field. | See the import rule above. |
| 8 | `import jakarta.persistence.Table;` | Chooses the table created by Flyway. | See the import rule above. |
| 10 | `import java.time.Instant;` | An absolute point in time, rendered in UTC. | See the import rule above. |
| 11 | `import java.util.UUID;` | Java's type for generated identifiers and parsed URL values. | See the import rule above. |
| 13–15 | `@Entity @Table(name = "startup_ideas") public class StartupIdeaEntity {` | Map this class to startup_ideas. Hibernate includes it in the persistence model. | An incorrect table name causes a startup schema error. |
| 16–18 | `@Id @GeneratedValue(strategy = GenerationType.UUID) UUID id;` | Mark the field as the identity. Hibernate generates a UUID when cascading persist from the result. | A missing key prevents linking the result to its snapshot. |
| 20–21 | `@Column(name = "startup_name", nullable = false, length = 120) String name;` | Read and write the same name that appears in the JPQL history projection. | The summary would show the wrong startup. |
| 22–23 | `@Column(name = "problem_statement", nullable = false, length = 2000) String problem;` | Map the domain problem to problem_statement, preserving the 2000-character limit. | A typo can fail schema validation. |
| 24–25 | `@Column(name = "proposed_solution", nullable = false, length = 2000) String solution;` | Map the proposed solution independently of the problem. | Swapped fields would change the meaning of the report. |
| 26–27 | `@Column(name = "target_customers", nullable = false, length = 500) String targetCustomers;` | Store targetCustomers under the explicit SQL name and limit. | The detail response would lose its customer segment. |
| 28–29 | `@Column(name = "target_country", nullable = false, length = 100) String country;` | Map the supplied country into target_country. | Context is required even though it never adjusts the score. |
| 30–31 | `@Column(nullable = false, length = 100) String industry;` | Use the matching industry field name and a non-null limit of 100. | Null violates the V1 schema. |
| 32–33 | `@Column(name = "revenue_model", nullable = false, length = 500) String revenueModel;` | Map revenueModel to the subscription or other pricing description. | Overlong inputs must be stopped at the DTO boundary. |
| 34–35 | `@Column(name = "created_at", nullable = false) Instant createdAt;` | Store the same instant used for the result. | Calling the clock again can produce slightly different times. |
| 37 | `protected StartupIdeaEntity() {` | Provide a protected no-argument constructor for Hibernate and the mapper in the same package. | Entity materialization needs a usable no-argument construction path. |

## FactorSnapshot

[src/main/java/com/premisefold/persistence/FactorSnapshot.java](../src/main/java/com/premisefold/persistence/FactorSnapshot.java)

Hibernate maps each value into its owner’s collection table. The field values preserve the actual assessment independently of live enum labels. There is no public constructor, independent ID or repository.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.persistence;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `import jakarta.persistence.Column;` | Jakarta column metadata for a field. | See the import rule above. |
| 4 | `import jakarta.persistence.Embeddable;` | Jakarta marker for a value type owned by another entity. | See the import rule above. |
| 6 | `import java.math.BigDecimal;` | An exact decimal value for PostgreSQL numeric columns. | See the import rule above. |
| 8–9 | `@Embeddable public class FactorSnapshot {` | Tell Hibernate that this class is a value embedded in the owning result's collection. | Mapping it as an independent entity would need its own identity. |
| 10–11 | `@Column(name = "evaluation_factor", nullable = false, length = 80) String key;` | Map the saved public key to one half of the composite primary key. | A second identical key in one evaluation fails. |
| 12–13 | `@Column(name = "factor_label", nullable = false, length = 120) String label;` | Save the original readable title. | A response rebuilt from current definitions could differ. |
| 14–15 | `@Column(name = "factor_position", nullable = false) int position;` | Record the zero-based list position used by OrderBy. | Duplicate positions violate the unique constraint. |
| 16–17 | `@Column(nullable = false) int rating;` | Store the original founder integer under rating. | The row must pass the database range check. |
| 18–19 | `@Column(nullable = false) int weight;` | Store the weight at evaluation time. | Reading current weights could misrepresent past scores. |
| 20–21 | `@Column(name = "weighted_contribution", nullable = false, precision = 4, scale = 1) BigDecimal contribution;` | Bind the decimal contribution with the same scale as V1. | Loss of fractional points would change the explanation. |
| 23 | `protected FactorSnapshot() {` | Permit framework construction when reading a result and package construction on save. | A missing constructor can prevent loading values. |

## ValidationResultEntity

[src/main/java/com/premisefold/persistence/ValidationResultEntity.java](../src/main/java/com/premisefold/persistence/ValidationResultEntity.java)

The repository manages this aggregate root. The profile is an exclusive associated entity. Each factor is an owned value. Only the persistence package assembles these package-visible fields. The API exposes no mutation endpoint.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.persistence;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `import jakarta.persistence.CascadeType;` | PERSIST and REMOVE operations propagated to the private profile. | See the import rule above. |
| 4 | `import jakarta.persistence.CollectionTable;` | Names the table for the factor values. | See the import rule above. |
| 5 | `import jakarta.persistence.Column;` | Jakarta column metadata for a field. | See the import rule above. |
| 6 | `import jakarta.persistence.ElementCollection;` | Maps the list of owned embeddable values. | See the import rule above. |
| 7 | `import jakarta.persistence.Entity;` | Jakarta marker for a persistent class with identity. | See the import rule above. |
| 8 | `import jakarta.persistence.FetchType;` | Specifies the association's default fetch strategy. | See the import rule above. |
| 9 | `import jakarta.persistence.GeneratedValue;` | Declares generated primary keys. | See the import rule above. |
| 10 | `import jakarta.persistence.GenerationType;` | Includes the UUID generation strategy. | See the import rule above. |
| 11 | `import jakarta.persistence.Id;` | Declares the persistent identity field. | See the import rule above. |
| 12 | `import jakarta.persistence.JoinColumn;` | Identifies a foreign key used to join rows. | See the import rule above. |
| 13 | `import jakarta.persistence.OneToOne;` | Maps the unique result-to-profile association. | See the import rule above. |
| 14 | `import jakarta.persistence.OrderBy;` | Defines read order using a persistent Java attribute. | See the import rule above. |
| 15 | `import jakarta.persistence.Table;` | Chooses the table created by Flyway. | See the import rule above. |
| 17 | `import java.math.BigDecimal;` | An exact decimal value for PostgreSQL numeric columns. | See the import rule above. |
| 18 | `import java.time.Instant;` | An absolute point in time, rendered in UTC. | See the import rule above. |
| 19 | `import java.util.ArrayList;` | Mutable list populated only while assembling a new entity. | See the import rule above. |
| 20 | `import java.util.List;` | Ordered collection abstraction for factors or summaries. | See the import rule above. |
| 21 | `import java.util.UUID;` | Java's type for generated identifiers and parsed URL values. | See the import rule above. |
| 23–25 | `@Entity @Table(name = "validation_results") public class ValidationResultEntity {` | Register the result type and map it to validation_results. | Repository startup requires a managed entity. |
| 26–28 | `@Id @GeneratedValue(strategy = GenerationType.UUID) UUID id;` | Mark the generated UUID returned to API clients. A new snapshot starts with a null ID. | A prefilled ID could make the repository use merge for an existing row. |
| 30 | `@OneToOne(fetch = FetchType.LAZY, cascade = {CascadeType.PERSIST, CascadeType.REMOVE}, optional = false)` | Associate one mandatory profile. Request lazy fetching and cascade only persist and remove. | Missing persist leaves a transient child. Cascading remove is only safe for exclusive ownership. |
| 31–32 | `@JoinColumn(name = "startup_idea_id", nullable = false, unique = true) StartupIdeaEntity idea;` | Place the non-null unique foreign key on the result and keep a reference to the idea. | A mismatched join can load another profile or fail at validation. |
| 34–35 | `@Column(name = "total_score", nullable = false, precision = 4, scale = 1) BigDecimal score;` | Use decimal score mapped to numeric(4,1). | The summary depends on preserving fractional totals. |
| 36–37 | `@Column(nullable = false, length = 120) String classification;` | Keep the classification label as a string rather than an enum ordinal. | Reordered enum constants must not reinterpret old labels. |
| 38–39 | `@Column(name = "strongest_factor", nullable = false, length = 80) String strongestFactor;` | Store the winning raw rating's key. | GET must preserve the original tie decision. |
| 40–41 | `@Column(name = "weakest_factor", nullable = false, length = 80) String weakestFactor;` | Store the lowest raw rating's key. | The smallest contribution is not necessarily the lowest rating. |
| 42–43 | `@Column(name = "ratings_source", nullable = false, length = 40) String ratingsSource;` | Keep the source indicator as it was recorded. | The client must know these are self-ratings. |
| 44–45 | `@Column(name = "methodology_version", nullable = false, length = 32) String methodologyVersion;` | Attach the rubric version field to the result. | Changing the live rubric must not change this version. |
| 46–47 | `@Column(nullable = false, length = 500) String limitations;` | Save the statement of limitations. | The disclaimer belongs with the stored report. |
| 48–49 | `@Column(name = "created_at", nullable = false) Instant createdAt;` | Record an Instant mapped to the indexed creation time. | A missing value breaks sorting and the non-null rule. |
| 51 | `@ElementCollection` | Manage the list as persistent owned values. Default collection loading is lazy. | A plain Java list would not write breakdown rows. |
| 52 | `@CollectionTable(name = "evaluation_breakdowns", joinColumns = @JoinColumn(name = "validation_result_id"))` | Use evaluation_breakdowns with the result's generated ID as the join column. | The foreign key must match the migration. |
| 53 | `@OrderBy("position ASC")` | Order rows by the Java position field as Hibernate loads them. | SQL may otherwise return any order. |
| 54 | `List<FactorSnapshot> breakdown = new ArrayList<>();` | Allocate a separate mutable list while constructing each snapshot. | Sharing a static list would mix requests. |
| 56 | `protected ValidationResultEntity() {` | Allow framework reconstruction and package-local snapshot creation. | Hibernate needs a no-argument constructor. |

## ValidationResultRepository

[src/main/java/com/premisefold/persistence/ValidationResultRepository.java](../src/main/java/com/premisefold/persistence/ValidationResultRepository.java)

Spring Data discovers this interface and supplies the runtime implementation. Inherited methods include saveAndFlush, delete, flush, existsById and count. The service calls it inside transactions. JPQL refers to Java types and properties that Hibernate resolves to columns.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.persistence;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `import com.premisefold.dto.ValidationHistoryItem;` | JPA projection with the five public summary fields. | See the import rule above. |
| 4 | `import org.springframework.data.domain.Page;` | Spring Data result containing items and count metadata. | See the import rule above. |
| 5 | `import org.springframework.data.domain.Pageable;` | Spring Data offset and size contract. | See the import rule above. |
| 6 | `import org.springframework.data.jpa.repository.EntityGraph;` | Spring Data's per-query fetch plan. | See the import rule above. |
| 7 | `import org.springframework.data.jpa.repository.JpaRepository;` | Provides the standard Spring Data JPA operations and flush. | See the import rule above. |
| 8 | `import org.springframework.data.jpa.repository.Query;` | Supplies the JPQL summary and count statements. | See the import rule above. |
| 10 | `import java.util.Optional;` | Expresses an absent UUID lookup without a null entity. | See the import rule above. |
| 11 | `import java.util.UUID;` | Java's type for generated identifiers and parsed URL values. | See the import rule above. |
| 13 | `public interface ValidationResultRepository extends JpaRepository<ValidationResultEntity, UUID> {` | Bind the repository to ValidationResultEntity with UUID identity. | The wrong ID type breaks lookup signatures. |
| 14 | `@Override` | Ask the compiler to verify the inherited method signature. | An accidental overload could miss the fetch plan. |
| 15 | `@EntityGraph(attributePaths = {"idea", "breakdown"})` | Request the profile and breakdown in the detail fetch. The verified SQL joined both. | A missing graph can cause extra queries or leave lazy data unresolved during mapping. |
| 16 | `Optional<ValidationResultEntity> findById(UUID id);` | Find one aggregate by a bound UUID and represent absence with an empty Optional. | The service must translate absence into 404. |
| 18 | `@Query(value = """` | Begin an explicit Spring Data query text block for paginated summaries. | A derived query cannot infer this projection from history alone. |
| 19–20 | `select new com.premisefold.dto.ValidationHistoryItem( r.id, r.idea.name, r.score, r.classification, r.createdAt)` | Construct a history record with id, joined name, decimal score, label and time in constructor order. | Incompatible argument order or types fail query creation or execution. |
| 21 | `from ValidationResultEntity r` | Read from the result entity aliased r. The profile name creates a join. | Joining the factor collection here would multiply the summary rows. |
| 22 | `order by r.createdAt desc, r.id desc` | Sort newest first, breaking ties by descending UUID. | Equal timestamps could move entries between adjacent pages. |
| 23 | `""", countQuery = "select count(r) from ValidationResultEntity r")` | Give Spring a count query over only the result table for pagination. | Counting joined breakdown rows would inflate the total. |
| 24 | `Page<ValidationHistoryItem> history(Pageable pageable);` | Accept the service's Pageable and return a Page of DTOs containing metadata and content. | Returning entities here can cause one extra relation load per history item. |

## EvaluationMapper

[src/main/java/com/premisefold/persistence/EvaluationMapper.java](../src/main/java/com/premisefold/persistence/EvaluationMapper.java)

A stateless utility keeps database field names and historical reads separate from scoring. It has no shared per-request state. The service calls these static methods directly. Only the write path refers to live factor definitions.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.persistence;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `import com.premisefold.dto.StartupValidationResponse;` | Public response record and its nested factor Row. | See the import rule above. |
| 4 | `import com.premisefold.enums.EvaluationFactor;` | Original enum for rating order, weights and API keys. | See the import rule above. |
| 5 | `import com.premisefold.model.ScoreBreakdown;` | One immutable Java engine row. | See the import rule above. |
| 6 | `import com.premisefold.model.StartupIdea;` | The seven-field domain profile. | See the import rule above. |
| 7 | `import com.premisefold.model.ValidationResult;` | The domain value returned by the scoring engine. | See the import rule above. |
| 9 | `import java.math.BigDecimal;` | An exact decimal value for PostgreSQL numeric columns. | See the import rule above. |
| 10 | `import java.time.Instant;` | An absolute point in time, rendered in UTC. | See the import rule above. |
| 11 | `import java.time.temporal.ChronoUnit;` | The microsecond unit for PostgreSQL precision. | See the import rule above. |
| 12 | `import java.util.Locale;` | ROOT supplies locale-independent casing for keys. | See the import rule above. |
| 13 | `import java.util.regex.Pattern;` | Compiled expression for underscore-separated enum names. | See the import rule above. |
| 15 | `public final class EvaluationMapper {` | Prevent subclasses of this conversion utility. | There is a single mapping convention. |
| 16 | `private static final Pattern WORD_BREAK = Pattern.compile("_([a-z])");` | Compile a pattern once to recognize underscore followed by a lowercase letter. | Repeated compilation wastes work and inconsistent patterns would break keys. |
| 18 | `private EvaluationMapper() {` | Hide the constructor. Callers use the class name for static operations. | Creating a mapper object is unnecessary. |
| 21 | `public static String key(EvaluationFactor factor) {` | Accept a domain factor and return its API key as a String. | Criteria and submitted keys must agree. |
| 22 | `String lower = factor.name().toLowerCase(Locale.ROOT);` | Lowercase the enum name using a locale-independent rule. | A different system locale can alter public keys. |
| 23 | `return WORD_BREAK.matcher(lower).replaceAll(match -> match.group(1).toUpperCase(Locale.ROOT));` | Remove each underscore and uppercase the captured letter. MARKET_DEMAND becomes marketDemand. | Malformed keys reject otherwise correct requests. |
| 26 | `public static ValidationResultEntity snapshot(ValidationResult result, String version, String limitations) {` | Accept a domain result plus rubric version and disclaimer. Return a new result entity. | Passing live web input here would bypass domain validation. |
| 27 | `Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);` | Read the clock once and trim nanoseconds to PostgreSQL microseconds. | Untrimmed fractional time can make POST and GET differ. |
| 28 | `StartupIdea source = result.idea();` | Get the original startup reference held by ValidationResult. | Constructing another demo here would overwrite real inputs. |
| 29 | `var idea = new StartupIdeaEntity();` | Allocate a new profile for every call. | Reusing a profile by name would mix founders. |
| 30 | `idea.name = source.getName();` | Copy the immutable startup name into the profile. | The history projection reads this field. |
| 31 | `idea.problem = source.getProblem();` | Preserve the founder's problem statement. | Null is rejected by the schema. |
| 32 | `idea.solution = source.getSolution();` | Copy the proposed solution independently. | A swapped field corrupts the description. |
| 33 | `idea.targetCustomers = source.getTargetCustomers();` | Copy the intended customer group. | Omission loses the segment in later reads. |
| 34 | `idea.country = source.getCountry();` | Carry the target country through unchanged. | Adding a location multiplier here would change the approved method. |
| 35 | `idea.industry = source.getIndustry();` | Copy the required industry. | The input contract requires seven fields. |
| 36 | `idea.revenueModel = source.getRevenueModel();` | Retain the revenue model wording. | An unrelated default could overwrite founder input. |
| 37 | `idea.createdAt = now;` | Use the shared creation instant for the profile. | A null timestamp fails on flush. |
| 39 | `var saved = new ValidationResultEntity();` | Allocate a transient evaluation with an empty breakdown list. | A new evaluation needs its own identity and factors. |
| 40 | `saved.idea = idea;` | Connect the result to the newly allocated profile. | Hibernate follows this reference during cascade persist. |
| 41 | `saved.score = BigDecimal.valueOf(result.totalScore());` | Convert the computed total to a decimal using the engine's double representation. | An integer cast would drop half-points. |
| 42 | `saved.classification = result.category().label();` | Copy the existing classification label. | An enum constant name would change the public contract. |
| 43 | `saved.strongestFactor = key(result.strongest());` | Encode the strongest enum as its public key. | This preserves the engine's tie-breaking rule. |
| 44 | `saved.weakestFactor = key(result.weakest());` | Encode the weakest enum with the identical convention. | The client links it to a breakdown row. |
| 45 | `saved.ratingsSource = "FOUNDER_PROVIDED";` | Label the supplied values as founder ratings for all current evaluations. | An incorrect source would suggest independent evidence. |
| 46 | `saved.methodologyVersion = version;` | Copy the method version received from ValidationService. | Readers must distinguish old and new methods. |
| 47 | `saved.limitations = limitations;` | Copy the scoring caveat with the historical record. | A later disclaimer change must not rewrite older rows. |
| 48 | `saved.createdAt = now;` | Copy the shared Instant used for history sorting. | The client needs an unambiguous creation time. |
| 50 | `for (ScoreBreakdown row : result.breakdown()) {` | Traverse the engine's ordered list once. | Skipping a row would make the breakdown incomplete. |
| 51 | `var detail = new FactorSnapshot();` | Create a different value object for this iteration. | Reusing one object would duplicate the final row. |
| 52 | `detail.key = key(row.factor());` | Derive the stable key before saving. | Missing keys violate the composite identity. |
| 53 | `detail.label = row.factor().label();` | Store the factor's display label at calculation time. | Later renaming must not change a past result. |
| 54 | `detail.position = saved.breakdown.size();` | Use the current list length before appending to produce 0 through 7. | Setting a constant position violates the unique ordering rule. |
| 55 | `detail.rating = row.rating();` | Copy the raw integer from the scored row. | Replacing it with points confuses two units. |
| 56 | `detail.weight = row.weight();` | Capture the actual weight used for this score. | The retrieval path cannot depend on later enum values. |
| 57 | `detail.contribution = BigDecimal.valueOf(row.contribution());` | Convert the engine's contribution to decimal for JDBC binding. | Recalculation would introduce a second scoring algorithm. |
| 58 | `saved.breakdown.add(detail);` | Append the assembled value to the owning entity. | Hibernate only writes values reachable from the collection. |
| 60 | `return saved;` | Return the complete graph to the service before persistence. | Returning before the loop would lose rows. |
| 63 | `public static StartupValidationResponse response(ValidationResultEntity saved) {` | Read a newly flushed or explicitly fetched aggregate and return a public record. | Returning the JPA entity would expose persistence internals. |
| 64 | `var idea = saved.idea;` | Use the associated profile already present on save or fetched by the repository graph. | An unloaded association would not provide its fields safely. |
| 65 | `var rows = saved.breakdown.stream()` | Begin conversion of saved rows in stored order. | A new enum walk would break older snapshots. |
| 66–67 | `.map(row -> new StartupValidationResponse.Row( row.key, row.label, row.rating, row.weight, row.contribution.doubleValue()))` | Build each public row from stored values. Decimal points become the established API double. | Swapping rating and weight would corrupt the breakdown. |
| 68 | `.toList();` | Collect into a read-only list for the outgoing record. | A mutable collection exposes changes after mapping. |
| 69–70 | `return new StartupValidationResponse(saved.id, saved.createdAt, idea.name, idea.problem, idea.solution, idea.targetCustomers, idea.country, idea.industry, idea.revenueModel, saved.score.doubleValue(),` | Construct the detail DTO with generated ID, timestamp, seven profile fields and total. | Field order must match the record constructor. |
| 71 | `saved.classification, rows, saved.strongestFactor, saved.weakestFactor,` | Pass the saved category, rows and extreme keys. | These must match the original evaluation. |
| 72 | `saved.ratingsSource, saved.methodologyVersion, saved.limitations);` | Finish with provenance, rubric version and caveat. Return the DTO to the service. | Omission breaks the Phase II response contract. |

## StartupValidationResponse

[src/main/java/com/premisefold/dto/StartupValidationResponse.java](../src/main/java/com/premisefold/dto/StartupValidationResponse.java)

This Java record is the common POST and detail GET shape. The compiler generates the canonical constructor, accessors and value equality. Jackson sends these values without serializing a managed entity. Row is a nested record.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.dto;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import java.time.Instant;` | An absolute point in time, rendered in UTC. | See the import rule above. |
| 4 | `import java.util.List;` | Maintains the order of factors, classifications or result rows. | See import rule. |
| 5 | `import java.util.UUID;` | Java's type for generated identifiers and parsed URL values. | See the import rule above. |
| 7 | `public record StartupValidationResponse(` | Keep the public result shape independent of storage and internal record names. | Returning the domain record directly could lose the derived weight. |
| 8 | `UUID id,` | Add the generated evaluation UUID for later requests. | A client could not address this specific evaluation. |
| 9 | `Instant createdAt,` | Expose the original instant in UTC. | A fresh time on each read would misstate history. |
| 10 | `String startupName,` | Return the original profile name for identification. | Copy it from the actual evaluated profile. |
| 11 | `String problem,` | Return the original problem text. | A future details screen would have incomplete context. |
| 12 | `String solution,` | Return the proposed solution. | Keeping it distinct avoids mixing the two descriptions. |
| 13 | `String targetCustomers,` | Return the customer segment. | A future analysis needs the intended audience. |
| 14 | `String country,` | Include the submitted target country. | Context remains independent of the arithmetic. |
| 15 | `String industry,` | Return the required industry. | The saved profile should round trip. |
| 16 | `String revenueModel,` | Return the original revenue model. | It must not be inferred from the ratings. |
| 17 | `double score,` | Expose the numeric domain score in points. | Sending 750 tenths would change the scale. |
| 18 | `String classification,` | Read the human-readable classification. | Sending an enum name alone would change the contract. |
| 19 | `List<Row> breakdown,` | Carry the ordered list of eight public rows. | A missing row would hide part of the calculation. |
| 20 | `String strongestFactor,` | Carry the key for the highest raw rating. | The highest-weight factor need not have the best rating. |
| 21 | `String weakestFactor,` | Carry the key for the earliest minimum rating. | Reordering can affect ties. |
| 22 | `String ratingsSource,` | Identify the source as FOUNDER_PROVIDED. | Omission obscures the unverified origin. |
| 23 | `String methodologyVersion,` | Label the rubric independently of the URL version. | Changing rules without a new version would complicate comparison. |
| 24 | `String limitations) {` | Tell clients the heuristic's limitations. | Do not infer a success probability. |
| 26 | `public record Row(String key, String label, int rating, int weight, double contribution) {` | Each row accepts two strings, two integers and a double. A row names one key and label, the founder's rating, the factor weight and its points. | The weight is a derived Java method and must be mapped explicitly. |

## ValidationHistoryItem

[src/main/java/com/premisefold/dto/ValidationHistoryItem.java](../src/main/java/com/premisefold/dto/ValidationHistoryItem.java)

This compact Java record is created by the repository's JPQL constructor expression. It avoids loading full profiles and factor tables.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.dto;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `import java.math.BigDecimal;` | An exact decimal value for PostgreSQL numeric columns. | See the import rule above. |
| 4 | `import java.time.Instant;` | An absolute point in time, rendered in UTC. | See the import rule above. |
| 5 | `import java.util.UUID;` | Java's type for generated identifiers and parsed URL values. | See the import rule above. |
| 7 | `public record ValidationHistoryItem(` | Declare the public record with an implicit canonical constructor and accessors. | The repository names this exact type in JPQL. |
| 8 | `UUID id, String startupName, BigDecimal score, String classification, Instant createdAt) {` | Accept the five projected values in order. BigDecimal matches the mapped score and Instant preserves the timestamp. | A mismatched type can prevent query execution. |

## ValidationHistory

[src/main/java/com/premisefold/dto/ValidationHistory.java](../src/main/java/com/premisefold/dto/ValidationHistory.java)

This DTO owns the externally visible pagination contract. The service constructs it from Spring Data's page.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.dto;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `import java.util.List;` | Ordered collection abstraction for factors or summaries. | See the import rule above. |
| 5 | `public record ValidationHistory(` | Declare a summary envelope with record-generated methods. | Returning a Spring Page directly would tie JSON fields to library internals. |
| 6 | `List<ValidationHistoryItem> items, int page, int size, long totalElements, int totalPages) {` | Carry ordered items, zero-based page number, requested size, long total and number of pages. | Confusing the page length with totalElements breaks navigation. |

## ValidationService

[src/main/java/com/premisefold/service/ValidationService.java](../src/main/java/com/premisefold/service/ValidationService.java)

The service owns the transaction and orchestrates the existing engine, mapping and repository. A public method called through the injected proxy gets transaction advice. Private helpers share the surrounding transaction and return directly.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.service;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.dto.EvaluationCriteriaResponse;` | Public response type for the criteria request. | See import rule. |
| 4 | `import com.premisefold.dto.StartupValidationRequest;` | Request record created from incoming JSON. | See import rule. |
| 5 | `import com.premisefold.dto.StartupValidationResponse;` | Public result record and its row type. | See import rule. |
| 6 | `import com.premisefold.dto.ValidationHistory;` | History envelope carrying summaries and pagination. | See the import rule above. |
| 7 | `import com.premisefold.enums.EvaluationFactor;` | Single source of weights, labels and factor order. | See import rule. |
| 8 | `import com.premisefold.enums.ValidationCategory;` | Source of classification messages and minimum scores. | See import rule. |
| 9 | `import com.premisefold.exception.EvaluationNotFoundException;` | Converts an empty lookup to an explicit application error. | See the import rule above. |
| 10 | `import com.premisefold.exception.InvalidInputException;` | Narrow domain error distinguishable from unexpected failures. | See import rule. |
| 11 | `import com.premisefold.model.StartupIdea;` | Immutable profile built using the seven text fields. | See import rule. |
| 12 | `import com.premisefold.model.ValidationInput;` | Pairs the profile with typed ratings for the calculator. | See import rule. |
| 13 | `import com.premisefold.model.ValidationResult;` | Domain output returned by the engine. | See import rule. |
| 14 | `import com.premisefold.persistence.EvaluationMapper;` | Snapshot, public response and key mapping helpers. | See the import rule above. |
| 15 | `import com.premisefold.persistence.ValidationResultEntity;` | Aggregate root loaded from the repository. | See the import rule above. |
| 16 | `import com.premisefold.persistence.ValidationResultRepository;` | Injected persistence proxy for result aggregates. | See the import rule above. |
| 17 | `import com.premisefold.validation.InputValidator;` | Holds the shared rating bounds and domain checks. | See import rule. |
| 18 | `import org.springframework.data.domain.PageRequest;` | Constructs a zero-based page request. | See the import rule above. |
| 19 | `import org.springframework.stereotype.Service;` | Registers the coordinator for constructor injection. | See import rule. |
| 20 | `import org.springframework.transaction.annotation.Transactional;` | Spring transaction advice marker for service methods. | See the import rule above. |
| 22 | `import java.util.Arrays;` | Opens an ordered stream over enum constants. | See import rule. |
| 23 | `import java.util.EnumMap;` | Typed map designed for the factor enum keys. | See import rule. |
| 24 | `import java.util.Map;` | Key-value data for ratings, fields or public health information. | See import rule. |
| 25 | `import java.util.Set;` | Stores recognized rating keys for exact membership checks. | See import rule. |
| 26 | `import java.util.UUID;` | Java's type for generated identifiers and parsed URL values. | See the import rule above. |
| 27 | `import java.util.stream.Collectors;` | Builds the allowed-key set or joins path segments. | See import rule. |
| 29 | `@Service` | Registers the class for service discovery when the root package is scanned. | The controller constructor would otherwise need another bean definition. |
| 30 | `public class ValidationService {` | Defines the public coordinator. It has no mutable per-request fields. | Avoid storing submitted data on this shared instance. |
| 31 | `private static final String VERSION = "1.0";` | Use the same static rubric identifier in both responses. | Changing it in one route alone would misidentify scores. |
| 32 | `private static final String LIMITATIONS = "Founder ratings are unverified. This heuristic does not predict startup success.";` | Keep the founder-data disclosure in a single shared string. | Leaving it out would obscure what the score measures. |
| 33 | `public static final int MAX_PAGE_SIZE = 50;` | Set a maximum of 50 summaries per request. | Unbounded page sizes can consume excessive memory. |
| 34–35 | `private static final Set<String> KEYS = Arrays.stream(EvaluationFactor.values()) .map(EvaluationMapper::key).collect(Collectors.toUnmodifiableSet());` | Collect the live domain keys through the same mapper used for persistence and criteria. | A duplicate key list could drift from the enum. |
| 36 | `private final ScoringEngine engine;` | One of the two injected dependencies is the private final scoring engine. | Sharing the stateless engine is safe because calculation locals stay in evaluate. |
| 37 | `private final ValidationResultRepository repository;` | Store the injected repository interface in a final field. | Persistence methods require a runtime proxy. |
| 39 | `public ValidationService(ScoringEngine engine, ValidationResultRepository repository) {` | Request the existing engine and new repository through a public constructor. | Spring needs both dependencies registered. |
| 40 | `this.engine = engine;` | Save the provided reference. No new calculator is constructed here. | A second implementation could yield inconsistent results. |
| 41 | `this.repository = repository;` | Retain the repository reference for all requests. | An uninitialized reference cannot execute database operations. |
| 44 | `public EvaluationCriteriaResponse criteria() {` | Return a public criteria record for a call with no arguments. | A criteria request requires no startup data. |
| 45 | `var factors = Arrays.stream(EvaluationFactor.values())` | Begin an ordered stream of actual factors. | A hash-based key iteration could lose the intended order. |
| 46–47 | `.map(f -> new EvaluationCriteriaResponse.Factor(EvaluationMapper.key(f), f.label(), f.weight())) .toList();` | Map each current factor to the public key, label and weight and collect it in order. | A second weight list would diverge from scoring. |
| 48–50 | `var bands = Arrays.stream(ValidationCategory.values()) .map(c -> new EvaluationCriteriaResponse.Band(c.minimumScore(), c.label())) .toList();` | Read category cutoffs and labels directly from the live enum. | Incorrect order would mislead clients selecting a band. |
| 51–53 | `return new EvaluationCriteriaResponse(VERSION, InputValidator.MIN_RATING, InputValidator.MAX_RATING, "Sum (whole rating / 10.0) x weight for all factors.", "Select the first minimumScore at or below the unrounded score.", factors, bands, LIMITATIONS);` | Return the existing criteria DTO with bounds, formula, classification method and caveat. | Clients require the live version even though past results retain their own version. |
| 56 | `@Transactional` | Start a write transaction for the complete public evaluation operation. | Splitting writes can leave an orphan profile after an error. |
| 57 | `public StartupValidationResponse evaluate(StartupValidationRequest request) {` | Accept a request after successful web validation. The return type documents the response contract. | Direct Java clients should call the engine for independent domain validation. |
| 58–59 | `StartupIdea idea = new StartupIdea(request.startupName(), request.problem(), request.solution(), request.targetCustomers(), request.country(), request.industry(), request.revenueModel());` | Construct StartupIdea from exactly the seven decoded profile fields, in constructor order. | Swapped strings compile but corrupt the saved profile. |
| 60 | `ValidationInput input = new ValidationInput(idea, toRatings(request.ratings()));` | Translate supplied keys using toRatings and construct a ValidationInput snapshot. | Unknown and missing factors stop here before calculation. |
| 61 | `ValidationResult result = engine.evaluate(input);` | Pass that reference to the injected engine. Receive its checked ValidationResult including 75.0 for MediQueue. | An engine exception returns through the controller to the advice. |
| 62 | `var snapshot = EvaluationMapper.snapshot(result, VERSION, LIMITATIONS);` | Give the verified domain result and method metadata to the mapper. | Scoring again here would duplicate the engine. |
| 63 | `return EvaluationMapper.response(repository.saveAndFlush(snapshot));` | Save the aggregate, flush pending writes, map the managed result and return it through the proxy, which commits. | An exception prevents a normal success return. Flush alone does not guarantee commit. |
| 66 | `@Transactional(readOnly = true)` | Request a read-only transaction for the detail call. | The association and collection must be available while mapping. |
| 67 | `public StartupValidationResponse find(UUID id) {` | Accept an already parsed evaluation UUID. | The public caller expects the complete response type. |
| 68 | `return EvaluationMapper.response(requireSaved(id));` | Load or throw, then convert stored fields without executing the engine. | Recalculation would alter historical values. |
| 71 | `@Transactional(readOnly = true)` | Group the history query and optional count in a read-only transaction. | This conveys read intent but is not an authorization boundary. |
| 72 | `public ValidationHistory history(int page, int size) {` | Accept the integer page and size and return the public history record. | These are separate from the count of all results. |
| 73–74 | `if (size < 1 \|\| size > MAX_PAGE_SIZE) { throw new InvalidInputException("size", "Choose a size from 1 to " + MAX_PAGE_SIZE + ".");` | Enforce the inclusive 1–50 range and identify size in a 400 error. | A nonpositive value is not a valid PageRequest. |
| 76–77 | `if (page < 0 \|\| (long) page * size > Integer.MAX_VALUE) { throw new InvalidInputException("page", "Choose a nonnegative page with a smaller offset.");` | Reject negative pages and offsets beyond the JPA integer limit. Compute the product in long first. | Integer overflow could turn an excessive offset into a valid-looking value. |
| 79 | `var results = repository.history(PageRequest.of(page, size));` | Ask the repository for a Page using the validated offset parameters. | Fetching before pagination could create large result sets. |
| 80–81 | `return new ValidationHistory(results.getContent(), page, size, results.getTotalElements(), results.getTotalPages());` | Pass items, page index, size, total rows and total pages to the public record constructor. | The client must distinguish navigation metadata from this page's contents. |
| 84 | `@Transactional` | Begin a write transaction around all removals. | A failed delete must leave all related rows unchanged. |
| 85 | `public void delete(UUID id) {` | Receive one UUID. A successful public deletion returns void. | An absent result must propagate as a 404. |
| 86 | `repository.delete(requireSaved(id));` | Fetch that exact record and ask the repository to remove it together with its owned values and profile. | Deleting by name could affect another founder. |
| 87 | `repository.flush();` | Force pending deletes to JDBC while still in the transaction. | A conflict can still undo the operation before commit. |
| 90 | `private ValidationResultEntity requireSaved(UUID id) {` | Use a private helper to share the required lookup across detail and deletion. | Both routes need the same missing-data behavior. |
| 91 | `return repository.findById(id).orElseThrow(EvaluationNotFoundException::new);` | Unwrap a populated Optional or create EvaluationNotFoundException on demand. | Returning null would defer the failure to the mapper. |
| 94 | `private static Map<EvaluationFactor, Integer> toRatings(Map<String, Integer> supplied) {` | A private static helper receives string keys and returns typed enum keys. Nothing is stored across requests. | Converting keys blindly can silently discard unsupported input. |
| 95 | `for (String name : supplied.keySet()) {` | Check every supplied key, including extras. | Counting eight entries alone cannot detect a replaced key. |
| 96–97 | `if (!KEYS.contains(name)) { throw new InvalidInputException("ratings." + name, "Unknown factor. Use the keys from criteria.");` | Reject any unexpected rating key and identify the field. | Ignoring extra ratings would silently accept a typo. |
| 100 | `Map<EvaluationFactor, Integer> ratings = new EnumMap<>(EvaluationFactor.class);` | Allocate a request-local map restricted to EvaluationFactor keys. | An ordinary string map cannot be given directly to the domain. |
| 101 | `for (EvaluationFactor factor : EvaluationFactor.values()) {` | Now iterate over every required enum in its original order. | Checking only keys that arrived misses absent ones. |
| 102 | `String name = EvaluationMapper.key(factor);` | Get the current HTTP key for this enum factor. | Inconsistent casing would hide a submitted value. |
| 103–104 | `if (!supplied.containsKey(name)) { throw new InvalidInputException("ratings." + name, "Supply a whole-number rating for this factor.");` | Require every current factor explicitly before creating ValidationInput. | A missing rating cannot default to zero. |
| 106 | `ratings.put(factor, supplied.get(name));` | Store the submitted Integer under the typed factor without any rounding or defaulting. | A wrong lookup could charge points to another factor. |
| 108 | `return ratings;` | Return the complete map to line 60 for the ValidationInput constructor. | No partial evaluation may reach the engine. |

## ValidationController

[src/main/java/com/premisefold/controller/ValidationController.java](../src/main/java/com/premisefold/controller/ValidationController.java)

Spring MVC matches a method and URL, decodes request arguments and injects the service once via the constructor. Business operations stay in the service. Existing criteria and evaluation mappings are preserved.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.controller;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.dto.EvaluationCriteriaResponse;` | Public response type for the criteria request. | See import rule. |
| 4 | `import com.premisefold.dto.StartupValidationRequest;` | Request record created from incoming JSON. | See import rule. |
| 5 | `import com.premisefold.dto.StartupValidationResponse;` | Public result record and its row type. | See import rule. |
| 6 | `import com.premisefold.dto.ValidationHistory;` | History envelope carrying summaries and pagination. | See the import rule above. |
| 7 | `import com.premisefold.exception.InvalidInputException;` | Typed field rejection translated to 400. | See the import rule above. |
| 8 | `import com.premisefold.service.ValidationService;` | Application layer that maps keys and coordinates the real engine. | See import rule. |
| 9 | `import jakarta.validation.Valid;` | Asks MVC to validate the decoded argument before method invocation. | See import rule. |
| 10 | `import org.springframework.http.HttpStatus;` | Spring status constants, including 204. | See the import rule above. |
| 11 | `import org.springframework.web.bind.annotation.DeleteMapping;` | Spring MVC's DELETE mapping. | See the import rule above. |
| 12 | `import org.springframework.web.bind.annotation.GetMapping;` | Declares an HTTP GET route during MVC mapping registration. | See import rule. |
| 13 | `import org.springframework.web.bind.annotation.PathVariable;` | Spring MVC binds the path segment to a parameter. | See the import rule above. |
| 14 | `import org.springframework.web.bind.annotation.PostMapping;` | Registers the evaluation route for HTTP POST. | See import rule. |
| 15 | `import org.springframework.web.bind.annotation.RequestBody;` | Asks an HTTP message converter to read JSON into the argument. | See import rule. |
| 16 | `import org.springframework.web.bind.annotation.RequestMapping;` | Defines the URL prefix shared by both method mappings. | See import rule. |
| 17 | `import org.springframework.web.bind.annotation.RequestParam;` | Spring MVC binds a query value or its default. | See the import rule above. |
| 18 | `import org.springframework.web.bind.annotation.ResponseStatus;` | Spring MVC's explicit success status for a void method. | See the import rule above. |
| 19 | `import org.springframework.web.bind.annotation.RestController;` | Registers an HTTP controller whose return values are response bodies. | See import rule. |
| 21 | `import java.util.UUID;` | Java's type for generated identifiers and parsed URL values. | See the import rule above. |
| 23 | `@RestController` | Make this a controller whose return values are serialized to the response body. | An unregistered class cannot handle requests. |
| 24 | `@RequestMapping("/api/v1/validation")` | Register the common API version and validation path. | Removing the prefix would break both public URLs. |
| 25 | `public class ValidationController {` | Define the controller type discovered under the root package. | Putting it outside the scan can produce a 404. |
| 27 | `private static final String BY_ID = "/{id:(?!evaluate$\|history$\|criteria$).+}";` | Reserve evaluate, history and criteria in the single-segment ID mapping. The negative lookahead excludes those exact words. | GET on evaluate could otherwise turn into a malformed ID and give 400 instead of 405. |
| 28 | `private final ValidationService service;` | Declare a private final reference to a ValidationService instance. The type specifies what can be injected. The name identifies this controller's field. | Manual construction here would bypass the shared dependency setup. |
| 30 | `public ValidationController(ValidationService service) {` | The single constructor takes the service selected by Spring from the context. | Zero or multiple matching beans can cause startup failure. |
| 31 | `this.service = service;` | Store the reference for both calls. No service is allocated by this assignment. | Omission would leave a required final field uninitialized. |
| 34 | `@GetMapping("/criteria")` | Append the criteria path for GET. | An unsupported verb produces 405. |
| 35 | `public EvaluationCriteriaResponse criteria() {` | Public criteria takes no arguments and returns the response record. | There is no request body to validate. |
| 36 | `return service.criteria();` | Delegate once and return the service's ordered result. | Rebuilding the rubric here could cause weight drift. |
| 39 | `@PostMapping("/evaluate")` | Map POST to the evaluation path. Content conversion chooses a supported reader. | A hard consumes filter intercepted bodyless requests as HTTP 415 during testing. |
| 40 | `public StartupValidationResponse evaluate(@Valid @RequestBody StartupValidationRequest request) {` | RequestBody asks MVC to bind the body to the record. Valid then invokes the validator. Only a successful request enters this method. | Without the body annotation the JSON will not be bound as designed. Omitting validation would lose length and field checks. |
| 41 | `return service.evaluate(request);` | Pass the request reference to the service. Return its response or let a thrown exception reach the advice. | The controller never calculates points or constructs an error string. |
| 44 | `@GetMapping(BY_ID)` | Map a GET matching the shared parameterized path to detail lookup. | The UUID would have no matching route. |
| 45 | `public StartupValidationResponse find(@PathVariable String id) {` | Extract the path variable as text. MVC serializes the response record returned here. | Unbound IDs would prevent lookup. |
| 46 | `return service.find(parseId(id));` | Convert the ID, call the transactional service and return its DTO. | A bypass could return data without its profile or factors. |
| 49 | `@GetMapping("/history")` | Expose the explicit history GET alongside the identifier route. | History must not be parsed as a UUID. |
| 50 | `public ValidationHistory history(@RequestParam(defaultValue = "0") int page,` | Bind the integer page with a default of zero. | A nonnumeric page goes to the type mismatch handler. |
| 51 | `@RequestParam(defaultValue = "10") int size) {` | Bind size with a default of ten. | The service separately checks the allowed range. |
| 52 | `return service.history(page, size);` | Return the validated history envelope from the service. | A controller-side loop could load the whole table. |
| 55 | `@DeleteMapping(BY_ID)` | Restrict removal to DELETE for the shared ID pattern. | A GET must never delete data. |
| 56 | `@ResponseStatus(HttpStatus.NO_CONTENT)` | Instruct MVC to send 204 after a normal return. | The default status on a void handler could be 200. |
| 57 | `public void delete(@PathVariable String id) {` | Accept a path ID for removal with no response body. | Returning an entity would expose data after deletion. |
| 58 | `service.delete(parseId(id));` | Validate the supplied ID and invoke the injected service. Failure propagates to advice. | A success code must wait for a completed transaction. |
| 61 | `private static UUID parseId(String value) {` | A private static helper converts exactly one textual ID to UUID. | Sharing the parser keeps both routes consistent. |
| 62 | `if (!value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {` | Enforce five canonical hexadecimal groups of lengths 8, 4, 4, 4 and 12. | Java can accept shortened groups, so conversion alone is too permissive. |
| 63 | `throw new InvalidInputException("id", "Supply a UUID in 8-4-4-4-12 format.");` | Throw a field-specific input error for malformed text. | Invalid input should return 400 before querying storage. |
| 65 | `return UUID.fromString(value);` | Return the parsed UUID for typed binding in the query. | A valid but absent ID is a separate 404 case. |

## EvaluationNotFoundException

[src/main/java/com/premisefold/exception/EvaluationNotFoundException.java](../src/main/java/com/premisefold/exception/EvaluationNotFoundException.java)

One small exception distinguishes a well-formed UUID with no row from invalid input. It crosses the transaction proxy and reaches the web advice.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.exception;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `public final class EvaluationNotFoundException extends RuntimeException {` | Create a specific unchecked error type that participates in Spring's default rollback rules. | Treating absence as generic input would send 400. |
| 4 | `public EvaluationNotFoundException() {` | Supply a public no-argument constructor usable by the Optional supplier. | No identifier or database message has to enter the error. |
| 5 | `super("Saved evaluation not found.");` | Pass a fixed, safe message to RuntimeException for the 404 envelope. | Leaking a query would reveal internal details. |

## GlobalExceptionHandler

[src/main/java/com/premisefold/exception/GlobalExceptionHandler.java](../src/main/java/com/premisefold/exception/GlobalExceptionHandler.java)

The inherited Spring MVC exception resolver delegates built-in errors to handleExceptionInternal. More specific handlers distinguish application errors from unexpected failures. The new pool reference is used only to diagnose an unclear storage failure. A failed write is never replayed here.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.exception;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.dto.ApiErrorResponse;` | Safe JSON contract used by the advice. | See import rule. |
| 4 | `import jakarta.persistence.PersistenceException;` | Jakarta persistence failure base class. | See the import rule above. |
| 5 | `import javax.sql.DataSource;` | Standard JDBC connection factory abstraction. | See the import rule above. |
| 6 | `import org.springframework.dao.DataAccessException;` | Spring's translated data access exception hierarchy. | See the import rule above. |
| 7 | `import org.springframework.http.HttpHeaders;` | Carries protocol headers such as Allow to the caller. | See import rule. |
| 8 | `import org.springframework.http.HttpStatus;` | Maps a status number to its standard name and reason phrase. | See import rule. |
| 9 | `import org.springframework.http.HttpStatusCode;` | Framework status abstraction passed into the override. | See import rule. |
| 10 | `import org.springframework.http.ResponseEntity;` | Pairs a Java response value with explicit headers and status. | See import rule. |
| 11 | `import org.springframework.http.converter.HttpMessageNotReadableException;` | Spring's missing-body or failed-decoding signal. | See import rule. |
| 12 | `import org.springframework.jdbc.CannotGetJdbcConnectionException;` | Spring's JDBC acquisition failure. | See the import rule above. |
| 13 | `import org.springframework.transaction.TransactionException;` | Spring's transaction manager error family. | See the import rule above. |
| 14 | `import org.springframework.web.bind.MethodArgumentNotValidException;` | Exposes field-level Jakarta constraint failures to MVC. | See import rule. |
| 15 | `import org.springframework.web.bind.annotation.ExceptionHandler;` | Associates an exception type with its response method. | See import rule. |
| 16 | `import org.springframework.web.bind.annotation.RestControllerAdvice;` | Applies shared exception handling to MVC controllers. | See import rule. |
| 17 | `import org.springframework.web.context.request.WebRequest;` | Spring's request abstraction required by the overridden signature. | See import rule. |
| 18 | `import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;` | MVC's error when a query string cannot become an integer. | See the import rule above. |
| 19 | `import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;` | Base class dispatching known MVC exceptions to override points. | See import rule. |
| 20 | `import tools.jackson.core.JacksonException;` | Supplies the structured JSON path without copying a parser dump. | See import rule. |
| 22 | `import java.sql.SQLException;` | Driver error with SQLSTATE details for safe classification. | See the import rule above. |
| 23 | `import java.sql.SQLTransientConnectionException;` | JDBC transient connection failure, including pool timeouts. | See the import rule above. |
| 24 | `import java.util.Map;` | Key-value data for ratings, fields or public health information. | See import rule. |
| 25 | `import java.util.Objects;` | Null-safe value conversion and filtering of path entries. | See import rule. |
| 26 | `import java.util.TreeMap;` | Sorts response field names for consistent diagnostics. | See import rule. |
| 27 | `import java.util.stream.Collectors;` | Builds the allowed-key set or joins path segments. | See import rule. |
| 29 | `@RestControllerAdvice` | Register shared REST exception handling for all controllers. | Without advice, failures could use inconsistent response bodies. |
| 30 | `public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {` | Inherit Spring's built-in dispatch for common web failures. | This preserves standard HTTP status and header decisions. |
| 31 | `private final DataSource dataSource;` | Keep the application's standard JDBC connection source. | Ambiguous transaction errors need an independent liveness check. |
| 33–34 | `public GlobalExceptionHandler(DataSource dataSource) { this.dataSource = dataSource;` | Accept the managed pool via constructor injection and assign the final reference. | Hand construction without a pool would bypass configuration. |
| 37 | `@Override` | Java checks that the protected method overrides the existing hook. | A signature mismatch would leave the base implementation active. |
| 38–39 | `protected ResponseEntity<Object> handleExceptionInternal(Exception failure, Object body, HttpHeaders headers, HttpStatusCode code, WebRequest request) {` | Override Spring's protected response hook. Use the exception, headers and status to create the existing custom envelope. | Changing the signature loses MVC's common failure path. |
| 40 | `HttpStatus status = HttpStatus.valueOf(code.value());` | Convert the supplied standard numeric status to an HttpStatus enum. | The reason and numeric body status should agree. |
| 41 | `Map<String, String> fields = new TreeMap<>();` | Allocate a sorted field-error map for this one failure. | A shared map could leak errors between calls. |
| 42 | `String message = switch (status) {` | Choose a brief public message by HTTP status. | Raw exception messages are unsuitable here. |
| 43 | `case BAD_REQUEST -> "Request validation failed.";` | Group input and decoding errors as bad requests. | A syntax problem must not become a server error. |
| 44 | `case NOT_FOUND -> "Check the API path.";` | Suggest a path correction for 404. | Avoid returning a server filesystem location. |
| 45 | `case METHOD_NOT_ALLOWED -> "Use a supported HTTP method.";` | Give a method hint for 405. | Also retain the protocol's Allow header. |
| 46 | `case UNSUPPORTED_MEDIA_TYPE -> "Send Content-Type application/json.";` | Tell callers which request media type to send for 415. | Changing the JSON content alone cannot fix a bad header. |
| 47 | `default -> status.getReasonPhrase();` | Use the standard reason phrase for any other built-in status. | Clients should never see the original internal exception. |
| 49 | `if (failure instanceof MethodArgumentNotValidException invalid) {` | Recognize a failed method argument validation and bind it to invalid. | These errors include constraint names and rejected data internally. |
| 50 | `invalid.getBindingResult().getFieldErrors().forEach(error -> {` | Walk the binding result's field failures. | A client can receive multiple corrections at once. |
| 51 | `String field = error.getField().replace('[', '.').replace("]", "");` | Normalize ratings[marketDemand] into ratings.marketDemand. | A frontend needs a consistent field identifier. |
| 52 | `fields.putIfAbsent(safePath(field), Objects.toString(error.getDefaultMessage(), "Invalid value."));` | Keep one safe entry per field and provide a fallback when a validator supplies no message. | Null or duplicate details could make the response confusing. |
| 54–55 | `} else if (failure instanceof MethodArgumentTypeMismatchException mismatch) { fields.put(safePath(mismatch.getName()), "Supply a whole number.");` | Catch an MVC integer conversion failure such as page=two and return a correction keyed by the argument name. | Bad query text would otherwise lack an actionable field. |
| 56 | `} else if (failure instanceof HttpMessageNotReadableException unreadable) {` | Distinguish missing or unreadable JSON from a decoded record violating constraints. | The controller has not run in either case. |
| 57 | `String field = jsonField(unreadable);` | Ask jsonField for a usable path or the body fallback. | Parser errors do not always have a property location. |
| 58–59 | `String correction = field.startsWith("ratings.") ? "Supply a whole JSON number from 0 to 10." : "Check the JSON syntax, field names and value types.";` | Choose the rating-specific whole-number hint or general JSON correction. | A malformed document and a quoted rating need different fixes. |
| 60 | `fields.put(field, unreadable.getCause() == null ? "Supply a JSON request body." : correction);` | Choose a body-required message when no parsing cause is present and store the correction. | Missing content needs a different fix from a bad token. |
| 62 | `return response(status, headers, message, fields);` | Delegate to the common response builder, passing through framework headers. | Discarding the headers would lose Allow on a 405. |
| 65 | `private static String jsonField(HttpMessageNotReadableException error) {` | Private static helper accepts the MVC reading exception and returns one path string. | It requires no application state. |
| 66 | `if (error.getCause() instanceof JacksonException json) {` | Only inspect path metadata when the cause is a Jackson exception. | Blind casting would fail for a missing body. |
| 67–68 | `String path = json.getPath().stream().map(JacksonException.Reference::getPropertyName) .filter(Objects::nonNull).collect(Collectors.joining("."));` | Read non-null property names from Jackson's path and join nested names with a dot. | Returning raw exception text could reveal implementation details. |
| 69 | `return safePath(path);` | Filter the resulting path before exposing it. | Reject arbitrary nested or oversized names. |
| 71 | `return "body";` | Use body as a general key when no path exists. | The client can show a form-level correction. |
| 74–75 | `private static String safePath(String field) { return field.matches("(ratings[.])?[a-zA-Z][a-zA-Z0-9]{0,63}") ? field : "body";` | Allow bounded simple property names and ratings paths. Fall back to body for other shapes. | Arbitrary input keys should not appear in diagnostics. |
| 78 | `@ExceptionHandler(InvalidInputException.class)` | Register the handler for known InvalidInputException instances. | Registering the superclass here would mask unexpected argument errors. |
| 79 | `public ResponseEntity<Object> invalidInput(InvalidInputException failure) {` | Receive a typed rejected input and return an explicit HTTP entity. | Only controlled domain and conversion failures use this method. |
| 80 | `String field = failure.field().equals("name") ? "startupName" : failure.field();` | Translate name into startupName for a domain rejection. Preserve other keys. | The front end uses the API property name. |
| 81–82 | `return response(HttpStatus.BAD_REQUEST, HttpHeaders.EMPTY, "Request validation failed.", Map.of(safePath(field), failure.getMessage()));` | Return 400 with the safe field and explicit input message. | This applies only to the deliberate InvalidInputException type. |
| 85 | `@ExceptionHandler(EvaluationNotFoundException.class)` | Route the specific missing-evaluation exception to this handler. | A well-formed missing resource requires 404. |
| 86–87 | `public ResponseEntity<Object> missing(EvaluationNotFoundException failure) { return response(HttpStatus.NOT_FOUND, HttpHeaders.EMPTY, failure.getMessage(), Map.of());` | Return a fixed message and empty field map with HTTP 404. | A missing evaluation is unrelated to field validation. |
| 90 | `@ExceptionHandler({DataAccessException.class, TransactionException.class, PersistenceException.class})` | Register the translated Spring DAO, transaction and Jakarta persistence error families. | A generic catch cannot distinguish a temporary outage. |
| 91 | `public ResponseEntity<Object> persistence(Exception failure) {` | Accept the framework exception and return the standard error response. | Clients depend on the same envelope for every status. |
| 92 | `for (Throwable cause = failure; cause != null; cause = cause.getCause()) {` | Walk nested causes. Spring and Hibernate can wrap a driver exception several times. | Looking only at the outer class can miss the actual SQLSTATE. |
| 93 | `String state = cause instanceof SQLException sql ? Objects.toString(sql.getSQLState(), "") : "";` | Read the JDBC state when present and use an empty string otherwise. | Null state must not cause a secondary error. |
| 94 | `if (state.equals("23505") \|\| state.equals("23503")) {` | Recognize unique-key and foreign-key collisions by PostgreSQL state. | A check violation or programmer error should not become a generic 409. |
| 95–96 | `return response(HttpStatus.CONFLICT, HttpHeaders.EMPTY, "The operation conflicts with stored data.", Map.of());` | Return a conflict message without table names, SQL text or bound values. | Detailed server data must remain private. |
| 98–99 | `if (cause instanceof CannotGetJdbcConnectionException \|\| cause instanceof SQLTransientConnectionException \|\| state.startsWith("08") \|\| state.startsWith("57P0") \|\| state.equals("53300")) {` | Recognize connection acquisition and transient connection errors, SQL connection class 08, server shutdown states and connection capacity exhaustion. | An unavailable database should not be blamed on malformed client data. |
| 100 | `return unavailable();` | Return the shared 503 envelope immediately for a known outage. | A second connection attempt would add delay. |
| 104 | `try (var connection = dataSource.getConnection()) {` | When rollback obscures the cause, borrow a connection once in a try-with-resources block. Closing returns it to the pool. | A leaked probe could exhaust the pool. No failed operation is repeated. |
| 105–106 | `if (!connection.isValid(2)) { return unavailable();` | Validate the connection with a two-second JDBC check. A false result indicates a current outage. | Checking only for a non-null handle cannot establish connectivity. |
| 108–109 | `} catch (SQLException disconnected) { return unavailable();` | Treat a failed probe as storage unavailability. | The original failure can be masked by a second SQL exception. |
| 111 | `logger.error("Persistence operation failed with " + failure.getClass().getSimpleName());` | Log the internal type for diagnosis without logging request values in this handler. | Returning the exception text could disclose SQL or server information. |
| 112–113 | `return response(HttpStatus.INTERNAL_SERVER_ERROR, HttpHeaders.EMPTY, "Unable to complete the storage operation.", Map.of());` | Report a generic 500 if storage is reachable but the operation still failed. | This covers unexpected failures such as the test-only check violation. |
| 116–118 | `private static ResponseEntity<Object> unavailable() { return response(HttpStatus.SERVICE_UNAVAILABLE, HttpHeaders.EMPTY, "Storage is temporarily unavailable.", Map.of());` | Build one 503 response with no fields to correct. Both outage paths use it. | Conflicting messages would hinder recovery. |
| 121 | `@ExceptionHandler(Exception.class)` | Install a less-specific fallback for unhandled exceptions. | Spring still prefers the narrower mappings. |
| 122 | `public ResponseEntity<Object> unexpected(Exception failure) {` | Receive the unexpected exception and return a safe entity. | An unrelated coding defect must stay a server error. |
| 123 | `logger.error("Unexpected failure during API processing", failure);` | Send diagnostic details to the server logger. Keep those logs private. | Client responses must never contain a trace. |
| 124 | `return response(HttpStatus.INTERNAL_SERVER_ERROR, HttpHeaders.EMPTY, "Unable to process this request.", Map.of());` | Return 500 with a fixed explanation and empty field details. | Leaking internal exception text could reveal sensitive information. |
| 127–128 | `private static ResponseEntity<Object> response(HttpStatus status, HttpHeaders headers, String message, Map<String, String> fields) {` | Accept status, preserved headers, safe message and field map in one private response factory. | Preserving headers matters for the Allow header on 405. |
| 129 | `var error = new ApiErrorResponse(status.value(), status.getReasonPhrase(), message, fields);` | Create the API error record with the integer value and reason phrase from the same HTTP status. | Manual duplication could yield conflicting codes. |
| 130 | `return new ResponseEntity<>(error, headers, status);` | Wrap the error, headers and status for MVC. The message converter writes JSON. | Returning only the record could lose the desired HTTP status. |

## TestDatabase

[src/test/java/com/premisefold/TestDatabase.java](../src/test/java/com/premisefold/TestDatabase.java)

A package-private test utility with an implicit constructor supplies real PostgreSQL connection arguments to the Boot test context. It never falls back to the application’s DB_NAME or DB_PASSWORD. Its only state is the optional disposable container. The separate native route is opt-in and uses dedicated credentials on loopback.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold;` | Declares the Java package matching this source directory. | A mismatch breaks name resolution or package scanning. |
| 3 | `import com.github.dockerjava.api.model.ExposedPort;` | Docker's internal PostgreSQL TCP port. | See the import rule above. |
| 4 | `import com.github.dockerjava.api.model.PortBinding;` | Docker binding between a host address and container port. | See the import rule above. |
| 5 | `import com.github.dockerjava.api.model.Ports;` | Docker bindings for the loopback address. | See the import rule above. |
| 6 | `import org.testcontainers.postgresql.PostgreSQLContainer;` | The PostgreSQL-specific Testcontainers launcher. | See the import rule above. |
| 8 | `import java.util.UUID;` | Java's type for generated identifiers and parsed URL values. | See the import rule above. |
| 10 | `final class TestDatabase implements AutoCloseable {` | Make the lifecycle explicit through AutoCloseable. The test calls close after the class finishes. | A lingering test container consumes local resources. |
| 11 | `private static final String NAME = "premisefold_test";` | Fix both the test database and role name to premisefold_test. | Using development identity could contaminate real history. |
| 12 | `private PostgreSQLContainer container;` | Hold the container only when this process creates one. | A separately provisioned server is not owned by the test. |
| 14 | `String[] arguments() {` | Return a String array directly to SpringApplication.run in this JVM. | The server must receive isolated properties before its first connection. |
| 15 | `String port = System.getenv("PF_TEST_PORT");` | Look for an explicit native test port in the environment. | A missing override selects the Docker path. |
| 16 | `String password;` | Declare a local password initialized in each mode. | Do not put a fixed secret in the test source. |
| 17 | `if (port == null) {` | Branch to Testcontainers when no test port was provided. | A Docker error must fail visibly instead of switching databases. |
| 18 | `password = UUID.randomUUID().toString();` | Generate an independent one-run password. | An application password must never be reused. |
| 19–20 | `container = new PostgreSQLContainer("postgres:17") .withDatabaseName(NAME).withUsername(NAME).withPassword(password)` | Configure the PostgreSQL 17 image with the dedicated database, login and generated credential. | Container initialization and JDBC settings must agree. |
| 21–22 | `.withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withPortBindings( new PortBinding(Ports.Binding.bindIp("127.0.0.1"), ExposedPort.tcp(5432))));` | Publish the container's TCP port on a Docker-selected loopback port. This path targets a local daemon. | A fixed public mapping could conflict with other projects or expose test data. |
| 23 | `container.start();` | Start the disposable container and wait for readiness. | Missing Docker or an unavailable image fails test setup. |
| 24 | `port = container.getMappedPort(5432).toString();` | Read the dynamically assigned host port. | The container's internal port can differ from the host mapping. |
| 25–26 | `} else { password = System.getenv("PF_TEST_PASSWORD");` | In native mode read the separate test password. | A development secret must not be used as a fallback. |
| 27–28 | `if (!port.matches("[0-9]{1,5}") \|\| password == null \|\| password.isBlank()) { throw new IllegalStateException("A dedicated PostgreSQL test port and PF_TEST_PASSWORD are required.");` | Check that the override consists of digits and the secret is present. Reject unusable input with a safe message. | The driver still validates the actual port and login. |
| 31 | `String schema = "pf_test_" + UUID.randomUUID().toString().replace("-", "");` | Generate a new schema name with a letter prefix for every run. | Repeated local runs must not share previous test rows. |
| 32 | `String url = "jdbc:postgresql://127.0.0.1:" + port + "/" + NAME + "?currentSchema=" + schema;` | Build a loopback JDBC URL restricted to the test database and current schema. | A remote application URL must never be used for test writes. |
| 33–34 | `return new String[]{ "--server.port=0",` | Ask the test server to use an ephemeral port. The arguments are passed within the JVM. | A fixed port can conflict with a developer's running service. |
| 35–37 | `"--spring.datasource.url=" + url, "--spring.datasource.username=" + NAME, "--spring.datasource.password=" + password,` | Override the application's datasource URL, username and password. | All JPA and JdbcTemplate statements must target the isolated database. |
| 38–40 | `"--spring.flyway.url=" + url, "--spring.flyway.user=" + NAME, "--spring.flyway.password=" + password,` | Explicitly point Flyway at that same test database and role. | The migration connection must stay isolated too. |
| 41–42 | `"--spring.flyway.schemas=" + schema, "--spring.flyway.default-schema=" + schema,` | Register the generated schema with Flyway and make it the default. | Migration history and Hibernate tables must live together. |
| 43 | `"--logging.level.com.premisefold.exception.GlobalExceptionHandler=OFF"` | Silence the advice logger for intentional fault tests. PostgreSQL and Hibernate can still log expected warnings. | A simulated stack trace can obscure the test summary. |
| 47–48 | `@Override public void close() {` | Implement the lifecycle contract for the suite's final callback. | Cleanup must run even after a test failure. |
| 49–50 | `if (container != null) { container.stop();` | Stop only the managed PostgreSQL container if one exists. | A native PostgreSQL instance remains under the test operator's control. |

## ValidationApiTest

[src/test/java/com/premisefold/ValidationApiTest.java](../src/test/java/com/premisefold/ValidationApiTest.java)

A JUnit 5 class with an implicit package-private constructor runs 57 API and persistence cases. Static callbacks manage one real application context for this suite. MockMvc invokes the real mappings and service without a separate network request. A single standalone controller with a deliberately faulty service checks for error leakage. Each test method returns void. An assertion failure or a thrown exception fails the case. The assertions retain earlier behavior and add checks that read PostgreSQL independently.

| Line | Source | Purpose, data and call flow | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.controller.ValidationController;` | The real controller used in the isolated 500 test. | See import rule. |
| 4 | `import com.premisefold.dto.EvaluationCriteriaResponse;` | Public response type for the criteria request. | See import rule. |
| 5 | `import com.premisefold.enums.EvaluationFactor;` | Single source of weights, labels and factor order. | See import rule. |
| 6 | `import com.premisefold.enums.ValidationCategory;` | Source of classification messages and minimum scores. | See import rule. |
| 7 | `import com.premisefold.exception.GlobalExceptionHandler;` | Reuses production error handling in the isolated test. | See import rule. |
| 8 | `import com.premisefold.persistence.ValidationResultRepository;` | Injected persistence proxy for result aggregates. | See the import rule above. |
| 9 | `import com.premisefold.service.ScoringEngine;` | Uses the unchanged Phase I calculator. | See import rule. |
| 10 | `import com.premisefold.service.ValidationService;` | Application layer that maps keys and coordinates the real engine. | See import rule. |
| 11 | `import org.junit.jupiter.api.AfterAll;` | JUnit callback to shut down the server after the suite. | See import rule. |
| 12 | `import org.junit.jupiter.api.BeforeAll;` | JUnit callback to prepare one context for all API cases. | See import rule. |
| 13 | `import org.junit.jupiter.api.Test;` | Registers a regular JUnit Jupiter test. | See import rule. |
| 14 | `import org.junit.jupiter.params.ParameterizedTest;` | Runs the same method against multiple supplied cases. | See import rule. |
| 15 | `import org.junit.jupiter.params.provider.CsvSource;` | Supplies multiple typed arguments per invocation. | See import rule. |
| 16 | `import org.junit.jupiter.params.provider.ValueSource;` | Supplies one argument per invocation. | See import rule. |
| 17 | `import org.springframework.boot.SpringApplication;` | Boot launcher that creates and starts the web context. | See import rule. |
| 18 | `import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;` | Boot Test context wrapper exposing startup failure and the real context. | See import rule. |
| 19 | `import org.springframework.http.MediaType;` | Standard JSON and plain-text media types. | See import rule. |
| 20 | `import org.springframework.dao.DataIntegrityViolationException;` | Expected translated constraint rejection in JDBC assertions. | See the import rule above. |
| 21 | `import org.springframework.jdbc.core.JdbcTemplate;` | Runs independent, parameterized database checks against the test datasource. | See the import rule above. |
| 22 | `import org.springframework.test.web.servlet.MockMvc;` | Runs the Spring MVC request pipeline in process. | See import rule. |
| 23 | `import org.springframework.test.web.servlet.RequestBuilder;` | Represents a request that MockMvc can execute. | See import rule. |
| 24 | `import org.springframework.test.web.servlet.setup.MockMvcBuilders;` | Constructs either a full-context or isolated MVC test. | See import rule. |
| 25 | `import org.springframework.web.context.ConfigurableWebApplicationContext;` | Web context produced by Boot and used for real bean lookup. | See import rule. |
| 26 | `import tools.jackson.databind.JsonNode;` | Read-only use of a JSON tree in assertions. | See import rule. |
| 27 | `import tools.jackson.databind.ObjectMapper;` | Active Jackson mapper used for fixtures and responses. | See import rule. |
| 28 | `import tools.jackson.databind.node.ObjectNode;` | Mutable copy of the sample for one test variation. | See import rule. |
| 30 | `import java.io.IOException;` | Checked error for opening or closing the fixture stream. | See import rule. |
| 31 | `import java.time.Instant;` | An absolute point in time, rendered in UTC. | See the import rule above. |
| 32 | `import java.util.Comparator;` | Java comparator reverses canonical UUID order for the tie test. | See the import rule above. |
| 33 | `import java.util.List;` | Maintains the order of factors, classifications or result rows. | See import rule. |
| 34 | `import java.util.UUID;` | Java's type for generated identifiers and parsed URL values. | See the import rule above. |
| 36 | `import static org.junit.jupiter.api.Assertions.*;` | Static JUnit checks including equality, truth and null assertions. | See import rule. |
| 37 | `import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;` | MockMvc builder for a simulated DELETE. | See the import rule above. |
| 38 | `import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;` | Static GET request builder for MockMvc. | See import rule. |
| 39 | `import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;` | Static POST request builder for MockMvc. | See import rule. |
| 40 | `import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;` | Static MVC matchers for status, headers, content and JSON paths. | See import rule. |
| 42 | `class ValidationApiTest {` | Package-private test class discovered by Maven Surefire. | Without the test naming convention discovery can change. |
| 43 | `private static final String CRITERIA = "/api/v1/validation/criteria";` | Store the criteria path in test code. | A route rename must be deliberate. |
| 44 | `private static final String EVALUATE = "/api/v1/validation/evaluate";` | Store the evaluation path used throughout these checks. | A mismatch would yield 404. |
| 45 | `private static AssertableWebApplicationContext context;` | Keep one Boot Test context wrapper for the class. | The after-all method must close it. |
| 46 | `private static final TestDatabase database = new TestDatabase();` | Create one helper for this suite to manage the isolated database. | Its lifetime must outlast all requests. |
| 47 | `private static ValidationResultRepository repository;` | Keep the real repository for independent reads and row counts. | Handler-only assertions could overlook missing writes. |
| 48 | `private static JdbcTemplate jdbc;` | Keep a JdbcTemplate for querying PostgreSQL independently of JPA. | SQL checks should not rely on cached entities. |
| 49 | `private static MockMvc mvc;` | Keep the in-process MVC client. | Using a different controller setup could miss wiring failures. |
| 50 | `private static ObjectMapper json;` | Share the configured Jackson mapper used for fixtures and responses. | An isolated mapper might behave differently. |
| 51 | `private static ObjectNode sample;` | Keep a base JSON object for the class. Changes always use a copy. | Editing the original would make tests order-dependent. |
| 53–54 | `@BeforeAll static void startServer() throws IOException {` | Run a static JUnit startup callback once and propagate fixture IO failures. | Each test needs the shared application first. |
| 55–56 | `context = AssertableWebApplicationContext.get(() -> (ConfigurableWebApplicationContext) SpringApplication.run(PremiseFoldApplication.class, database.arguments()));` | Start the production launcher with isolated settings inside a Boot assertable context supplier. | A broken migration or database login must fail the suite. |
| 57 | `assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));` | Check that Boot recorded no startup failure. The lambda defers diagnostic formatting. | A failure here means the context never became ready. |
| 58 | `repository = context.getBean(ValidationResultRepository.class);` | Resolve the real Spring Data interface from that context. | A missing proxy would prevent persistence. |
| 59 | `jdbc = context.getBean(JdbcTemplate.class);` | Resolve Spring JDBC on the same test datasource. | Direct assertions must inspect the test database. |
| 60 | `mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();` | Build MockMvc with the actual web context and production MVC configuration. | A controller-only setup would miss mapper and validator changes. |
| 61 | `json = context.getBean(ObjectMapper.class);` | Ask the context for its ObjectMapper bean. | A missing bean fails early. |
| 62–63 | `try (var file = ValidationApiTest.class.getResourceAsStream("/mediqueue.json")) { sample = (ObjectNode) json.readTree(file);` | Open the classpath JSON fixture, parse it with the actual mapper and close the input automatically. | A missing fixture or wrong JSON type halts setup. |
| 67–68 | `@AfterAll static void stopServer() {` | Register the once-per-class shutdown callback. | The pool and the transient server must be closed. |
| 69–71 | `try { if (context != null) { context.close();` | Close a constructed context and release the pool before the server stops. | A failed startup may have no usable context. |
| 73–74 | `} finally { database.close();` | Always close the database helper after attempting context shutdown. | A failing close must not skip container cleanup. |
| 78–79 | `private static RequestBuilder submit(String body) { return post(EVALUATE).contentType(MediaType.APPLICATION_JSON).content(body);` | Build an evaluation POST using the supplied JSON string and media type. | Wrong media types would test 415 rather than validation. |
| 82 | `private static JsonNode send(RequestBuilder request, int expected) throws Exception {` | send takes a request builder and expected status, returning a parsed JsonNode. | An unexpected MVC exception propagates to JUnit. |
| 83–84 | `var result = mvc.perform(request).andExpect(status().is(expected)) .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andReturn();` | Perform the request and require the expected HTTP status and JSON media type before capturing the response. | The empty 204 case deliberately uses MockMvc directly. |
| 85 | `return json.readTree(result.getResponse().getContentAsByteArray());` | Read the response bytes into a tree and return it for further assertions. | Invalid JSON fails immediately. |
| 88–89 | `private static void rejected(String body, String field) throws Exception { JsonNode error = send(submit(body), 400);` | Submit an invalid input and parse its 400 response for subsequent field checks. | Unexpected success would leave a corrupt record. |
| 90 | `assertEquals(400, error.path("status").intValue());` | Require the body status to match the response. | Catches mismatched codes. |
| 91 | `assertEquals("Bad Request", error.path("error").stringValue());` | Require the public Bad Request reason. | Catches an inconsistent error title. |
| 92 | `assertTrue(error.path("fieldErrors").hasNonNull(field), error::toString);` | Check the exact failing key has an explanation. Use the whole response as a diagnostic on failure. | A generic unhelpful error would fail. |
| 93 | `assertFalse(error.has("score"));` | Ensure no score is sent for bad input. | Partial results could look valid. |
| 96–97 | `@Test void contextStartsWithOneRealEngine() {` | Run the application-context test against the real initialized beans. | Missing or duplicate services should fail early. |
| 98 | `assertEquals(1, context.getBeansOfType(ScoringEngine.class).size());` | Require a single ScoringEngine bean. | Detect missing or duplicate registration. |
| 99 | `assertEquals(1, context.getBeansOfType(ValidationService.class).size());` | Require a single ValidationService bean. | Detect incorrect service discovery. |
| 102–104 | `@Test void healthReportsOnlyPublicStatus() throws Exception { JsonNode result = send(get("/api/v1/health"), 200);` | Issue the health GET to check the minimal public response. | A database status field would change this contract. |
| 105 | `assertEquals(2, result.size());` | Require exactly two public fields. | Avoid accidental disclosure of additional configuration. |
| 106 | `assertEquals("UP", result.path("status").stringValue());` | Check the health signal. | Catches incorrect status text. |
| 107 | `assertEquals("PremiseFold", result.path("application").stringValue());` | Check the injected application name. | Catches property drift. |
| 110–112 | `@Test void criteriaReflectDomainAndMatchInputKeys() throws Exception { JsonNode criteria = send(get(CRITERIA), 200);` | Read the criteria document through the actual HTTP mapping. | The engine and the API must expose one rubric. |
| 113 | `assertEquals(0, criteria.path("minRating").intValue());` | Check that zero is the legal minimum. | Clients need the complete scale. |
| 114 | `assertEquals(10, criteria.path("maxRating").intValue());` | Check that ten is the maximum. | Protects the original rubric. |
| 115 | `var factors = criteria.path("factors");` | Select the public factors array. | Later checks require an ordered array. |
| 116 | `var keys = List.copyOf(sample.path("ratings").propertyNames());` | Extract the independent fixture's expected key order. | Catches renamed keys. |
| 117 | `assertEquals(8, factors.size());` | Require exactly eight rows. | Prevents omission or duplicate factors. |
| 118 | `int weight = 0;` | Initialize an independent integer weight accumulator. | This check must start from zero. |
| 119–120 | `for (EvaluationFactor factor : EvaluationFactor.values()) { JsonNode row = factors.get(factor.ordinal());` | Iterate the enum in declaration order and select the matching JSON index. | A reordered list can break the questionnaire. |
| 121 | `assertEquals(keys.get(factor.ordinal()), row.get("key").stringValue());` | Match the input key at the same position. | Guards the form contract. |
| 122 | `assertEquals(factor.label(), row.get("label").stringValue());` | Match the factor's domain display label. | Checks label-to-factor association. |
| 123 | `assertEquals(factor.weight(), row.get("weight").intValue());` | Compare the serialized weight with the real factor weight. | Avoids a duplicate test weight table. |
| 124 | `weight += row.get("weight").intValue();` | Add the actual response weight. | A duplicated or missing value changes the total. |
| 126 | `assertEquals(100, weight);` | Assert exactly 100 available points. | Protects the score scale. |
| 127–128 | `var bands = criteria.get("classifications"); assertEquals(3, bands.size());` | Require all three category bands. | A missing classification leaves scores unexplained. |
| 129–130 | `for (ValidationCategory band : ValidationCategory.values()) { JsonNode entry = bands.get(band.ordinal());` | Select each band's entry by ordinal for label and threshold checks. | A mismatched boundary can put a founder in the wrong band. |
| 131 | `assertEquals(band.label(), entry.get("classification").stringValue());` | Compare label text with the enum. | Prevents inconsistent descriptions. |
| 132 | `assertEquals(band, ValidationCategory.fromScore(entry.get("minimumScore").doubleValue()));` | Run the actual classifier on the published inclusive minimum. | The client should agree with the engine at that point. |
| 136–138 | `@Test void mediQueueReturnsAllEightContributionsThroughRealEngine() throws Exception { JsonNode result = send(submit(sample.toString()), 200);` | Submit the full fictional request to the real engine and database. | Testing a canned controller response would miss broken integration. |
| 139 | `assertEquals("MediQueue", result.get("startupName").stringValue());` | Assert the expected identity. | Detects wrong profile. |
| 140 | `assertEquals(75.0, result.get("score").doubleValue());` | Assert the expected 75.0 total. | Detects arithmetic or mapping drift. |
| 141 | `assertEquals("Promising but requires improvement", result.get("classification").stringValue());` | Assert the expected promising classification. | Detects wrong band. |
| 142 | `assertEquals("FOUNDER_PROVIDED", result.get("ratingsSource").stringValue());` | Assert the expected founder source. | Detects misleading provenance. |
| 143 | `assertEquals("1.0", result.get("methodologyVersion").stringValue());` | Assert the expected methodology version. | Detects version drift. |
| 144 | `assertTrue(result.get("limitations").stringValue().contains("unverified"));` | Assert the expected unverified warning. | Detects missing limitations. |
| 145 | `assertEquals("problemSeverity", result.get("strongestFactor").stringValue());` | Assert the expected strongest key. | Detects incorrect ranking. |
| 146 | `assertEquals("competitiveDifferentiation", result.get("weakestFactor").stringValue());` | Assert the expected earliest tied weakest key. | Detects unstable tie handling. |
| 147 | `double[] points = {18, 16, 10.5, 9, 8, 7, 3, 3.5};` | Keep the eight manually derived points as an independent test oracle. | The engine itself must calculate them. |
| 148–149 | `JsonNode rows = result.get("breakdown"); assertEquals(points.length, rows.size());` | Read the returned breakdown and require the expected eight entries. | Partial serialization would lose explanations. |
| 150–151 | `for (int i = 0; i < points.length; i++) { JsonNode row = rows.get(i);` | Visit each row by index for the existing score, key and weight checks. | Checking the total alone could hide compensating errors. |
| 152 | `assertEquals(points[i], row.get("contribution").doubleValue());` | Check the independently calculated contribution for that position. | Two row errors could cancel in the total. |
| 153 | `assertEquals(EvaluationFactor.values()[i].weight(), row.get("weight").intValue());` | Require the enum weight at this index. | Detects incorrect public weight mapping. |
| 154 | `assertEquals(sample.get("ratings").get(row.get("key").stringValue()), row.get("rating"));` | Look up the original value by the returned key and compare with the raw rating. | Detects swapped or transformed ratings. |
| 156 | `JsonNode repeat = send(submit(sample.toString()), 200);` | Submit identical ratings a second time. | A single request cannot establish repeatability. |
| 157 | `assertNotEquals(id(result), id(repeat));` | Require a different generated ID. | Name-based deduplication would incorrectly merge submissions. |
| 158 | `assertEquals(withoutIdentity(result), withoutIdentity(repeat));` | Compare every field except the two generated identity/time values. | Changing business output on repeat must fail. |
| 161–162 | `private static ObjectNode withoutIdentity(JsonNode response) { ObjectNode copy = (ObjectNode) response.deepCopy();` | Deep-copy a JSON object for comparison only. | Mutating the original would hide errors in later assertions. |
| 163–164 | `copy.remove("id"); copy.remove("createdAt");` | Remove exactly the generated UUID and timestamp from this copy. | Comparing those values for equality would reject valid independent saves. |
| 165 | `return copy;` | Return the normalized object to the equality assertion. | Removing score fields would weaken the regression test. |
| 168–170 | `@ParameterizedTest @CsvSource({"0,RECONSIDER","6,PROMISING","8,STRONG","10,STRONG"}) void changesScoreWhenRatingsChange(int rating, ValidationCategory expected) throws Exception {` | Run four parameterized cases using uniform ratings 0, 6, 8 and 10 and expected categories. | Covers both inclusive boundaries and both extremes. |
| 171–172 | `ObjectNode body = sample.deepCopy(); var ratings = body.withObjectProperty("ratings");` | Clone the fixture and select its nested ratings object. | Fixture mutation could affect other tests. |
| 173 | `List.copyOf(ratings.propertyNames()).forEach(key -> ratings.put(key, rating));` | Snapshot the keys and replace every value with the current test rating. | Changing a single value would invalidate the expected total. |
| 174 | `JsonNode result = send(submit(body.toString()), 200);` | Submit this variant through the real endpoint. | Both extremes must be accepted. |
| 175 | `assertEquals(rating * 10.0, result.get("score").doubleValue());` | Uniform ratings produce ten times that rating in points. | Covers 0, 60, 80 and 100. |
| 176 | `assertEquals(expected.label(), result.get("classification").stringValue());` | Compare the returned label with the expected enum description. | Catches exclusive threshold errors. |
| 179–181 | `@ParameterizedTest @ValueSource(strings = {"startupName","problem","solution","targetCustomers","country","industry","revenueModel"}) void requiresMeaningfulProfileText(String field) throws Exception {` | Invoke once per profile property including country and industry. | Missing any field case would leave a validation gap. |
| 182–184 | `ObjectNode body = sample.deepCopy(); body.remove(field); rejected(body.toString(), field);` | Clone the example, remove the selected field and check the named rejection. | Required properties must fail before persistence. |
| 185 | `rejected(body.putNull(field).toString(), field);` | Replace the selected field with explicit null and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 186 | `rejected(body.put(field, "").toString(), field);` | Replace the selected field with empty string and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 187 | `rejected(body.put(field, " \t ").toString(), field);` | Replace the selected field with spaces and a tab and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 188 | `rejected(body.put(field, "\u00a0").toString(), field);` | Replace the selected field with nonbreaking space and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 189 | `rejected(body.put(field, 42).toString(), field);` | Replace the selected field with an integer token and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 190 | `rejected(body.put(field, true).toString(), field);` | Replace the selected field with a boolean token and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 191 | `rejected(body.put(field, "x".repeat(2001)).toString(), field);` | Replace the selected field with 2,001 characters and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 194–198 | `@Test void rejectsMissingNullAndUnsupportedRatings() throws Exception { ObjectNode body = sample.deepCopy(); body.remove("ratings"); rejected(body.toString(), "ratings");` | Exercise a missing ratings object using a fresh request. | Missing input cannot silently become eight zeroes. |
| 199 | `rejected(body.putNull("ratings").toString(), "ratings");` | Test a null ratings object. | Distinguishes absence from a valid collection. |
| 200 | `rejected(body.put("ratings", "7").toString(), "ratings");` | Submit a string where an object is required. | Catches JSON shape errors. |
| 201–203 | `body = sample.deepCopy(); body.withObjectProperty("ratings").put("virality", 7); rejected(body.toString(), "ratings.virality");` | Add an unsupported factor to a complete fixture and check its precise field path. | Silently ignoring it would mislead API users. |
| 206–208 | `@Test void reportsTheExactMissingOrNullFactor() throws Exception { for (String key : sample.get("ratings").propertyNames()) {` | Loop over every expected rating key in the fixture. | One example cannot cover a typo in another key. |
| 209–211 | `ObjectNode body = sample.deepCopy(); body.withObjectProperty("ratings").remove(key); rejected(body.toString(), "ratings." + key);` | Remove that one key from a copy and expect the exact missing path. | A generic failure would be less useful for correction. |
| 212–213 | `body.withObjectProperty("ratings").putNull(key); rejected(body.toString(), "ratings." + key);` | Reinsert the key with an explicit null value and recheck the field. | A present null needs a different validation route from an absent key. |
| 217–219 | `@ParameterizedTest @ValueSource(strings = {"-1","11","3.5","7.0","1e0","2147483648","true","\"7\"","\"\"","[]","{}"}) void rejectsCoercionAndRangeErrors(String literal) throws Exception {` | Supply forbidden rating literals, including decimals, strings, overflow and nonnumeric shapes, to the same parameterized test. | Jackson must not silently coerce these into accepted integers. |
| 220 | `String body = sample.toString().replace("\"marketDemand\":8", "\"marketDemand\":" + literal);` | Replace the submitted token in raw text, preserving lexical forms such as 7.0. | Parsing first could normalize the test value. |
| 221 | `rejected(body, "ratings.marketDemand");` | Require the precise marketDemand key. | Protects the frontend's input correction path. |
| 224–226 | `@ParameterizedTest @ValueSource(strings = {"","null","{","[]","{\"problem\":","{\"ratings\":{\"problemSeverity\":NaN}}"}) void rejectsEmptyOrUnreadableBody(String body) throws Exception {` | Supply empty, null, malformed, wrong-shaped and non-finite bodies. | Malformed requests must stay safe client errors. |
| 227 | `JsonNode response = send(submit(body), 400);` | Send raw content and require HTTP 400. | An API must not score an unreadable body. |
| 228 | `assertFalse(response.get("fieldErrors").isEmpty());` | Require at least one correction. | Empty feedback would frustrate clients. |
| 229 | `assertFalse(response.has("trace"));` | Ensure no trace field is exposed. | Protects internal details. |
| 232–234 | `@Test void rejectsUnknownPropertiesDuplicatesAndTrailingDocuments() throws Exception { rejected(sample.deepCopy().put("unexpected", "secret").toString(), "unexpected");` | Add an unknown root property to a copy and check the error path before the duplicate-key tests. | A mistyped API field should not be swallowed. |
| 235 | `String duplicate = sample.toString().replace("\"ratings\":{", "\"ratings\":{\"marketDemand\":3,");` | Insert a duplicate key into JSON text, avoiding map deduplication. | A tree could erase the duplicate before submission. |
| 236 | `assertEquals(400, send(submit(duplicate), 400).get("status").intValue());` | Require the duplicate to yield a 400 body and status. | Prevents last-value-wins behavior. |
| 237 | `rejected(sample + "{}", "body");` | Append another JSON object and require a body error. | Trailing documents must fail. |
| 240–242 | `@Test void absentBodyAndAbsentMediaTypeAreDistinct() throws Exception { send(post(EVALUATE), 400);` | Send a POST with neither body nor header. Expect missing-body status 400. | A route-level content-type gate might incorrectly force 415. |
| 243 | `send(post(EVALUATE).content(sample.toString()), 415);` | Submit data with no media type and require 415. | A real body needs a supported converter. |
| 246–247 | `@Test void httpFailuresUseTheSameErrorContract() throws Exception {` | Run the common error envelope test over routing and media failures. | New UUID routes must preserve existing 405 handling. |
| 248 | `JsonNode missing = send(get("/api/v1/missing"), 404);` | Send a request with unknown path and capture the error. | Checks HTTP 404. |
| 249 | `JsonNode wrong = send(get(EVALUATE), 405);` | Send a request with wrong HTTP method and capture the error. | Checks HTTP 405. |
| 250 | `JsonNode type = send(post(EVALUATE).contentType(MediaType.TEXT_PLAIN).content("{}"), 415);` | Send a request with plain text content type and capture the error. | Checks HTTP 415. |
| 251 | `assertEquals(404, missing.get("status").intValue());` | Require 404 in the response body. | The body and HTTP status must agree. |
| 252 | `assertEquals(405, wrong.get("status").intValue());` | Require 405 in the response body. | The body and HTTP status must agree. |
| 253 | `assertEquals(415, type.get("status").intValue());` | Require 415 in the response body. | The body and HTTP status must agree. |
| 254 | `for (JsonNode error : List.of(missing, wrong, type)) {` | Visit all three errors for common shape checks. | Each branch must expose the same fields. |
| 255 | `assertEquals(4, error.size());` | Require four envelope members. | Detects accidental diagnostic additions. |
| 256 | `assertTrue(error.get("fieldErrors").isObject());` | Ensure fieldErrors is an object. | The frontend can always inspect it. |
| 257 | `assertFalse(error.get("error").stringValue().isBlank());` | Require nonblank error text. | A missing title fails. |
| 258 | `assertFalse(error.get("message").stringValue().isBlank());` | Require a nonblank public message. | Clients need a correction. |
| 260 | `mvc.perform(get(EVALUATE)).andExpect(header().string("Allow", "POST"));` | Check the protocol's Allow header for the invalid GET. | The handler must preserve the framework header. |
| 263–264 | `@Test void unexpectedProgrammingErrorBecomesSafe500() throws Exception {` | Run a deliberate application fault in an isolated controller. | A real public failure route would be inappropriate. |
| 265 | `ValidationService broken = new ValidationService(new ScoringEngine(), repository) {` | Construct a temporary service subclass with an engine and the real repository reference. | This uses the new two-argument constructor without changing the production bean. |
| 266–268 | `@Override public EvaluationCriteriaResponse criteria() { throw new IllegalArgumentException("private internal detail");` | Override only criteria to throw a programming exception carrying private test text. | Treating every IllegalArgumentException as client input would misclassify this server error. |
| 271–272 | `MockMvc isolated = MockMvcBuilders.standaloneSetup(new ValidationController(broken)) .setControllerAdvice(context.getBean(GlobalExceptionHandler.class)).build();` | Build a standalone MVC dispatcher with that controller and the actual injected advice instance. | Manually creating the handler would skip its datasource dependency. |
| 273–274 | `String response = isolated.perform(get(CRITERIA)).andExpect(status().isInternalServerError()) .andExpect(jsonPath("$.status").value(500)).andReturn().getResponse().getContentAsString();` | Perform the GET and require both HTTP 500 and a matching JSON status. Capture the raw text for leak checks. | A stack trace or private message in the body would violate the contract. |
| 275 | `assertFalse(response.contains("private internal detail"));` | Reject the private marker in the body. | A leaked exception message fails. |
| 276 | `assertFalse(response.contains("IllegalArgumentException"));` | Reject the Java exception name. | Internal types should not reach clients. |
| 277 | `assertFalse(response.contains("trace"));` | Reject trace content. | Clients get only the safe error envelope. |
| 280–281 | `private static final String ROOT = "/api/v1/validation/"; private static final String HISTORY = ROOT + "history";` | Define the validation root with a trailing separator and derive the static history URL. | One incorrect prefix would misroute every ID test. |
| 283–284 | `private static UUID id(JsonNode saved) { return UUID.fromString(saved.get("id").stringValue());` | Extract the id string and parse a real UUID from each successful response. | Missing or malformed identifiers fail immediately. |
| 287–288 | `private static long count(String query, Object... args) { return jdbc.queryForObject(query, Long.class, args);` | Run a parameterized scalar query through JdbcTemplate and return its long count. | Bound arguments avoid assembling SQL from request text. |
| 291–294 | `private static List<Long> totals() { return List.of(count("select count(*) from startup_ideas"), count("select count(*) from validation_results"), count("select count(*) from evaluation_breakdowns"));` | Take a three-table row count snapshot in fixed order. | Only checking results could miss orphan profiles or partial factors. |
| 297–298 | `@Test void runsFlywayOnIsolatedPostgres() {` | Test the actual database identity and migration history. | An in-memory substitute cannot satisfy this contract. |
| 299 | `assertEquals("premisefold_test", jdbc.queryForObject("select current_database()", String.class));` | Require the dedicated test database name. | An accidental development connection must be detected. |
| 300 | `assertTrue(jdbc.queryForObject("select current_schema()", String.class).startsWith("pf_test_"));` | Require the generated test namespace prefix. | The public schema must stay outside these tests. |
| 301 | `assertEquals(1, count("select count(*) from flyway_schema_history where version = '1' and success"));` | Query Flyway history for one successful V1 entry. | A manually created table is not evidence of migration success. |
| 304–305 | `@Test void roundTripsACompleteSnapshot() throws Exception {` | Start a saved-evaluation round trip spanning HTTP, repository and SQL. | The same request must be visible outside the saving transaction. |
| 306–307 | `JsonNode saved = send(submit(sample.toString()), 200); UUID id = id(saved);` | POST the fixture and parse the returned UUID for independent operations. | Reusing a fixed known UUID could hide a save failure. |
| 308 | `Instant.parse(saved.get("createdAt").stringValue());` | Parse the timestamp as an Instant. | A non-ISO or missing timestamp breaks the test. |
| 309 | `assertEquals(saved, send(get(ROOT + id), 200));` | GET by UUID and compare the entire JSON tree. | This detects changes to precision, ordering, timestamps or metadata. |
| 310 | `assertTrue(repository.findById(id).isPresent());` | Verify an independent repository lookup returns a result. | A fabricated HTTP response must not pass. |
| 311–313 | `for (String field : sample.propertyNames()) { if (!field.equals("ratings")) { assertEquals(sample.get(field), saved.get(field));` | Check every original profile field. Ratings appear in breakdown rows and have their own checks. | Verifies that all seven strings survived mapping. |
| 316–320 | `assertEquals(1, count(""" select count(*) from validation_results r join startup_ideas s on s.id = r.startup_idea_id where r.id = ? and s.startup_name = ? and s.target_country = ? and r.total_score = 75.0 and r.classification = ? and r.methodology_version = '1.0' """, id, "MediQueue", "India", "Promising but requires improvement"));` | Bind the generated UUID, expected name, country and classification to a join with score 75.0 and version 1.0. Require one matching pair. | A missing, duplicated or mislinked profile would fail the count. |
| 321 | `assertEquals(8, count("select count(*) from evaluation_breakdowns where validation_result_id = ?", id));` | Count the factor rows for this specific UUID. | An incomplete write must fail the test. |
| 322 | `assertEquals(100, count("select sum(weight) from evaluation_breakdowns where validation_result_id = ?", id));` | Sum stored weights in PostgreSQL and require 100. | The criteria endpoint alone does not prove stored weights. |
| 325–327 | `@Test void readsHistoricalValuesWithoutRescoring() throws Exception { UUID id = id(send(submit(sample.toString()), 200));` | Save a separate snapshot for a test-only historical-data scenario. | Other tests should not depend on its ID. |
| 328 | `jdbc.update("update validation_results set methodology_version = 'old', total_score = 74.0 where id = ?", id);` | Change the test row's version and total to a distinct historical fixture. | Using today's engine would overwrite this sentinel value. |
| 329–332 | `jdbc.update(""" update evaluation_breakdowns set factor_label = 'Old label', weight = 19, weighted_contribution = 17 where validation_result_id = ? and factor_position = 0 """, id);` | Change only position zero of that result to a synthetic old label, weight and points. This is test setup, not a migration. | The reader must use stored values independently of the enum. |
| 333–335 | `JsonNode result = send(get(ROOT + id), 200); assertEquals("old", result.get("methodologyVersion").stringValue()); assertEquals(74.0, result.get("score").doubleValue());` | Read by ID and verify the synthetic version and total. | Detects recomputing historical results on GET. |
| 336–339 | `JsonNode row = result.get("breakdown").get(0); assertEquals("Old label", row.get("label").stringValue()); assertEquals(19, row.get("weight").intValue()); assertEquals(17.0, row.get("contribution").doubleValue());` | Inspect the first returned factor and require all three synthetic values. | Copying current weights or labels would fail. |
| 342–343 | `@Test void pagesNewestFirstAndBreaksTiesByUuid() throws Exception {` | Run an ordering and page-boundary test. | A history query needs stable behavior at tied timestamps. |
| 344–346 | `UUID early = id(send(submit(sample.toString()), 200)); UUID one = id(send(submit(sample.toString()), 200)); UUID two = id(send(submit(sample.toString()), 200));` | Create three independent evaluations with distinct generated UUIDs. | Existing data should not determine the test order. |
| 347–348 | `jdbc.update("update validation_results set created_at = '2100-01-01T00:00:00Z' where id = ?", early); jdbc.update("update validation_results set created_at = '2101-01-01T00:00:00Z' where id in (?, ?)", one, two);` | Assign the first record an earlier date and the other two the same later instant in the test schema. | A deliberate tie verifies the second sort key. |
| 349 | `var expected = List.of(one.toString(), two.toString()).stream().sorted(Comparator.reverseOrder()).toList();` | Construct the expected descending canonical UUID order independently of PostgreSQL. | Natural Java signed UUID comparison could disagree with byte ordering. |
| 350 | `JsonNode first = send(get(HISTORY + "?size=2"), 200);` | Request two items using the default first page. | A wrong offset can skip the newest evaluation. |
| 351–352 | `assertEquals(0, first.get("page").intValue()); assertEquals(2, first.get("size").intValue());` | Require page zero and the requested size two. | Confusing page number and offset breaks navigation. |
| 353–354 | `assertEquals(repository.count(), first.get("totalElements").longValue()); assertEquals((repository.count() + 1) / 2, first.get("totalPages").intValue());` | Compare the overall result count and ceiling of count divided by two against repository values. | Factor joins could inflate the total or lose the last page. |
| 355–357 | `for (int i = 0; i < 2; i++) { JsonNode item = first.get("items").get(i); assertEquals(expected.get(i), item.get("id").stringValue());` | Walk the two summaries and verify their IDs in order. | An unstable sort could duplicate or skip results between pages. |
| 358–360 | `assertEquals("MediQueue", item.get("startupName").stringValue()); assertEquals(75.0, item.get("score").doubleValue()); assertFalse(item.has("breakdown"));` | Require the name and score but exclude full factor details. | List responses should remain small. |
| 362–363 | `JsonNode second = send(get(HISTORY + "?page=1&size=2"), 200); assertEquals(early, id(second.get("items").get(0)));` | Read the next page and require the older test result first. | Catches an incorrect offset calculation. |
| 364 | `assertEquals(10, send(get(HISTORY), 200).get("size").intValue());` | Check the default page size of ten. | Unbounded history should not be the default. |
| 365 | `assertTrue(send(get(HISTORY + "?page=9999"), 200).get("items").isEmpty());` | A far, valid page returns an empty list. | No more items is a successful page response. |
| 368–370 | `@ParameterizedTest @ValueSource(strings = {"page=-1", "size=0", "size=-1", "size=51", "page=two", "size=1.5", "page=2147483647"}) void rejectsBadPagination(String query) throws Exception {` | Exercise negative, zero, oversized, fractional, nonnumeric and overflowing offsets in seven invocations. | Bad numbers must not reach an expensive or invalid SQL query. |
| 371–372 | `JsonNode error = send(get(HISTORY + "?" + query), 400); assertTrue(error.get("fieldErrors").has(query.split("=")[0]));` | Require a 400 and the name of the invalid query parameter. | Rejecting input without a repairable field loses specificity. |
| 375–377 | `@ParameterizedTest @ValueSource(strings = {"broken", "1-1-1-1-1", "bad-id-123", "11111111111111111111111111111111"}) void rejectsBadIdsForBothVerbs(String value) throws Exception {` | Supply four malformed UUID forms including shortened and undashed forms. | The API accepts a canonical format on both operations. |
| 378–379 | `assertTrue(send(get(ROOT + value), 400).get("fieldErrors").has("id")); assertTrue(send(delete(ROOT + value), 400).get("fieldErrors").has("id"));` | Require an id field error for both GET and DELETE. | Both paths must share validation before touching data. |
| 382–383 | `@Test void deletesOnlyOneOfTwoEvaluationsWithTheSameName() throws Exception {` | Test deletion safety with identical startup names. | This protects the independent snapshot design. |
| 384–385 | `JsonNode keep = send(submit(sample.toString()), 200); UUID remove = id(send(submit(sample.toString()), 200));` | Create one retained example and a second, disposable ID. | Deleting by name would remove the wrong result. |
| 386 | `UUID idea = jdbc.queryForObject("select startup_idea_id from validation_results where id = ?", UUID.class, remove);` | Read the internal profile UUID from the second evaluation before removal. | The child cleanup test needs the exact owner. |
| 387 | `mvc.perform(delete(ROOT + remove)).andExpect(status().isNoContent()).andExpect(content().string(""));` | Delete only the disposable ID and require 204 with an empty body. | A JSON success body would violate the HTTP contract. |
| 388 | `assertFalse(repository.existsById(remove));` | Verify the repository cannot find the deleted result. | A success status alone cannot establish deletion. |
| 389–390 | `assertEquals(0, count("select count(*) from startup_ideas where id = ?", idea)); assertEquals(0, count("select count(*) from evaluation_breakdowns where validation_result_id = ?", remove));` | Use two direct counts to ensure the profile and all factor rows disappeared. | A leaked dependent record would preserve private data. |
| 391–392 | `assertEquals(404, send(get(ROOT + remove), 404).get("status").intValue()); assertEquals(404, send(delete(ROOT + remove), 404).get("status").intValue());` | Check 404 on a subsequent read and repeat deletion. | Missing IDs must not appear to succeed. |
| 393 | `assertEquals(keep, send(get(ROOT + id(keep)), 200));` | Read the retained UUID and compare every value with the original. | Detects cascades reaching a different evaluation. |
| 396–398 | `@Test void enforcesBothForeignKeysAndFactorUniqueness() throws Exception { UUID id = id(send(submit(sample.toString()), 200));` | Create an isolated record for direct integrity checks. | The database must guard writes even outside the service. |
| 399–400 | `assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update validation_results set startup_idea_id = ? where id = ?", UUID.randomUUID(), id));` | Try an absent profile UUID and expect a translated integrity failure. | Tests the result-to-idea foreign key. |
| 401–404 | `assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(""" update evaluation_breakdowns set validation_result_id = ? where validation_result_id = ? and factor_position = 0 """, UUID.randomUUID(), id));` | Move the first factor to a random nonexistent result using bound parameters. | Tests the factor-to-result foreign key. |
| 405–408 | `assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(""" update evaluation_breakdowns set evaluation_factor = 'problemSeverity' where validation_result_id = ? and factor_position = 1 """, id));` | Rename the second factor to match the first within a single evaluation. | The composite primary key must reject duplicates. |
| 409–410 | `assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update evaluation_breakdowns set rating = 11 where validation_result_id = ?", id));` | Try to store rating 11 through SQL and expect a check violation. | Verifies the database range even if Java validation is bypassed. |
| 413–415 | `@Test void rollsBackTheEntireWriteWhenTheEighthFactorFails() throws Exception { List<Long> before = totals();` | Record all three table counts before the partial-write test. | Rollback requires comparison with a baseline. |
| 416 | `jdbc.execute("alter table evaluation_breakdowns add constraint fail_eighth check (factor_position < 7) not valid");` | Temporarily reject factor position seven for new writes. NOT VALID avoids rechecking existing test rows. | The failure must occur late, after earlier inserts were attempted. |
| 417–418 | `try { JsonNode error = send(submit(sample.toString()), 500);` | Submit a completely valid request and expect 500 when the database rejects row eight. | An input error would test the wrong layer. |
| 419–420 | `assertEquals("Unable to complete the storage operation.", error.get("message").stringValue()); assertFalse(error.toString().contains("fail_eighth"));` | Require the safe storage message and verify the internal check name stays private. | Raw SQL diagnostics would leak implementation details. |
| 421 | `assertEquals(before, totals());` | Compare all three counts after rollback with the baseline. | Any committed part of that evaluation fails the assertion. |
| 422–423 | `} finally { jdbc.execute("alter table evaluation_breakdowns drop constraint fail_eighth");` | Remove only the temporary test constraint regardless of assertion outcome. | A remaining guard would poison later requests. |
| 427–429 | `@Test void genuineUniqueConflictReturns409WithoutPartialRows() throws Exception { String body = sample.deepCopy().put("startupName", "Unique test").toString();` | Create a unique test marker in a copy of the sample. | The scenario must not impose uniqueness on normal names. |
| 430 | `jdbc.execute("create unique index only_test on startup_ideas(startup_name) where startup_name = 'Unique test'");` | Add a temporary partial index only for the marker inside this test schema. | The application schema always allows repeated names. |
| 431–433 | `try { send(submit(body), 200); List<Long> before = totals();` | Save the first marked idea successfully and record table counts. | An initial failure would invalidate the intended conflict. |
| 434–435 | `JsonNode error = send(submit(body), 409); assertEquals(409, error.get("status").intValue());` | Submit it again. Check HTTP and JSON status 409 for a real duplicate-key failure. | A blanket 500 would hide the genuine conflict. |
| 436–437 | `assertFalse(error.toString().contains("only_test")); assertEquals(before, totals());` | Check that the index name is absent and no additional rows survived. | Protects error privacy and transaction boundaries. |
| 438–439 | `} finally { jdbc.execute("drop index only_test");` | Drop only the temporary index in a finally block. | Prevents this test rule from leaking into subsequent cases. |
