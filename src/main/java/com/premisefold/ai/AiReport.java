package com.premisefold.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AiReport(
        Summary executiveSummary,
        String problemAnalysis,
        String marketAnalysis,
        String customerAnalysis,
        String competitiveAnalysis,
        String revenueModelAnalysis,
        @Valid Swot swotAnalysis,
        @Size(min = 3, max = 7) List<@NotNull Risk> risks,
        @Size(min = 8, max = 8) List<@NotNull Critique> scoringCritique,
        @Size(min = 3, max = 5) List<@NotNull Assumption> assumptions,
        Roadmap validationRoadmap,
        Verdict aiVerdict,
        @Size(min = 1, max = 3) List<@NotNull String> limitations) {

    public enum Level { LOW, MEDIUM, HIGH }
    public enum Category { MARKET, FINANCIAL, TECHNICAL, OPERATIONAL, REGULATORY, COMPETITIVE, ADOPTION }
    public enum Evidence { FOUNDER_INPUT_ONLY }

    public record Summary(String summary, String mainOpportunity, String mainConcern, String validationReadiness) {}
    public record Swot(@Size(min = 1, max = 3) List<String> strengths,
                       @Size(min = 1, max = 3) List<String> weaknesses,
                       @Size(min = 1, max = 3) List<String> opportunities,
                       @Size(min = 1, max = 3) List<String> threats) {}
    public record Risk(Category category, Level severity, String description, String reason, String mitigation) {}
    public record Critique(String factor, int founderRating, Evidence evidenceAvailable,
                           String potentialOverconfidence, String missingInformation, String validationMethod) {}
    public record Assumption(String statement, String whyItMatters, Evidence evidenceAvailable,
                             String evidenceMissing, String validationExperiment, Level priority) {}
    public record Step(String action, String experimentTarget) {}
    public record Roadmap(Step immediate, Step firstWeek, Step firstMonth) {}
    public record Verdict(String recommendation, String reasoning) {}
}
