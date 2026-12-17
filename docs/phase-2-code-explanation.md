# How the Phase II code works

Start from a symptom. For a wrong rating, inspect the [actual example](phase-2-api.md#request), then the [service](#validationservice) and finally the [scoring trace](phase-2-architecture.md#inside-the-engine). For a request rejected before entry, begin with [Jackson configuration](#jsonconfiguration), [request constraints](#startupvalidationrequest) and [the advice](#globalexceptionhandler). The [architecture diagrams](phase-2-architecture.md) show how these parts call each other.

## Reading order

1. [pom.xml](#pomxml)
2. [application.properties](#applicationproperties)
3. [PremiseFoldApplication](#premisefoldapplication)
4. [JsonConfiguration](#jsonconfiguration)
5. [HealthController](#healthcontroller)
6. [ValidationController](#validationcontroller)
7. [StartupValidationRequest](#startupvalidationrequest)
8. [ValidationService](#validationservice)
9. [InputValidator](#inputvalidator)
10. [ValidationCategory](#validationcategory)
11. [EvaluationCriteriaResponse](#evaluationcriteriaresponse)
12. [StartupValidationResponse](#startupvalidationresponse)
13. [InvalidInputException](#invalidinputexception)
14. [GlobalExceptionHandler](#globalexceptionhandler)
15. [ApiErrorResponse](#apierrorresponse)
16. [ValidationApiTest](#validationapitest)

## How the moving parts fit

**Client, server and HTTP.** Curl or Postman is the client. Embedded Tomcat listens for TCP connections on the server. In this project `127.0.0.1` means the same machine as the caller. Port 8080 selects our process. A POST includes a path, headers and a JSON body. The response contains a status, headers and usually JSON. A Codespaces terminal shares the server's machine. A phone has a different loopback address.

**REST and JSON.** The two GET paths read the public status and rules. A POST supplies a structured idea for computation. HTTP 200 describes a finished calculation. The service persists no record, so it has no created resource or new identifier to return. The JSON object named ratings maps field names to numeric values. The response breakdown is an ordered array. Jackson deserialization constructs Java data from input bytes. Serialization writes the returned records as JSON. A JSON number 7 and the JSON string "7" are distinct inputs.

**Spring and Boot.** Spring Framework provides the managed object registry, MVC request routing and dependency injection. Boot uses available libraries and application settings to configure these pieces, including Tomcat, Jackson and validation. This removes the need for an external servlet container. The application context is the running registry. Its managed objects are beans. Inversion of control means Spring controls creation of the annotated components and calls our methods at the right time. Constructor injection supplies already resolved references. The engine remains ordinary Java even when its factory is managed by Spring.

**Routing and separation.** Tomcat passes the request to Spring MVC's DispatcherServlet. A HandlerMapping selects the method by URL and verb. An adapter resolves its arguments. The message converter and validator run before the controller. The controller owns the web contract. The service maps the DTOs and calls the domain. DTO means data transfer object, a shape for information crossing the API boundary. A future database column need not become a public JSON property. A returned object is passed through MVC's converter. Thrown errors go through the registered exception resolvers instead. Follow [one full return path](phase-2-architecture.md#mediqueue-debugger-trace).

**Errors.** An annotation constraint or an unsupported factor is an input problem. An unrelated implementation failure is a server problem. A dedicated exception subtype lets the handler distinguish them without parsing arbitrary exception strings. A response entity controls status and headers explicitly. Returning a bare data object from a successful REST controller lets MVC use its normal 200 status.

## Shared syntax rules

- Each table covers the linked file as it exists in this revision. A range joins one statement, multi-line signature, annotation plus declaration, or repeated operation. Empty lines, closing braces and explanatory comments have no separate execution step.
- **Import rule.** Each import row names the providing package and its use. Importing lets Java resolve that short name at compile time. Removing a necessary import causes a symbol error unless the code uses the fully qualified type. Static imports expose methods such as `assertEquals`. The import itself never constructs an object or handles a request.
- A class declares a type. `new` invokes its constructor. A local variable holds a primitive value or a reference. A method gets a copy of the argument value. With objects this lets the service and controller see the same instance. `return` passes a result to the waiting caller. A thrown exception unwinds calls until a matching handler is found.
- `public` exposes an operation across packages, `private` restricts it to the declaring class, and `protected` allows the inherited hook used by the advice. Ordinary members without a modifier are package-private. `static` methods need no receiver. A final field can be assigned once. `this` refers to the current instance. A class with no declared constructor receives a default one.
- We use Java 21 records for fixed request and response shapes. Declaration order gives the canonical constructor parameters. Every component has a private final field and a public no-argument accessor of the declared type, e.g. `double score` provides `double score()`. Each nested record is implicitly static. Final references alone do not freeze maps. The input domain record copies its ratings. Returned lists are collected with `toList()` and expose no list mutation operations.
- A stream visits values from a source. A lambda supplies work such as a mapping, and a method reference passes an existing method as a function. `var` means the compiler infers the local's fixed type. In a switch expression the selected arm supplies a value. Boolean OR evaluates the right side only if needed.
- Annotation providers appear in each import block. Spring scans stereotypes when building the context and records method mappings at startup. It reads parameter annotations when binding a request. Jakarta annotations supply constraints to Apache BVal. JUnit annotations control test discovery and callbacks. Java's built-in `@Override` asks the compiler to check a parent method signature. No Spring runtime behavior is attached to that Java annotation.
- Unit tests call the original Java engine in isolation. Integration tests run several real components together. MockMvc uses simulated HTTP request and response objects. The normal API tests use real beans. The final fault test deliberately substitutes behavior in one service. Arrange, Act and Assert means construct an input, send it, then compare the response against an independent expectation. For example, change all ratings at lines 145–147 of the API tests, submit on 148 and verify on 149–150.

## pom.xml

[pom.xml](../pom.xml)

Maven reads this build model before compiling. The project remains one module. The parent manages matching versions and defaults, including UTF-8, compilation for the Java release and test discovery. Dependency coordinates select libraries. Build plugins perform operations. Maven caches downloads locally.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1-2 | `<project xmlns="http://maven.apache.org/POM/4.0.0"> <modelVersion>4.0.0</modelVersion>` | Declare the Maven project XML namespace and POM syntax level. | Maven may fail to parse an invalid root. |
| 4-9 | `<parent> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-starter-parent</artifactId> <version>4.2.0</version> <relativePath/> </parent>` | Inherit Boot 4.2.0 defaults from the published parent. The empty relative path directs resolution away from a local parent. | Versions and executable packaging conventions depend on this parent. |
| 11-13 | `<groupId>com.premisefold</groupId> <artifactId>premisefold</artifactId> <version>0.1.0-SNAPSHOT</version>` | Keep the original group, artifact and development version. Together they identify the existing project and JAR name. | Renaming would change run commands and artifact paths. |
| 15-16 | `<properties> <java.version>21</java.version>` | The parent reads the Java 21 target for the compiler. | A JDK below 21 cannot compile this release. |
| 17-18 | `<junit-jupiter.version>5.14.5</junit-jupiter.version> </properties>` | Override the parent Jupiter BOM to 5.14.5, the retained JUnit 5 family. The API suite starts Spring explicitly. | The managed default would switch the test major version. |
| 20-24 | `<dependencies> <dependency> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-starter-webmvc</artifactId> </dependency>` | Open dependencies and include Spring MVC, its Jackson HTTP converter and embedded Tomcat through the web starter. | The main method alone cannot serve HTTP. |
| 25-27 | `<dependency> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-validation</artifactId>` | Enable Boot's Jakarta validation configuration. | The MVC validator needs a compatible provider. |
| 28-34 | `<exclusions> <exclusion> <groupId>org.hibernate.validator</groupId> <artifactId>hibernate-validator</artifactId> </exclusion> </exclusions> </dependency>` | Exclude the Hibernate Validator dependency on this path. Inspection of the first package found two providers. | Keeping both would violate the dependency scope and leave provider selection ambiguous. |
| 35-38 | `<dependency> <groupId>jakarta.validation</groupId> <artifactId>jakarta.validation-api</artifactId> </dependency>` | Declare the Jakarta constraints and validation interfaces explicitly with the managed version. | The annotations require the API even after excluding the default provider. |
| 39-43 | `<dependency> <groupId>org.apache.bval</groupId> <artifactId>bval-jsr</artifactId> <version>3.1.0</version> </dependency>` | Add Apache BVal 3.1.0 as the implementation that actually checks record and map constraints. | An API without a provider cannot perform the checks. |
| 44-49 | `<dependency> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-starter-test</artifactId> <scope>test</scope> </dependency> </dependencies>` | Include Boot Test, Spring Test and Jupiter only for test compilation and execution. | Without test scope these test helpers could enter the shipped server. |
| 51-55 | `<build> <plugins> <plugin> <groupId>org.springframework.boot</groupId> <artifactId>spring-boot-maven-plugin</artifactId>` | Enable the Spring Boot Maven plugin. The parent supplies compatible compiler and Surefire versions, replacing explicit Phase I plugin pins. | Without repackaging the plain JAR lacks the nested libraries and launcher. |
| 56-59 | `<configuration> <mainClass>com.premisefold.PremiseFoldApplication</mainClass> </configuration> </plugin>` | Select the fully qualified server launcher for both the run goal and the packaged archive. Main remains usable with the classes directory. | Two viable main methods otherwise make selection ambiguous. |
| 60-62 | `</plugins> </build> </project>` | Close the plugin list, build and project elements. | Incomplete XML prevents Maven from loading the project. |

## application.properties

[src/main/resources/application.properties](../src/main/resources/application.properties)

Boot loads these application defaults from the classpath. Command-line properties can override them. There are no credentials.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `spring.application.name=PremiseFold` | The application name is injected into the health controller. | A missing value can leave its placeholder unresolved. |
| 2 | `server.port=${PORT:8080}` | Resolve the PORT environment variable or use 8080. The integration test passes server.port=0 to request an available port. | A busy or nonnumeric configured port prevents normal startup. |
| 3 | `server.address=127.0.0.1` | Listen only on the machine's IPv4 loopback interface. Codespaces can forward that internal port privately. | Binding a wider interface would change who can connect. |

## PremiseFoldApplication

[src/main/java/com/premisefold/PremiseFoldApplication.java](../src/main/java/com/premisefold/PremiseFoldApplication.java)

This public class is the executable web entry point. It has no fields and uses its implicit no-argument constructor. Its root package includes every new component below it.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.service.ScoringEngine;` | Uses the unchanged Phase I calculator. | See import rule. |
| 4 | `import org.springframework.boot.SpringApplication;` | Boot launcher that creates and starts the web context. | See import rule. |
| 5 | `import org.springframework.boot.autoconfigure.SpringBootApplication;` | Combined configuration, auto-configuration and package scan marker. | See import rule. |
| 6 | `import org.springframework.context.annotation.Bean;` | Registers a factory method's return value as a managed object. | See import rule. |
| 8 | `@SpringBootApplication` | The combined annotation enables Boot configuration, component scanning and conditional defaults for MVC and validation. | A narrower scan root can miss siblings such as the service. |
| 9 | `public class PremiseFoldApplication {` | Provides a configuration class Spring can instantiate. | The launcher configured in Maven must match this name. |
| 10 | `public static void main(String[] args) {` | Public static JVM entry point accepts launcher arguments and returns void. | The process cannot launch without the expected method. |
| 11 | `SpringApplication.run(PremiseFoldApplication.class, args);` | Run Boot using this class as the configuration source. Boot builds the context, initializes dependencies and starts Tomcat. The returned context stays alive with the server. | Startup failures propagate to the launcher. Read the deepest cause. |
| 14 | `@Bean` | Register the method's result in the container as a bean named scoringEngine. | The service would have no engine candidate. |
| 15 | `ScoringEngine scoringEngine() {` | Package-private, no-argument factory advertises its concrete return type for injection. | A second unqualified factory of the same type can cause ambiguity. |
| 16 | `return new ScoringEngine();` | Invoke the original no-argument constructor. The singleton has no per-request state. | A framework annotation inside the engine would couple both entry points to Spring. |

## JsonConfiguration

[src/main/java/com/premisefold/config/JsonConfiguration.java](../src/main/java/com/premisefold/config/JsonConfiguration.java)

This configuration class has an implicit no-argument constructor and no fields. Boot invokes the returned customization when preparing its shared Jackson 3 JSON mapper.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.config;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;` | Boot callback applied to the Jackson builder before use. | See import rule. |
| 4 | `import org.springframework.context.annotation.Bean;` | Registers a factory method's return value as a managed object. | See import rule. |
| 5 | `import org.springframework.context.annotation.Configuration;` | Marks the class that contributes JSON settings. | See import rule. |
| 6 | `import tools.jackson.core.StreamReadFeature;` | Parser switches, including duplicate-key detection. | See import rule. |
| 7 | `import tools.jackson.databind.DeserializationFeature;` | Controls invalid object shapes and trailing documents. | See import rule. |
| 8 | `import tools.jackson.databind.cfg.CoercionAction;` | Specifies that an attempted conversion must fail. | See import rule. |
| 9 | `import tools.jackson.databind.cfg.CoercionInputShape;` | Distinguishes incoming strings, floats, integers and booleans. | See import rule. |
| 10 | `import tools.jackson.databind.type.LogicalType;` | Targets Jackson's integer or text destination group. | See import rule. |
| 12 | `@Configuration(proxyBeanMethods = false)` | Register configuration without proxying the class. This factory has no inter-bean method calls. | Without discovery the mapper would keep its defaults. |
| 13 | `public class JsonConfiguration {` | Group HTTP decoding rules outside of domain code. | A new standalone mapper would risk bypassing MVC settings. |
| 14 | `@Bean` | Expose a callback that Boot can find by type. | Without this bean the strict rules would be unused. |
| 15 | `JsonMapperBuilderCustomizer strictRequests() {` | The no-argument package-private factory returns a JsonMapperBuilderCustomizer. | A different callback type would not participate in Boot customization. |
| 16 | `return builder -> builder` | Return a lambda. Its builder parameter is supplied by Boot during initialization. | The rules must apply to the actual MVC mapper. |
| 17 | `.enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)` | Detect repeated JSON names while reading tokens, including a repeated rating. | A later value could silently overwrite an earlier one. |
| 18 | `.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)` | Fail on extra record fields and on a second JSON document. Dynamic map keys are checked by the service. | Typos or a trailing document could go unnoticed. |
| 19 | `.withCoercionConfig(LogicalType.Integer, rules -> rules` | Apply the following rules to integer targets such as map values. | Constraints run after decoding and cannot recover a lost token type. |
| 20 | `.setCoercion(CoercionInputShape.Float, CoercionAction.Fail)` | Reject decimal and exponent tokens, including 3.5 and 7.0. | Truncating would change a founder's rating. |
| 21 | `.setCoercion(CoercionInputShape.String, CoercionAction.Fail)` | Reject numeric-looking text such as the string 7. | Parsing a string would hide a client error. |
| 22 | `.setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail))` | Reject the empty string at the type boundary. | It could otherwise be treated as null. |
| 23 | `.withCoercionConfig(LogicalType.Textual, rules -> rules` | Target the seven profile text fields. | Numeric and boolean tokens must remain distinguishable from text. |
| 24 | `.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)` | Do not convert integer tokens into profile text. | A numeric startup name would slip through. |
| 25 | `.setCoercion(CoercionInputShape.Float, CoercionAction.Fail)` | Reject a floating-point token for a text field. | A fraction cannot stand in for a description. |
| 26 | `.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));` | Reject boolean-to-string conversion and finish the customization. | A true or false value could be displayed as a name. |

## HealthController

[src/main/java/com/premisefold/controller/HealthController.java](../src/main/java/com/premisefold/controller/HealthController.java)

This controller handles the simplest request. It needs only a configuration string, so an HTTP 200 here confirms routing and JSON writing. The scoring path has separate tests.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.controller;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import org.springframework.beans.factory.annotation.Value;` | Injects the configured application name into the constructor. | See import rule. |
| 4 | `import org.springframework.web.bind.annotation.GetMapping;` | Declares an HTTP GET route during MVC mapping registration. | See import rule. |
| 5 | `import org.springframework.web.bind.annotation.RestController;` | Registers an HTTP controller whose return values are response bodies. | See import rule. |
| 7 | `import java.util.Map;` | Key-value data for ratings, fields or public health information. | See import rule. |
| 9 | `@RestController` | Register the handler and enable response-body conversion. | Removing it prevents normal controller discovery. |
| 10 | `public class HealthController {` | Define the public web adapter. | Its package must be included in the root scan. |
| 11 | `private final String application;` | Hold the resolved name privately and once per controller. | A mutable field could accidentally mix request state. |
| 13 | `public HealthController(@Value("${spring.application.name}") String application) {` | Spring calls the single public constructor. The parameter annotation resolves the application's configured name. | A misnamed property can break bean construction. |
| 14 | `this.application = application;` | Assign the supplied reference to the instance field. | A blank final field must be assigned before construction completes. |
| 17 | `@GetMapping("/api/v1/health")` | Map an HTTP GET at the complete versioned path. | A path typo leads to 404. |
| 18 | `public Map<String, String> health() {` | The public no-argument method returns a two-entry string map. | The endpoint needs no body. |
| 19 | `return Map.of("status", "UP", "application", application);` | Create a compact immutable response that Jackson serializes as UP and PremiseFold. | Extra configuration here could expose internal information. |

## ValidationController

[src/main/java/com/premisefold/controller/ValidationController.java](../src/main/java/com/premisefold/controller/ValidationController.java)

A thin adapter for two routes. Spring constructs it once with the managed service reference. Its method return values are written by the HTTP converter.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.controller;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.dto.EvaluationCriteriaResponse;` | Public response type for the criteria request. | See import rule. |
| 4 | `import com.premisefold.dto.StartupValidationRequest;` | Request record created from incoming JSON. | See import rule. |
| 5 | `import com.premisefold.dto.StartupValidationResponse;` | Public result record and its row type. | See import rule. |
| 6 | `import com.premisefold.service.ValidationService;` | Application layer that maps keys and coordinates the real engine. | See import rule. |
| 7 | `import jakarta.validation.Valid;` | Asks MVC to validate the decoded argument before method invocation. | See import rule. |
| 8 | `import org.springframework.web.bind.annotation.GetMapping;` | Declares an HTTP GET route during MVC mapping registration. | See import rule. |
| 9 | `import org.springframework.web.bind.annotation.PostMapping;` | Registers the evaluation route for HTTP POST. | See import rule. |
| 10 | `import org.springframework.web.bind.annotation.RequestBody;` | Asks an HTTP message converter to read JSON into the argument. | See import rule. |
| 11 | `import org.springframework.web.bind.annotation.RequestMapping;` | Defines the URL prefix shared by both method mappings. | See import rule. |
| 12 | `import org.springframework.web.bind.annotation.RestController;` | Registers an HTTP controller whose return values are response bodies. | See import rule. |
| 14 | `@RestController` | Make this a controller whose return values are serialized to the response body. | An unregistered class cannot handle requests. |
| 15 | `@RequestMapping("/api/v1/validation")` | Register the common API version and validation path. | Removing the prefix would break both public URLs. |
| 16 | `public class ValidationController {` | Define the controller type discovered under the root package. | Putting it outside the scan can produce a 404. |
| 17 | `private final ValidationService service;` | Declare a private final reference to a ValidationService instance. The type specifies what can be injected. The name identifies this controller's field. | Manual construction here would bypass the shared dependency setup. |
| 19 | `public ValidationController(ValidationService service) {` | The single constructor takes the service selected by Spring from the context. | Zero or multiple matching beans can cause startup failure. |
| 20 | `this.service = service;` | Store the reference for both calls. No service is allocated by this assignment. | Omission would leave a required final field uninitialized. |
| 23 | `@GetMapping("/criteria")` | Append the criteria path for GET. | An unsupported verb produces 405. |
| 24 | `public EvaluationCriteriaResponse criteria() {` | Public criteria takes no arguments and returns the response record. | There is no request body to validate. |
| 25 | `return service.criteria();` | Delegate once and return the service's ordered result. | Rebuilding the rubric here could cause weight drift. |
| 28 | `@PostMapping("/evaluate")` | Map POST to the evaluation path. Content conversion chooses a supported reader. | A hard consumes filter intercepted bodyless requests as HTTP 415 during testing. |
| 29 | `public StartupValidationResponse evaluate(@Valid @RequestBody StartupValidationRequest request) {` | RequestBody asks MVC to bind the body to the record. Valid then invokes the validator. Only a successful request enters this method. | Without the body annotation the JSON will not be bound as designed. Omitting validation would lose length and field checks. |
| 30 | `return service.evaluate(request);` | Pass the request reference to the service. Return its response or let a thrown exception reach the advice. | The controller never calculates points or constructs an error string. |

## StartupValidationRequest

[src/main/java/com/premisefold/dto/StartupValidationRequest.java](../src/main/java/com/premisefold/dto/StartupValidationRequest.java)

Jackson calls the canonical constructor with seven Strings followed by a Map of string keys and boxed integers. Spring requests validation of this value before calling the controller. The declaration of each component also gives its accessor and type.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.dto;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.validation.InputValidator;` | Holds the shared rating bounds and domain checks. | See import rule. |
| 4 | `import jakarta.validation.constraints.Max;` | Jakarta constraint for the highest permitted integer. | See import rule. |
| 5 | `import jakarta.validation.constraints.Min;` | Jakarta constraint for the lowest permitted integer. | See import rule. |
| 6 | `import jakarta.validation.constraints.NotBlank;` | Jakarta constraint requiring nonblank text. | See import rule. |
| 7 | `import jakarta.validation.constraints.NotNull;` | Jakarta constraint requiring an object or individual value to be present. | See import rule. |
| 8 | `import jakarta.validation.constraints.Size;` | Jakarta length constraint for each descriptive field. | See import rule. |
| 10 | `import java.util.Map;` | Key-value data for ratings, fields or public health information. | See import rule. |
| 12 | `public record StartupValidationRequest(` | Expose a typed record for the public input contract. | Renaming a component changes the JSON key. |
| 13 | `@NotBlank @Size(max = 120) String startupName,` | StartupName identifies MediQueue. NotBlank requires actual text and Size caps length at 120. | An invalid value produces a 400 field error before scoring. |
| 14 | `@NotBlank @Size(max = 2000) String problem,` | Problem carries the clinic waiting issue. NotBlank requires actual text and Size caps length at 2000. | An invalid value produces a 400 field error before scoring. |
| 15 | `@NotBlank @Size(max = 2000) String solution,` | Solution carries digital booking and queue management. NotBlank requires actual text and Size caps length at 2000. | An invalid value produces a 400 field error before scoring. |
| 16 | `@NotBlank @Size(max = 500) String targetCustomers,` | TargetCustomers names small and medium-sized clinics. NotBlank requires actual text and Size caps length at 500. | An invalid value produces a 400 field error before scoring. |
| 17 | `@NotBlank @Size(max = 100) String country,` | Country stores India without adjusting the score. NotBlank requires actual text and Size caps length at 100. | An invalid value produces a 400 field error before scoring. |
| 18 | `@NotBlank @Size(max = 100) String industry,` | Industry carries Healthcare software. NotBlank requires actual text and Size caps length at 100. | An invalid value produces a 400 field error before scoring. |
| 19 | `@NotBlank @Size(max = 500) String revenueModel,` | RevenueModel describes the subscription. NotBlank requires actual text and Size caps length at 500. | An invalid value produces a 400 field error before scoring. |
| 20 | `@NotNull Map<String, @NotNull @Min(InputValidator.MIN_RATING)` | The outer NotNull requires the ratings map. The type-use NotNull rejects null entries and Min checks the inclusive lower limit. | A null map differs from a missing key. The latter reaches service membership checks. |
| 21 | `@Max(InputValidator.MAX_RATING) Integer> ratings) {` | Max applies the shared upper limit to each Integer. The component accessor returns the map to toRatings. | Primitive values would be unable to represent a submitted null. |

## ValidationService

[src/main/java/com/premisefold/service/ValidationService.java](../src/main/java/com/premisefold/service/ValidationService.java)

Spring creates this coordinator once and passes it to the validation controller. It translates between the two representations of an idea and owns the API names. All calculation stays in the existing engine.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.service;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.dto.EvaluationCriteriaResponse;` | Public response type for the criteria request. | See import rule. |
| 4 | `import com.premisefold.dto.StartupValidationRequest;` | Request record created from incoming JSON. | See import rule. |
| 5 | `import com.premisefold.dto.StartupValidationResponse;` | Public result record and its row type. | See import rule. |
| 6 | `import com.premisefold.enums.EvaluationFactor;` | Single source of weights, labels and factor order. | See import rule. |
| 7 | `import com.premisefold.enums.ValidationCategory;` | Source of classification messages and minimum scores. | See import rule. |
| 8 | `import com.premisefold.exception.InvalidInputException;` | Narrow domain error distinguishable from unexpected failures. | See import rule. |
| 9 | `import com.premisefold.model.StartupIdea;` | Immutable profile built using the seven text fields. | See import rule. |
| 10 | `import com.premisefold.model.ValidationInput;` | Pairs the profile with typed ratings for the calculator. | See import rule. |
| 11 | `import com.premisefold.model.ValidationResult;` | Domain output returned by the engine. | See import rule. |
| 12 | `import com.premisefold.validation.InputValidator;` | Holds the shared rating bounds and domain checks. | See import rule. |
| 13 | `import org.springframework.stereotype.Service;` | Registers the coordinator for constructor injection. | See import rule. |
| 15 | `import java.util.Arrays;` | Opens an ordered stream over enum constants. | See import rule. |
| 16 | `import java.util.EnumMap;` | Typed map designed for the factor enum keys. | See import rule. |
| 17 | `import java.util.Locale;` | Provides language-independent identifier conversion. | See import rule. |
| 18 | `import java.util.Map;` | Key-value data for ratings, fields or public health information. | See import rule. |
| 19 | `import java.util.Set;` | Stores recognized rating keys for exact membership checks. | See import rule. |
| 20 | `import java.util.regex.Pattern;` | Compiles a reusable rule for underscores followed by a letter. | See import rule. |
| 21 | `import java.util.stream.Collectors;` | Builds the allowed-key set or joins path segments. | See import rule. |
| 23 | `@Service` | Registers the class for service discovery when the root package is scanned. | The controller constructor would otherwise need another bean definition. |
| 24 | `public class ValidationService {` | Defines the public coordinator. It has no mutable per-request fields. | Avoid storing submitted data on this shared instance. |
| 25 | `private static final String VERSION = "1.0";` | Use the same static rubric identifier in both responses. | Changing it in one route alone would misidentify scores. |
| 26 | `private static final String LIMITATIONS = "Founder ratings are unverified. This heuristic does not predict startup success.";` | Keep the founder-data disclosure in a single shared string. | Leaving it out would obscure what the score measures. |
| 27 | `private static final Pattern WORD_BREAK = Pattern.compile("_([a-z])");` | Compile an underscore followed by a captured letter once. This is used only on known enum names. | The wrong expression would produce incompatible keys. |
| 28-29 | `private static final Set<String> KEYS = Arrays.stream(EvaluationFactor.values()) .map(ValidationService::key).collect(Collectors.toUnmodifiableSet());` | Generate the immutable allowed-key set by calling key on every factor. Class initialization happens before normal service calls. | A separate list of eight handwritten keys could diverge. |
| 30 | `private final ScoringEngine engine;` | The only instance dependency is the private final scoring engine. | Sharing the stateless engine is safe because calculation locals stay in evaluate. |
| 32 | `public ValidationService(ScoringEngine engine) {` | Spring resolves the public constructor's engine parameter from the application bean factory. | Missing or ambiguous engine beans prevent startup. |
| 33 | `this.engine = engine;` | Save the provided reference. No new calculator is constructed here. | A second implementation could yield inconsistent results. |
| 36 | `public EvaluationCriteriaResponse criteria() {` | Return a public criteria record for a call with no arguments. | A criteria request requires no startup data. |
| 37 | `var factors = Arrays.stream(EvaluationFactor.values())` | Begin an ordered stream of actual factors. | A hash-based key iteration could lose the intended order. |
| 38-39 | `.map(f -> new EvaluationCriteriaResponse.Factor(key(f), f.label(), f.weight())) .toList();` | For each enum instance call key, label and weight. Construct a Factor record and collect the ordered list. | Reading weights from the enum prevents drift. |
| 40-42 | `var bands = Arrays.stream(ValidationCategory.values()) .map(c -> new EvaluationCriteriaResponse.Band(c.minimumScore(), c.label())) .toList();` | Read all category constants and create Band records from each actual minimum and label. Collect them in descending order. | Changing the enum order would affect client interpretation. |
| 43-45 | `return new EvaluationCriteriaResponse(VERSION, InputValidator.MIN_RATING, InputValidator.MAX_RATING, "Sum (whole rating / 10.0) x weight for all factors.", "Select the first minimumScore at or below the unrounded score.", factors, bands, LIMITATIONS);` | Combine the version, domain limits, explanation, selection rule, two lists and caveat. The response returns through the controller. | Check formula text when revising the rubric. |
| 48 | `public StartupValidationResponse evaluate(StartupValidationRequest request) {` | Accept a request after successful web validation. The return type documents the response contract. | Direct Java clients should call the engine for independent domain validation. |
| 49-50 | `StartupIdea idea = new StartupIdea(request.startupName(), request.problem(), request.solution(), request.targetCustomers(), request.country(), request.industry(), request.revenueModel());` | Map all seven request components by constructor position. In particular startupName becomes name and industry stays required. | Swapping string arguments can compile yet silently corrupt the profile. |
| 51 | `ValidationInput input = new ValidationInput(idea, toRatings(request.ratings()));` | Translate supplied keys using toRatings and construct a ValidationInput snapshot. | Unknown and missing factors stop here before calculation. |
| 52 | `ValidationResult result = engine.evaluate(input);` | Pass that reference to the injected engine. Receive its checked ValidationResult including 75.0 for MediQueue. | An engine exception returns through the controller to the advice. |
| 53-56 | `var rows = result.breakdown().stream() .map(row -> new StartupValidationResponse.Row(key(row.factor()), row.factor().label(), row.rating(), row.weight(), row.contribution())) .toList();` | Visit every immutable domain row, compute its API key, copy its label, raw rating, derived weight and points, then collect the DTOs. | Changing the values here would break parity with the console. |
| 57-58 | `return new StartupValidationResponse(result.idea().getName(), result.totalScore(), result.category().label(), rows, key(result.strongest()), key(result.weakest()), "FOUNDER_PROVIDED", VERSION, LIMITATIONS);` | Use the original profile name and unrounded points, classification text and extremes. Label the source as founder-provided and return the record. | Clients rely on the version and source when displaying the result. |
| 61 | `private static Map<EvaluationFactor, Integer> toRatings(Map<String, Integer> supplied) {` | A private static helper receives string keys and returns typed enum keys. Nothing is stored across requests. | Converting keys blindly can silently discard unsupported input. |
| 62 | `for (String name : supplied.keySet()) {` | Check every supplied key, including extras. | Counting eight entries alone cannot detect a replaced key. |
| 63-64 | `if (!KEYS.contains(name)) { throw new InvalidInputException("ratings." + name, "Unknown factor. Use the keys from criteria.");` | Reject a case-sensitive unknown identifier with a field-specific InvalidInputException. | This catches ratings.virality even when all required ratings also exist. |
| 67 | `Map<EvaluationFactor, Integer> ratings = new EnumMap<>(EvaluationFactor.class);` | Allocate a request-local map restricted to EvaluationFactor keys. | An ordinary string map cannot be given directly to the domain. |
| 68 | `for (EvaluationFactor factor : EvaluationFactor.values()) {` | Now iterate over every required enum in its original order. | Checking only keys that arrived misses absent ones. |
| 69 | `String name = key(factor);` | Generate the required camel-case key for the lookup. | The criteria list uses the same conversion. |
| 70-71 | `if (!supplied.containsKey(name)) { throw new InvalidInputException("ratings." + name, "Supply a whole-number rating for this factor.");` | Check membership explicitly and report the missing field, such as ratings.marketDemand. | An absent answer is different from a submitted zero. |
| 73 | `ratings.put(factor, supplied.get(name));` | Store the submitted Integer under the typed factor without any rounding or defaulting. | A wrong lookup could charge points to another factor. |
| 75 | `return ratings;` | Return the complete map to line 51 for snapshotting. | No partial evaluation may reach the engine. |
| 78 | `private static String key(EvaluationFactor factor) {` | The private static function converts a single factor into its external String key. | Keep this transformation stable across versions. |
| 79 | `String lower = factor.name().toLowerCase(Locale.ROOT);` | Lowercase the enum name under Locale.ROOT. MARKET_DEMAND becomes market_demand. | Default regional case rules could vary across machines. |
| 80 | `return WORD_BREAK.matcher(lower).replaceAll(match -> match.group(1).toUpperCase(Locale.ROOT));` | Replace each underscore and letter with the uppercase captured letter. The returned key is marketDemand. | A different rule between input and output would break valid submissions. |

## InputValidator

[src/main/java/com/premisefold/validation/InputValidator.java](../src/main/java/com/premisefold/validation/InputValidator.java)

The original framework-independent checks still run for the console and API. Two public constants now supply the same limits to the request annotations and criteria. Typed rejections preserve the original exception superclass.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.validation;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.enums.EvaluationFactor;` | Single source of weights, labels and factor order. | See import rule. |
| 4 | `import com.premisefold.exception.InvalidInputException;` | Narrow domain error distinguishable from unexpected failures. | See import rule. |
| 5 | `import com.premisefold.model.StartupIdea;` | Immutable profile built using the seven text fields. | See import rule. |
| 6 | `import com.premisefold.model.ValidationInput;` | Pairs the profile with typed ratings for the calculator. | See import rule. |
| 8 | `import java.util.Map;` | Key-value data for ratings, fields or public health information. | See import rule. |
| 10 | `public final class InputValidator {` | Keep all checks together in a final utility type. | No request state is retained. |
| 11 | `public static final int MIN_RATING = 0;` | Set the shared minimum whole rating. | Zero must remain valid. |
| 12 | `public static final int MAX_RATING = 10;` | Set the shared maximum whole rating. | This value is part of the 0-to-10 rubric. |
| 14 | `private InputValidator() {` | The private no-argument constructor prevents unnecessary instances. | The engine calls the static checks. |
| 17 | `public static void validate(ValidationInput input) {` | Public validate receives a domain request and returns void after every check passes. | It must run before the engine unboxes any Integer. |
| 18-19 | `if (input == null) { throw new InvalidInputException("input", "Validation input is required");` | Reject an absent top-level request with the input key. | Dereferencing null would obscure the reason. |
| 21 | `StartupIdea idea = input.idea();` | Read the immutable profile reference. | A valid wrapper can still hold a missing profile. |
| 22-23 | `if (idea == null) { throw new InvalidInputException("idea", "Startup idea is required");` | Reject a missing StartupIdea explicitly. | Its getters cannot run safely on null. |
| 25 | `requireText("name", idea.getName());` | Call the getter and pass name and its value to requireText. | Omission would let the console accept a missing name. |
| 26 | `requireText("problem", idea.getProblem());` | Call the getter and pass problem and its value to requireText. | Omission would let the console accept a missing problem. |
| 27 | `requireText("solution", idea.getSolution());` | Call the getter and pass solution and its value to requireText. | Omission would let the console accept a missing solution. |
| 28 | `requireText("targetCustomers", idea.getTargetCustomers());` | Call the getter and pass targetCustomers and its value to requireText. | Omission would let the console accept a missing targetCustomers. |
| 29 | `requireText("country", idea.getCountry());` | Call the getter and pass country and its value to requireText. | Omission would let the console accept a missing country. |
| 30 | `requireText("industry", idea.getIndustry());` | Call the getter and pass industry and its value to requireText. | Omission would let the console accept a missing industry. |
| 31 | `requireText("revenueModel", idea.getRevenueModel());` | Call the getter and pass revenueModel and its value to requireText. | Omission would let the console accept a missing revenueModel. |
| 32 | `validateRatings(input.ratings());` | Pass the ratings snapshot to the map helper. A normal return completes validation. | Skipping this would risk null unboxing or an incomplete calculation. |
| 35 | `private static void requireText(String field, String value) {` | Private static check takes a String key and String value and returns void. | Keep the field name separate from submitted text. |
| 36 | `if (value == null \|\| value.codePoints().allMatch(c -> Character.isWhitespace(c) \|\| Character.isSpaceChar(c))) {` | Short-circuit null. Otherwise reject a value consisting entirely of Unicode whitespace or space characters, including the empty string. | A simple ASCII trim could miss a nonbreaking space. |
| 37 | `throw new InvalidInputException(field, "Startup " + field + " is required");` | Throw the typed exception carrying the field and the explanation. | The advice translates the domain name to its public key. |
| 42 | `private static void validateRatings(Map<?, ?> ratings) {` | Inspect an unknown-key, unknown-value Map to guard against raw Java callers. | Generics alone cannot protect against unchecked inputs at runtime. |
| 43-44 | `if (ratings == null) { throw new InvalidInputException("ratings", "Evaluation ratings are required");` | Check the map object before iterating. | A missing map deserves a ratings error. |
| 46 | `for (Object key : ratings.keySet()) {` | Inspect all supplied key objects. | Checking only known keys would ignore extra input. |
| 47-48 | `if (!(key instanceof EvaluationFactor)) { throw new InvalidInputException("ratings", "Unsupported evaluation factor: " + key);` | Reject null keys and anything other than an EvaluationFactor. | Untyped Java code can bypass compile-time checks. |
| 51 | `for (EvaluationFactor factor : EvaluationFactor.values()) {` | Iterate over the required set independently of the supplied keys. | An incomplete set must fail. |
| 52-53 | `if (!ratings.containsKey(factor)) { throw new InvalidInputException("ratings", "Missing rating for " + factor);` | Reject absence of any required rating. | A default value would alter the score. |
| 55 | `Object value = ratings.get(factor);` | Read the value as Object before casting or unboxing. | Null or an incorrect runtime type must produce a controlled error. |
| 56 | `if (!(value instanceof Integer rating) \|\| rating < MIN_RATING \|\| rating > MAX_RATING) {` | Pattern-match Integer before comparing with the two shared inclusive bounds. | Strings, floating point, null and out-of-range integers fail. |
| 57-58 | `throw new InvalidInputException("ratings", "Rating for " + factor + " must be an integer from " + MIN_RATING + " to " + MAX_RATING);` | Report the key and the exact limits without clamping. Otherwise continue through the last key and return to the engine. | A typed exception allows the caller to distinguish bad data from a calculation defect. |

## ValidationCategory

[src/main/java/com/premisefold/enums/ValidationCategory.java](../src/main/java/com/premisefold/enums/ValidationCategory.java)

The Phase I enum now exposes the actual inclusive minimum attached to each message. The engine's public static classification method keeps the same input, output and score boundaries. Java supplies values() in declaration order.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.enums;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `public enum ValidationCategory {` | Define the fixed set of typed outcomes. | A free-text band could be inconsistent. |
| 4 | `STRONG(80, "Strong candidate for further market validation"),` | Initialize the strong category with an inclusive floor of 80. | The upper bound stays 100. |
| 5 | `PROMISING(60, "Promising but requires improvement"),` | Initialize the promising category at 60. | MediQueue belongs in this interval. |
| 6 | `RECONSIDER(0, "Reconsider key assumptions");` | Initialize the remaining category at zero. | The lowest permitted score must have a label. |
| 8 | `private final int minimumScore;` | Store one private final integer threshold per constant. | The API and decision code read the same value. |
| 9 | `private final String label;` | Store its private final display label. | The API needs human-readable text. |
| 11-13 | `ValidationCategory(int minimumScore, String label) { this.minimumScore = minimumScore; this.label = label;` | The enum's implicitly private constructor accepts an int and String, assigning them during class initialization. | The two values stay linked for the lifetime of that constant. |
| 16-17 | `public int minimumScore() { return minimumScore;` | Expose the integer minimum through a public no-argument accessor. | The criteria service would otherwise have to copy thresholds. |
| 20-21 | `public String label() { return label;` | Return the display text for both the console and the API. | A wording change affects both clients. |
| 24 | `public static ValidationCategory fromScore(double score) {` | Accept raw double points and return exactly one ValidationCategory. | Display rounding belongs after this call. |
| 25-26 | `if (!Double.isFinite(score) \|\| score < 0 \|\| score > 100) { throw new IllegalArgumentException("Score must be finite and between 0 and 100");` | Reject non-finite values or scores outside 0 to 100 with ordinary IllegalArgumentException. | An impossible computed score is a server defect. The API should not blame the founder. |
| 28-29 | `if (score >= STRONG.minimumScore) { return STRONG;` | Compare against the highest inclusive floor and return immediately on success. | Changing to a strict comparison would exclude 80. |
| 31-32 | `if (score >= PROMISING.minimumScore) { return PROMISING;` | Check the next inclusive floor for the remaining scores. | A wrong comparison would misclassify 60. |
| 34 | `return RECONSIDER;` | Return the low band for every remaining valid score. | This includes zero and 59.5. |

## EvaluationCriteriaResponse

[src/main/java/com/premisefold/dto/EvaluationCriteriaResponse.java](../src/main/java/com/premisefold/dto/EvaluationCriteriaResponse.java)

This response supplies form metadata in enum declaration order. All three public records have generated constructors and typed no-argument accessors. No score is computed by the criteria endpoint.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.dto;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import java.util.List;` | Maintains the order of factors, classifications or result rows. | See import rule. |
| 5 | `public record EvaluationCriteriaResponse(` | Declare a separate record for the read-only rubric. | Mixing an evaluated idea into this response would confuse clients. |
| 6 | `String methodologyVersion,` | Carry the same rubric identifier as a successful evaluation. | Inconsistent versions make results difficult to interpret. |
| 7 | `int minRating,` | Return the inclusive lower rating bound. | A client must accept zero. |
| 8 | `int maxRating,` | Return the inclusive upper bound. | A client must accept ten. |
| 9 | `String formula,` | Carry a human-readable calculation rule. | This is explanatory text. Arithmetic stays in ScoringEngine. |
| 10 | `String classificationRule,` | Tell the client how to evaluate the descending bands. | Evaluating them in the wrong order could classify 80 incorrectly. |
| 11 | `List<Factor> factors,` | Expose the eight keys, labels and weights in a list. | A set would not convey the intended order. |
| 12 | `List<Band> classifications,` | Expose the three ordered minimums and descriptions. | Separate hardcoded cutoffs could drift. |
| 13 | `String limitations) {` | Share the same caution as the evaluation output. | The rubric carries no independent evidence. |
| 15 | `public record Factor(String key, String label, int weight) {` | Construct each Factor using its stable key, label and integer maximum. | The client must submit the key. |
| 18 | `public record Band(int minimumScore, String classification) {` | Construct each Band with the inclusive minimum and category text. | The matching minimum comes from the actual enum. |

## StartupValidationResponse

[src/main/java/com/premisefold/dto/StartupValidationResponse.java](../src/main/java/com/premisefold/dto/StartupValidationResponse.java)

The service builds this public record once per successful evaluation. Jackson reads the generated accessors. The constructor argument sequence follows the component order. The nested row is an independent public record.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.dto;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import java.util.List;` | Maintains the order of factors, classifications or result rows. | See import rule. |
| 5 | `public record StartupValidationResponse(` | Keep the public result shape independent of storage and internal record names. | Returning the domain record directly could lose the derived weight. |
| 6 | `String startupName,` | Return the original profile name for identification. | Copy it from the actual evaluated profile. |
| 7 | `double score,` | Expose the numeric domain score in points. | Sending 750 tenths would change the scale. |
| 8 | `String classification,` | Read the human-readable classification. | Sending an enum name alone would change the contract. |
| 9 | `List<Row> breakdown,` | Carry the ordered list of eight public rows. | A missing row would hide part of the calculation. |
| 10 | `String strongestFactor,` | Carry the key for the highest raw rating. | The highest-weight factor need not have the best rating. |
| 11 | `String weakestFactor,` | Carry the key for the earliest minimum rating. | Reordering can affect ties. |
| 12 | `String ratingsSource,` | Identify the source as FOUNDER_PROVIDED. | Omission obscures the unverified origin. |
| 13 | `String methodologyVersion,` | Label the rubric independently of the URL version. | Changing rules without a new version would complicate comparison. |
| 14 | `String limitations) {` | Tell clients the heuristic's limitations. | Do not infer a success probability. |
| 16 | `public record Row(String key, String label, int rating, int weight, double contribution) {` | Each row accepts two strings, two integers and a double. A row names one key and label, the founder's rating, the factor weight and its points. | The weight is a derived Java method and must be mapped explicitly. |

## InvalidInputException

[src/main/java/com/premisefold/exception/InvalidInputException.java](../src/main/java/com/premisefold/exception/InvalidInputException.java)

This plain Java exception adds one field to the existing argument-error contract. Both the service and the original validator can throw it. The console's existing catch still applies.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.exception;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `public final class InvalidInputException extends IllegalArgumentException {` | A final subtype allows the advice to recognize known input problems specifically. | Treating all argument errors as HTTP 400 would mask programming faults. |
| 4 | `private final String field;` | Retain the offending field name as a private final string. | An unstructured message alone would require fragile text parsing. |
| 6 | `public InvalidInputException(String field, String message) {` | The public constructor accepts the field name and controlled reason. | Pass a useful key and an explanation suitable for the caller. |
| 7 | `super(message);` | Initialize the superclass message used by getMessage(). | Without this the error reason would be null. |
| 8 | `this.field = field;` | Assign the supplied field name to the current exception. | The getter depends on this value. |
| 11-12 | `public String field() { return field;` | Return that field as a String to the error handler. The method takes no arguments. | The handler translates the domain name field into startupName. |

## GlobalExceptionHandler

[src/main/java/com/premisefold/exception/GlobalExceptionHandler.java](../src/main/java/com/premisefold/exception/GlobalExceptionHandler.java)

Spring MVC creates one advice component. Its inherited exception mappings deal with the normal MVC error types. The two explicit handlers cover our own rejections and unexpected faults. The class has no per-request fields and uses an implicit constructor.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.exception;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.dto.ApiErrorResponse;` | Safe JSON contract used by the advice. | See import rule. |
| 4 | `import org.springframework.http.HttpHeaders;` | Carries protocol headers such as Allow to the caller. | See import rule. |
| 5 | `import org.springframework.http.HttpStatus;` | Maps a status number to its standard name and reason phrase. | See import rule. |
| 6 | `import org.springframework.http.HttpStatusCode;` | Framework status abstraction passed into the override. | See import rule. |
| 7 | `import org.springframework.http.ResponseEntity;` | Pairs a Java response value with explicit headers and status. | See import rule. |
| 8 | `import org.springframework.http.converter.HttpMessageNotReadableException;` | Spring's missing-body or failed-decoding signal. | See import rule. |
| 9 | `import org.springframework.web.bind.MethodArgumentNotValidException;` | Exposes field-level Jakarta constraint failures to MVC. | See import rule. |
| 10 | `import org.springframework.web.bind.annotation.ExceptionHandler;` | Associates an exception type with its response method. | See import rule. |
| 11 | `import org.springframework.web.bind.annotation.RestControllerAdvice;` | Applies shared exception handling to MVC controllers. | See import rule. |
| 12 | `import org.springframework.web.context.request.WebRequest;` | Spring's request abstraction required by the overridden signature. | See import rule. |
| 13 | `import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;` | Base class dispatching known MVC exceptions to override points. | See import rule. |
| 14 | `import tools.jackson.core.JacksonException;` | Supplies the structured JSON path without copying a parser dump. | See import rule. |
| 16 | `import java.util.Map;` | Key-value data for ratings, fields or public health information. | See import rule. |
| 17 | `import java.util.Objects;` | Null-safe value conversion and filtering of path entries. | See import rule. |
| 18 | `import java.util.TreeMap;` | Sorts response field names for consistent diagnostics. | See import rule. |
| 19 | `import java.util.stream.Collectors;` | Builds the allowed-key set or joins path segments. | See import rule. |
| 21 | `@RestControllerAdvice` | Register shared REST exception handling for all controllers. | Without advice, failures could use inconsistent response bodies. |
| 22 | `public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {` | Inherit Spring's built-in dispatch for common web failures. | This preserves standard HTTP status and header decisions. |
| 23 | `@Override` | Java checks that the protected method overrides the existing hook. | A signature mismatch would leave the base implementation active. |
| 24-25 | `protected ResponseEntity<Object> handleExceptionInternal(Exception failure, Object body, HttpHeaders headers, HttpStatusCode code, WebRequest request) {` | The hook receives an exception, the proposed body, headers, status code and WebRequest. Return a ResponseEntity with a safe replacement body. | The original body and request can contain material unsuitable for clients. |
| 26 | `HttpStatus status = HttpStatus.valueOf(code.value());` | Convert the supplied standard numeric status to an HttpStatus enum. | The reason and numeric body status should agree. |
| 27 | `Map<String, String> fields = new TreeMap<>();` | Allocate a sorted field-error map for this one failure. | A shared map could leak errors between calls. |
| 28 | `String message = switch (status) {` | Choose a brief public message by HTTP status. | Raw exception messages are unsuitable here. |
| 29 | `case BAD_REQUEST -> "Request validation failed.";` | Group input and decoding errors as bad requests. | A syntax problem must not become a server error. |
| 30 | `case NOT_FOUND -> "Check the API path.";` | Suggest a path correction for 404. | Avoid returning a server filesystem location. |
| 31 | `case METHOD_NOT_ALLOWED -> "Use a supported HTTP method.";` | Give a method hint for 405. | Also retain the protocol's Allow header. |
| 32 | `case UNSUPPORTED_MEDIA_TYPE -> "Send Content-Type application/json.";` | Tell callers which request media type to send for 415. | Changing the JSON content alone cannot fix a bad header. |
| 33-34 | `default -> status.getReasonPhrase(); };` | Fallback to the standard reason phrase for other recognized HTTP statuses. | Never return a raw framework dump. |
| 35 | `if (failure instanceof MethodArgumentNotValidException invalid) {` | Recognize a failed method argument validation and bind it to invalid. | These errors include constraint names and rejected data internally. |
| 36 | `invalid.getBindingResult().getFieldErrors().forEach(error -> {` | Walk the binding result's field failures. | A client can receive multiple corrections at once. |
| 37 | `String field = error.getField().replace('[', '.').replace("]", "");` | Normalize ratings[marketDemand] into ratings.marketDemand. | A frontend needs a consistent field identifier. |
| 38-39 | `fields.putIfAbsent(safePath(field), Objects.toString(error.getDefaultMessage(), "Invalid value.")); });` | Keep the first explanation per safe path with a fallback if no message exists. | Avoid returning the rejected value or replacing a useful correction. |
| 40 | `} else if (failure instanceof HttpMessageNotReadableException unreadable) {` | Distinguish missing or unreadable JSON from a decoded record violating constraints. | The controller has not run in either case. |
| 41 | `String field = jsonField(unreadable);` | Ask jsonField for a usable path or the body fallback. | Parser errors do not always have a property location. |
| 42-43 | `String correction = field.startsWith("ratings.") ? "Supply a whole JSON number from 0 to 10." : "Check the JSON syntax, field names and value types.";` | Use a rating-specific correction for numeric problems. Otherwise give a general syntax and type hint. | An arbitrary parser message could expose Java internals. |
| 44 | `fields.put(field, unreadable.getCause() == null ? "Supply a JSON request body." : correction);` | Choose a body-required message when no parsing cause is present and store the correction. | Missing content needs a different fix from a bad token. |
| 46 | `return response(status, headers, message, fields);` | Delegate to the common response builder, passing through framework headers. | Discarding the headers would lose Allow on a 405. |
| 49 | `private static String jsonField(HttpMessageNotReadableException error) {` | Private static helper accepts the MVC reading exception and returns one path string. | It requires no application state. |
| 50 | `if (error.getCause() instanceof JacksonException json) {` | Only inspect path metadata when the cause is a Jackson exception. | Blind casting would fail for a missing body. |
| 51-52 | `String path = json.getPath().stream().map(JacksonException.Reference::getPropertyName) .filter(Objects::nonNull).collect(Collectors.joining("."));` | Map path references to property names, drop null segments and join them with dots. | Indexes or unavailable names can leave an empty path. |
| 53 | `return safePath(path);` | Filter the resulting path before exposing it. | Reject arbitrary nested or oversized names. |
| 55 | `return "body";` | Use body as a general key when no path exists. | The client can show a form-level correction. |
| 58-59 | `private static String safePath(String field) { return field.matches("(ratings[.])?[a-zA-Z][a-zA-Z0-9]{0,63}") ? field : "body";` | The private String helper permits a single bounded identifier with an optional ratings prefix, else returns body. | A malicious property name should not appear unchecked in the client response. |
| 62 | `@ExceptionHandler(InvalidInputException.class)` | Register the handler for known InvalidInputException instances. | Registering the superclass here would mask unexpected argument errors. |
| 63 | `public ResponseEntity<Object> invalidInput(InvalidInputException failure) {` | Receive a typed rejected input and return an explicit HTTP entity. | Only controlled domain and conversion failures use this method. |
| 64 | `String field = failure.field().equals("name") ? "startupName" : failure.field();` | Translate name into startupName for a domain rejection. Preserve other keys. | The front end uses the API property name. |
| 65-66 | `return response(HttpStatus.BAD_REQUEST, HttpHeaders.EMPTY, "Request validation failed.", Map.of(safePath(field), failure.getMessage()));` | Build a 400 with one controlled message under a safe field key. | A bad request never receives a partial score. |
| 69 | `@ExceptionHandler(Exception.class)` | Install a less-specific fallback for unhandled exceptions. | Spring still prefers the narrower mappings. |
| 70 | `public ResponseEntity<Object> unexpected(Exception failure) {` | Receive the unexpected exception and return a safe entity. | An unrelated coding defect must stay a server error. |
| 71 | `logger.error("Unexpected failure during API processing", failure);` | Send diagnostic details to the server logger. Keep those logs private. | Client responses must never contain a trace. |
| 72 | `return response(HttpStatus.INTERNAL_SERVER_ERROR, HttpHeaders.EMPTY, "Unable to process this request.", Map.of());` | Return 500 with a fixed explanation and empty field details. | Leaking internal exception text could reveal sensitive information. |
| 75-76 | `private static ResponseEntity<Object> response(HttpStatus status, HttpHeaders headers, String message, Map<String, String> fields) {` | The private static builder accepts status, headers, message and the string corrections map. | Sharing the builder keeps failure shapes uniform. |
| 77 | `var error = new ApiErrorResponse(status.value(), status.getReasonPhrase(), message, fields);` | Create the API error record with the integer value and reason phrase from the same HTTP status. | Manual duplication could yield conflicting codes. |
| 78 | `return new ResponseEntity<>(error, headers, status);` | Wrap the error, headers and status for MVC. The message converter writes JSON. | Returning only the record could lose the desired HTTP status. |

## ApiErrorResponse

[src/main/java/com/premisefold/dto/ApiErrorResponse.java](../src/main/java/com/premisefold/dto/ApiErrorResponse.java)

The handler constructs this public record for all handled failures. Its four generated accessors keep the JSON shape stable.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold.dto;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import java.util.Map;` | Key-value data for ratings, fields or public health information. | See import rule. |
| 5-6 | `public record ApiErrorResponse( int status, String error, String message, Map<String, String> fieldErrors) {` | Pair the numeric HTTP status with a reason, a safe explanatory message and a map of field-specific corrections. | Returning raw exceptions could disclose framework details or request contents. |

## ValidationApiTest

[src/test/java/com/premisefold/ValidationApiTest.java](../src/test/java/com/premisefold/ValidationApiTest.java)

A JUnit 5 class with an implicit package-private constructor runs 38 invocations, alongside the original 40 scoring tests. The real context and MockMvc handle the primary tests. Only the last test substitutes a deliberately broken service. Lifecycle and test methods return void. Exceptions declared with throws reach JUnit as failed checks or test errors.

| Line | Code | Execution, data and purpose | Failure or omission |
| --- | --- | --- | --- |
| 1 | `package com.premisefold;` | Declares this file's Java namespace. Its folder is listed above. | A mismatch breaks imports or discovery. |
| 3 | `import com.premisefold.controller.ValidationController;` | The real controller used in the isolated 500 test. | See import rule. |
| 4 | `import com.premisefold.dto.EvaluationCriteriaResponse;` | Public response type for the criteria request. | See import rule. |
| 5 | `import com.premisefold.enums.EvaluationFactor;` | Single source of weights, labels and factor order. | See import rule. |
| 6 | `import com.premisefold.enums.ValidationCategory;` | Source of classification messages and minimum scores. | See import rule. |
| 7 | `import com.premisefold.exception.GlobalExceptionHandler;` | Reuses production error handling in the isolated test. | See import rule. |
| 8 | `import com.premisefold.service.ScoringEngine;` | Uses the unchanged Phase I calculator. | See import rule. |
| 9 | `import com.premisefold.service.ValidationService;` | Application layer that maps keys and coordinates the real engine. | See import rule. |
| 10 | `import org.junit.jupiter.api.AfterAll;` | JUnit callback to shut down the server after the suite. | See import rule. |
| 11 | `import org.junit.jupiter.api.BeforeAll;` | JUnit callback to prepare one context for all API cases. | See import rule. |
| 12 | `import org.junit.jupiter.api.Test;` | Registers a regular JUnit Jupiter test. | See import rule. |
| 13 | `import org.junit.jupiter.params.ParameterizedTest;` | Runs the same method against multiple supplied cases. | See import rule. |
| 14 | `import org.junit.jupiter.params.provider.CsvSource;` | Supplies multiple typed arguments per invocation. | See import rule. |
| 15 | `import org.junit.jupiter.params.provider.ValueSource;` | Supplies one argument per invocation. | See import rule. |
| 16 | `import org.springframework.boot.SpringApplication;` | Boot launcher that creates and starts the web context. | See import rule. |
| 17 | `import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;` | Boot Test context wrapper exposing startup failure and the real context. | See import rule. |
| 18 | `import org.springframework.http.MediaType;` | Standard JSON and plain-text media types. | See import rule. |
| 19 | `import org.springframework.test.web.servlet.MockMvc;` | Runs the Spring MVC request pipeline in process. | See import rule. |
| 20 | `import org.springframework.test.web.servlet.RequestBuilder;` | Represents a request that MockMvc can execute. | See import rule. |
| 21 | `import org.springframework.test.web.servlet.setup.MockMvcBuilders;` | Constructs either a full-context or isolated MVC test. | See import rule. |
| 22 | `import org.springframework.web.context.ConfigurableWebApplicationContext;` | Web context produced by Boot and used for real bean lookup. | See import rule. |
| 23 | `import tools.jackson.databind.JsonNode;` | Read-only use of a JSON tree in assertions. | See import rule. |
| 24 | `import tools.jackson.databind.ObjectMapper;` | Active Jackson mapper used for fixtures and responses. | See import rule. |
| 25 | `import tools.jackson.databind.node.ObjectNode;` | Mutable copy of the sample for one test variation. | See import rule. |
| 27 | `import java.io.IOException;` | Checked error for opening or closing the fixture stream. | See import rule. |
| 28 | `import java.util.List;` | Maintains the order of factors, classifications or result rows. | See import rule. |
| 30 | `import static org.junit.jupiter.api.Assertions.*;` | Static JUnit checks including equality, truth and null assertions. | See import rule. |
| 31 | `import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;` | Static GET request builder for MockMvc. | See import rule. |
| 32 | `import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;` | Static POST request builder for MockMvc. | See import rule. |
| 33 | `import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;` | Static MVC matchers for status, headers, content and JSON paths. | See import rule. |
| 35 | `class ValidationApiTest {` | Package-private test class discovered by Maven Surefire. | Without the test naming convention discovery can change. |
| 36 | `private static final String CRITERIA = "/api/v1/validation/criteria";` | Store the criteria path in test code. | A route rename must be deliberate. |
| 37 | `private static final String EVALUATE = "/api/v1/validation/evaluate";` | Store the evaluation path used throughout these checks. | A mismatch would yield 404. |
| 38 | `private static AssertableWebApplicationContext context;` | Keep one Boot Test context wrapper for the class. | The after-all method must close it. |
| 39 | `private static MockMvc mvc;` | Keep the in-process MVC client. | Using a different controller setup could miss wiring failures. |
| 40 | `private static ObjectMapper json;` | Share the configured Jackson mapper used for fixtures and responses. | An isolated mapper might behave differently. |
| 41 | `private static ObjectNode sample;` | Keep a base JSON object for the class. Changes always use a copy. | Editing the original would make tests order-dependent. |
| 43-44 | `@BeforeAll static void startServer() throws IOException {` | JUnit invokes the static startup callback once before all cases. Reading the sample may throw IOException. | Setup failures block the dependent cases. |
| 45-47 | `context = AssertableWebApplicationContext.get(() -> (ConfigurableWebApplicationContext) SpringApplication.run(PremiseFoldApplication.class, "--server.port=0", "--logging.level.com.premisefold.exception.GlobalExceptionHandler=OFF"));` | Launch the actual application through Boot Test's context supplier. Choose an ephemeral port and silence only the advice logger in this test process. | A fixed port risks collisions. The isolated fault test deliberately raises a logged exception. |
| 48 | `assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));` | Check that Boot recorded no startup failure. The lambda defers diagnostic formatting. | A failure here means the context never became ready. |
| 49 | `mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();` | Build MockMvc with the actual web context and production MVC configuration. | A controller-only setup would miss mapper and validator changes. |
| 50 | `json = context.getBean(ObjectMapper.class);` | Ask the context for its ObjectMapper bean. | A missing bean fails early. |
| 51-52 | `try (var file = ValidationApiTest.class.getResourceAsStream("/mediqueue.json")) { sample = (ObjectNode) json.readTree(file);` | Open the classpath MediQueue fixture, parse it into an object tree and close the stream automatically. | Missing or invalid sample data prevents setup. |
| 56-58 | `@AfterAll static void stopServer() { context.close();` | After all cases, stop the application context and release embedded Tomcat. | Leaving it open can retain a port or threads. |
| 61-62 | `private static RequestBuilder submit(String body) { return post(EVALUATE).contentType(MediaType.APPLICATION_JSON).content(body);` | Private static submit accepts a raw body string. Build a JSON POST request and return its builder. | Omitting the media type changes the expected error. |
| 65 | `private static JsonNode send(RequestBuilder request, int expected) throws Exception {` | send takes a request builder and expected status, returning a parsed JsonNode. | An unexpected MVC exception propagates to JUnit. |
| 66-67 | `var result = mvc.perform(request).andExpect(status().is(expected)) .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andReturn();` | Perform the request and assert both HTTP status and a JSON-compatible media type. | A string or HTML error page should fail. |
| 68 | `return json.readTree(result.getResponse().getContentAsByteArray());` | Read the response bytes into a tree and return it for further assertions. | Invalid JSON fails immediately. |
| 71-72 | `private static void rejected(String body, String field) throws Exception { JsonNode error = send(submit(body), 400);` | rejected accepts a body and field, submits them and requires 400. | A coerced value could produce a false success. |
| 73 | `assertEquals(400, error.path("status").intValue());` | Require the body status to match the response. | Catches mismatched codes. |
| 74 | `assertEquals("Bad Request", error.path("error").stringValue());` | Require the public Bad Request reason. | Catches an inconsistent error title. |
| 75 | `assertTrue(error.path("fieldErrors").hasNonNull(field), error::toString);` | Check the exact failing key has an explanation. Use the whole response as a diagnostic on failure. | A generic unhelpful error would fail. |
| 76 | `assertFalse(error.has("score"));` | Ensure no score is sent for bad input. | Partial results could look valid. |
| 79-80 | `@Test void contextStartsWithOneRealEngine() {` | Register the real-context bean test. | This checks the object graph independently of score output. |
| 81 | `assertEquals(1, context.getBeansOfType(ScoringEngine.class).size());` | Require a single ScoringEngine bean. | Detect missing or duplicate registration. |
| 82 | `assertEquals(1, context.getBeansOfType(ValidationService.class).size());` | Require a single ValidationService bean. | Detect incorrect service discovery. |
| 85-87 | `@Test void healthReportsOnlyPublicStatus() throws Exception { JsonNode result = send(get("/api/v1/health"), 200);` | GET the live mapping through MockMvc and expect 200. | A missing route fails immediately. |
| 88 | `assertEquals(2, result.size());` | Require exactly two public fields. | Avoid accidental disclosure of additional configuration. |
| 89 | `assertEquals("UP", result.path("status").stringValue());` | Check the health signal. | Catches incorrect status text. |
| 90 | `assertEquals("PremiseFold", result.path("application").stringValue());` | Check the injected application name. | Catches property drift. |
| 93-95 | `@Test void criteriaReflectDomainAndMatchInputKeys() throws Exception { JsonNode criteria = send(get(CRITERIA), 200);` | Exercise the criteria endpoint and parse its result. | A missing handler or failed dependency breaks this test. |
| 96 | `assertEquals(0, criteria.path("minRating").intValue());` | Check that zero is the legal minimum. | Clients need the complete scale. |
| 97 | `assertEquals(10, criteria.path("maxRating").intValue());` | Check that ten is the maximum. | Protects the original rubric. |
| 98 | `var factors = criteria.path("factors");` | Select the public factors array. | Later checks require an ordered array. |
| 99 | `var keys = List.copyOf(sample.path("ratings").propertyNames());` | Extract the independent fixture's expected key order. | Catches renamed keys. |
| 100 | `assertEquals(8, factors.size());` | Require exactly eight rows. | Prevents omission or duplicate factors. |
| 101 | `int weight = 0;` | Initialize an independent integer weight accumulator. | This check must start from zero. |
| 102-103 | `for (EvaluationFactor factor : EvaluationFactor.values()) { JsonNode row = factors.get(factor.ordinal());` | Walk enum declaration order and index into the returned array. | A changed order will surface in the comparisons. |
| 104 | `assertEquals(keys.get(factor.ordinal()), row.get("key").stringValue());` | Match the input key at the same position. | Guards the form contract. |
| 105 | `assertEquals(factor.label(), row.get("label").stringValue());` | Match the factor's domain display label. | Checks label-to-factor association. |
| 106 | `assertEquals(factor.weight(), row.get("weight").intValue());` | Compare the serialized weight with the real factor weight. | Avoids a duplicate test weight table. |
| 107 | `weight += row.get("weight").intValue();` | Add the actual response weight. | A duplicated or missing value changes the total. |
| 109 | `assertEquals(100, weight);` | Assert exactly 100 available points. | Protects the score scale. |
| 110-111 | `var bands = criteria.get("classifications"); assertEquals(3, bands.size());` | Require three classification bands. | A missing band makes the form incomplete. |
| 112-113 | `for (ValidationCategory band : ValidationCategory.values()) { JsonNode entry = bands.get(band.ordinal());` | Read the response entry for each domain enum in order. | Bad ordering affects band selection. |
| 114 | `assertEquals(band.label(), entry.get("classification").stringValue());` | Compare label text with the enum. | Prevents inconsistent descriptions. |
| 115 | `assertEquals(band, ValidationCategory.fromScore(entry.get("minimumScore").doubleValue()));` | Run the actual classifier on the published inclusive minimum. | The client should agree with the engine at that point. |
| 119-121 | `@Test void mediQueueReturnsAllEightContributionsThroughRealEngine() throws Exception { JsonNode result = send(submit(sample.toString()), 200);` | POST the full example and obtain the real engine response. | A deserialization or validation failure prevents scoring. |
| 122 | `assertEquals("MediQueue", result.get("startupName").stringValue());` | Assert the expected identity. | Detects wrong profile. |
| 123 | `assertEquals(75.0, result.get("score").doubleValue());` | Assert the expected 75.0 total. | Detects arithmetic or mapping drift. |
| 124 | `assertEquals("Promising but requires improvement", result.get("classification").stringValue());` | Assert the expected promising classification. | Detects wrong band. |
| 125 | `assertEquals("FOUNDER_PROVIDED", result.get("ratingsSource").stringValue());` | Assert the expected founder source. | Detects misleading provenance. |
| 126 | `assertEquals("1.0", result.get("methodologyVersion").stringValue());` | Assert the expected methodology version. | Detects version drift. |
| 127 | `assertTrue(result.get("limitations").stringValue().contains("unverified"));` | Assert the expected unverified warning. | Detects missing limitations. |
| 128 | `assertEquals("problemSeverity", result.get("strongestFactor").stringValue());` | Assert the expected strongest key. | Detects incorrect ranking. |
| 129 | `assertEquals("competitiveDifferentiation", result.get("weakestFactor").stringValue());` | Assert the expected earliest tied weakest key. | Detects unstable tie handling. |
| 130 | `double[] points = {18, 16, 10.5, 9, 8, 7, 3, 3.5};` | Keep the eight manually derived points as an independent test oracle. | The engine itself must calculate them. |
| 131-132 | `JsonNode rows = result.get("breakdown"); assertEquals(points.length, rows.size());` | Select all returned rows and check their count. | The total alone cannot prove a complete explanation. |
| 133-134 | `for (int i = 0; i < points.length; i++) { JsonNode row = rows.get(i);` | Visit each item by position. | This also verifies the expected output order. |
| 135 | `assertEquals(points[i], row.get("contribution").doubleValue());` | Check the independently calculated contribution for that position. | Two row errors could cancel in the total. |
| 136 | `assertEquals(EvaluationFactor.values()[i].weight(), row.get("weight").intValue());` | Require the enum weight at this index. | Detects incorrect public weight mapping. |
| 137 | `assertEquals(sample.get("ratings").get(row.get("key").stringValue()), row.get("rating"));` | Look up the original value by the returned key and compare with the raw rating. | Detects swapped or transformed ratings. |
| 139 | `assertEquals(result, send(submit(sample.toString()), 200));` | Submit identical JSON again and compare the entire tree. | Detects request-state leakage or nondeterminism. |
| 142-144 | `@ParameterizedTest @CsvSource({"0,RECONSIDER","6,PROMISING","8,STRONG","10,STRONG"}) void changesScoreWhenRatingsChange(int rating, ValidationCategory expected) throws Exception {` | Four CSV rows bind a uniform rating and category to four JUnit invocations. | Constant 75.0 responses cannot pass this set. |
| 145-146 | `ObjectNode body = sample.deepCopy(); var ratings = body.withObjectProperty("ratings");` | Copy the fixture and get its nested ratings object. | Protect the shared sample. |
| 147 | `List.copyOf(ratings.propertyNames()).forEach(key -> ratings.put(key, rating));` | Snapshot the keys and replace every value with the current test rating. | Changing a single value would invalidate the expected total. |
| 148 | `JsonNode result = send(submit(body.toString()), 200);` | Submit this variant through the real endpoint. | Both extremes must be accepted. |
| 149 | `assertEquals(rating * 10.0, result.get("score").doubleValue());` | Uniform ratings produce ten times that rating in points. | Covers 0, 60, 80 and 100. |
| 150 | `assertEquals(expected.label(), result.get("classification").stringValue());` | Compare the returned label with the expected enum description. | Catches exclusive threshold errors. |
| 153-155 | `@ParameterizedTest @ValueSource(strings = {"startupName","problem","solution","targetCustomers","country","industry","revenueModel"}) void requiresMeaningfulProfileText(String field) throws Exception {` | Run the same invalid-text checks on each of seven profile keys. | No required field is omitted. |
| 156-158 | `ObjectNode body = sample.deepCopy(); body.remove(field); rejected(body.toString(), field);` | Copy the sample, remove one field and require its specific error. | Missing fields must be rejected. |
| 159 | `rejected(body.putNull(field).toString(), field);` | Replace the selected field with explicit null and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 160 | `rejected(body.put(field, "").toString(), field);` | Replace the selected field with empty string and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 161 | `rejected(body.put(field, " \t ").toString(), field);` | Replace the selected field with spaces and a tab and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 162 | `rejected(body.put(field, "\u00a0").toString(), field);` | Replace the selected field with nonbreaking space and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 163 | `rejected(body.put(field, 42).toString(), field);` | Replace the selected field with an integer token and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 164 | `rejected(body.put(field, true).toString(), field);` | Replace the selected field with a boolean token and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 165 | `rejected(body.put(field, "x".repeat(2001)).toString(), field);` | Replace the selected field with 2,001 characters and expect a field-specific 400. | Protects text type, meaningful content and length constraints. |
| 168-169 | `@Test void rejectsMissingNullAndUnsupportedRatings() throws Exception {` | Register map-shape and extra-key checks. | A valid profile alone cannot be scored. |
| 170-172 | `ObjectNode body = sample.deepCopy(); body.remove("ratings"); rejected(body.toString(), "ratings");` | Test a request without a ratings member. | No default ratings should be created. |
| 173 | `rejected(body.putNull("ratings").toString(), "ratings");` | Test a null ratings object. | Distinguishes absence from a valid collection. |
| 174 | `rejected(body.put("ratings", "7").toString(), "ratings");` | Submit a string where an object is required. | Catches JSON shape errors. |
| 175-177 | `body = sample.deepCopy(); body.withObjectProperty("ratings").put("virality", 7); rejected(body.toString(), "ratings.virality");` | Restore the valid fixture, add virality and check the exact unknown field. | Required entries can coexist with an illegal extra. |
| 180-182 | `@Test void reportsTheExactMissingOrNullFactor() throws Exception { for (String key : sample.get("ratings").propertyNames()) {` | Visit each factor key independently. | Every factor is required. |
| 183-185 | `ObjectNode body = sample.deepCopy(); body.withObjectProperty("ratings").remove(key); rejected(body.toString(), "ratings." + key);` | On a fresh copy, omit one rating and verify the dotted error key. | Missing values cannot be replaced by zero. |
| 186-187 | `body.withObjectProperty("ratings").putNull(key); rejected(body.toString(), "ratings." + key);` | Restore the key with null and check the same path. | Type-use NotNull must detect null entries. |
| 191-193 | `@ParameterizedTest @ValueSource(strings = {"-1","11","3.5","7.0","1e0","2147483648","true","\"7\"","\"\"","[]","{}"}) void rejectsCoercionAndRangeErrors(String literal) throws Exception {` | Run eleven raw JSON tokens including fractions, strings, booleans, integer overflow and containers. | Each literal must be rejected before arithmetic. |
| 194 | `String body = sample.toString().replace("\"marketDemand\":8", "\"marketDemand\":" + literal);` | Replace the submitted token in raw text, preserving lexical forms such as 7.0. | Parsing first could normalize the test value. |
| 195 | `rejected(body, "ratings.marketDemand");` | Require the precise marketDemand key. | Protects the frontend's input correction path. |
| 198-200 | `@ParameterizedTest @ValueSource(strings = {"","null","{","[]","{\"problem\":","{\"ratings\":{\"problemSeverity\":NaN}}"}) void rejectsEmptyOrUnreadableBody(String body) throws Exception {` | Use six variants of empty, malformed or non-object JSON including NaN. | Prevents silent acceptance of malformed content. |
| 201 | `JsonNode response = send(submit(body), 400);` | Send raw content and require HTTP 400. | An API must not score an unreadable body. |
| 202 | `assertFalse(response.get("fieldErrors").isEmpty());` | Require at least one correction. | Empty feedback would frustrate clients. |
| 203 | `assertFalse(response.has("trace"));` | Ensure no trace field is exposed. | Protects internal details. |
| 206-208 | `@Test void rejectsUnknownPropertiesDuplicatesAndTrailingDocuments() throws Exception { rejected(sample.deepCopy().put("unexpected", "secret").toString(), "unexpected");` | Check an unexpected top-level field. | Unknown properties must not disappear silently. |
| 209 | `String duplicate = sample.toString().replace("\"ratings\":{", "\"ratings\":{\"marketDemand\":3,");` | Insert a duplicate key into JSON text, avoiding map deduplication. | A tree could erase the duplicate before submission. |
| 210 | `assertEquals(400, send(submit(duplicate), 400).get("status").intValue());` | Require the duplicate to yield a 400 body and status. | Prevents last-value-wins behavior. |
| 211 | `rejected(sample + "{}", "body");` | Append another JSON object and require a body error. | Trailing documents must fail. |
| 214-216 | `@Test void absentBodyAndAbsentMediaTypeAreDistinct() throws Exception { send(post(EVALUATE), 400);` | Submit a completely bodyless POST and require 400. | Regression test for the initial 415 caused by the mapping filter. |
| 217 | `send(post(EVALUATE).content(sample.toString()), 415);` | Submit data with no media type and require 415. | A real body needs a supported converter. |
| 220-221 | `@Test void httpFailuresUseTheSameErrorContract() throws Exception {` | Register the shared HTTP error contract checks. | Covers routing separately from input errors. |
| 222 | `JsonNode missing = send(get("/api/v1/missing"), 404);` | Send a request with unknown path and capture the error. | Checks HTTP 404. |
| 223 | `JsonNode wrong = send(get(EVALUATE), 405);` | Send a request with wrong HTTP method and capture the error. | Checks HTTP 405. |
| 224 | `JsonNode type = send(post(EVALUATE).contentType(MediaType.TEXT_PLAIN).content("{}"), 415);` | Send a request with plain text content type and capture the error. | Checks HTTP 415. |
| 225 | `assertEquals(404, missing.get("status").intValue());` | Require 404 in the response body. | The body and HTTP status must agree. |
| 226 | `assertEquals(405, wrong.get("status").intValue());` | Require 405 in the response body. | The body and HTTP status must agree. |
| 227 | `assertEquals(415, type.get("status").intValue());` | Require 415 in the response body. | The body and HTTP status must agree. |
| 228 | `for (JsonNode error : List.of(missing, wrong, type)) {` | Visit all three errors for common shape checks. | Each branch must expose the same fields. |
| 229 | `assertEquals(4, error.size());` | Require four envelope members. | Detects accidental diagnostic additions. |
| 230 | `assertTrue(error.get("fieldErrors").isObject());` | Ensure fieldErrors is an object. | The frontend can always inspect it. |
| 231 | `assertFalse(error.get("error").stringValue().isBlank());` | Require nonblank error text. | A missing title fails. |
| 232 | `assertFalse(error.get("message").stringValue().isBlank());` | Require a nonblank public message. | Clients need a correction. |
| 234 | `mvc.perform(get(EVALUATE)).andExpect(header().string("Allow", "POST"));` | Check the protocol's Allow header for the invalid GET. | The handler must preserve the framework header. |
| 237-238 | `@Test void unexpectedProgrammingErrorBecomesSafe500() throws Exception {` | Register the isolated unexpected-failure test. | The production server has no debug fault route. |
| 239 | `ValidationService broken = new ValidationService(new ScoringEngine()) {` | Create a test-only anonymous subclass of the service using a real engine. | Only this test replaces normal behavior. |
| 240-244 | `@Override public EvaluationCriteriaResponse criteria() { throw new IllegalArgumentException("private internal detail"); } };` | Override criteria so it throws an ordinary IllegalArgumentException with a private marker. | The generic exception must not be treated as our typed 400. |
| 245-246 | `MockMvc isolated = MockMvcBuilders.standaloneSetup(new ValidationController(broken)) .setControllerAdvice(new GlobalExceptionHandler()).build();` | Wire the actual controller and advice in standalone MockMvc using the faulting service. | Other API cases keep the production context. |
| 247-248 | `String response = isolated.perform(get(CRITERIA)).andExpect(status().isInternalServerError()) .andExpect(jsonPath("$.status").value(500)).andReturn().getResponse().getContentAsString();` | GET criteria, assert HTTP 500 and JSON status 500, then capture text. | An incorrect 400 would fail the test. |
| 249 | `assertFalse(response.contains("private internal detail"));` | Reject the private marker in the body. | A leaked exception message fails. |
| 250 | `assertFalse(response.contains("IllegalArgumentException"));` | Reject the Java exception name. | Internal types should not reach clients. |
| 251 | `assertFalse(response.contains("trace"));` | Reject trace content. | Clients get only the safe error envelope. |
