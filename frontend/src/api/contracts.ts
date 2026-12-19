import { z } from 'zod'

const text = z.string().trim().min(1, 'This field is required.')
const integer = z.number().int()
const score = z.number().min(0).max(100)
export const profile = z.object({
  startupName: text.max(120),
  problem: text.max(2000),
  solution: text.max(2000),
  industry: text.max(100),
  country: text.max(100),
  targetCustomers: text.max(500),
  revenueModel: text.max(500),
})
export type Profile = z.infer<typeof profile>
const factor = z.object({ key: text, label: text, weight: integer.positive() })
export const criteria = z
  .object({
    methodologyVersion: text,
    minRating: integer,
    maxRating: integer,
    formula: text,
    classificationRule: text,
    factors: z.array(factor).length(8),
    classifications: z.array(z.object({ minimumScore: score, classification: text })).min(1),
    limitations: text,
  })
  .refine(
    (c) =>
      c.maxRating > c.minRating &&
      new Set(c.factors.map((f) => f.key)).size === 8 &&
      c.factors.reduce((a, b) => a + b.weight, 0) === 100,
  )
export type Criteria = z.infer<typeof criteria>
export function questionnaire(rules: Criteria) {
  const rating = integer.min(rules.minRating).max(rules.maxRating)
  return profile.extend({ ratings: z.record(z.string(), rating) }).superRefine(({ ratings }, ctx) => {
    for (const factor of rules.factors)
      if (ratings[factor.key] === undefined)
        ctx.addIssue({ code: 'custom', path: ['ratings', factor.key], message: 'Select a rating.' })
    if (Object.keys(ratings).some((k) => !rules.factors.some((f) => f.key === k)))
      ctx.addIssue({
        code: 'custom',
        path: ['ratings'],
        message: 'The criteria have changed. Refresh and try again.',
      })
  })
}
export type Submission = Profile & { ratings: Record<string, number> }
const timestamp = z.iso.datetime({ offset: true })
const summary = z.object({
  id: z.uuid(),
  createdAt: timestamp,
  startupName: text,
  score,
  classification: text,
})
export type Summary = z.infer<typeof summary>
export const history = z.object({
  items: z.array(summary),
  page: integer,
  size: integer,
  totalElements: integer,
  totalPages: integer,
})
const row = factor.extend({ rating: integer, contribution: score })
export type Row = z.infer<typeof row>
export const example = summary
  .omit({ id: true, createdAt: true })
  .extend({ country: text, industry: text, breakdown: z.array(row).length(8) })
export const result = summary.extend({
  ...profile.shape,
  breakdown: z.array(row).length(8),
  strongestFactor: text,
  weakestFactor: text,
  ratingsSource: text,
  methodologyVersion: text,
  limitations: text,
})
export type Evaluation = z.infer<typeof result>
const step = z.object({ action: text, experimentTarget: text })
const level = z.enum(['LOW', 'MEDIUM', 'HIGH'])
const list = z.array(text).min(1)
export const report = z.object({
  executiveSummary: z.object({
    summary: text,
    mainOpportunity: text,
    mainConcern: text,
    validationReadiness: text,
  }),
  problemAnalysis: text,
  marketAnalysis: text,
  customerAnalysis: text,
  competitiveAnalysis: text,
  revenueModelAnalysis: text,
  swotAnalysis: z.object({ strengths: list, weaknesses: list, opportunities: list, threats: list }),
  risks: z
    .array(
      z.object({ category: text, severity: level, description: text, reason: text, mitigation: text }),
    )
    .min(1),
  scoringCritique: z
    .array(
      z.object({
        factor: text,
        founderRating: integer,
        evidenceAvailable: text,
        potentialOverconfidence: text,
        missingInformation: text,
        validationMethod: text,
      }),
    )
    .length(8),
  assumptions: z
    .array(
      z.object({
        statement: text,
        whyItMatters: text,
        evidenceAvailable: text,
        evidenceMissing: text,
        validationExperiment: text,
        priority: level,
      }),
    )
    .min(1),
  validationRoadmap: z.object({ immediate: step, firstWeek: step, firstMonth: step }),
  aiVerdict: z.object({ recommendation: text, reasoning: text }),
  limitations: list,
})
export const analysis = z
  .object({
    evaluationId: z.uuid(),
    attemptId: z.uuid(),
    status: z.enum(['PROCESSING', 'COMPLETED', 'FAILED']),
    provider: text,
    modelName: text,
    promptVersion: text,
    schemaVersion: text,
    createdAt: timestamp,
    finishedAt: timestamp.nullish(),
    errorCode: text.nullish(),
    report: report.nullish(),
  })
  .refine((a) => (a.status === 'COMPLETED') === Boolean(a.report))
export type Analysis = z.infer<typeof analysis>
export type Report = z.infer<typeof report>
