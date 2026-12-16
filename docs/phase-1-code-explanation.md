# Reading the Phase I Java code

Start with [the runnable example](../README.md), then follow **one rating**. Willingness to pay enters as `7`, becomes `105` tenths in the engine, and appears as `10.5` points in the report. If that path makes sense, the other seven rows follow the same rule.

- [Objects and dependencies](#objects-and-dependencies)
- [Runtime sequence](#runtime-sequence)
- [Calls and returned values](#calls-and-returned-values)
- [Java reading key](#java-reading-key)
- [Main](#main) · [StartupIdea](#startupidea) · [ValidationInput](#validationinput)
- [EvaluationFactor](#evaluationfactor) · [InputValidator](#inputvalidator) · [ScoringEngine](#scoringengine)
- [ScoreBreakdown](#scorebreakdown) · [ValidationCategory](#validationcategory) · [ValidationResult](#validationresult)
- [ScoringEngineTest](#scoringenginetest) · [Phase II handoff](#phase-ii-handoff)
- [Separate debugging guide](phase-1-debugging-guide.md)

## Objects and dependencies

The entry point chooses data and prints the report. The input and result objects carry values. The validator rejects bad requests, the engine performs arithmetic, and the two enums describe the rubric. A dotted arrow means one type uses another. A solid arrow means one instance keeps a reference. The filled diamond marks the rows belonging to a result. The diagram marks static methods with a trailing dollar sign in the Mermaid source.

```mermaid
classDiagram
    direction TB
    class Main {
        +main(String[] args) void$
        -printReport(ValidationResult result) void$
    }
    class StartupIdea {
        -String name
        -String problem
        -String solution
        -String targetCustomers
        -String country
        -String industry
        -String revenueModel
        +getName() String
        +getProblem() String
        +getSolution() String
        +getTargetCustomers() String
        +getCountry() String
        +getIndustry() String
        +getRevenueModel() String
    }
    class ValidationInput {
        <<record>>
        -StartupIdea idea
        -Map ratings
        +idea() StartupIdea
        +ratings() Map
    }
    class InputValidator {
        +validate(ValidationInput input) void$
        -requireText(String field, String value) void$
        -validateRatings(Map ratings) void$
    }
    class ScoringEngine {
        +evaluate(ValidationInput input) ValidationResult
    }
    class EvaluationFactor {
        <<enumeration>>
        -String label
        -int weight
        +label() String
        +weight() int
        +values() EvaluationFactor[]$
    }
    class ScoreBreakdown {
        <<record>>
        -EvaluationFactor factor
        -int rating
        -double contribution
        +factor() EvaluationFactor
        +rating() int
        +weight() int
        +contribution() double
    }
    class ValidationCategory {
        <<enumeration>>
        STRONG
        PROMISING
        RECONSIDER
        -String label
        +label() String
        +fromScore(double score) ValidationCategory$
    }
    class ValidationResult {
        <<record>>
        -StartupIdea idea
        -List breakdown
        -double totalScore
        -ValidationCategory category
        -EvaluationFactor strongest
        -EvaluationFactor weakest
        +breakdown() List
        +totalScore() double
        +category() ValidationCategory
    }
    Main ..> ValidationInput : prepares
    Main ..> ScoringEngine : calls
    Main ..> ValidationResult : reads
    ScoringEngine ..> InputValidator : validates first
    InputValidator ..> ValidationInput : inspects
    ScoringEngine ..> ValidationCategory : classifies
    ScoringEngine ..> EvaluationFactor : iterates
    ScoringEngine ..> ScoreBreakdown : creates
    ScoringEngine ..> ValidationResult : returns
    ValidationInput --> StartupIdea : profile
    ValidationInput --> EvaluationFactor : keys
    ValidationResult --> StartupIdea : same profile
    ValidationResult "1" *-- "8" ScoreBreakdown : rows
    ValidationResult --> ValidationCategory : category
    ValidationResult --> EvaluationFactor : extremes
    ScoreBreakdown --> EvaluationFactor : weight source
```

The map pairs each `EvaluationFactor` with an `Integer`. The list contains `ScoreBreakdown` records. The numbers on the diagram describe successful engine output. Calling a record constructor by hand can bypass business rules. Use `evaluate` to produce legitimate results. The test class is a separate caller outside the application JAR.

## Runtime sequence

```mermaid
sequenceDiagram
    participant M as Main
    participant E as ScoringEngine
    participant V as InputValidator
    participant F as EvaluationFactor
    participant C as ValidationCategory
    M->>M: Construct MediQueue profile
    M->>F: Reference constants while building ratings
    F->>F: Check positive weights and sum once
    M->>M: Construct ValidationInput and engine
    M->>E: evaluate(input)
    E->>V: validate(input)
    V->>V: Check profile text and supplied keys
    V->>F: values()
    F-->>V: All eight factors
    V->>V: Check required ratings and range
    alt Invalid input at any check
        V-->>E: Throw IllegalArgumentException
        E-->>M: Propagate the same exception
        M->>M: Print the reason and exit with status 1
    else All checks passed
        V-->>E: Return normally
        E->>F: values()
        F-->>E: Declaration order
        loop Each factor
            E->>F: weight()
            F-->>E: Percentage points
            E->>E: Add rating times weight in tenths
            E->>E: Create row and track high and low ratings
        end
        E->>C: fromScore(75.0)
        C-->>E: PROMISING
        E->>E: Construct ValidationResult with copied rows
        E-->>M: Return result reference
        M->>M: printReport(result)
    end
```

A failed check stops execution immediately. For example, a blank name skips the later map checks. The diagram groups those checks to show the two possible outcomes.

## Calls and returned values

The JVM starts `Main.main` with the command-line strings. The demo takes no arguments. The following table follows one successful run. Each step names the code that actually initiates the call.

| Caller | Destination and arguments | Work, return and next instruction |
| --- | --- | --- |
| `Main.main` | `new StartupIdea(…)` with the seven values in the field table below | The constructor assigns fields. The expression gives the caller a reference named `idea`. Main now builds the rating map. |
| `Main.main` | `Map.of` with the eight named pairs, ratings 9, 8, 7, 6, 8, 7, 6, 7 | First use initializes the factor constants and checks the total. The map is returned to `ratings`. |
| `Main.main` | `new ValidationInput(idea, ratings)` | Stores the profile reference and a protected copy of the map. Main receives `input`. |
| `Main.main` | `new ScoringEngine()`, then `engine.evaluate(input)` | The implicit constructor creates a stateless instance. The caller waits at line 36 while the engine runs. |
| `ScoringEngine.evaluate` | `InputValidator.validate(input)` | The static method reads `input.idea()`, calls seven getters, passes each value to `requireText`, then calls `validateRatings(input.ratings())`. |
| `InputValidator.validateRatings` | `ratings.keySet()`, `EvaluationFactor.values()`, `containsKey` and `get` | Checks every supplied key, then the eight required keys and their values. Both validator methods return `void`. Execution resumes at engine line 17. |
| `ScoringEngine.evaluate` | `EvaluationFactor.values()`, `input.ratings().get(factor)` and `factor.weight()` | For problem severity, the pair is 9 and 20. Engine locals become 180 tenths and 180 running tenths. |
| `ScoringEngine.evaluate` | `new ScoreBreakdown(PROBLEM_SEVERITY, 9, 18.0)` and `rows.add(row)` | First row leads both rankings. The loop continues. The [dry run](phase-1-debugging-guide.md#mediqueue-dry-run) shows all eight iterations. |
| `ScoringEngine.evaluate` | `ValidationCategory.fromScore(75.0)` | 750 tenths gives 75.0 points. The 80 check fails and the 60 check succeeds. The engine receives `PROMISING`. |
| `ScoringEngine.evaluate` | `new ValidationResult(idea, rows, 75.0, PROMISING, PROBLEM_SEVERITY, COMPETITIVE_DIFFERENTIATION)` | The record takes an immutable list snapshot. The engine returns the new reference to Main line 36. |
| `Main.main` | `printReport(result)` | Main reads profile getters and result accessors. Each row delegates `weight()` to its factor. The formatter prints one decimal place. Both methods finish with no return value. |

Java passes arguments **by value**. For an object, the copied value is a reference. Main, the input and the result all refer to the same immutable profile. The engine receives a copy of the input reference. Its local `totalTenths` is a primitive integer belonging to that single call. Each new row is an immutable object. The temporary list and the returned list are different containers sharing the same row objects. A second call starts with fresh locals.

## Java reading key

The following conventions apply in every table. Numbered source links target the matching revision of the file. Ranges group a single statement, signature or repeated pattern. Blank lines, comments and closing braces add no operations.

| Syntax | How to read it and what can go wrong |
| --- | --- |
| `package` and `import` | The package names a type's namespace. An import lets the compiler resolve a short name. Neither creates an instance. A misspelling produces a compilation error such as `cannot find symbol`. Classes in the same package and `java.lang` need no import. |
| `public`, `private`, no modifier | Public callers can use a public member. Private helpers and fields are internal to their class. A top-level class or ordinary method without a modifier is package-private. Access from a forbidden location fails to compile. |
| `final`, `static` | A final field cannot be reassigned after construction. Keeping the referenced collection immutable takes a separate copy or wrapper. A final class cannot be subclassed. Static code belongs to the class and needs no receiver object. |
| `new`, `this`, `return` | `new` allocates an object and invokes its constructor. `this.name` selects the current instance field. Constructors have no return type. An ordinary method returns a value of its declared type or finishes without a value for `void`. An uncaught exception returns control to a matching handler instead. |
| `record` | Java generates private final component fields, a public constructor for these public records, accessors named after the components, and value-based `equals`, `hashCode` and `toString`. A compact constructor runs its body before Java assigns the component fields. Each accessor takes no arguments and returns that component's declared type. |
| `enum` | A fixed set of named objects. Each constant invokes the enum's implicitly private constructor once. Java supplies `values()` in declaration order. Reordering factors also changes report order and tie resolution. |
| `Map<K,V>`, `List<T>` | A map looks up one value by key. A list keeps ordered entries. Generics guide the compiler. An unchecked caller can still supply incorrect runtime types. `Integer` can hold null. Converting a null wrapper to primitive `int` throws `NullPointerException`. |
| Conditions and loops | `==` checks primitive equality or reference identity. `!` negates a boolean. Logical OR stops at the first true expression, which makes the null guards safe. A loop of the form `for (Type value : collection)` visits each element once. |
| Local references | In `ScoringEngine engine = new ScoringEngine()`, the first word is the type, `engine` is a local reference, and the expression on the right creates an instance. `engine.evaluate(input)` invokes an instance method on that object. A null receiver would fail before method entry. |

## Main

[src/main/java/com/premisefold/app/Main.java](../src/main/java/com/premisefold/app/Main.java)

The console adapter owns the fictional example and all presentation. The Java launcher calls the public static entry point. It returns `void`. The private static helper receives one result and writes to standard output. No Main instance is needed.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L1](../src/main/java/com/premisefold/app/Main.java#L1) `package com.premisefold.app` | Places the launcher in the `app` package. | Use the fully qualified name `com.premisefold.app.Main`. |
| [L3](../src/main/java/com/premisefold/app/Main.java#L3) `import com.premisefold.enums.EvaluationFactor` | Imports the eight keys used to build the sample. | An unknown key cannot compile. |
| [L4](../src/main/java/com/premisefold/app/Main.java#L4) `import com.premisefold.model.ScoreBreakdown` | Names the type of each printed row. | Use the model package. |
| [L5](../src/main/java/com/premisefold/app/Main.java#L5) `import com.premisefold.model.StartupIdea` | Imports the original seven-field profile. | Match its constructor order. |
| [L6](../src/main/java/com/premisefold/app/Main.java#L6) `import com.premisefold.model.ValidationInput` | Names the input record that pairs profile and ratings. | Pass the map with the expected key and value types. |
| [L7](../src/main/java/com/premisefold/app/Main.java#L7) `import com.premisefold.model.ValidationResult` | Names the result returned by the engine. | Keep the helper parameter consistent with `evaluate`. |
| [L8](../src/main/java/com/premisefold/app/Main.java#L8) `import com.premisefold.service.ScoringEngine` | Resolves the engine type in `service`. | The import only makes the name available. |
| [L10](../src/main/java/com/premisefold/app/Main.java#L10) `import java.util.Locale` | Imports `Locale` so numeric formatting uses a decimal point. | Default locales can print a comma. |
| [L11](../src/main/java/com/premisefold/app/Main.java#L11) `import java.util.Map` | Imports the map type and its `of` factory. | The factory rejects duplicates and null entries. |
| [L13](../src/main/java/com/premisefold/app/Main.java#L13) `public final class Main {` | Defines a final class for the launcher. Java supplies a no-argument constructor that the demo never needs. | Keep class and file names consistent. |
| [L14](../src/main/java/com/premisefold/app/Main.java#L14) `public static void main(String[] args) {` | Receives unused launcher arguments. The JVM can call this static method directly. | A different signature can prevent launch. |
| [L15](../src/main/java/com/premisefold/app/Main.java#L15) `StartupIdea idea = new StartupIdea(` | Starts the seven-argument profile expression. The assignment completes after line 22. | Swapping two strings can compile and change their meanings. |
| [L16](../src/main/java/com/premisefold/app/Main.java#L16) `"MediQueue",` | Supplies `name` for the report identity. | `requireText` checks this value when scoring begins. |
| [L17](../src/main/java/com/premisefold/app/Main.java#L17) `"Patients experience long waiting times at clinics.",` | Supplies `problem` for the pain a founder is investigating. | `requireText` checks this value when scoring begins. |
| [L18](../src/main/java/com/premisefold/app/Main.java#L18) `"A digital appointment booking and queue management platform.",` | Supplies `solution` for how the product might address it. | `requireText` checks this value when scoring begins. |
| [L19](../src/main/java/com/premisefold/app/Main.java#L19) `"Small and medium-sized clinics",` | Supplies `targetCustomers` for who might buy it. | `requireText` checks this value when scoring begins. |
| [L20](../src/main/java/com/premisefold/app/Main.java#L20) `"India",` | Supplies `country` for the location, without a score adjustment. | `requireText` checks this value when scoring begins. |
| [L21](../src/main/java/com/premisefold/app/Main.java#L21) `"Healthcare software",` | Supplies `industry` for the sector chosen for this demo. | `requireText` checks this value when scoring begins. |
| [L22](../src/main/java/com/premisefold/app/Main.java#L22) `"Monthly subscription paid by clinics.")` | Supplies `revenueModel` for how the founder proposes to earn revenue. | `requireText` checks this value when scoring begins. |
| [L23](../src/main/java/com/premisefold/app/Main.java#L23) `Map<EvaluationFactor, Integer> ratings = Map.of(` | Starts a read-only map. Java boxes each literal into an `Integer`. | A duplicate factor fails in the factory before the try block. |
| [L24](../src/main/java/com/premisefold/app/Main.java#L24) `EvaluationFactor.PROBLEM_SEVERITY, 9,` | Pairs problem severity with 9/10. The engine later awards 18.0 points. | The key must match `PROBLEM_SEVERITY`. |
| [L25](../src/main/java/com/premisefold/app/Main.java#L25) `EvaluationFactor.MARKET_DEMAND, 8,` | Pairs market demand with 8/10. The engine later awards 16.0 points. | The key must match `MARKET_DEMAND`. |
| [L26](../src/main/java/com/premisefold/app/Main.java#L26) `EvaluationFactor.WILLINGNESS_TO_PAY, 7,` | Pairs willingness to pay with 7/10. The engine later awards 10.5 points. | The key must match `WILLINGNESS_TO_PAY`. |
| [L27](../src/main/java/com/premisefold/app/Main.java#L27) `EvaluationFactor.COMPETITIVE_DIFFERENTIATION, 6,` | Pairs competitive differentiation with 6/10. The engine later awards 9.0 points. | The key must match `COMPETITIVE_DIFFERENTIATION`. |
| [L28](../src/main/java/com/premisefold/app/Main.java#L28) `EvaluationFactor.TECHNICAL_FEASIBILITY, 8,` | Pairs technical feasibility with 8/10. The engine later awards 8.0 points. | The key must match `TECHNICAL_FEASIBILITY`. |
| [L29](../src/main/java/com/premisefold/app/Main.java#L29) `EvaluationFactor.BUSINESS_MODEL_VIABILITY, 7,` | Pairs business model viability with 7/10. The engine later awards 7.0 points. | The key must match `BUSINESS_MODEL_VIABILITY`. |
| [L30](../src/main/java/com/premisefold/app/Main.java#L30) `EvaluationFactor.CUSTOMER_ACCESSIBILITY, 6,` | Pairs customer accessibility with 6/10. The engine later awards 3.0 points. | The key must match `CUSTOMER_ACCESSIBILITY`. |
| [L31](../src/main/java/com/premisefold/app/Main.java#L31) `EvaluationFactor.EXECUTION_READINESS, 7)` | Pairs execution readiness with 7/10. The engine later awards 3.5 points. | The key must match `EXECUTION_READINESS`. |
| [L33](../src/main/java/com/premisefold/app/Main.java#L33) `try {` | Starts the part of the demo that can recover from a rejected evaluation. | Only exceptions thrown inside the block reach its handler. |
| [L34](../src/main/java/com/premisefold/app/Main.java#L34) `ValidationInput input = new ValidationInput(idea, ratings)` | Creates the input and saves the returned reference. Its constructor snapshots the map. | Null entries in a mutable map reach validation. |
| [L35](../src/main/java/com/premisefold/app/Main.java#L35) `ScoringEngine engine = new ScoringEngine()` | Invokes the implicit public no-argument constructor and names the new engine `engine`. | A missing import or changed constructor prevents compilation. |
| [L36](../src/main/java/com/premisefold/app/Main.java#L36) `ValidationResult result = engine.evaluate(input)` | Passes the input reference into `evaluate`. The caller waits and stores the returned result. | Rejection jumps to line 38. No partial result is printed. |
| [L37](../src/main/java/com/premisefold/app/Main.java#L37) `printReport(result)` | Gives the completed result to the report helper. Execution returns here after printing. | If skipped, successful scoring would produce no output. |
| [L38](../src/main/java/com/premisefold/app/Main.java#L38) `} catch (IllegalArgumentException error) {` | Catches a bad argument and binds the exception to `error`. | A coding fault such as a null dereference is allowed to surface. |
| [L39](../src/main/java/com/premisefold/app/Main.java#L39) `System.err.println("Cannot evaluate the startup. " + error.getMessage())` | Writes the reason to the error stream, including the field identified by validation. | Check standard error if normal output is empty. |
| [L40](../src/main/java/com/premisefold/app/Main.java#L40) `System.exit(1)` | Returns a nonzero process status for invalid demo data. | Keep process termination confined to this launcher. |
| [L44](../src/main/java/com/premisefold/app/Main.java#L44) `private static void printReport(ValidationResult result) {` | Defines the report helper. It needs only the returned values. | Calling it with null would fail on line 45. |
| [L45](../src/main/java/com/premisefold/app/Main.java#L45) `StartupIdea idea = result.idea()` | Reads the exact stored profile via the generated accessor. | A hand-built invalid result can have a null profile. |
| [L46](../src/main/java/com/premisefold/app/Main.java#L46) `System.out.println("PremiseFold \| " + idea.getName())` | Prints `getName()` from the evaluated profile. | If this appears under the wrong heading, check argument 1 on line 16. |
| [L47](../src/main/java/com/premisefold/app/Main.java#L47) `System.out.println("Problem       " + idea.getProblem())` | Prints `getProblem()` from the evaluated profile. | If this appears under the wrong heading, check argument 2 on line 17. |
| [L48](../src/main/java/com/premisefold/app/Main.java#L48) `System.out.println("Solution      " + idea.getSolution())` | Prints `getSolution()` from the evaluated profile. | If this appears under the wrong heading, check argument 3 on line 18. |
| [L49](../src/main/java/com/premisefold/app/Main.java#L49) `System.out.println("Customers     " + idea.getTargetCustomers())` | Prints `getTargetCustomers()` from the evaluated profile. | If this appears under the wrong heading, check argument 4 on line 19. |
| [L50](../src/main/java/com/premisefold/app/Main.java#L50) `System.out.println("Country       " + idea.getCountry())` | Prints `getCountry()` from the evaluated profile. | If this appears under the wrong heading, check argument 5 on line 20. |
| [L51](../src/main/java/com/premisefold/app/Main.java#L51) `System.out.println("Industry      " + idea.getIndustry())` | Prints `getIndustry()` from the evaluated profile. | If this appears under the wrong heading, check argument 6 on line 21. |
| [L52](../src/main/java/com/premisefold/app/Main.java#L52) `System.out.println("Revenue       " + idea.getRevenueModel())` | Prints `getRevenueModel()` from the evaluated profile. | If this appears under the wrong heading, check argument 7 on line 22. |
| [L53](../src/main/java/com/premisefold/app/Main.java#L53) `System.out.println()` | Adds space before the scoring table. | Presentation only. |
| [L54](../src/main/java/com/premisefold/app/Main.java#L54) `System.out.println("Fictional founder-provided ratings. No indep …` | Identifies the founder as the source of these fictional ratings. | Removing this could make assumptions look like evidence. |
| [L55](../src/main/java/com/premisefold/app/Main.java#L55) `System.out.printf("%-30s %7s %7s %8s%n", "Factor", "Rating", "We …` | Formats four string headings. A negative width aligns the first heading left. `%n` ends the line. | Each placeholder needs an argument. |
| [L56](../src/main/java/com/premisefold/app/Main.java#L56) `for (ScoreBreakdown row : result.breakdown()) {` | Visits the result rows in engine order without recalculation. | Compare the list order with the enum. |
| [L57-58](../src/main/java/com/premisefold/app/Main.java#L57-L58) `System.out.printf(Locale.ROOT, "%-30s %4d/10 %6d%% %8.1f%n", row …` | Reads label, whole rating, weight and contribution. `%d` uses an integer, `%%` prints a percent sign, and `%.1f` displays one decimal place. | A mismatched conversion throws a formatting exception. |
| [L60](../src/main/java/com/premisefold/app/Main.java#L60) `System.out.printf(Locale.ROOT, "%nScore         %.1f/100%n", res …` | Displays the already classified score with `Locale.ROOT`. | Rounding here must never feed back into classification. |
| [L61](../src/main/java/com/premisefold/app/Main.java#L61) `System.out.println("Category      " + result.category().label())` | Prints the returned category's human-readable label. | Check `fromScore` for a wrong band. |
| [L62](../src/main/java/com/premisefold/app/Main.java#L62) `System.out.println("Strongest     " + result.strongest().label())` | Prints the highest-rated factor from the engine. | Use the raw rating for this ranking. |
| [L63](../src/main/java/com/premisefold/app/Main.java#L63) `System.out.println("Weakest       " + result.weakest().label())` | Prints the first lowest-rated factor. | Two sixes tie in this example. |
| [L64](../src/main/java/com/premisefold/app/Main.java#L64) `System.out.println("This heuristic does not estimate the probabi …` | Explains the limits of the heuristic. | A score has no calibrated success probability. |

## StartupIdea

[src/main/java/com/premisefold/model/StartupIdea.java](../src/main/java/com/premisefold/model/StartupIdea.java)

This pre-existing immutable class stores the seven profile strings. Its public constructor assigns them without validation. Each public getter takes zero arguments and returns a `String`. Main and the validator call these methods. The profile never invokes the engine. Java supplies `String` automatically.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L2](../src/main/java/com/premisefold/model/StartupIdea.java#L2) `package com.premisefold.model` | Shares the model namespace with input and output records. | The existing file begins with a blank line. |
| [L4](../src/main/java/com/premisefold/model/StartupIdea.java#L4) `public final class StartupIdea {` | Declares a final type so a subclass cannot replace getter behavior. | Keep the public filename identical. |
| [L5](../src/main/java/com/premisefold/model/StartupIdea.java#L5) `private final String name` | Keeps the report identity in a private final string. | The reference may still be null before validation. |
| [L6](../src/main/java/com/premisefold/model/StartupIdea.java#L6) `private final String problem` | Keeps the pain a founder is investigating in a private final string. | The reference may still be null before validation. |
| [L7](../src/main/java/com/premisefold/model/StartupIdea.java#L7) `private final String solution` | Keeps how the product might address it in a private final string. | The reference may still be null before validation. |
| [L8](../src/main/java/com/premisefold/model/StartupIdea.java#L8) `private final String targetCustomers` | Keeps who might buy it in a private final string. | The reference may still be null before validation. |
| [L9](../src/main/java/com/premisefold/model/StartupIdea.java#L9) `private final String country` | Keeps the location, without a score adjustment in a private final string. | The reference may still be null before validation. |
| [L10](../src/main/java/com/premisefold/model/StartupIdea.java#L10) `private final String industry` | Keeps the sector chosen for this demo in a private final string. | The reference may still be null before validation. |
| [L11](../src/main/java/com/premisefold/model/StartupIdea.java#L11) `private final String revenueModel` | Keeps how the founder proposes to earn revenue in a private final string. | The reference may still be null before validation. |
| [L13](../src/main/java/com/premisefold/model/StartupIdea.java#L13) `public StartupIdea(` | Declares the public constructor used by Main and the tests. | All seven parameters are required at the call site. |
| [L14](../src/main/java/com/premisefold/model/StartupIdea.java#L14) `String name,` | Receives argument 1, `MediQueue`. | Match `name` by position. |
| [L15](../src/main/java/com/premisefold/model/StartupIdea.java#L15) `String problem,` | Receives argument 2, `Patients experience long waiting times at clinics.`. | Match `problem` by position. |
| [L16](../src/main/java/com/premisefold/model/StartupIdea.java#L16) `String solution,` | Receives argument 3, `A digital appointment booking and queue management platform.`. | Match `solution` by position. |
| [L17](../src/main/java/com/premisefold/model/StartupIdea.java#L17) `String targetCustomers,` | Receives argument 4, `Small and medium-sized clinics`. | Match `targetCustomers` by position. |
| [L18](../src/main/java/com/premisefold/model/StartupIdea.java#L18) `String country,` | Receives argument 5, `India`. | Match `country` by position. |
| [L19](../src/main/java/com/premisefold/model/StartupIdea.java#L19) `String industry,` | Receives argument 6, `Healthcare software`. | Match `industry` by position. |
| [L20](../src/main/java/com/premisefold/model/StartupIdea.java#L20) `String revenueModel) {` | Receives argument 7, `Monthly subscription paid by clinics.`. | Match `revenueModel` by position. |
| [L21](../src/main/java/com/premisefold/model/StartupIdea.java#L21) `this.name = name` | Assigns the `name` parameter to this object's field. | Omitting a final-field assignment prevents compilation. |
| [L22](../src/main/java/com/premisefold/model/StartupIdea.java#L22) `this.problem = problem` | Assigns the `problem` parameter to this object's field. | Omitting a final-field assignment prevents compilation. |
| [L23](../src/main/java/com/premisefold/model/StartupIdea.java#L23) `this.solution = solution` | Assigns the `solution` parameter to this object's field. | Omitting a final-field assignment prevents compilation. |
| [L24](../src/main/java/com/premisefold/model/StartupIdea.java#L24) `this.targetCustomers = targetCustomers` | Assigns the `targetCustomers` parameter to this object's field. | Omitting a final-field assignment prevents compilation. |
| [L25](../src/main/java/com/premisefold/model/StartupIdea.java#L25) `this.country = country` | Assigns the `country` parameter to this object's field. | Omitting a final-field assignment prevents compilation. |
| [L26](../src/main/java/com/premisefold/model/StartupIdea.java#L26) `this.industry = industry` | Assigns the `industry` parameter to this object's field. | Omitting a final-field assignment prevents compilation. |
| [L27](../src/main/java/com/premisefold/model/StartupIdea.java#L27) `this.revenueModel = revenueModel` | Assigns the `revenueModel` parameter to this object's field. | Omitting a final-field assignment prevents compilation. |
| [L30-31](../src/main/java/com/premisefold/model/StartupIdea.java#L30-L31) `public String getName() { return name` | Returns `name` for `requireText` and the report. The field stays unchanged. | Returning the wrong string can mislabel the report or its validation error. |
| [L34-35](../src/main/java/com/premisefold/model/StartupIdea.java#L34-L35) `public String getProblem() { return problem` | Returns `problem` for `requireText` and the report. The field stays unchanged. | Returning the wrong string can mislabel the report or its validation error. |
| [L38-39](../src/main/java/com/premisefold/model/StartupIdea.java#L38-L39) `public String getSolution() { return solution` | Returns `solution` for `requireText` and the report. The field stays unchanged. | Returning the wrong string can mislabel the report or its validation error. |
| [L42-43](../src/main/java/com/premisefold/model/StartupIdea.java#L42-L43) `public String getTargetCustomers() { return targetCustomers` | Returns `targetCustomers` for `requireText` and the report. The field stays unchanged. | Returning the wrong string can mislabel the report or its validation error. |
| [L46-47](../src/main/java/com/premisefold/model/StartupIdea.java#L46-L47) `public String getCountry() { return country` | Returns `country` for `requireText` and the report. The field stays unchanged. | Returning the wrong string can mislabel the report or its validation error. |
| [L50-51](../src/main/java/com/premisefold/model/StartupIdea.java#L50-L51) `public String getIndustry() { return industry` | Returns `industry` for `requireText` and the report. The field stays unchanged. | Returning the wrong string can mislabel the report or its validation error. |
| [L54-55](../src/main/java/com/premisefold/model/StartupIdea.java#L54-L55) `public String getRevenueModel() { return revenueModel` | Returns `revenueModel` for `requireText` and the report. The field stays unchanged. | Returning the wrong string can mislabel the report or its validation error. |

## ValidationInput

[src/main/java/com/premisefold/model/ValidationInput.java](../src/main/java/com/premisefold/model/ValidationInput.java)

This record keeps startup description and founder ratings distinct in one request. Its public canonical constructor accepts `(StartupIdea, Map<EvaluationFactor, Integer>)`. Main and the tests construct it. The validator and engine read it.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L1](../src/main/java/com/premisefold/model/ValidationInput.java#L1) `package com.premisefold.model` | Groups the request with the other domain values. | Package path must match imports. |
| [L3](../src/main/java/com/premisefold/model/ValidationInput.java#L3) `import com.premisefold.enums.EvaluationFactor` | Names the only supported factor key type. | A string cannot be a key in ordinary typed calls. |
| [L5](../src/main/java/com/premisefold/model/ValidationInput.java#L5) `import java.util.Collections` | Imports the read-only map wrapper. | A wrapper alone would still reflect source changes. |
| [L6](../src/main/java/com/premisefold/model/ValidationInput.java#L6) `import java.util.LinkedHashMap` | Imports a map capable of copying entries including nulls in supplied iteration order. | A null-rejecting copy would erase the more specific validation error. |
| [L7](../src/main/java/com/premisefold/model/ValidationInput.java#L7) `import java.util.Map` | Uses the `Map` contract so callers can choose their own implementation. | A generic type mismatch is normally a compile-time error. |
| [L9](../src/main/java/com/premisefold/model/ValidationInput.java#L9) `public record ValidationInput(StartupIdea idea, Map<EvaluationFa …` | Declares generated `idea()` and `ratings()` accessors. Both return references to stored values. | An unvalidated record may still contain missing data. |
| [L10](../src/main/java/com/premisefold/model/ValidationInput.java#L10) `public ValidationInput {` | Begins the compact constructor. Its parameters have the component names. | A compact constructor updates the parameters before field assignment. |
| [L12](../src/main/java/com/premisefold/model/ValidationInput.java#L12) `if (ratings != null) {` | Leaves a missing map intact for the validator to report. | Blind copying would throw a null-pointer exception. |
| [L13](../src/main/java/com/premisefold/model/ValidationInput.java#L13) `ratings = Collections.unmodifiableMap(new LinkedHashMap<>(ratings))` | Copies entries to a private map and wraps it against changes. Enum keys and integers are immutable. | Mutating the exposed map throws `UnsupportedOperationException`. |

## EvaluationFactor

[src/main/java/com/premisefold/enums/EvaluationFactor.java](../src/main/java/com/premisefold/enums/EvaluationFactor.java)

The eight enum constants form the single executable weight table. A weight is the maximum number of points a perfect rating can earn. The class needs only built-in Java types. The numbers are design choices for this rubric.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L1](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L1) `package com.premisefold.enums` | Places the vocabulary in the shared `enums` package. | An import error here affects the input, engine and report. |
| [L3](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L3) `public enum EvaluationFactor {` | Defines the finite set of keys accepted by the program. | Adding a constant also makes it required. |
| [L4](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L4) `PROBLEM_SEVERITY("Problem severity", 20),` | How costly is the problem for customers? A one-step rating increase adds 2.0 points. | Check the total and the independent expected contributions if this weight changes. |
| [L5](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L5) `MARKET_DEMAND("Market demand", 20),` | How much interest does the founder expect? A one-step rating increase adds 2.0 points. | Check the total and the independent expected contributions if this weight changes. |
| [L6](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L6) `WILLINGNESS_TO_PAY("Willingness to pay", 15),` | Would customers spend money to fix it? A one-step rating increase adds 1.5 points. | Check the total and the independent expected contributions if this weight changes. |
| [L7](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L7) `COMPETITIVE_DIFFERENTIATION("Competitive differentiation", 15),` | What makes the offer preferable to substitutes? A one-step rating increase adds 1.5 points. | Check the total and the independent expected contributions if this weight changes. |
| [L8](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L8) `TECHNICAL_FEASIBILITY("Technical feasibility", 10),` | Can the team build a working version? A one-step rating increase adds 1.0 points. | Check the total and the independent expected contributions if this weight changes. |
| [L9](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L9) `BUSINESS_MODEL_VIABILITY("Business model viability", 10),` | Could revenue support the operation? A one-step rating increase adds 1.0 points. | Check the total and the independent expected contributions if this weight changes. |
| [L10](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L10) `CUSTOMER_ACCESSIBILITY("Customer accessibility", 5),` | Can the team reach prospective buyers? A one-step rating increase adds 0.5 points. | Check the total and the independent expected contributions if this weight changes. |
| [L11](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L11) `EXECUTION_READINESS("Execution readiness", 5)` | Is the team prepared to test the idea? A one-step rating increase adds 0.5 points. | Check the total and the independent expected contributions if this weight changes. |
| [L13](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L13) `private final String label` | Stores the display label separately from the enum name. | The console prints this text. |
| [L14](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L14) `private final int weight` | Keeps the maximum weight as a final whole number. | Use whole percentage points such as 20. |
| [L16](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L16) `EvaluationFactor(String label, int weight) {` | Each constant supplies its label and weight to the implicitly private constructor. | Callers use the constants directly. |
| [L17](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L17) `this.label = label` | Copies the string into this factor. | Switched labels can misidentify a row. |
| [L18](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L18) `this.weight = weight` | Saves the weight for use by the calculator and report. | An incorrect assignment changes all evaluations. |
| [L21](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L21) `static {` | Runs once during initialization after the constants exist. | An initialization failure prevents use of a broken rubric. |
| [L22](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L22) `int total = 0` | Starts a local integer sum at zero. | This sum checks weights independently of ratings. |
| [L23](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L23) `for (EvaluationFactor factor : values()) {` | Visits every constant, including any future addition. | Never maintain a second list of factors here. |
| [L24](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L24) `if (factor.weight <= 0) {` | Checks that this factor can contribute points. | Zero and negative weights break the rubric. |
| [L25](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L25) `throw new IllegalStateException(factor + " must have a positive weight")` | Names the invalid factor in an `IllegalStateException`. | The first use generally surfaces `ExceptionInInitializerError`. Inspect its cause. |
| [L27](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L27) `total += factor.weight` | Adds the current constant's weight to the sum. | For this rubric the last total is 100. |
| [L29](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L29) `if (total != 100) {` | Checks exact equality with 100 using integer arithmetic. | An omitted or altered factor can break this invariant. |
| [L30](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L30) `throw new IllegalStateException("Factor weights must total 100, …` | Raises a configuration error including the actual sum. | Correct the constants before retrying in a fresh JVM. |
| [L34-35](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L34-L35) `public String label() { return label` | Public `label()` returns the display string for Main. No arguments. | A typo is visible in the report. |
| [L38-39](../src/main/java/com/premisefold/enums/EvaluationFactor.java#L38-L39) `public int weight() { return weight` | Public `weight()` returns an `int` to the engine and each row. No arguments. | The calculation and presentation should use this same accessor. |

## InputValidator

[src/main/java/com/premisefold/validation/InputValidator.java](../src/main/java/com/premisefold/validation/InputValidator.java)

A stateless utility enforces the shared business rules at the entry to the engine. Its public static method returns normally on success and throws `IllegalArgumentException` on the first invalid field. Both private static helpers also return `void`.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L1](../src/main/java/com/premisefold/validation/InputValidator.java#L1) `package com.premisefold.validation` | Keeps validation in a package that can be reused by other callers. | No console or web dependency is needed. |
| [L3](../src/main/java/com/premisefold/validation/InputValidator.java#L3) `import com.premisefold.enums.EvaluationFactor` | Imports the factor type for key checks and iteration. | Check the enum package if resolution fails. |
| [L4](../src/main/java/com/premisefold/validation/InputValidator.java#L4) `import com.premisefold.model.StartupIdea` | Imports the profile type for the local reference. | Keep getter names in sync with the original class. |
| [L5](../src/main/java/com/premisefold/validation/InputValidator.java#L5) `import com.premisefold.model.ValidationInput` | Imports the complete request record for the public method. | The engine must supply a `ValidationInput`. |
| [L7](../src/main/java/com/premisefold/validation/InputValidator.java#L7) `import java.util.Map` | Imports the map interface used by the runtime checks. | The helper can inspect untyped entries. |
| [L9](../src/main/java/com/premisefold/validation/InputValidator.java#L9) `public final class InputValidator {` | Defines a final utility class. | All checks are stateless. |
| [L10](../src/main/java/com/premisefold/validation/InputValidator.java#L10) `private InputValidator() {` | A private empty constructor prevents unnecessary instances. | Call the static entry point directly. |
| [L13](../src/main/java/com/premisefold/validation/InputValidator.java#L13) `public static void validate(ValidationInput input) {` | Accepts the single request supplied by the engine. | The method either finishes or throws. |
| [L14](../src/main/java/com/premisefold/validation/InputValidator.java#L14) `if (input == null) {` | Guards the request reference before any accessor call. | Calling `input.idea()` on null would throw. |
| [L15](../src/main/java/com/premisefold/validation/InputValidator.java#L15) `throw new IllegalArgumentException("Validation input is required")` | Reports the missing request to the caller. | The engine stops before making rows. |
| [L17](../src/main/java/com/premisefold/validation/InputValidator.java#L17) `StartupIdea idea = input.idea()` | Reads the profile reference, with no mutation or copy. | The reference may itself be null. |
| [L18](../src/main/java/com/premisefold/validation/InputValidator.java#L18) `if (idea == null) {` | Checks that profile before invoking its getters. | The input object alone cannot guarantee a profile. |
| [L19](../src/main/java/com/premisefold/validation/InputValidator.java#L19) `throw new IllegalArgumentException("Startup idea is required")` | Identifies the missing startup profile. | Supply an actual `StartupIdea`. |
| [L21](../src/main/java/com/premisefold/validation/InputValidator.java#L21) `requireText("name", idea.getName())` | Passes the field name `name` and `getName()` to the helper. A normal return continues to the next check. | An absent or blank value names `name` in the error. |
| [L22](../src/main/java/com/premisefold/validation/InputValidator.java#L22) `requireText("problem", idea.getProblem())` | Passes the field name `problem` and `getProblem()` to the helper. A normal return continues to the next check. | An absent or blank value names `problem` in the error. |
| [L23](../src/main/java/com/premisefold/validation/InputValidator.java#L23) `requireText("solution", idea.getSolution())` | Passes the field name `solution` and `getSolution()` to the helper. A normal return continues to the next check. | An absent or blank value names `solution` in the error. |
| [L24](../src/main/java/com/premisefold/validation/InputValidator.java#L24) `requireText("targetCustomers", idea.getTargetCustomers())` | Passes the field name `targetCustomers` and `getTargetCustomers()` to the helper. A normal return continues to the next check. | An absent or blank value names `targetCustomers` in the error. |
| [L25](../src/main/java/com/premisefold/validation/InputValidator.java#L25) `requireText("country", idea.getCountry())` | Passes the field name `country` and `getCountry()` to the helper. A normal return continues to the next check. | An absent or blank value names `country` in the error. |
| [L26](../src/main/java/com/premisefold/validation/InputValidator.java#L26) `requireText("industry", idea.getIndustry())` | Passes the field name `industry` and `getIndustry()` to the helper. A normal return continues to the next check. | An absent or blank value names `industry` in the error. |
| [L27](../src/main/java/com/premisefold/validation/InputValidator.java#L27) `requireText("revenueModel", idea.getRevenueModel())` | Passes the field name `revenueModel` and `getRevenueModel()` to the helper. A normal return continues to the next check. | An absent or blank value names `revenueModel` in the error. |
| [L28](../src/main/java/com/premisefold/validation/InputValidator.java#L28) `validateRatings(input.ratings())` | Passes the ratings snapshot to the second helper. A normal return completes validation. | A valid profile can still have an invalid map. |
| [L31](../src/main/java/com/premisefold/validation/InputValidator.java#L31) `private static void requireText(String field, String value) {` | Receives the display key and the actual text separately to identify the failing field. | A wrong key misdirects the caller. |
| [L32](../src/main/java/com/premisefold/validation/InputValidator.java#L32) `if (value == null \|\| value.codePoints().allMatch(c -> Character. …` | Checks null first. Otherwise all code points must be whitespace or space characters to count as blank. An empty stream also satisfies `allMatch`. | Tabs, newlines and nonbreaking spaces cannot stand in for content. |
| [L33](../src/main/java/com/premisefold/validation/InputValidator.java#L33) `throw new IllegalArgumentException("Startup " + field + " is required")` | Throws the field-specific exception. No value is substituted. | For example, `Startup country is required`. |
| [L38](../src/main/java/com/premisefold/validation/InputValidator.java#L38) `private static void validateRatings(Map<?, ?> ratings) {` | Accepts `Map<?, ?>` so erased or raw entries can be inspected as objects before Java tries a cast. | This protects callers that bypass compile-time type checks. |
| [L39](../src/main/java/com/premisefold/validation/InputValidator.java#L39) `if (ratings == null) {` | Checks the whole map before iteration. | An empty map proceeds to the missing-key check. |
| [L40](../src/main/java/com/premisefold/validation/InputValidator.java#L40) `throw new IllegalArgumentException("Evaluation ratings are required")` | Rejects absent ratings. | The caller must supply all eight entries. |
| [L42](../src/main/java/com/premisefold/validation/InputValidator.java#L42) `for (Object key : ratings.keySet()) {` | Examines every provided key, including extra ones. | Checking the map size alone would miss substitutions. |
| [L43](../src/main/java/com/premisefold/validation/InputValidator.java#L43) `if (!(key instanceof EvaluationFactor)) {` | Requires an actual factor constant. Null also fails `instanceof`. | Strings belong in a future mapping layer. |
| [L44](../src/main/java/com/premisefold/validation/InputValidator.java#L44) `throw new IllegalArgumentException("Unsupported evaluation factor: " + key)` | Reports the unsupported key, including `null` or `VIRALITY`. | Supplying all valid keys does not excuse an extra key. |
| [L47](../src/main/java/com/premisefold/validation/InputValidator.java#L47) `for (EvaluationFactor factor : EvaluationFactor.values()) {` | Now visits each required key in canonical order. | A loop over only the submitted keys would miss absent ones. |
| [L48](../src/main/java/com/premisefold/validation/InputValidator.java#L48) `if (!ratings.containsKey(factor)) {` | Distinguishes a missing key from a present null or a valid zero. | Zero is accepted as a real rating. |
| [L49](../src/main/java/com/premisefold/validation/InputValidator.java#L49) `throw new IllegalArgumentException("Missing rating for " + factor)` | Stops with the missing enum name. | The program supplies no default. |
| [L51](../src/main/java/com/premisefold/validation/InputValidator.java#L51) `Object value = ratings.get(factor)` | Reads the value as an object before numeric conversion. | This prevents an early cast or unboxing failure. |
| [L52](../src/main/java/com/premisefold/validation/InputValidator.java#L52) `if (!(value instanceof Integer rating) \|\| rating < 0 \|\| rating > 10) {` | Pattern matching binds `rating` only for an Integer. The range checks then allow 0 through 10 inclusive. | Null, strings, floating-point values and out-of-range integers fail. |
| [L53](../src/main/java/com/premisefold/validation/InputValidator.java#L53) `throw new IllegalArgumentException("Rating for " + factor + " mu …` | Throws an exception identifying the factor and accepted interval. | No clamping occurs. A valid last value ends the loop normally. |

## ScoringEngine

[src/main/java/com/premisefold/service/ScoringEngine.java](../src/main/java/com/premisefold/service/ScoringEngine.java)

This class is the business operation. It has an implicit public no-argument constructor and no instance fields. One `evaluate(ValidationInput)` call returns a `ValidationResult`. All intermediate values belong to that call.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L1](../src/main/java/com/premisefold/service/ScoringEngine.java#L1) `package com.premisefold.service` | Keeps the reusable operation in `service`. | This is plain Java. |
| [L3](../src/main/java/com/premisefold/service/ScoringEngine.java#L3) `import com.premisefold.enums.EvaluationFactor` | Imports factor order and weights. | Order controls tie resolution. |
| [L4](../src/main/java/com/premisefold/service/ScoringEngine.java#L4) `import com.premisefold.enums.ValidationCategory` | Imports the category selection method. | Use the central classification method. |
| [L5](../src/main/java/com/premisefold/service/ScoringEngine.java#L5) `import com.premisefold.model.ScoreBreakdown` | Imports the row type used for items and rankings. | Match its three components. |
| [L6](../src/main/java/com/premisefold/service/ScoringEngine.java#L6) `import com.premisefold.model.ValidationInput` | Imports the input type used by the method signature. | This is the same record Main created. |
| [L7](../src/main/java/com/premisefold/service/ScoringEngine.java#L7) `import com.premisefold.model.ValidationResult` | Imports the structured result returned to any caller. | No formatted string is required. |
| [L8](../src/main/java/com/premisefold/service/ScoringEngine.java#L8) `import com.premisefold.validation.InputValidator` | Imports the shared validator. | It must run before unboxing. |
| [L10](../src/main/java/com/premisefold/service/ScoringEngine.java#L10) `import java.util.ArrayList` | Imports the growable list implementation. | A read-only list would reject `add`. |
| [L11](../src/main/java/com/premisefold/service/ScoringEngine.java#L11) `import java.util.List` | Imports the general list interface for the variable type. | Keep row order stable. |
| [L13](../src/main/java/com/premisefold/service/ScoringEngine.java#L13) `public final class ScoringEngine {` | Declares a final, stateless engine. | Accumulating values in fields could leak one request into another. |
| [L14](../src/main/java/com/premisefold/service/ScoringEngine.java#L14) `public ValidationResult evaluate(ValidationInput input) {` | Receives one request by reference value. The caller waits for the result. | An invalid input exits through an exception. |
| [L15](../src/main/java/com/premisefold/service/ScoringEngine.java#L15) `InputValidator.validate(input)` | Performs the entire validation pass. A successful call resumes at line 17. | Any bad argument propagates to Main or the calling test. |
| [L17](../src/main/java/com/premisefold/service/ScoringEngine.java#L17) `List<ScoreBreakdown> rows = new ArrayList<>()` | Creates a fresh list for this request's output rows. | Sharing it would risk cross-request changes. |
| [L18](../src/main/java/com/premisefold/service/ScoringEngine.java#L18) `int totalTenths = 0` | Starts exact integer accumulation. With these rules the maximum is 1000 tenths. | A starting value other than zero biases the score. |
| [L19](../src/main/java/com/premisefold/service/ScoringEngine.java#L19) `ScoreBreakdown strongest = null` | Leaves the leading row unset until the first iteration. | The null guard on line 31 handles the first row. |
| [L20](../src/main/java/com/premisefold/service/ScoringEngine.java#L20) `ScoreBreakdown weakest = null` | Leaves the lowest row unset for the same reason. | The null guard on line 34 handles the first row. |
| [L22](../src/main/java/com/premisefold/service/ScoringEngine.java#L22) `for (EvaluationFactor factor : EvaluationFactor.values()) {` | Visits all factors in declared order instead of relying on a map's iteration order. | The positive 100-point invariant guarantees at least one factor. |
| [L23](../src/main/java/com/premisefold/service/ScoringEngine.java#L23) `int rating = input.ratings().get(factor)` | Looks up the validated key and unboxes its Integer to `int`. | A null here indicates the validation contract was bypassed. |
| [L25](../src/main/java/com/premisefold/service/ScoringEngine.java#L25) `int tenths = rating * factor.weight()` | Multiplies in tenths. Willingness to pay gives `7 × 15 = 105`. This rearranges `(rating / 10.0) × weight`. | Dividing integers first would erase every rating under ten. |
| [L26](../src/main/java/com/premisefold/service/ScoringEngine.java#L26) `totalTenths += tenths` | Accumulates tenths. After the third row the running sum is `340 + 105 = 445`. | Look for `+=` and a single update per row. |
| [L27](../src/main/java/com/premisefold/service/ScoringEngine.java#L27) `ScoreBreakdown row = new ScoreBreakdown(factor, rating, tenths / 10.0)` | Constructs one immutable row in points. `105 / 10.0` produces `10.5`. | An integer divisor would lose the half point. |
| [L28](../src/main/java/com/premisefold/service/ScoringEngine.java#L28) `rows.add(row)` | Appends that row to the list in the same order. | Omission would leave an incomplete explanation even if the total were correct. |
| [L31](../src/main/java/com/premisefold/service/ScoringEngine.java#L31) `if (strongest == null \|\| rating > strongest.rating()) {` | Checks the first row or a strictly higher raw rating. The right side is skipped for null. | Using greater-than-or-equal would choose the last tied factor. |
| [L32](../src/main/java/com/premisefold/service/ScoringEngine.java#L32) `strongest = row` | Keeps the best row reference. MediQueue's first row stays ahead at 9. | Comparing points would favor larger weights. |
| [L34](../src/main/java/com/premisefold/service/ScoringEngine.java#L34) `if (weakest == null \|\| rating < weakest.rating()) {` | Checks the first row or a strictly lower rating. | Equal sixes leave the earlier row selected. |
| [L35](../src/main/java/com/premisefold/service/ScoringEngine.java#L35) `weakest = row` | Replaces the weakest reference when the test succeeds. | The last replacement in this run is differentiation. |
| [L39](../src/main/java/com/premisefold/service/ScoringEngine.java#L39) `double score = totalTenths / 10.0` | Converts the final integer sum to points once. `750 / 10.0` gives 75.0. | There is no intermediate rounding. |
| [L40](../src/main/java/com/premisefold/service/ScoringEngine.java#L40) `ValidationCategory category = ValidationCategory.fromScore(score)` | Passes the unformatted score to the category function and saves its enum return. | An invalid computed total is rejected by the category guard. |
| [L41](../src/main/java/com/premisefold/service/ScoringEngine.java#L41) `return new ValidationResult(input.idea(), rows, score, category, …` | Constructs the return record from the original profile, ordered rows, score, category and two factor references. Control resumes in the caller. | Both extremes exist because every valid request evaluates all eight factors. |

## ScoreBreakdown

[src/main/java/com/premisefold/model/ScoreBreakdown.java](../src/main/java/com/premisefold/model/ScoreBreakdown.java)

One public record captures one explanation. Its generated public constructor takes `(EvaluationFactor, int, double)`. The engine creates the row, the result keeps it, and Main reads it.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L1](../src/main/java/com/premisefold/model/ScoreBreakdown.java#L1) `package com.premisefold.model` | Places the row in the model package. | It stores data for a single factor. |
| [L3](../src/main/java/com/premisefold/model/ScoreBreakdown.java#L3) `import com.premisefold.enums.EvaluationFactor` | Imports the central enum used by the first component. | Check the enum name if this import fails. |
| [L5](../src/main/java/com/premisefold/model/ScoreBreakdown.java#L5) `public record ScoreBreakdown(EvaluationFactor factor, int rating …` | Generates `factor()`, `rating()` and `contribution()` for the key, founder's whole rating and computed points. | A row made directly can bypass the engine's checks. |
| [L6-7](../src/main/java/com/premisefold/model/ScoreBreakdown.java#L6-L7) `public int weight() { return factor.weight()` | Public `weight()` takes no arguments and delegates to its factor. This returns the percentage as an integer without a second weight table. | A hand-built row with a null factor would fail here. |

## ValidationCategory

[src/main/java/com/premisefold/enums/ValidationCategory.java](../src/main/java/com/premisefold/enums/ValidationCategory.java)

The enum centralizes the three messages and the boundary rule. It uses only implicitly imported Java types. The engine calls the public static classifier. Main calls the public label accessor.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L1](../src/main/java/com/premisefold/enums/ValidationCategory.java#L1) `package com.premisefold.enums` | Places the score bands alongside factor vocabulary. | Imports need the `enums` package. |
| [L3](../src/main/java/com/premisefold/enums/ValidationCategory.java#L3) `public enum ValidationCategory {` | Restricts valid categories to the constants below. | Avoid separate text classification in callers. |
| [L4](../src/main/java/com/premisefold/enums/ValidationCategory.java#L4) `STRONG("Strong candidate for further market validation"),` | Creates the high band for scores from 80 through 100. | The wording still calls for market validation. |
| [L5](../src/main/java/com/premisefold/enums/ValidationCategory.java#L5) `PROMISING("Promising but requires improvement"),` | Creates the middle band for 60 up to but excluding 80. | MediQueue receives this exact message. |
| [L6](../src/main/java/com/premisefold/enums/ValidationCategory.java#L6) `RECONSIDER("Reconsider key assumptions")` | Creates the low band for scores below 60. | A score of zero belongs here. |
| [L8](../src/main/java/com/premisefold/enums/ValidationCategory.java#L8) `private final String label` | Stores the human-readable label in a private final field. | Its name is separate from the stable enum identifier. |
| [L10-11](../src/main/java/com/premisefold/enums/ValidationCategory.java#L10-L11) `ValidationCategory(String label) { this.label = label` | The implicitly private constructor receives the text once and saves it. | A spelling error would appear in every report in that band. |
| [L14-15](../src/main/java/com/premisefold/enums/ValidationCategory.java#L14-L15) `public String label() { return label` | The public no-argument getter returns the stored label as a string. | Main calls it on the returned enum. |
| [L18](../src/main/java/com/premisefold/enums/ValidationCategory.java#L18) `public static ValidationCategory fromScore(double score) {` | Accepts raw points as `double` and returns a category without constructing a new object. | The range check also protects direct callers. |
| [L19](../src/main/java/com/premisefold/enums/ValidationCategory.java#L19) `if (!Double.isFinite(score) \|\| score < 0 \|\| score > 100) {` | Rejects non-finite numbers and values outside 0 through 100. | Simple comparisons alone would miss NaN. |
| [L20](../src/main/java/com/premisefold/enums/ValidationCategory.java#L20) `throw new IllegalArgumentException("Score must be finite and bet …` | Throws a clear `IllegalArgumentException` for invalid scores. | Inspect the caller before adjusting thresholds. |
| [L22](../src/main/java/com/premisefold/enums/ValidationCategory.java#L22) `if (score >= 80) {` | Tests the higher inclusive lower bound first. | Testing the 60 band first could capture 80 too. |
| [L23](../src/main/java/com/premisefold/enums/ValidationCategory.java#L23) `return STRONG` | Returns `STRONG` immediately. | Exactly 80 must reach this return. |
| [L25](../src/main/java/com/premisefold/enums/ValidationCategory.java#L25) `if (score >= 60) {` | Tests the remaining values against 60 inclusive. 75.0 passes. | A strict comparison would misclassify 60. |
| [L26](../src/main/java/com/premisefold/enums/ValidationCategory.java#L26) `return PROMISING` | Returns `PROMISING` to the engine. | 79.5 must still reach this line. |
| [L28](../src/main/java/com/premisefold/enums/ValidationCategory.java#L28) `return RECONSIDER` | Returns `RECONSIDER` for every remaining valid value. | 59.5 must land here even if a UI rounds it to a whole number. |

## ValidationResult

[src/main/java/com/premisefold/model/ValidationResult.java](../src/main/java/com/premisefold/model/ValidationResult.java)

The public output record combines the identity and complete explanation. It has a six-argument constructor in the component order below. The engine supplies all values. The record neither scores nor prints anything.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L1](../src/main/java/com/premisefold/model/ValidationResult.java#L1) `package com.premisefold.model` | Places the result with the other records and the original profile. | The result can be read independently of the console. |
| [L3](../src/main/java/com/premisefold/model/ValidationResult.java#L3) `import com.premisefold.enums.EvaluationFactor` | Imports the factor type of the two ranking components. | The results store keys, preserving access to labels. |
| [L4](../src/main/java/com/premisefold/model/ValidationResult.java#L4) `import com.premisefold.enums.ValidationCategory` | Imports the typed classification. | This prevents spelling differences between callers. |
| [L6](../src/main/java/com/premisefold/model/ValidationResult.java#L6) `import java.util.List` | Imports `List` and its `copyOf` factory. | Use an immutable snapshot at the boundary. |
| [L8](../src/main/java/com/premisefold/model/ValidationResult.java#L8) `public record ValidationResult(` | Introduces the record's components and their generated accessors. | Argument order must match the engine's return expression. |
| [L9](../src/main/java/com/premisefold/model/ValidationResult.java#L9) `StartupIdea idea,` | `idea()` returns the profile supplied to the engine. | No second profile needs to be reconstructed. |
| [L10](../src/main/java/com/premisefold/model/ValidationResult.java#L10) `List<ScoreBreakdown> breakdown,` | `breakdown()` returns a list of the eight row records. | The engine supplies them in factor order. |
| [L11](../src/main/java/com/premisefold/model/ValidationResult.java#L11) `double totalScore,` | `totalScore()` returns the numeric value in points. | Reading tenths as points would multiply the reported score by ten. |
| [L12](../src/main/java/com/premisefold/model/ValidationResult.java#L12) `ValidationCategory category,` | `category()` returns the enum chosen before display formatting. | Use `.label()` for display. |
| [L13](../src/main/java/com/premisefold/model/ValidationResult.java#L13) `EvaluationFactor strongest,` | `strongest()` returns the winning raw-rating factor. | The highest point contribution can be a different factor. |
| [L14](../src/main/java/com/premisefold/model/ValidationResult.java#L14) `EvaluationFactor weakest) {` | `weakest()` returns the first lowest-rated factor. | When all ratings tie, both references identify the first factor. |
| [L16](../src/main/java/com/premisefold/model/ValidationResult.java#L16) `public ValidationResult {` | Begins the compact constructor at creation time. | No input validation is repeated here. |
| [L17](../src/main/java/com/premisefold/model/ValidationResult.java#L17) `breakdown = List.copyOf(breakdown)` | Replaces the list parameter with a read-only snapshot before the field is assigned. Immutable row records make a shallow copy sufficient. | Null lists or elements fail in `copyOf`. Mutation through the getter throws `UnsupportedOperationException`. |

## ScoringEngineTest

[src/test/java/com/premisefold/ScoringEngineTest.java](../src/test/java/com/premisefold/ScoringEngineTest.java)

Maven Surefire runs this test class through JUnit Jupiter. JUnit uses the implicit package-private constructor and creates a fresh instance per invocation by default. Each test method is package-private and returns `void`. A normal return means its assertions held. A failed assertion reports a failure, and an unexpected exception can report an error.

**Arrange, Act, Assert** means prepare the data, invoke the operation, then compare with an independent expectation. For the first test, lines 52–55 arrange, line 57 acts and lines 59–71 assert. A parameterized test repeats one method with multiple input sets. The 40 reported cases include those repeats. Loops inside a single invocation check more values without increasing that count.

| Lines and statement | What happens and why | What to check if it fails |
| --- | --- | --- |
| [L1](../src/test/java/com/premisefold/ScoringEngineTest.java#L1) `package com.premisefold` | Keeps tests in the root application package under the test source tree. | A misplaced class may escape discovery. |
| [L3](../src/test/java/com/premisefold/ScoringEngineTest.java#L3) `import com.premisefold.app.Main` | Names Main for a separate-process demonstration test. | A wrong class name causes a launch error. |
| [L4](../src/test/java/com/premisefold/ScoringEngineTest.java#L4) `import com.premisefold.enums.EvaluationFactor` | Imports the enum type for maps and test parameters. | The static import below supplies its constants. |
| [L5](../src/test/java/com/premisefold/ScoringEngineTest.java#L5) `import com.premisefold.enums.ValidationCategory` | Imports the category type and its static classifier. | CSV band names must match constants. |
| [L6](../src/test/java/com/premisefold/ScoringEngineTest.java#L6) `import com.premisefold.model.ScoreBreakdown` | Imports the row type for ordered comparisons. | A changed accessor breaks method references. |
| [L7](../src/test/java/com/premisefold/ScoringEngineTest.java#L7) `import com.premisefold.model.StartupIdea` | Imports the original profile for fixtures. | Match its seven parameters. |
| [L8](../src/test/java/com/premisefold/ScoringEngineTest.java#L8) `import com.premisefold.model.ValidationInput` | Imports the request record. | Inputs include valid and intentionally invalid cases. |
| [L9](../src/test/java/com/premisefold/ScoringEngineTest.java#L9) `import com.premisefold.model.ValidationResult` | Imports structured results for comparisons. | Constructing one copy also tests its list protection. |
| [L10](../src/test/java/com/premisefold/ScoringEngineTest.java#L10) `import com.premisefold.service.ScoringEngine` | Imports the production engine. | The tests exercise the real calculation. |
| [L11](../src/test/java/com/premisefold/ScoringEngineTest.java#L11) `import org.junit.jupiter.api.Test` | JUnit Jupiter's `Test` marks each ordinary case for discovery. | Missing annotations can silently reduce the count. |
| [L12](../src/test/java/com/premisefold/ScoringEngineTest.java#L12) `import org.junit.jupiter.params.ParameterizedTest` | `ParameterizedTest` requests repeated invocations. | Each such method needs a compatible source. |
| [L13](../src/test/java/com/premisefold/ScoringEngineTest.java#L13) `import org.junit.jupiter.params.provider.CsvSource` | `CsvSource` supplies rows for multiple arguments. | Wrong column counts or unknown enums fail conversion. |
| [L14](../src/test/java/com/premisefold/ScoringEngineTest.java#L14) `import org.junit.jupiter.params.provider.EnumSource` | `EnumSource` supplies all real factors one at a time. | A newly added factor is checked too. |
| [L15](../src/test/java/com/premisefold/ScoringEngineTest.java#L15) `import org.junit.jupiter.params.provider.ValueSource` | `ValueSource` supplies single numeric arguments. | Use the correct primitive type. |
| [L17](../src/test/java/com/premisefold/ScoringEngineTest.java#L17) `import java.io.IOException` | Imports the checked exception for process launch or stream reading. | The demo method passes it to JUnit. |
| [L18](../src/test/java/com/premisefold/ScoringEngineTest.java#L18) `import java.nio.charset.StandardCharsets` | Imports the standard UTF-8 decoder for captured console bytes. | A wrong decoder can corrupt output. |
| [L19](../src/test/java/com/premisefold/ScoringEngineTest.java#L19) `import java.nio.file.Path` | Imports `Path` to locate the current JDK launcher. | The environment must permit a child Java process. |
| [L20](../src/test/java/com/premisefold/ScoringEngineTest.java#L20) `import java.util.ArrayList` | Imports a mutable list to test defensive copying. | The test clears only its own copy. |
| [L21](../src/test/java/com/premisefold/ScoringEngineTest.java#L21) `import java.util.EnumMap` | Imports an enum-keyed mutable map for regular test inputs. | Used where every key is a real constant. |
| [L22](../src/test/java/com/premisefold/ScoringEngineTest.java#L22) `import java.util.HashMap` | Imports a general map that permits extra keys and nulls. | A restrictive factory could throw before reaching validation. |
| [L23](../src/test/java/com/premisefold/ScoringEngineTest.java#L23) `import java.util.List` | Imports lists for rows and wrong-type fixtures. | Immutable lists reject changes. |
| [L24](../src/test/java/com/premisefold/ScoringEngineTest.java#L24) `import java.util.Map` | Imports the map interface used by helpers and fixtures. | Mismatched key types normally fail at compile time. |
| [L26](../src/test/java/com/premisefold/ScoringEngineTest.java#L26) `import static com.premisefold.enums.EvaluationFactor.*` | Makes factor constants available by short name inside the test. | Check this static import if `MARKET_DEMAND` cannot resolve. |
| [L27](../src/test/java/com/premisefold/ScoringEngineTest.java#L27) `import static org.junit.jupiter.api.Assertions.*` | Imports JUnit assertion methods by short name. | Assertions supply the expected-versus-actual diagnostics. |
| [L29](../src/test/java/com/premisefold/ScoringEngineTest.java#L29) `class ScoringEngineTest {` | Declares the test class following Surefire's `*Test` convention. | JUnit 5 allows package-private tests. |
| [L30](../src/test/java/com/premisefold/ScoringEngineTest.java#L30) `private final ScoringEngine engine = new ScoringEngine()` | Initializes a private final engine reference for each test instance. | Repeatability tests reuse the same engine within one case. |
| [L31](../src/test/java/com/premisefold/ScoringEngineTest.java#L31) `private final StartupIdea idea = new StartupIdea(` | Builds the reusable private final profile. | A broken profile can affect many unrelated tests. |
| [L32](../src/test/java/com/premisefold/ScoringEngineTest.java#L32) `"MediQueue", "Patients experience long waiting times at clinics.",` | Supplies MediQueue and its waiting-time problem. | These are the first two constructor arguments. |
| [L33](../src/test/java/com/premisefold/ScoringEngineTest.java#L33) `"A digital appointment booking and queue management platform.",` | Supplies appointment and queue management as the proposed solution. | This belongs in the third argument. |
| [L34](../src/test/java/com/premisefold/ScoringEngineTest.java#L34) `"Small and medium-sized clinics", "India", "Healthcare software",` | Sets the customer, country and industry in declaration order. | Mixing the three strings is a logical error. |
| [L35](../src/test/java/com/premisefold/ScoringEngineTest.java#L35) `"Monthly subscription paid by clinics.")` | Supplies the subscription model and completes the profile. | Missing fields would prevent scoring. |
| [L37](../src/test/java/com/premisefold/ScoringEngineTest.java#L37) `private Map<EvaluationFactor, Integer> uniformRatings(int rating) {` | Private helper accepts one integer and returns a fresh mutable ratings map. | Each test receives its own map. |
| [L38](../src/test/java/com/premisefold/ScoringEngineTest.java#L38) `Map<EvaluationFactor, Integer> ratings = new EnumMap<>(Evaluatio …` | Uses the enum's class token to initialize a typed empty `EnumMap`. | A different enum would produce incompatible keys. |
| [L39](../src/test/java/com/premisefold/ScoringEngineTest.java#L39) `for (EvaluationFactor factor : EvaluationFactor.values()) {` | Visits each supported factor. | This avoids a separately maintained factor list. |
| [L40](../src/test/java/com/premisefold/ScoringEngineTest.java#L40) `ratings.put(factor, rating)` | Sets this factor's rating to the supplied value. | The helper intentionally provides a uniform baseline. |
| [L42](../src/test/java/com/premisefold/ScoringEngineTest.java#L42) `return ratings` | Returns the populated map to the arranging test. | Omitting the return is a compile-time error. |
| [L45](../src/test/java/com/premisefold/ScoringEngineTest.java#L45) `private void assertInvalid(ValidationInput input, String messagePart) {` | Private assertion helper receives the invalid request and a required message fragment. | A void helper still fails the test if an assertion fails. |
| [L46](../src/test/java/com/premisefold/ScoringEngineTest.java#L46) `IllegalArgumentException error = assertThrows(IllegalArgumentExc …` | `assertThrows` executes the lambda, verifies the exception type and returns the caught error. | No exception or a different exception fails this assertion. |
| [L47](../src/test/java/com/premisefold/ScoringEngineTest.java#L47) `assertTrue(error.getMessage().contains(messagePart), error::getMessage)` | Checks for a meaningful field name. The method reference supplies the actual message on failure. | A generic message cannot pass this check. |
| [L50-51](../src/test/java/com/premisefold/ScoringEngineTest.java#L50-L51) `@Test void evaluatesMediQueueInFactorOrder() {` | Registers the MediQueue example as a regression case. | A failure here narrows investigation to the profile, calculations, rankings or labels. |
| [L52](../src/test/java/com/premisefold/ScoringEngineTest.java#L52) `Map<EvaluationFactor, Integer> ratings = Map.of(` | Begins the known map of founder ratings. | Its iteration order is deliberately irrelevant. |
| [L53](../src/test/java/com/premisefold/ScoringEngineTest.java#L53) `PROBLEM_SEVERITY, 9, MARKET_DEMAND, 8, WILLINGNESS_TO_PAY, 7,` | Sets the first three ratings to 9, 8 and 7. | Compare with Main lines 24–26. |
| [L54](../src/test/java/com/premisefold/ScoringEngineTest.java#L54) `COMPETITIVE_DIFFERENTIATION, 6, TECHNICAL_FEASIBILITY, 8,` | Sets differentiation and feasibility to 6 and 8. | Compare with Main lines 27–28. |
| [L55](../src/test/java/com/premisefold/ScoringEngineTest.java#L55) `BUSINESS_MODEL_VIABILITY, 7, CUSTOMER_ACCESSIBILITY, 6, EXECUTIO …` | Sets the last three ratings to 7, 6 and 7. | Compare with Main lines 29–31. |
| [L57](../src/test/java/com/premisefold/ScoringEngineTest.java#L57) `ValidationResult result = engine.evaluate(new ValidationInput(id …` | Constructs a fresh input and calls the engine once. | An exception here means no assertions have run yet. |
| [L59](../src/test/java/com/premisefold/ScoringEngineTest.java#L59) `assertSame(idea, result.idea())` | Checks object identity for the original profile. | A substituted profile would fail. |
| [L60](../src/test/java/com/premisefold/ScoringEngineTest.java#L60) `assertEquals(75.0, result.totalScore())` | Checks the independently calculated 75.0 total. | A wrong divisor, omitted row or changed rating can affect the sum. |
| [L61](../src/test/java/com/premisefold/ScoringEngineTest.java#L61) `assertEquals(ValidationCategory.PROMISING, result.category())` | Checks the type-safe category. | A bad threshold can leave the total correct. |
| [L62](../src/test/java/com/premisefold/ScoringEngineTest.java#L62) `assertEquals("Promising but requires improvement", result.catego …` | Checks the exact display label. | This detects accidental wording changes. |
| [L63](../src/test/java/com/premisefold/ScoringEngineTest.java#L63) `assertEquals(PROBLEM_SEVERITY, result.strongest())` | Requires problem severity to rank first. | Its raw rating is 9. |
| [L64](../src/test/java/com/premisefold/ScoringEngineTest.java#L64) `assertEquals(COMPETITIVE_DIFFERENTIATION, result.weakest())` | Requires differentiation to win the lowest-rating tie. | Changing the strict comparison would select a later six. |
| [L65](../src/test/java/com/premisefold/ScoringEngineTest.java#L65) `List<ScoreBreakdown> rows = result.breakdown()` | Saves the returned rows in a local list reference. | A missing breakdown would fail on use. |
| [L66](../src/test/java/com/premisefold/ScoringEngineTest.java#L66) `assertEquals(List.of(EvaluationFactor.values()), rows.stream().m …` | Maps every row to its factor, collects the ordered keys and compares with the declared sequence. | Detects missing, duplicate or shuffled rows. |
| [L67-68](../src/test/java/com/premisefold/ScoringEngineTest.java#L67-L68) `assertArrayEquals(new double[]{18, 16, 10.5, 9, 8, 7, 3, 3.5}, r …` | Extracts contributions into a double array and compares every position with manually calculated points. | Opposite row errors could cancel in the final sum. |
| [L69](../src/test/java/com/premisefold/ScoringEngineTest.java#L69) `for (ScoreBreakdown row : rows) {` | Iterates over all returned rows. | This also checks the individual explanations. |
| [L70](../src/test/java/com/premisefold/ScoringEngineTest.java#L70) `assertEquals(ratings.get(row.factor()), row.rating())` | Compares the source map value for the key with the exposed raw rating. | Detects lost or swapped ratings. |
| [L71](../src/test/java/com/premisefold/ScoringEngineTest.java#L71) `assertEquals(row.factor().weight(), row.weight())` | Compares the row weight with the central enum weight. | Detects a stale copied display weight. |
| [L75-76](../src/test/java/com/premisefold/ScoringEngineTest.java#L75-L76) `@Test void weightsCoverOneHundredPoints() {` | Registers a separate rubric-invariant test. | A broken static guard can surface before the body. |
| [L77](../src/test/java/com/premisefold/ScoringEngineTest.java#L77) `int total = 0` | Starts a test-local sum at zero. | It is independent of engine scores. |
| [L78](../src/test/java/com/premisefold/ScoringEngineTest.java#L78) `for (EvaluationFactor factor : EvaluationFactor.values()) {` | Reads each enum entry. | A new factor is included automatically. |
| [L79](../src/test/java/com/premisefold/ScoringEngineTest.java#L79) `assertTrue(factor.weight() > 0)` | Requires every weight to be positive. | A zero-weight factor would contribute nothing. |
| [L80](../src/test/java/com/premisefold/ScoringEngineTest.java#L80) `total += factor.weight()` | Adds the actual weight to the test sum. | Check the constants if the sum drifts. |
| [L82](../src/test/java/com/premisefold/ScoringEngineTest.java#L82) `assertEquals(100, total)` | Requires a 100-point maximum. | Changing the rubric must preserve its scale. |
| [L85-86](../src/test/java/com/premisefold/ScoringEngineTest.java#L85-L86) `@ParameterizedTest @CsvSource({` | Requests six runs with a base, last rating, expected score and expected band. | The four values in each row match the method signature. |
| [L87](../src/test/java/com/premisefold/ScoringEngineTest.java#L87) `"0,  0,   0.0, RECONSIDER",` | All zero ratings must give 0.0 in the low band. | Detects minimum-value rejection. |
| [L88](../src/test/java/com/premisefold/ScoringEngineTest.java#L88) `"6,  5,  59.5, RECONSIDER",` | Lowering the last six to five yields 59.5. | Detects premature rounding at 60. |
| [L89](../src/test/java/com/premisefold/ScoringEngineTest.java#L89) `"6,  6,  60.0, PROMISING",` | Uniform sixes yield exactly 60.0. | Detects an exclusive lower boundary. |
| [L90](../src/test/java/com/premisefold/ScoringEngineTest.java#L90) `"8,  7,  79.5, PROMISING",` | Lowering the last eight to seven yields 79.5. | Detects premature rounding at 80. |
| [L91](../src/test/java/com/premisefold/ScoringEngineTest.java#L91) `"8,  8,  80.0, STRONG",` | Uniform eights yield exactly 80.0. | Detects an exclusive high boundary. |
| [L92-93](../src/test/java/com/premisefold/ScoringEngineTest.java#L92-L93) `"10, 10, 100.0, STRONG" })` | Uniform tens yield 100.0 and end the CSV source. | Detects maximum-value rejection. |
| [L94](../src/test/java/com/premisefold/ScoringEngineTest.java#L94) `void scoresAtAndJustBelowBoundaries(int base, int last, double s …` | Binds the converted integer ratings, double score and expected enum. | Changing argument order breaks the cases. |
| [L95](../src/test/java/com/premisefold/ScoringEngineTest.java#L95) `Map<EvaluationFactor, Integer> ratings = uniformRatings(base)` | Builds the uniform baseline. | The baseline should include every key. |
| [L96](../src/test/java/com/premisefold/ScoringEngineTest.java#L96) `ratings.put(EXECUTION_READINESS, last)` | Overwrites only readiness. A one-step change moves the score by 0.5. | A different factor could move the total farther. |
| [L97](../src/test/java/com/premisefold/ScoringEngineTest.java#L97) `ValidationResult result = engine.evaluate(new ValidationInput(id …` | Calls the real engine on this variant. | An unexpected rejection is an error. |
| [L98](../src/test/java/com/premisefold/ScoringEngineTest.java#L98) `assertEquals(score, result.totalScore())` | Checks the exact numeric output. | Half points are exactly representable with this rubric. |
| [L99](../src/test/java/com/premisefold/ScoringEngineTest.java#L99) `assertEquals(category, result.category())` | Checks the expected band separately. | This isolates classification errors from arithmetic errors. |
| [L102-103](../src/test/java/com/premisefold/ScoringEngineTest.java#L102-L103) `@Test void classifiesBeforeDisplayRounding() {` | Exercises the classifier directly, independently of integer-rating granularity. | These two synthetic scores do not arise from the current rating grid. |
| [L104](../src/test/java/com/premisefold/ScoringEngineTest.java#L104) `assertEquals(ValidationCategory.RECONSIDER, ValidationCategory.f …` | `Math.nextDown` supplies the nearest representable double below 60. It must stay low. | Pre-rounding would promote it. |
| [L105](../src/test/java/com/premisefold/ScoringEngineTest.java#L105) `assertEquals(ValidationCategory.PROMISING, ValidationCategory.fr …` | Repeats the same test immediately below 80. It must stay promising. | Inspect category comparison order. |
| [L106](../src/test/java/com/premisefold/ScoringEngineTest.java#L106) `assertEquals("Strong candidate for further market validation", V …` | Checks the strong-band wording. | Protects the distinction between validation and predicted success. |
| [L107](../src/test/java/com/premisefold/ScoringEngineTest.java#L107) `assertEquals("Reconsider key assumptions", ValidationCategory.RE …` | Checks the reconsideration wording. | Detects accidental display changes. |
| [L110-111](../src/test/java/com/premisefold/ScoringEngineTest.java#L110-L111) `@ParameterizedTest @ValueSource(doubles = {-0.01, 100.01, Double …` | Supplies five impossible totals, including both infinities and NaN. | Missing finiteness checks can let NaN reach a fallback band. |
| [L112-113](../src/test/java/com/premisefold/ScoringEngineTest.java#L112-L113) `void rejectsImpossibleScores(double score) { assertThrows(Illega …` | Passes each double to the classifier and expects `IllegalArgumentException`. | A return or another exception fails the case. |
| [L116-117](../src/test/java/com/premisefold/ScoringEngineTest.java#L116-L117) `@Test void ranksByRatingAndBreaksTiesByDeclarationOrder() {` | Checks that raw ratings determine extremes, with stable ties. | Contribution size should have no influence. |
| [L118](../src/test/java/com/premisefold/ScoringEngineTest.java#L118) `Map<EvaluationFactor, Integer> ratings = uniformRatings(7)` | Begins with eight sevens. | The first six remain tied at the minimum. |
| [L119](../src/test/java/com/premisefold/ScoringEngineTest.java#L119) `ratings.put(CUSTOMER_ACCESSIBILITY, 9)` | Raises accessibility to nine. | This factor has fewer available points than severity. |
| [L120](../src/test/java/com/premisefold/ScoringEngineTest.java#L120) `ratings.put(EXECUTION_READINESS, 9)` | Raises readiness to the same nine. | Creates a high tie. |
| [L121](../src/test/java/com/premisefold/ScoringEngineTest.java#L121) `ValidationResult result = engine.evaluate(new ValidationInput(id …` | Evaluates the prepared data. | Inspect `strongest` and `weakest` in the loop. |
| [L122](../src/test/java/com/premisefold/ScoringEngineTest.java#L122) `assertEquals(CUSTOMER_ACCESSIBILITY, result.strongest())` | Requires the earlier high factor to win. | Awarding the later tie or sorting by points fails. |
| [L123](../src/test/java/com/premisefold/ScoringEngineTest.java#L123) `assertEquals(PROBLEM_SEVERITY, result.weakest())` | Requires the first seven to remain weakest. | Changing to a non-strict comparison fails. |
| [L126-127](../src/test/java/com/premisefold/ScoringEngineTest.java#L126-L127) `@Test void isRepeatableAndCountryNeutral() {` | Checks repeatability and country neutrality. | A hidden location multiplier changes the result. |
| [L128](../src/test/java/com/premisefold/ScoringEngineTest.java#L128) `Map<EvaluationFactor, Integer> ratings = uniformRatings(7)` | Sets all ratings to seven. | Holds business inputs constant. |
| [L129](../src/test/java/com/premisefold/ScoringEngineTest.java#L129) `ValidationInput input = new ValidationInput(idea, ratings)` | Creates the first snapshot. | Uses the original India profile. |
| [L130](../src/test/java/com/premisefold/ScoringEngineTest.java#L130) `ValidationResult first = engine.evaluate(input)` | Computes the reference result. | This is the control for subsequent checks. |
| [L131](../src/test/java/com/premisefold/ScoringEngineTest.java#L131) `assertEquals(first, engine.evaluate(new ValidationInput(idea, ne …` | Uses a fresh `HashMap` with identical values and compares complete records for the same profile object. | Stale engine state or map-dependent row order would differ. |
| [L132-133](../src/test/java/com/premisefold/ScoringEngineTest.java#L132-L133) `StartupIdea other = new StartupIdea(idea.getName(), idea.getProb …` | Constructs a second profile changing only the country to Canada. | This original model uses identity equality, so compare the scoring fields individually. |
| [L134](../src/test/java/com/premisefold/ScoringEngineTest.java#L134) `ValidationResult second = engine.evaluate(new ValidationInput(ot …` | Evaluates the second profile with unchanged ratings. | The returned profile should differ. |
| [L135](../src/test/java/com/premisefold/ScoringEngineTest.java#L135) `assertEquals(first.totalScore(), second.totalScore())` | Requires identical scores across countries. | Detects numeric adjustments. |
| [L136](../src/test/java/com/premisefold/ScoringEngineTest.java#L136) `assertEquals(first.category(), second.category())` | Requires the same band. | Detects a special location classification rule. |
| [L137](../src/test/java/com/premisefold/ScoringEngineTest.java#L137) `assertEquals(first.breakdown(), second.breakdown())` | Requires identical per-factor rows. | Detects offsetting country adjustments. |
| [L140-141](../src/test/java/com/premisefold/ScoringEngineTest.java#L140-L141) `@Test void snapshotsInputsAndResults() {` | Tests that input and output snapshots survive later mutations. | Read-only views alone can leak source changes. |
| [L142](../src/test/java/com/premisefold/ScoringEngineTest.java#L142) `Map<EvaluationFactor, Integer> ratings = uniformRatings(7)` | Creates a mutable source of sevens. | Mutation will happen after construction. |
| [L143](../src/test/java/com/premisefold/ScoringEngineTest.java#L143) `ValidationInput input = new ValidationInput(idea, ratings)` | Constructs the input snapshot. | This is the defensive-copy boundary. |
| [L144](../src/test/java/com/premisefold/ScoringEngineTest.java#L144) `ratings.clear()` | Clears the original source map. | The stored eight entries should remain intact. |
| [L145](../src/test/java/com/premisefold/ScoringEngineTest.java#L145) `assertThrows(UnsupportedOperationException.class, () -> input.ra …` | Tries to clear the exposed map and expects rejection. | A writable accessor fails the assertion. |
| [L146](../src/test/java/com/premisefold/ScoringEngineTest.java#L146) `ValidationResult result = engine.evaluate(input)` | Evaluates after the original was cleared. | An aliased source would have missing keys. |
| [L147](../src/test/java/com/premisefold/ScoringEngineTest.java#L147) `assertEquals(70.0, result.totalScore())` | Confirms the original 70.0 result. | Detects mutation or fallback values. |
| [L148](../src/test/java/com/premisefold/ScoringEngineTest.java#L148) `assertThrows(UnsupportedOperationException.class, () -> result.b …` | Tries to clear the exposed list and expects rejection. | Checks the result accessor's protection. |
| [L149](../src/test/java/com/premisefold/ScoringEngineTest.java#L149) `List<ScoreBreakdown> rows = new ArrayList<>(result.breakdown())` | Creates a separate mutable list holding the same immutable rows. | The next constructor should take its own snapshot. |
| [L150-151](../src/test/java/com/premisefold/ScoringEngineTest.java#L150-L151) `ValidationResult copy = new ValidationResult(idea, rows, result. …` | Builds a second result with the supplied mutable list and all other components unchanged. | An unsafe result might keep this list by reference. |
| [L152](../src/test/java/com/premisefold/ScoringEngineTest.java#L152) `rows.clear()` | Clears the external list after construction. | The result must still retain its rows. |
| [L153](../src/test/java/com/premisefold/ScoringEngineTest.java#L153) `assertEquals(result, copy)` | Checks record equality, including the breakdown. | A view backed by the source list would fail. |
| [L156-157](../src/test/java/com/premisefold/ScoringEngineTest.java#L156-L157) `@Test void rejectsNullInputs() {` | Registers the three top-level missing-value checks. | Each case must fail before calculation. |
| [L158](../src/test/java/com/premisefold/ScoringEngineTest.java#L158) `assertInvalid(null, "input")` | Passes a null request. | The message must identify the input. |
| [L159](../src/test/java/com/premisefold/ScoringEngineTest.java#L159) `assertInvalid(new ValidationInput(null, uniformRatings(7)), "idea")` | Provides ratings and a null startup. | The message must identify the idea. |
| [L160](../src/test/java/com/premisefold/ScoringEngineTest.java#L160) `assertInvalid(new ValidationInput(idea, null), "ratings")` | Provides the idea and a null map. | The message must identify ratings. |
| [L163-164](../src/test/java/com/premisefold/ScoringEngineTest.java#L163-L164) `@ParameterizedTest @CsvSource({"0,name", "1,problem", "2,solutio …` | Pairs each zero-based constructor position with its expected field name. | Check the order against `StartupIdea`. |
| [L165](../src/test/java/com/premisefold/ScoringEngineTest.java#L165) `void rejectsMissingStartupText(int index, String field) {` | Receives one integer index and one field name per invocation. | A wrong index would target a different field. |
| [L166](../src/test/java/com/premisefold/ScoringEngineTest.java#L166) `for (String missing : new String[]{null, "", " \t\n", "\u00a0"}) {` | Tries null, empty text, ordinary whitespace and a nonbreaking space. | A trim-only test can miss a nonbreaking space. |
| [L167-168](../src/test/java/com/premisefold/ScoringEngineTest.java#L167-L168) `String[] fields = {idea.getName(), idea.getProblem(), idea.getSo …` | Copies the seven known-good getters to a fresh array for every attempt. | Fresh data isolates the failing field. |
| [L169](../src/test/java/com/premisefold/ScoringEngineTest.java#L169) `fields[index] = missing` | Substitutes only the targeted value. | An invalid index would cause an array bounds error. |
| [L170-171](../src/test/java/com/premisefold/ScoringEngineTest.java#L170-L171) `StartupIdea invalid = new StartupIdea(fields[0], fields[1], fiel …` | Reconstructs the profile in constructor order. | The constructor itself accepts null. |
| [L172](../src/test/java/com/premisefold/ScoringEngineTest.java#L172) `assertInvalid(new ValidationInput(invalid, uniformRatings(7)), field)` | Supplies valid ratings and checks for the precise field name. | A rejection for another field fails this assertion. |
| [L176-178](../src/test/java/com/premisefold/ScoringEngineTest.java#L176-L178) `@ParameterizedTest @EnumSource(EvaluationFactor.class) void reje …` | Requests one test per enum value, bound to `factor`. | Every required key is tested. |
| [L179](../src/test/java/com/premisefold/ScoringEngineTest.java#L179) `Map<EvaluationFactor, Integer> ratings = uniformRatings(7)` | Starts with all eight ratings. | A valid baseline isolates one condition. |
| [L180](../src/test/java/com/premisefold/ScoringEngineTest.java#L180) `ratings.remove(factor)` | Removes one key completely. | The next check must detect absence. |
| [L181](../src/test/java/com/premisefold/ScoringEngineTest.java#L181) `assertInvalid(new ValidationInput(idea, ratings), "Missing ratin …` | Requires the missing-key diagnostic to contain that factor. | A default score would incorrectly pass evaluation. |
| [L182](../src/test/java/com/premisefold/ScoringEngineTest.java#L182) `ratings.put(factor, null)` | Restores the key with a null rating. | This is distinct from an absent key. |
| [L183](../src/test/java/com/premisefold/ScoringEngineTest.java#L183) `assertInvalid(new ValidationInput(idea, ratings), "Rating for " + factor)` | Requires the invalid-value message for that specific key. | A null unboxing failure has the wrong type. |
| [L186-188](../src/test/java/com/premisefold/ScoringEngineTest.java#L186-L188) `@ParameterizedTest @ValueSource(ints = {-1, 11, Integer.MIN_VALU …` | Binds a negative, an eleven and the two extreme `int` values to four invocations. | The extremes help detect arithmetic before validation. |
| [L189](../src/test/java/com/premisefold/ScoringEngineTest.java#L189) `Map<EvaluationFactor, Integer> ratings = uniformRatings(7)` | Creates a valid baseline. | All other factors remain valid. |
| [L190](../src/test/java/com/premisefold/ScoringEngineTest.java#L190) `ratings.put(MARKET_DEMAND, rating)` | Replaces market demand with the invalid integer. | This targets a single key. |
| [L191](../src/test/java/com/premisefold/ScoringEngineTest.java#L191) `assertInvalid(new ValidationInput(idea, ratings), "MARKET_DEMAND")` | Requires the error to identify market demand. | Silent clamping fails this assertion. |
| [L195-196](../src/test/java/com/premisefold/ScoringEngineTest.java#L195-L196) `@SuppressWarnings("unchecked") private ValidationInput unchecked …` | The private helper accepts a wildcard map and isolates one deliberately unchecked conversion. Suppression affects only the compiler warning. | Keep the bypass in tests. |
| [L197](../src/test/java/com/premisefold/ScoringEngineTest.java#L197) `return new ValidationInput(idea, (Map<EvaluationFactor, Integer>) ratings)` | Simulates an untyped caller and returns a record whose entries the validator must inspect. | Java erases generic types. Accessing entries without guards could throw `ClassCastException`. |
| [L200-201](../src/test/java/com/premisefold/ScoringEngineTest.java#L200-L201) `@Test void rejectsUnknownOrNullKeysEvenWithAllRequiredRatings() {` | Tests unexpected entries even when no required entry is missing. | A presence-only check would overlook extras. |
| [L202](../src/test/java/com/premisefold/ScoringEngineTest.java#L202) `for (Object key : new Object[]{"VIRALITY", null}) {` | Tries an unknown string and a null key. | Both fail the enum type check. |
| [L203](../src/test/java/com/premisefold/ScoringEngineTest.java#L203) `Map<Object, Object> ratings = new HashMap<>(uniformRatings(7))` | Copies a complete input into an unrestricted map. | A typed `EnumMap` would prevent the test setup. |
| [L204](../src/test/java/com/premisefold/ScoringEngineTest.java#L204) `ratings.put(key, 8)` | Adds the unsupported key with an otherwise valid value. | The map now has an extra entry. |
| [L205](../src/test/java/com/premisefold/ScoringEngineTest.java#L205) `assertInvalid(uncheckedInput(ratings), "Unsupported evaluation f …` | Passes the unchecked request and verifies the reason and key. | A generic error would obscure the problem. |
| [L209-210](../src/test/java/com/premisefold/ScoringEngineTest.java#L209-L210) `@Test void rejectsWrongRatingTypesBeforeArithmetic() {` | Tests unexpected numeric representations from an untyped caller. | No parsing or rounding is allowed. |
| [L211](../src/test/java/com/premisefold/ScoringEngineTest.java#L211) `for (Object value : List.of("7", 7.5, Double.NaN, Double.POSITIV …` | Tries a numeric-looking string, fractional double, NaN and both infinities. | All fail the Integer type check. |
| [L212](../src/test/java/com/premisefold/ScoringEngineTest.java#L212) `Map<Object, Object> ratings = new HashMap<>(uniformRatings(7))` | Creates a fresh unrestricted map for each value. | Prevents one invalid value from affecting the next attempt. |
| [L213](../src/test/java/com/premisefold/ScoringEngineTest.java#L213) `ratings.put(PROBLEM_SEVERITY, value)` | Replaces the severity rating only. | The key itself remains valid. |
| [L214](../src/test/java/com/premisefold/ScoringEngineTest.java#L214) `assertInvalid(uncheckedInput(ratings), "PROBLEM_SEVERITY")` | Requires a rejection naming severity. | Coercion or a runtime cast failure would fail. |
| [L218-219](../src/test/java/com/premisefold/ScoringEngineTest.java#L218-L219) `@Test void demoUsesOneDecimalEvenWithACommaLocale() throws IOExc …` | Registers a real console run under a German locale. Launch, read or interruption errors reach JUnit. | This checks the complete console path alongside the unit tests. |
| [L220](../src/test/java/com/premisefold/ScoringEngineTest.java#L220) `String java = Path.of(System.getProperty("java.home"), "bin", "j …` | Locates the launcher under the current Java home. | An incomplete JDK may lack the executable. |
| [L221-223](../src/test/java/com/premisefold/ScoringEngineTest.java#L221-L223) `Process demo = new ProcessBuilder(java, "-Duser.language=de", "- …` | Starts a new JVM with German defaults and the test classpath. Resolves the actual Main class and merges standard error into captured output. | Check classpath and permissions if the process cannot start. |
| [L224](../src/test/java/com/premisefold/ScoringEngineTest.java#L224) `String output = new String(demo.getInputStream().readAllBytes(), …` | Reads the short report to completion and decodes UTF-8. | A blocking interactive demo would prevent the read from finishing. |
| [L225](../src/test/java/com/premisefold/ScoringEngineTest.java#L225) `assertEquals(0, demo.waitFor(), output)` | Waits for exit code zero and prints captured text on failure. | A rejected example exits with status one. |
| [L226](../src/test/java/com/premisefold/ScoringEngineTest.java#L226) `assertTrue(output.contains("75.0/100"), output)` | Requires a decimal point and exactly one visible decimal in the score. | Detects locale drift or a missing fractional digit. |
| [L227](../src/test/java/com/premisefold/ScoringEngineTest.java#L227) `assertTrue(output.contains("10.5"), output)` | Checks the 10.5 contribution survives formatting. | An integer division mistake can remove it. |
| [L228](../src/test/java/com/premisefold/ScoringEngineTest.java#L228) `assertTrue(output.contains("Promising but requires improvement"), output)` | Checks that the report prints the selected classification. | A correct object alone cannot guarantee visible output. |
| [L229](../src/test/java/com/premisefold/ScoringEngineTest.java#L229) `assertTrue(output.contains("Fictional founder-provided ratings"), output)` | Requires the fictional-founder disclosure. | Prevents misrepresenting the example as market evidence. |

## Phase II handoff

In the next phase the web application can replace the demonstration caller while keeping all scoring code independent. No Spring classes or network services are present here.

| Planned component | Input and action | Output and next caller |
| --- | --- | --- |
| REST controller | Accept the request after JSON decoding and request-level validation. | Call an application service with the request DTO. |
| Request DTO and mapping | Carry the seven profile fields and submitted factor identifiers. Reject unknown identifiers, duplicate keys, missing entries, decimal numbers and string-to-integer coercion before information can be lost. | Construct the existing profile and a typed ratings map, then a new `ValidationInput`. |
| Application service | Receive an engine through constructor injection. A future configuration method can register the plain Java instance. | Call `evaluate` once. Keep domain validation in the engine for every caller. |
| Error handler | Translate known input rejections into field-level client errors. Keep internal failures private. | The HTTP layer decides the response status. No error status belongs in a domain class. |
| Response DTO and mapping | Read the profile, row keys, labels, ratings, `row.weight()`, contributions, numeric score, category and extremes. Map the derived weight explicitly. | Return the desired public fields for serialization, with rating provenance and limitations. |
| Criteria endpoint | Read `EvaluationFactor.values()`, labels and weights from the same enum and describe the rubric. | A client can present the same factors without maintaining another scoring table. |

Retain the 40 Phase I test invocations when adding HTTP tests. Verify that posting the same fictional data returns 75.0 and the same ordered contributions. Any future evidence or AI commentary should keep a separate source label. This score measures only the supplied ratings against the rubric.
