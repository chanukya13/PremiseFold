package com.premisefold;

import com.premisefold.controller.ValidationController;
import com.premisefold.dto.EvaluationCriteriaResponse;
import com.premisefold.enums.EvaluationFactor;
import com.premisefold.enums.ValidationCategory;
import com.premisefold.exception.GlobalExceptionHandler;
import com.premisefold.persistence.ValidationResultRepository;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.ConfigurableWebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ValidationApiTest {
    private static final String CRITERIA = "/api/v1/validation/criteria";
    private static final String EVALUATE = "/api/v1/validation/evaluate";
    private static AssertableWebApplicationContext context;
    private static final TestDatabase database = new TestDatabase();
    private static ValidationResultRepository repository;
    private static JdbcTemplate jdbc;
    private static MockMvc mvc;
    private static ObjectMapper json;
    private static ObjectNode sample;

    @BeforeAll
    static void startServer() throws IOException {
        context = AssertableWebApplicationContext.get(() -> (ConfigurableWebApplicationContext)
                SpringApplication.run(PremiseFoldApplication.class, database.arguments()));
        assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));
        repository = context.getBean(ValidationResultRepository.class);
        jdbc = context.getBean(JdbcTemplate.class);
        mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
        json = context.getBean(ObjectMapper.class);
        try (var file = ValidationApiTest.class.getResourceAsStream("/mediqueue.json")) {
            sample = (ObjectNode) json.readTree(file);
        }
    }

    @AfterAll
    static void stopServer() {
        try {
            if (context != null) {
                context.close();
            }
        } finally {
            database.close();
        }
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
    void exampleUsesRealScoringWithoutCreatingARecord() throws Exception {
        long before = repository.count();
        var preview = send(get("/api/v1/validation/example"), 200);
        assertEquals(before, repository.count());
        assertFalse(preview.has("id"));
        assertFalse(preview.has("createdAt"));
        var evaluated = send(submit(sample.toString()), 200);
        for (var key : List.of("startupName", "industry", "country", "score", "classification", "breakdown")) {
            assertEquals(evaluated.get(key), preview.get(key), key);
        }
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
        JsonNode repeat = send(submit(sample.toString()), 200);
        assertNotEquals(id(result), id(repeat));
        assertEquals(withoutIdentity(result), withoutIdentity(repeat));
    }

    private static ObjectNode withoutIdentity(JsonNode response) {
        ObjectNode copy = (ObjectNode) response.deepCopy();
        copy.remove("id");
        copy.remove("createdAt");
        return copy;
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
        ValidationService broken = new ValidationService(new ScoringEngine(), repository) {
            @Override
            public EvaluationCriteriaResponse criteria() {
                throw new IllegalArgumentException("private internal detail");
            }
        };
        MockMvc isolated = MockMvcBuilders.standaloneSetup(new ValidationController(broken))
                .setControllerAdvice(context.getBean(GlobalExceptionHandler.class)).build();
        String response = isolated.perform(get(CRITERIA)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500)).andReturn().getResponse().getContentAsString();
        assertFalse(response.contains("private internal detail"));
        assertFalse(response.contains("IllegalArgumentException"));
        assertFalse(response.contains("trace"));
    }

    private static final String ROOT = "/api/v1/validation/";
    private static final String HISTORY = ROOT + "history";

    private static UUID id(JsonNode saved) {
        return UUID.fromString(saved.get("id").stringValue());
    }

    private static long count(String query, Object... args) {
        return jdbc.queryForObject(query, Long.class, args);
    }

    private static List<Long> totals() {
        return List.of(count("select count(*) from startup_ideas"),
                count("select count(*) from validation_results"),
                count("select count(*) from evaluation_breakdowns"));
    }

    @Test
    void runsFlywayOnIsolatedPostgres() {
        assertEquals("premisefold_test", jdbc.queryForObject("select current_database()", String.class));
        assertTrue(jdbc.queryForObject("select current_schema()", String.class).startsWith("pf_test_"));
        assertEquals(1, count("select count(*) from flyway_schema_history where version = '1' and success"));
    }

    @Test
    void roundTripsACompleteSnapshot() throws Exception {
        JsonNode saved = send(submit(sample.toString()), 200);
        UUID id = id(saved);
        Instant.parse(saved.get("createdAt").stringValue());
        assertEquals(saved, send(get(ROOT + id), 200));
        assertTrue(repository.findById(id).isPresent());
        for (String field : sample.propertyNames()) {
            if (!field.equals("ratings")) {
                assertEquals(sample.get(field), saved.get(field));
            }
        }
        assertEquals(1, count("""
                select count(*) from validation_results r join startup_ideas s on s.id = r.startup_idea_id
                where r.id = ? and s.startup_name = ? and s.target_country = ? and r.total_score = 75.0
                and r.classification = ? and r.methodology_version = '1.0'
                """, id, "MediQueue", "India", "Promising but requires improvement"));
        assertEquals(8, count("select count(*) from evaluation_breakdowns where validation_result_id = ?", id));
        assertEquals(100, count("select sum(weight) from evaluation_breakdowns where validation_result_id = ?", id));
    }

    @Test
    void readsHistoricalValuesWithoutRescoring() throws Exception {
        UUID id = id(send(submit(sample.toString()), 200));
        jdbc.update("update validation_results set methodology_version = 'old', total_score = 74.0 where id = ?", id);
        jdbc.update("""
                update evaluation_breakdowns set factor_label = 'Old label', weight = 19, weighted_contribution = 17
                where validation_result_id = ? and factor_position = 0
                """, id);
        JsonNode result = send(get(ROOT + id), 200);
        assertEquals("old", result.get("methodologyVersion").stringValue());
        assertEquals(74.0, result.get("score").doubleValue());
        JsonNode row = result.get("breakdown").get(0);
        assertEquals("Old label", row.get("label").stringValue());
        assertEquals(19, row.get("weight").intValue());
        assertEquals(17.0, row.get("contribution").doubleValue());
    }

    @Test
    void pagesNewestFirstAndBreaksTiesByUuid() throws Exception {
        UUID early = id(send(submit(sample.toString()), 200));
        UUID one = id(send(submit(sample.toString()), 200));
        UUID two = id(send(submit(sample.toString()), 200));
        jdbc.update("update validation_results set created_at = '2100-01-01T00:00:00Z' where id = ?", early);
        jdbc.update("update validation_results set created_at = '2101-01-01T00:00:00Z' where id in (?, ?)", one, two);
        var expected = List.of(one.toString(), two.toString()).stream().sorted(Comparator.reverseOrder()).toList();
        JsonNode first = send(get(HISTORY + "?size=2"), 200);
        assertEquals(0, first.get("page").intValue());
        assertEquals(2, first.get("size").intValue());
        assertEquals(repository.count(), first.get("totalElements").longValue());
        assertEquals((repository.count() + 1) / 2, first.get("totalPages").intValue());
        for (int i = 0; i < 2; i++) {
            JsonNode item = first.get("items").get(i);
            assertEquals(expected.get(i), item.get("id").stringValue());
            assertEquals("MediQueue", item.get("startupName").stringValue());
            assertEquals(75.0, item.get("score").doubleValue());
            assertFalse(item.has("breakdown"));
        }
        JsonNode second = send(get(HISTORY + "?page=1&size=2"), 200);
        assertEquals(early, id(second.get("items").get(0)));
        assertEquals(10, send(get(HISTORY), 200).get("size").intValue());
        assertTrue(send(get(HISTORY + "?page=9999"), 200).get("items").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=-1", "size=51", "page=two", "size=1.5", "page=2147483647"})
    void rejectsBadPagination(String query) throws Exception {
        JsonNode error = send(get(HISTORY + "?" + query), 400);
        assertTrue(error.get("fieldErrors").has(query.split("=")[0]));
    }

    @ParameterizedTest
    @ValueSource(strings = {"broken", "1-1-1-1-1", "bad-id-123", "11111111111111111111111111111111"})
    void rejectsBadIdsForBothVerbs(String value) throws Exception {
        assertTrue(send(get(ROOT + value), 400).get("fieldErrors").has("id"));
        assertTrue(send(delete(ROOT + value), 400).get("fieldErrors").has("id"));
    }

    @Test
    void deletesOnlyOneOfTwoEvaluationsWithTheSameName() throws Exception {
        JsonNode keep = send(submit(sample.toString()), 200);
        UUID remove = id(send(submit(sample.toString()), 200));
        UUID idea = jdbc.queryForObject("select startup_idea_id from validation_results where id = ?", UUID.class, remove);
        mvc.perform(delete(ROOT + remove)).andExpect(status().isNoContent()).andExpect(content().string(""));
        assertFalse(repository.existsById(remove));
        assertEquals(0, count("select count(*) from startup_ideas where id = ?", idea));
        assertEquals(0, count("select count(*) from evaluation_breakdowns where validation_result_id = ?", remove));
        assertEquals(404, send(get(ROOT + remove), 404).get("status").intValue());
        assertEquals(404, send(delete(ROOT + remove), 404).get("status").intValue());
        assertEquals(keep, send(get(ROOT + id(keep)), 200));
    }

    @Test
    void enforcesBothForeignKeysAndFactorUniqueness() throws Exception {
        UUID id = id(send(submit(sample.toString()), 200));
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("update validation_results set startup_idea_id = ? where id = ?", UUID.randomUUID(), id));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                update evaluation_breakdowns set validation_result_id = ?
                where validation_result_id = ? and factor_position = 0
                """, UUID.randomUUID(), id));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                update evaluation_breakdowns set evaluation_factor = 'problemSeverity'
                where validation_result_id = ? and factor_position = 1
                """, id));
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("update evaluation_breakdowns set rating = 11 where validation_result_id = ?", id));
    }

    @Test
    void rollsBackTheEntireWriteWhenTheEighthFactorFails() throws Exception {
        List<Long> before = totals();
        jdbc.execute("alter table evaluation_breakdowns add constraint fail_eighth check (factor_position < 7) not valid");
        try {
            JsonNode error = send(submit(sample.toString()), 500);
            assertEquals("Unable to complete the storage operation.", error.get("message").stringValue());
            assertFalse(error.toString().contains("fail_eighth"));
            assertEquals(before, totals());
        } finally {
            jdbc.execute("alter table evaluation_breakdowns drop constraint fail_eighth");
        }
    }

    @Test
    void genuineUniqueConflictReturns409WithoutPartialRows() throws Exception {
        String body = sample.deepCopy().put("startupName", "Unique test").toString();
        jdbc.execute("create unique index only_test on startup_ideas(startup_name) where startup_name = 'Unique test'");
        try {
            send(submit(body), 200);
            List<Long> before = totals();
            JsonNode error = send(submit(body), 409);
            assertEquals(409, error.get("status").intValue());
            assertFalse(error.toString().contains("only_test"));
            assertEquals(before, totals());
        } finally {
            jdbc.execute("drop index only_test");
        }
    }
}
