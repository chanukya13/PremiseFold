# PremiseFold

PremiseFold helps a founder decide which assumptions about a startup idea to test next. A founder who expects strong demand can still have little evidence about what customers will pay. The Phase I Java engine makes the effect of each assumption visible in a score breakdown.

**Phase I is a working console application and reusable scoring engine.** The current example evaluates MediQueue, a fictional clinic queue management startup in India. Its founder-supplied ratings yield **75.0/100** and **Promising but requires improvement**. A score of 75 does not mean a 75% chance of success.

## Run in GitHub Codespaces or a local checkout

Use a JDK 21 and Maven 3.9 or newer in the folder containing `pom.xml`. This revision was verified with OpenJDK 21 and Maven 3.9.11. The existing POM targets Java release 21 and declares JUnit Jupiter 5.13.4 for tests only.

1. Open the repository's default branch in a Codespace, or use an authenticated Git checkout. If an older Codespace shows `master`, check the branch on GitHub before assuming it contains the latest merge. Preserve any local edits.
2. In the terminal, verify that Maven is using JDK 21. A first Maven build needs access to download plugins and test dependencies.
3. Compile and run the demonstration.

```sh
java -version
javac -version
mvn -version
mvn compile
java -cp target/classes com.premisefold.app.Main
```

No prompt, database, API key or network connection is required at runtime. The classpath command above loads the compiled classes directly.

### Test and package

```sh
mvn clean test
mvn clean package
java -cp target/premisefold-0.1.0-SNAPSHOT.jar com.premisefold.app.Main
```

The two Maven commands each run the suite. The existing POM produces a plain JAR, so the last command specifies the entry point explicitly. The verified summary for each clean run was `Tests run: 40, Failures: 0, Errors: 0, Skipped: 0` and `BUILD SUCCESS`.

[ScoringEngineTest.java](src/test/java/com/premisefold/ScoringEngineTest.java) checks the worked example and every contribution, total weight, extremes, threshold neighbors, input errors, protected collections, repeatability, country neutrality and actual console formatting in a German locale. The [debugging guide](docs/phase-1-debugging-guide.md) shows how to isolate one failing case.

## Input and scoring

The [demo](src/main/java/com/premisefold/app/Main.java) constructs the following profile. Phase I requires meaningful text in all seven existing fields, including industry.

| Field | Fictional value |
| --- | --- |
| Name | MediQueue |
| Problem | Patients experience long waiting times at clinics. |
| Solution | A digital appointment booking and queue management platform. |
| Target customers | Small and medium-sized clinics |
| Country | India |
| Industry | Healthcare software |
| Revenue model | Monthly subscription paid by clinics. |

Supply a complete map of **whole numbers from 0 through 10** keyed by [EvaluationFactor](src/main/java/com/premisefold/enums/EvaluationFactor.java). That enum is the only executable definition of the weights. It verifies that every weight is positive and that they total 100. The table below is a worked example.

| Factor | Weight | Founder rating | Contribution |
| --- | ---: | ---: | ---: |
| Problem severity | 20% | 9 | 18.0 |
| Market demand | 20% | 8 | 16.0 |
| Willingness to pay | 15% | 7 | 10.5 |
| Competitive differentiation | 15% | 6 | 9.0 |
| Technical feasibility | 10% | 8 | 8.0 |
| Business model viability | 10% | 7 | 7.0 |
| Customer accessibility | 5% | 6 | 3.0 |
| Execution readiness | 5% | 7 | 3.5 |
| **Total** | **100%** | | **75.0** |

For each row, `points = (rating / 10.0) × weight`. The engine accumulates the equivalent integer products in tenths. For instance, 7 × 15 gives 105 tenths, or 10.5 points. The eight products sum to 750 tenths. Converting once yields 75.0 with no floating-point accumulation error. With this rubric, valid totals move in half-point steps.

[ValidationCategory](src/main/java/com/premisefold/enums/ValidationCategory.java) compares the unrounded total. Only the console formats numbers to one decimal place using a decimal point.

| Raw points | Classification |
| --- | --- |
| 80 through 100 | Strong candidate for further market validation |
| At least 60 and below 80 | Promising but requires improvement |
| 0 to below 60 | Reconsider key assumptions |

The strongest and weakest factors use raw ratings. A tie keeps the earliest factor in enum order. Differentiation and accessibility both have 6, so differentiation is displayed. If all ratings tie, both extremes identify the first factor. A weight describes how much a rating affects the total.

**Limits.** The weights are heuristics. The founder supplies the ratings and the program does not verify market evidence. Country, sector and other profile text give context and never adjust the score. Repeated inputs give the same breakdown and classification. No AI recommendations are generated.

## Actual console output

```text
PremiseFold | MediQueue
Problem       Patients experience long waiting times at clinics.
Solution      A digital appointment booking and queue management platform.
Customers     Small and medium-sized clinics
Country       India
Industry      Healthcare software
Revenue       Monthly subscription paid by clinics.

Fictional founder-provided ratings. No independent market evidence.
Factor                          Rating  Weight   Points
Problem severity                  9/10     20%     18.0
Market demand                     8/10     20%     16.0
Willingness to pay                7/10     15%     10.5
Competitive differentiation       6/10     15%      9.0
Technical feasibility             8/10     10%      8.0
Business model viability          7/10     10%      7.0
Customer accessibility            6/10      5%      3.0
Execution readiness               7/10      5%      3.5

Score         75.0/100
Category      Promising but requires improvement
Strongest     Problem severity
Weakest       Competitive differentiation
This heuristic does not estimate the probability of startup success.
```

## Project structure and architecture

Production packages live under `src/main/java/com/premisefold/`. The application uses only the Java standard library.

| Path | Role |
| --- | --- |
| [app/Main.java](src/main/java/com/premisefold/app/Main.java) | Constructs the fictional data, calls the engine and prints the report or an input error. |
| [model/StartupIdea.java](src/main/java/com/premisefold/model/StartupIdea.java) | Existing immutable startup profile. |
| [model/ValidationInput.java](src/main/java/com/premisefold/model/ValidationInput.java) | Pairs a profile with a protected snapshot of submitted ratings. |
| [enums/EvaluationFactor.java](src/main/java/com/premisefold/enums/EvaluationFactor.java) | Defines the valid keys, labels, order and weights. |
| [validation/InputValidator.java](src/main/java/com/premisefold/validation/InputValidator.java) | Checks the complete request before calculation and names the first invalid field. |
| [service/ScoringEngine.java](src/main/java/com/premisefold/service/ScoringEngine.java) | Stateless `evaluate(ValidationInput)` orchestrates validation, arithmetic and ranking. |
| [model/ScoreBreakdown.java](src/main/java/com/premisefold/model/ScoreBreakdown.java) | Stores one rating and its contribution. Reads its weight from the factor. |
| [enums/ValidationCategory.java](src/main/java/com/premisefold/enums/ValidationCategory.java) | Maps raw points to one of the three descriptions. |
| [model/ValidationResult.java](src/main/java/com/premisefold/model/ValidationResult.java) | Returns the original profile, ordered read-only rows, score, band and extremes. |
| [src/test/java/com/premisefold/ScoringEngineTest.java](src/test/java/com/premisefold/ScoringEngineTest.java) | JUnit 5 regression and console tests. |
| [pom.xml](pom.xml) · [.gitignore](.gitignore) | Maven build and exclusions for generated or private files. |

The validator rejects null inputs, empty or whitespace-only required text, missing, null or unsupported keys, and null or invalid values. Ratings are never filled in, clipped or silently converted. On rejection, `IllegalArgumentException` reaches the caller before scoring. The demo reports the reason on standard error and exits with status 1. The engine performs no console operations.

## Learn and extend

- [Class diagram](docs/phase-1-code-explanation.md#objects-and-dependencies) and [sequence diagram](docs/phase-1-code-explanation.md#runtime-sequence)
- [Calls, source lines and returned values](docs/phase-1-code-explanation.md#calls-and-returned-values)
- [MediQueue debugger walkthrough](docs/phase-1-debugging-guide.md#mediqueue-dry-run) and [common faults](docs/phase-1-debugging-guide.md#common-faults-and-fixes)
- [Phase II integration plan](docs/phase-1-code-explanation.md#phase-ii-handoff)

Phase II can map a request DTO into these objects, inject the engine into a Spring Boot application service and map the result into a response DTO. A criteria endpoint can reuse the enum directly. Later work may include evidence tracking, AI analysis, what-if comparisons, persistence and the frontend. These features remain outside Phase I.
