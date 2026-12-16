# Phase I debugging guide

Use the first point where a value goes wrong to locate the owner of the bug. For example, if the report shows 75.0 but the wrong words, start in `ValidationCategory.fromScore` and `Main.printReport`. Editing weights would change an already correct total.

## First checks

Open the folder containing `pom.xml` in Codespaces. Run these commands in its terminal.

```sh
git status -sb
java -version
javac -version
mvn -version
mvn clean test
java -cp target/classes com.premisefold.app.Main
```

Java, the compiler and Maven's **Java version** should all identify a JDK 21 environment. Maven has its own version number. This revision runs 40 test invocations. Confirm the count as well as the final status. The console should show MediQueue, eight rows, 75.0/100 and the promising classification.

1. If Java never starts, read the first Maven error and the file path, line and column. A later summary often only names the failed build stage.
2. If Java throws, locate the first `com.premisefold` frame in the most specific exception. Read downward to find who called it. In a chain, follow each `Caused by` message to the underlying fault.
3. If the program finishes but produces the wrong result, compare the first different rating, row or running sum with the dry run. The first mismatch usually tells you which method to inspect.
4. Use the smallest matching test while investigating. Finish with the full clean build and console run.

## Breakpoints in VS Code or Codespaces

Use a Java-capable debugger in the editor. Open a Java source file under `src/main/java/com/premisefold/`. Click the gutter left of an executable line to set a red dot. Run **Debug** above `Main.main`, or select a test's **Debug Test** action to use a failing input. Open the Run and Debug panel to see Variables, Watch and Call Stack.

| Control | When to use it |
| --- | --- |
| Continue (F5) | Run up to the next breakpoint. |
| Step Into (F11) | On `engine.evaluate(input)`, enter the engine. On `InputValidator.validate(input)`, enter the checks. |
| Step Over (F10) | Execute one line and return to the current method. Useful for getters, collection methods and printing. |
| Step Out (Shift+F11) | Finish the current call and pause in its caller. |
| Conditional breakpoint | Right-click the breakpoint at engine line 25 and use `factor.name().equals("WILLINGNESS_TO_PAY")` to stop only at the third row. |

The toolbar works when browser or mobile shortcuts are unavailable. A breakpoint usually pauses **before** the highlighted line runs. Step over an assignment before inspecting the new value. A local name is available only in its own method and scope. Switch frames to view the caller's variables.

## MediQueue dry run

| Stop | Call stack, newest first | What the debugger should show |
| --- | --- | --- |
| [Main line 34](../src/main/java/com/premisefold/app/Main.java#L34) | `Main.main` | The profile contains MediQueue, clinic wait times, appointment and queue management, small and medium-sized clinics, India, Healthcare software and a monthly clinic subscription. The map has eight entries. |
| [Main line 36](../src/main/java/com/premisefold/app/Main.java#L36) | `Main.main` | `input.idea() == idea` is true. `input.ratings().equals(ratings)` is true. The map is a protected copy. The engine has no request fields. |
| [Engine line 15](../src/main/java/com/premisefold/service/ScoringEngine.java#L15) | `evaluate` then `main` | The engine sees the same input object. Step into the validator. |
| [Validator line 28](../src/main/java/com/premisefold/validation/InputValidator.java#L28) | `validate`, `evaluate`, `main` | The seven text checks returned normally. Step into `validateRatings` to see the keys, factor and value. |
| [Engine line 22](../src/main/java/com/premisefold/service/ScoringEngine.java#L22) | `evaluate`, `main` | The validator has returned. Rows are empty, total is zero and both extremes are null. |
| [Engine lines 25–28](../src/main/java/com/premisefold/service/ScoringEngine.java#L25-L28) | `evaluate`, `main` | Watch `factor`, `rating`, `factor.weight()`, `tenths`, `totalTenths` and `rows.size()`. Compare after each assignment with the table below. |
| [Category line 22](../src/main/java/com/premisefold/enums/ValidationCategory.java#L22) | `fromScore`, `evaluate`, `main` | `score` is 75.0. The high check is false, the next check is true and the enum return is `PROMISING`. |
| [Engine line 41](../src/main/java/com/premisefold/service/ScoringEngine.java#L41) | `evaluate`, `main` | Inspect eight rows and the two selected factors. Step over the constructor and return to Main. |
| [Main line 37](../src/main/java/com/premisefold/app/Main.java#L37) | `Main.main` | `result.totalScore()` is 75.0. `result.idea() == idea` is true. Step into `printReport` to compare actual stored values with printed text. |

| Factor | Rating | Weight | Added tenths | Points | Running tenths | Running points |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Problem severity | 9 | 20% | 180 | 18.0 | 180 | 18.0 |
| Market demand | 8 | 20% | 160 | 16.0 | 340 | 34.0 |
| Willingness to pay | 7 | 15% | 105 | 10.5 | 445 | 44.5 |
| Competitive differentiation | 6 | 15% | 90 | 9.0 | 535 | 53.5 |
| Technical feasibility | 8 | 10% | 80 | 8.0 | 615 | 61.5 |
| Business model viability | 7 | 10% | 70 | 7.0 | 685 | 68.5 |
| Customer accessibility | 6 | 5% | 30 | 3.0 | 715 | 71.5 |
| Execution readiness | 7 | 5% | 35 | 3.5 | 750 | 75.0 |

The strongest raw rating is 9 for problem severity. Differentiation and accessibility both score 6. Strict comparisons preserve the earlier differentiation row. The lowest contribution is accessibility at 3.0, which answers a different question.

## Trace an invalid request

Run this existing regression test without editing the sample.

```sh
mvn -Dtest=ScoringEngineTest#rejectsMissingAndNullRatings test
```

1. Debug the same method in [ScoringEngineTest](../src/test/java/com/premisefold/ScoringEngineTest.java#L178). Set a breakpoint on [InputValidator line 49](../src/main/java/com/premisefold/validation/InputValidator.java#L49) with condition `factor.name().equals("MARKET_DEMAND")`.
2. Inspect `ratings.size()` (7), `factor` (`MARKET_DEMAND`) and `ratings.containsKey(factor)` (false). The test intentionally removed that key. The stack includes `validateRatings`, `validate`, `evaluate` and the test's assertion lambda.
3. Continue. Java throws `IllegalArgumentException: Missing rating for MARKET_DEMAND`. The engine creates no rows. JUnit catches it with `assertThrows` and verifies the message.
4. Put a second conditional breakpoint on line 53 for the same factor. The next variant has eight keys, the key is present, and `value` is null. This produces a rating error instead. All eight test invocations should pass.
5. For the same failure from the console, Main's catch block writes the reason to standard error and exits with code 1. The test path calls the engine directly, so Main is absent from that call stack.

## Common faults and fixes

These are example diagnostics for investigation. Deliberately broken expressions below describe possible regressions. For an experiment that changes source, use a disposable working copy, restore the line after the experiment and rerun the tests. The existing negative tests reproduce validation failures without edits.

### 1. Compilation fails

- **Example** `Main.java:[36,45] cannot find symbol ... method score(...)`. A misspelled call such as `engine.score(input)` would cause this.
- **Reproduce or inspect** with `mvn compile`. Read the first error and open `Main.main` line 36, then navigate to `ScoringEngine.evaluate` line 14. Verify the receiver type, method name, access modifier and parameter type. A compiler failure occurs before breakpoints can run.
- **Fix and verify** by matching the public method signature and import. Run `mvn compile` and start the demo. A red underline with a successful Maven build may mean the editor opened a different folder or JDK.

### 2. Maven cannot start or finish a build

| Example | How to locate the cause | Fix and verification |
| --- | --- | --- |
| `There is no POM in this directory` | Running Maven from `src` instead of the project root reproduces it. Inspect `pwd` and `ls`. No Java method has started. | Open the directory containing `pom.xml` and run `mvn clean test`. |
| `release version 21 not supported` | A previous JDK running the compiler plugin can cause this. Compare `mvn -version` with `javac -version` and the release property in `pom.xml`. | Select JDK 21 for Maven and the shell, then run `mvn clean test`. Keep the project release at 21. |
| `Could not transfer artifact` or `PluginResolutionException` | A new Maven cache needs downloads. An unreachable proxy, offline mode or an untrusted certificate can break that step. Check the named artifact, server and first underlying cause in `mvn -e compile`. | Correct the network, trusted certificate or Maven settings. Retry `mvn -U compile`, then `mvn clean package`. Keep machine-specific settings and credentials out of Git. |
| `There are test failures` | The Surefire plugin ran tests. Inspect `target/surefire-reports/com.premisefold.ScoringEngineTest.txt` and find the first failing assertion. | Debug the named test and then run the full suite. A skipped suite provides no verification. |
| `Could not find or load main class` | A wrong package, wrong classpath or missing `target/classes` causes a launcher error before Main. Check for `target/classes/com/premisefold/app/Main.class`. | Run `mvn compile` followed by the exact classpath command above. The JAR uses an explicit main class as well. |

### 3. NullPointerException at runtime

- **Example** `Cannot invoke "java.lang.Integer.intValue()" because ... is null`. A missing value converted to primitive `int` can cause this if validation is bypassed. A null entry passed to `Map.of` can fail even earlier inside the factory.
- **Reproduce or inspect** with the missing/null test above. A valid build rejects it before engine line 23. Set breakpoints at validator lines 48 and 52 and engine line 23. Inspect `containsKey`, `value` and the current factor. If the exception happens inside the map factory, inspect Main lines 23–31 first.
- **Fix and verify** by restoring validation before lookup and providing an explicit valid rating. For intentionally null test values use a mutable map such as `EnumMap`. Run the missing/null test. Expect a descriptive argument exception for the bad case and normal scores for valid inputs.

### 4. IllegalArgumentException for text, range or type

- **Examples** include `Startup country is required`, `Rating for MARKET_DEMAND must be an integer from 0 to 10` and `Unsupported evaluation factor: VIRALITY`.
- **Reproduce or inspect** using the tests below. Break at `InputValidator.requireText` line 32 or `validateRatings` lines 43 and 52. Inspect `field`, `value`, `key` and `factor` in their respective scopes. For a non-null value, `value.getClass().getName()` distinguishes an Integer from a string or a double.
- **Fix and verify** by supplying meaningful text for all seven fields and one whole rating for each enum constant. Choose only supported keys. Correct input at its source. The engine must reject out-of-range or untyped data without clipping or coercing it. Each of these focused commands should complete successfully.

```sh
mvn -Dtest=ScoringEngineTest#rejectsMissingStartupText test
mvn -Dtest=ScoringEngineTest#rejectsOutOfRangeRatings test
mvn -Dtest=ScoringEngineTest#rejectsUnknownOrNullKeysEvenWithAllRequiredRatings test
mvn -Dtest=ScoringEngineTest#rejectsWrongRatingTypesBeforeArithmetic test
```

### 5. Missing evaluation factor

- **Example** `Missing rating for EXECUTION_READINESS`. The profile can be valid while the map lacks a key.
- **Reproduce or inspect** using the invalid-request walkthrough with the condition changed to `factor.name().equals("EXECUTION_READINESS")`. Inspect the supplied keys in `InputValidator.validateRatings`. A map size of eight alone cannot rule out a substitution.
- **Fix and verify** by supplying that specific rating from the founder. Keep a genuine zero as zero. Re-run the missing/null test and confirm the successful demo has eight distinct rows.

### 6. The program runs but the score is incorrect

- **Example** `expected: <75.0> but was: <74.0>`. This could happen if someone truncated both half-point contributions before adding them.
- **Reproduce or inspect** with the first test below. Break in `ScoringEngine.evaluate` at lines 23, 26 and 39. Compare each rating, weight and running total with the trace. If the rating differs, inspect Main's map. If the weight differs, inspect `EvaluationFactor`. If both match, step through multiplication and accumulation. A correct score with a wrong table points to row construction or printing.
- **Fix and verify** by computing one product per factor and adding it exactly once in tenths. The final sum should be 750. A changed weight total can cause `ExceptionInInitializerError` with an `IllegalStateException` cause. Inspect the enum's static block at line 29, restore the rubric and rerun in a fresh JVM.

```sh
mvn -Dtest=ScoringEngineTest#evaluatesMediQueueInFactorOrder test
mvn -Dtest=ScoringEngineTest#weightsCoverOneHundredPoints test
```

### 7. Integer division loses points

- **Example** `expected: <10.5> but was: <10.0>`. Evaluating `105 / 10` in Java drops the fraction. Evaluating `(7 / 10) * 15` yields zero.
- **Reproduce or inspect** at the conditional breakpoint on engine line 25. Use the debugger's expression evaluator to compare `rating / 10`, `rating / 10.0` and `rating * factor.weight() / 10.0`. For willingness to pay they produce 0, 0.7 and 10.5.
- **Fix and verify** by keeping the product as an integer in tenths and using `10.0` for the row and final conversion at lines 27 and 39. The MediQueue test must see 10.5 and 3.5 for the two fractional rows.

### 8. Wrong classification or rounding

- **Example** `expected: <PROMISING> but was: <STRONG>` at 79.5. Rounding to an integer before comparing would promote the result to 80.
- **Reproduce or inspect** with the boundary tests below. Set breakpoints in `ValidationCategory.fromScore` at lines 22 and 25. Watch `score` before each comparison. A score of 59.5 stays low, 60 enters the middle band, 79.5 stays there and 80 enters the high band. The direct tests probe even closer floating-point neighbors.
- **Fix and verify** by comparing raw points in descending threshold order with inclusive lower bounds. Format only at `Main.printReport` lines 57 and 60. A comma in `75,0` indicates a formatting locale issue. Both formatters use `Locale.ROOT`.

```sh
mvn -Dtest=ScoringEngineTest#scoresAtAndJustBelowBoundaries test
mvn -Dtest=ScoringEngineTest#classifiesBeforeDisplayRounding test
mvn -Dtest=ScoringEngineTest#demoUsesOneDecimalEvenWithACommaLocale test
```

## Confirm the repair

Run the full test and packaging lifecycle from the repository root. Packaging runs the tests again. Read each summary separately.

```sh
mvn clean test
mvn clean package
java -cp target/premisefold-0.1.0-SNAPSHOT.jar com.premisefold.app.Main
git diff --check
```

Verify zero test failures and errors, no skipped cases, and the same eight contributions. A fix is complete when the original fault is covered by a test and the rest of the application still works. See the [source guide](phase-1-code-explanation.md) to connect these breakpoints to the implementation.
