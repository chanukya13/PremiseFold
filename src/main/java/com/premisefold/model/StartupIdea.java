
package com.premisefold.model;

public final class StartupIdea {
    private final String name;
    private final String problem;
    private final String solution;
    private final String targetCustomers;
    private final String country;
    private final String industry;
    private final String revenueModel;

    public StartupIdea(
            String name,
            String problem,
            String solution,
            String targetCustomers,
            String country,
            String industry,
            String revenueModel) {
        this.name = name;
        this.problem = problem;
        this.solution = solution;
        this.targetCustomers = targetCustomers;
        this.country = country;
        this.industry = industry;
        this.revenueModel = revenueModel;
    }

    public String getName() {
        return name;
    }

    public String getProblem() {
        return problem;
    }

    public String getSolution() {
        return solution;
    }

    public String getTargetCustomers() {
        return targetCustomers;
    }

    public String getCountry() {
        return country;
    }

    public String getIndustry() {
        return industry;
    }

    public String getRevenueModel() {
        return revenueModel;
    }
}