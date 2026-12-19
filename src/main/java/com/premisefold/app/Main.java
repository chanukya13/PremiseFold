package com.premisefold.app;

import com.premisefold.model.MediQueue;
import com.premisefold.model.ScoreBreakdown;
import com.premisefold.model.StartupIdea;
import com.premisefold.model.ValidationInput;
import com.premisefold.model.ValidationResult;
import com.premisefold.service.ScoringEngine;

import java.util.Locale;

public final class Main {
    public static void main(String[] args) {
        try {
            ValidationInput input = MediQueue.example();
            ScoringEngine engine = new ScoringEngine();
            ValidationResult result = engine.evaluate(input);
            printReport(result);
        } catch (IllegalArgumentException error) {
            System.err.println("Cannot evaluate the startup. " + error.getMessage());
            System.exit(1);
        }
    }

    private static void printReport(ValidationResult result) {
        StartupIdea idea = result.idea();
        System.out.println("PremiseFold | " + idea.getName());
        System.out.println("Problem       " + idea.getProblem());
        System.out.println("Solution      " + idea.getSolution());
        System.out.println("Customers     " + idea.getTargetCustomers());
        System.out.println("Country       " + idea.getCountry());
        System.out.println("Industry      " + idea.getIndustry());
        System.out.println("Revenue       " + idea.getRevenueModel());
        System.out.println();
        System.out.println("Fictional founder-provided ratings. No independent market evidence.");
        System.out.printf("%-30s %7s %7s %8s%n", "Factor", "Rating", "Weight", "Points");
        for (ScoreBreakdown row : result.breakdown()) {
            System.out.printf(Locale.ROOT, "%-30s %4d/10 %6d%% %8.1f%n",
                    row.factor().label(), row.rating(), row.weight(), row.contribution());
        }
        System.out.printf(Locale.ROOT, "%nScore         %.1f/100%n", result.totalScore());
        System.out.println("Category      " + result.category().label());
        System.out.println("Strongest     " + result.strongest().label());
        System.out.println("Weakest       " + result.weakest().label());
        System.out.println("This heuristic does not estimate the probability of startup success.");
    }
}
