# Debugging the PremiseFold API

Start with the earliest point where the observed value differs from the expected value. The [API guide](phase-2-api.md) supplies a known input and the exact response. The [architecture guide](phase-2-architecture.md#mediqueue-debugger-trace) shows the values between the two. Use the [annotated code](phase-2-code-explanation.md) to understand a specific statement.

## Find the right copy

A Codespace can contain both `/workspaces/codespaces-blank` and `/workspaces/PremiseFold`. The Explorer can show one while a terminal runs commands in the other. A relative path such as `target/classes` starts in that terminal's current folder. A successful build in another checkout has no effect here.

```bash
cd /workspaces/PremiseFold
pwd
git rev-parse --show-toplevel
git status -sb
git log -1 --oneline
ls pom.xml src/main/java/com/premisefold/PremiseFoldApplication.java
java -version
javac -version
mvn -version
```

In a local checkout use its root instead. The two printed paths should agree. If the web launcher is missing, check the branch against the [README](../README.md#open-the-existing-project). Keep any local edits. Use **File → Open Folder** in VS Code to align Explorer with the same path. No extra Codespace or second clone is necessary.

## Isolate the failing stage

1. Run `mvn clean verify` with the server stopped. For a compilation error, begin with the first project file and the line and column in square brackets. For a failed test, find its method and the first differing expected and actual values in `target/surefire-reports/`. Save relevant details before another clean build removes the report.
2. Run `mvn spring-boot:run`. A normal start prints `Tomcat started on port 8080 (http)` and `Started PremiseFoldApplication`. The terminal stays busy while the server runs. A build success message alone does not start a listener.
3. Open a second terminal in the same repository and send the smallest request. If health succeeds, use the criteria endpoint, then the [MediQueue request](#trace-a-successful-evaluation). For a different port, change BASE in this terminal too.

```bash
BASE=http://127.0.0.1:8080
curl -i -H 'Accept: application/json' "$BASE/api/v1/health"
curl -i -H 'Accept: application/json' "$BASE/api/v1/validation/criteria"
```

A missing HTTP response points to a startup, connection or forwarding issue. An HTTP response means a server received the request. Check the application name and response type to confirm which server replied. When startup fails, read the `Description` and `Action` sections and follow each `Caused by` down to the specific exception. For a runtime failure, locate the first relevant `com.premisefold` stack frame.

## Build and startup problems

The messages below are representative. Version numbers and exception wording can vary. File paths for Java classes start at [the main package](../src/main/java/com/premisefold).

| Symptom | Likely cause and location | Inspect and fix | Verify |
| --- | --- | --- | --- |
| `release version 21 not supported` or `UnsupportedClassVersionError` | Maven uses an older JDK, or the launch JVM cannot read the compiled classes. See [pom.xml](../pom.xml). | Compare all three version checks above. Select a JDK 21 in the terminal and VS Code. With SDKMAN, use the installed Java 21 identifier shown by `sdk list java` with `sdk use java`. Check JAVA_HOME if Maven differs. | `mvn -version` reports Java 21, then `mvn clean verify` succeeds. |
| `Non-resolvable parent POM` or `Could not transfer artifact` | Maven could not download a parent, dependency or plugin. | Inspect the first failed artifact, repository URL and underlying DNS, proxy, certificate or version error. Compare the POM with Git. Restore connectivity or fix local Maven settings. Keep credentials out of the repository. | After correcting the cause, run `mvn -U clean verify` to retry downloads. |
| `ClassNotFoundException: com.premisefold.app.Main` or Bash reports `command not found` | Wrong folder, no compiled classes, or Java and the class name were entered separately. | Check the folder, run `mvn compile` and check for `target/classes/com/premisefold/app/Main.class`. Use the full command on one line. | `java -cp target/classes com.premisefold.app.Main` prints 75.0 and exits. Use the Boot launcher for HTTP. |
| `APPLICATION FAILED TO START` with a bind error for `server.port` | A nonnumeric PORT override reaches [application.properties](../src/main/resources/application.properties). | Read the deepest cause and check `printenv PORT`. If the value is mistyped, run `PORT=8080 mvn spring-boot:run`. If another property is named, inspect that key first. | Look for both startup markers and call health. |
| `Port 8080 was already in use` | An existing Boot process or another app owns the address. | Check the running terminals and Ports panel. Stop only your known server with Ctrl+C, or launch this one with `PORT=8081 mvn spring-boot:run`. | Use `curl -i http://127.0.0.1:8081/api/v1/health` for the alternate port. Update Postman and forwarding too. |
| Server starts but all API paths return 404 | Component scanning missed the controllers. | Confirm the running class is `com.premisefold.PremiseFoldApplication` with `@SpringBootApplication`. Both controllers must be under that package and have `@RestController`. Compare their class and method mappings. | Restart, test both GETs, then run `mvn -Dtest=ValidationApiTest test`. |
| `BeanCreationException: Error creating bean with name ...` | Spring found the definition but failed to build an instance. | Follow the named bean to its constructor or factory, for example `PremiseFoldApplication.scoringEngine()`. A missing validation provider points to the BVal dependency. Repair the deepest cause, preserving a single provider. | The context test starts the real application and finds exactly one engine. Re-run the API test class. |
| `UnsatisfiedDependencyException` or `required a bean of type ... that could not be found` | A constructor argument cannot be resolved. | Trace `ValidationController(ValidationService)` → `ValidationService(ScoringEngine)`. Restore the service annotation or the engine factory method. If Spring reports two candidates, remove the unintended duplicate registration. | Start once, submit the valid fixture and verify eight contributions. |

## HTTP and score problems

Use `curl -i` to keep both the response status and body visible. Reproduce failures with a copy of the fixture. The [error examples](phase-2-api.md#error-contract) include runnable requests.

| Symptom or reproduction | Where to look and why | Fix and check |
| --- | --- | --- |
| `400` with `Check the JSON syntax, field names and value types.` | A broken brace, unknown field, duplicate key or wrong type can stop Jackson before the controller runs. Inspect the raw outgoing body, `JsonConfiguration` and `GlobalExceptionHandler.handleExceptionInternal` line 40. | Send a single JSON object matching the fixture. For ratings send integer tokens such as 8. Strings, booleans and decimal tokens such as 8.0 are rejected. Check that the valid request returns 200. |
| `400` with `ratings.marketDemand` or `industry` | The DTO decoded, but a field constraint failed. Look at `StartupValidationRequest` and the handler at line 35. | Read `fieldErrors`. Supply nonblank text in all seven fields, including industry, and whole ratings from 0 to 10. Recheck the field and resubmit. |
| `400` with `Supply a whole-number rating for this factor.` or `Unknown factor.` | `ValidationService.toRatings` checks keys against the domain enum. An extra key can hide a missing key until corrected. | Compare the submitted keys with the criteria endpoint, including case. Supply all eight exact keys. Verify the service now reaches the engine. |
| `404` with `Check the API path.` | A request such as `/api/v1/absent` has no matching handler. Compare the host, prefix and spelling with `HealthController` or `ValidationController`. | Use `/api/v1/health` to confirm the application. Then try `/api/v1/validation/criteria` exactly. If both fail, check scanning and the branch. |
| `405` with `Use a supported HTTP method.` | The URL matches, but a browser address bar sends GET to the POST evaluation handler. | Read the Allow response header and `@PostMapping`. Send the valid request with POST. Expect 200. |
| `415` with `Send Content-Type application/json.` | No converter accepts a nonempty plain-text body for this DTO. Check sent headers before stepping into the service. | Choose raw JSON in Postman or set `Content-Type: application/json` in curl. An empty body may instead produce 400. Verify with the unmodified fixture. |
| `500` with `Unable to process this request.` | An unexpected exception reached `GlobalExceptionHandler.unexpected` at line 71. | Look for `Unexpected failure during API processing` in private logs. Inspect the first application frame, reproduce with a small test, fix the failing operation and rerun it. Keep the response generic. The isolated fault test below checks for leaks. |
| `200` but unexpected points or category | Check the submitted ratings, `ValidationService.toRatings`, the engine loop and `ValidationCategory.fromScore`. | Compare console and API using the same data. If the console is correct, inspect field mapping and returned rows. If both are wrong, check the first divergent product, division by 10.0 and inclusive 60 and 80 thresholds. Run both test classes. |
| `Connection refused`, a GitHub sign-in page, 401 or 502 on the forwarded URL | The server stopped, the forwarded port differs, or the proxy requires authorization. A GitHub HTML page is outside the API error handler. | First get 200 from inside the Codespace. In **Ports**, forward the running port privately and copy its current HTTPS address. Append the route once. Test in a signed-in browser. For Postman use the [private access instructions](phase-2-api.md#postman-and-codespaces). Keep the port private. |

## Trace a successful evaluation

In VS Code with Java debugging available, stop any server you launched on the same port. Open [PremiseFoldApplication.java](../src/main/java/com/premisefold/PremiseFoldApplication.java) and choose **Debug** above its main method. If prompted, select the web application. A terminal process launched separately with Maven will not pause at editor breakpoints unless a debugger is attached to that process.

Click the gutter beside the executable lines below. A breakpoint pauses **before** its statement. Use **Step Over** (F10) to execute it, **Step Into** (F11) to follow a method, **Step Out** (Shift+F11) to return, and **Continue** (F5) for the next breakpoint. Inspect the selected frame under **Call Stack** and open **Variables** or **Watch** to see local values. While paused, the client waits.

From a second terminal at the repository root, submit the request.

```bash
BASE=http://127.0.0.1:8080
curl -i -H 'Accept: application/json' -H 'Content-Type: application/json' \
  --data-binary @src/test/resources/mediqueue.json "$BASE/api/v1/validation/evaluate"
```

| Pause in the project | What to inspect | Where control goes |
| --- | --- | --- |
| [ValidationController.evaluate](../src/main/java/com/premisefold/controller/ValidationController.java) line 30 | `request.startupName()` is MediQueue and `request.ratings().get("marketDemand")` is 8. MVC already decoded and checked the body. | The injected service receives the same request reference. |
| [ValidationService.evaluate](../src/main/java/com/premisefold/service/ValidationService.java) lines 49–52 | Step over the constructor, then expand `idea`. Look for India and Healthcare software. Step into `toRatings` to watch the string keys become enum keys. | The service passes a new `ValidationInput` with eight ratings to the existing engine. |
| [ScoringEngine.evaluate](../src/main/java/com/premisefold/service/ScoringEngine.java) line 15 | Step into [InputValidator.validate](../src/main/java/com/premisefold/validation/InputValidator.java). All seven text checks and the eight domain ratings pass. | Step out to the engine. At this point the application frames are controller, service and engine. |
| Engine lines 25–28 | Inspect `factor`, `rating`, `tenths` and `totalTenths` after assignment. The totals are 180, 340, 445, 535, 615, 685, 715 and 750. At the third pass the rating is 7 and weight is 15. | Each row records its own points. The third row has 10.5. Disable the loop breakpoint after the last row. |
| Engine lines 39–41 | `score` becomes 75.0. `fromScore` selects PROMISING. The first 6 wins the weakest tie. | The immutable result returns to the suspended service call. |
| Service lines 53–58 | Inspect `result` and the eight outgoing `rows`. Confirm the value passed as score matches `result.totalScore()`. | Step out through the controller. Continue to let MVC serialize the response. Confirm HTTP 200 and [the full response](phase-2-api.md#successful-response). |

## Trace a rejected evaluation

Keep the controller and engine breakpoints. Add one inside [GlobalExceptionHandler.handleExceptionInternal](../src/main/java/com/premisefold/exception/GlobalExceptionHandler.java) at line 35 and another at line 46. Send an out-of-range value without editing the file.

```bash
BASE=http://127.0.0.1:8080
sed 's/"marketDemand": 8/"marketDemand": 11/' src/test/resources/mediqueue.json | \
  curl -i -H 'Content-Type: application/json' --data-binary @- "$BASE/api/v1/validation/evaluate"
```

1. Jackson accepts the integer 11. Bean Validation checks the map value against the maximum 10. Spring produces `MethodArgumentNotValidException` before invoking the controller method.
2. Inspect `failure` and then `fields` on line 46. The field key is `ratings.marketDemand` and the message is `must be less than or equal to 10`. The handler returns a 400 envelope. The two business breakpoints stay untouched.
3. Send the original fixture again. Now those breakpoints fire. If the bad value had been 3.5, deserialization would have failed earlier. If a key had been missing, `toRatings` would have thrown `InvalidInputException` and the handler at line 64 would have taken over.

## Verify a fix

Stop debugging before cleaning the project. Run a focused test while investigating, then the full build.

```bash
mvn -Dtest=ValidationApiTest#mediQueueReturnsAllEightContributionsThroughRealEngine test
mvn -Dtest=ValidationApiTest#unexpectedProgrammingErrorBecomesSafe500 test
mvn clean verify
```

The second test deliberately raises an error through a test-only service. The test context suppresses the handler’s error logger to keep the test output readable. Check the Surefire summary to decide whether the assertion passed. The complete Phase II baseline is 78 tests, zero failures, errors and skips. Repeat the original request against the restarted server to verify the user-visible behavior.
