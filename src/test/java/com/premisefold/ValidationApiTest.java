package com.premisefold;

import com.premisefold.controller.ValidationController;
import com.premisefold.dto.EvaluationCriteriaResponse;
import com.premisefold.enums.EvaluationFactor;
import com.premisefold.enums.ValidationCategory;
import com.premisefold.exception.GlobalExceptionHandler;
import com.premisefold.service.ScoringEngine;
import com.premisefold.service.ValidationService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.ConfigurableWebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ValidationApiTest {
    private static final String CRITERIA = "/api/v1/validation/criteria";
    private static final String EVALUATE = "/api/v1/validation/evaluate";
    private static AssertableWebApplicationContext context;
    private static MockMvc mvc;
    private static ObjectMapper json;
    private static ObjectNode sample;

    @BeforeAll
    static void startServer() throws IOException {
        context = AssertableWebApplicationContext.get(() -> (ConfigurableWebApplicationContext)
                SpringApplication.run(PremiseFoldApplication.class, "--server.port=0",
                        "--logging.level.com.premisefold.exception.GlobalExceptionHandler=OFF"));
        assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));
        mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
        json = context.getBean(ObjectMapper.class);
        try (var file = ValidationApiTest.class.getResourceAsStream("/mediqueue.json")) {
            sample = (ObjectNode) json.readTree(file);
        }
    }

    @AfterAll
    static void stopServer() {
        context.close();
    }

    private static RequestBuilder submit(String body) {
        return post(EVALUATE).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static JsonNode send(RequestBuilder request, int expected) throws Exception {
        var result = mvc.perform(request).andExpect(status().is(expected))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private static void rejected(String body, String field) throws Exception {
        JsonNode error = send(submit(body), 400);
        assertEquals(400, error.path("status").intValue());
        assertEquals("Bad Request", error.path("error").stringValue());
        assertTrue(error.path("fieldErrors").hasNonNull(field), error::toString);
        assertFalse(error.has("score"));
    }

    @Test
    void contextStartsWithOneRealEngine() {
        assertEquals(1, context.getBeansOfType(ScoringEngine.class).size());
        assertEquals(1, context.getBeansOfType(ValidationService.class).size());
    }

    @Test
    void healthReportsOnlyPublicStatus() throws Exception {
        JsonNode result = send(get("/api/v1/health"), 200);
        assertEquals(2, result.size());
        assertEquals("UP", result.path("status").stringValue());
        assertEquals("PremiseFold", result.path("application").stringValue());
    }

    @Test
    void criteriaReflectDomainAndMatchInputKeys() throws Exception {
        JsonNode criteria = send(get(CRITERIA), 200);
        assertEquals(0, criteria.path("minRating").intValue());
        assertEquals(10, criteria.path("maxRating").intValue());
        var factors = criteria.path("factors");
        var keys = List.copyOf(sample.path("ratings").propertyNames());
        assertEquals(8, factors.size());
        int weight = 0;
        for (EvaluationFactor factor : EvaluationFactor.values()) {
            JsonNode row = factors.get(factor.ordinal());
            assertEquals(keys.get(factor.ordinal()), row.get("key").stringValue());
            assertEquals(factor.label(), row.get("label").stringValue());
            assertEquals(factor.weight(), row.get("weight").intValue());
            weight += row.get("weight").intValue();
        }
        assertEquals(100, weight);
        var bands = criteria.get("classifications");
        assertEquals(3, bands.size());
        for (ValidationCategory band : ValidationCategory.values()) {
            JsonNode entry = bands.get(band.ordinal());
            assertEquals(band.label(), entry.get("classification").stringValue());
            assertEquals(band, ValidationCategory.fromScore(entry.get("minimumScore").doubleValue()));
        }
    }

    @Test
    void mediQueueReturnsAllEightContributionsThroughRealEngine() throws Exception {
        JsonNode result = send(submit(sample.toString()), 200);
        assertEquals("MediQueue", result.get("startupName").stringValue());
        assertEquals(75.0, result.get("score").doubleValue());
        assertEquals("Promising but requires improvement", result.get("classification").stringValue());
        assertEquals("FOUNDER_PROVIDED", result.get("ratingsSource").stringValue());
        assertEquals("1.0", result.get("methodologyVersion").stringValue());
        assertTrue(result.get("limitations").stringValue().contains("unverified"));
        assertEquals("problemSeverity", result.get("strongestFactor").stringValue());
        assertEquals("competitiveDifferentiation", result.get("weakestFactor").stringValue());
        double[] points = {18, 16, 10.5, 9, 8, 7, 3, 3.5};
        JsonNode rows = result.get("breakdown");
        assertEquals(points.length, rows.size());
        for (int i = 0; i < points.length; i++) {
            JsonNode row = rows.get(i);
            assertEquals(points[i], row.get("contribution").doubleValue());
            assertEquals(EvaluationFactor.values()[i].weight(), row.get("weight").intValue());
            assertEquals(sample.get("ratings").get(row.get("key").stringValue()), row.get("rating"));
        }
        assertEquals(result, send(submit(sample.toString()), 200));
    }

    @ParameterizedTest
    @CsvSource({"0,RECONSIDER","6,PROMISING","8,STRONG","10,STRONG"})
    void changesScoreWhenRatingsChange(int rating, ValidationCategory expected) throws Exception {
        ObjectNode body = sample.deepCopy();
        var ratings = body.withObjectProperty("ratings");
        List.copyOf(ratings.propertyNames()).forEach(key -> ratings.put(key, rating));
        JsonNode result = send(submit(body.toString()), 200);
        assertEquals(rating * 10.0, result.get("score").doubleValue());
        assertEquals(expected.label(), result.get("classification").stringValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"startupName","problem","solution","targetCustomers","country","industry","revenueModel"})
    void requiresMeaningfulProfileText(String field) throws Exception {
        ObjectNode body = sample.deepCopy();
        body.remove(field);
        rejected(body.toString(), field);
        rejected(body.putNull(field).toString(), field);
        rejected(body.put(field, "").toString(), field);
        rejected(body.put(field, " \t ").toString(), field);
        rejected(body.put(field, "\u00a0").toString(), field);
        rejected(body.put(field, 42).toString(), field);
        rejected(body.put(field, true).toString(), field);
        rejected(body.put(field, "x".repeat(2001)).toString(), field);
    }

    @Test
    void rejectsMissingNullAndUnsupportedRatings() throws Exception {
        ObjectNode body = sample.deepCopy();
        body.remove("ratings");
        rejected(body.toString(), "ratings");
        rejected(body.putNull("ratings").toString(), "ratings");
        rejected(body.put("ratings", "7").toString(), "ratings");
        body = sample.deepCopy();
        body.withObjectProperty("ratings").put("virality", 7);
        rejected(body.toString(), "ratings.virality");
    }

    @Test
    void reportsTheExactMissingOrNullFactor() throws Exception {
        for (String key : sample.get("ratings").propertyNames()) {
            ObjectNode body = sample.deepCopy();
            body.withObjectProperty("ratings").remove(key);
            rejected(body.toString(), "ratings." + key);
            body.withObjectProperty("ratings").putNull(key);
            rejected(body.toString(), "ratings." + key);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1","11","3.5","7.0","1e0","2147483648","true","\"7\"","\"\"","[]","{}"})
    void rejectsCoercionAndRangeErrors(String literal) throws Exception {
        String body = sample.toString().replace("\"marketDemand\":8", "\"marketDemand\":" + literal);
        rejected(body, "ratings.marketDemand");
    }

    @ParameterizedTest
    @ValueSource(strings = {"","null","{","[]","{\"problem\":","{\"ratings\":{\"problemSeverity\":NaN}}"})
    void rejectsEmptyOrUnreadableBody(String body) throws Exception {
        JsonNode response = send(submit(body), 400);
        assertFalse(response.get("fieldErrors").isEmpty());
        assertFalse(response.has("trace"));
    }

    @Test
    void rejectsUnknownPropertiesDuplicatesAndTrailingDocuments() throws Exception {
        rejected(sample.deepCopy().put("unexpected", "secret").toString(), "unexpected");
        String duplicate = sample.toString().replace("\"ratings\":{", "\"ratings\":{\"marketDemand\":3,");
        assertEquals(400, send(submit(duplicate), 400).get("status").intValue());
        rejected(sample + "{}", "body");
    }

    @Test
    void absentBodyAndAbsentMediaTypeAreDistinct() throws Exception {
        send(post(EVALUATE), 400);
        send(post(EVALUATE).content(sample.toString()), 415);
    }

    @Test
    void httpFailuresUseTheSameErrorContract() throws Exception {
        JsonNode missing = send(get("/api/v1/missing"), 404);
        JsonNode wrong = send(get(EVALUATE), 405);
        JsonNode type = send(post(EVALUATE).contentType(MediaType.TEXT_PLAIN).content("{}"), 415);
        assertEquals(404, missing.get("status").intValue());
        assertEquals(405, wrong.get("status").intValue());
        assertEquals(415, type.get("status").intValue());
        for (JsonNode error : List.of(missing, wrong, type)) {
            assertEquals(4, error.size());
            assertTrue(error.get("fieldErrors").isObject());
            assertFalse(error.get("error").stringValue().isBlank());
            assertFalse(error.get("message").stringValue().isBlank());
        }
        mvc.perform(get(EVALUATE)).andExpect(header().string("Allow", "POST"));
    }

    @Test
    void unexpectedProgrammingErrorBecomesSafe500() throws Exception {
        ValidationService broken = new ValidationService(new ScoringEngine()) {
            @Override
            public EvaluationCriteriaResponse criteria() {
                throw new IllegalArgumentException("private internal detail");
            }
        };
        MockMvc isolated = MockMvcBuilders.standaloneSetup(new ValidationController(broken))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        String response = isolated.perform(get(CRITERIA)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500)).andReturn().getResponse().getContentAsString();
        assertFalse(response.contains("private internal detail"));
        assertFalse(response.contains("IllegalArgumentException"));
        assertFalse(response.contains("trace"));
    }
}
