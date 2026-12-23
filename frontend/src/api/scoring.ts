import { criteria, questionnaire, type Submission } from './contracts.js'

// Version 1.0 mirrors ScoringEngine, EvaluationFactor and ValidationCategory.
// Accumulate tenths before comparing thresholds. Earlier factors win ties.
export const rules = criteria.parse({
  methodologyVersion: '1.0',
  minRating: 0,
  maxRating: 10,
  formula: 'Sum (whole rating / 10.0) x weight for all factors.',
  classificationRule: 'Select the first minimumScore at or below the unrounded score.',
  limitations: 'Founder ratings are unverified. This heuristic does not predict startup success.',
  factors: [
    { key: 'problemSeverity', label: 'Problem severity', weight: 20 },
    { key: 'marketDemand', label: 'Market demand', weight: 20 },
    { key: 'willingnessToPay', label: 'Willingness to pay', weight: 15 },
    { key: 'competitiveDifferentiation', label: 'Competitive differentiation', weight: 15 },
    { key: 'technicalFeasibility', label: 'Technical feasibility', weight: 10 },
    { key: 'businessModelViability', label: 'Business model viability', weight: 10 },
    { key: 'customerAccessibility', label: 'Customer accessibility', weight: 5 },
    { key: 'executionReadiness', label: 'Execution readiness', weight: 5 },
  ],
  classifications: [
    { minimumScore: 80, classification: 'Strong candidate for further market validation' },
    { minimumScore: 60, classification: 'Promising but requires improvement' },
    { minimumScore: 0, classification: 'Reconsider key assumptions' },
  ],
})

export const inputSchema = questionnaire(rules)
export function evaluate(input: Submission) {
  const { ratings, ...founder } = inputSchema.parse(input)
  let tenths = 0
  const breakdown = rules.factors.map((factor) => {
    const rating = ratings[factor.key]
    const points = rating * factor.weight
    tenths += points
    return { ...factor, rating, contribution: points / 10 }
  })
  const score = tenths / 10
  const band = rules.classifications.find((v) => score >= v.minimumScore)!
  const strongest = breakdown.reduce((a, b) => (b.rating > a.rating ? b : a))
  const weakest = breakdown.reduce((a, b) => (b.rating < a.rating ? b : a))
  return {
    ...founder,
    score,
    breakdown,
    classification: band.classification,
    strongestFactor: strongest.key,
    weakestFactor: weakest.key,
    ratingsSource: 'FOUNDER_PROVIDED',
    methodologyVersion: rules.methodologyVersion,
    limitations: rules.limitations,
  }
}
