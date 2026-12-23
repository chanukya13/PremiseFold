import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { profile, report } from '../frontend/src/api/contracts.js'
import { evaluate, inputSchema } from '../frontend/src/api/scoring.js'

const modelDefault = 'gemini-3.5-flash-lite'
const response = (body: unknown, status = 200) =>
  Response.json(body, { status, headers: { 'Cache-Control': 'private, no-store' } })
const fail = (message: string, status: number) => response({ message }, status)
const resources = join(process.cwd(), 'src/main/resources/prompts')
const jsonSchema = JSON.parse(readFileSync(join(resources, 'startup-analysis-schema-v2.json'), 'utf8'))
const instructions = readFileSync(join(resources, 'startup-analysis-v3.txt'), 'utf8')

// Absorb repeat clicks on a warm instance. Configure project-wide quotas before
// enabling public generation. This map cannot enforce a global usage budget.
const requests = new Map<string, number>()
function limited(req: Request) {
  const now = Date.now()
  for (const [client, time] of requests) if (time <= now) requests.delete(client)
  const client = req.headers.get('x-vercel-forwarded-for') || req.headers.get('x-real-ip') || 'unknown'
  if (requests.has(client) || requests.size >= 100) return true
  requests.set(client, now + 15000)
  return false
}

export default {
  async fetch(req: Request) {
    const key = process.env.GEMINI_API_KEY?.trim()
    const model = process.env.GEMINI_MODEL?.trim() || modelDefault
    const state =
      process.env.GEMINI_ENABLED !== 'true'
        ? 'DISABLED'
        : key && /^gemini-[\w.-]{1,80}$/.test(model)
          ? 'CONFIGURED'
          : 'MISCONFIGURED'
    if (req.method === 'GET') return response({ gemini: state })
    if (req.method !== 'POST') return fail('Use GET or POST.', 405)
    if (state !== 'CONFIGURED' || !key) return fail('Gemini is disabled on this deployment.', 503)
    if (req.headers.get('origin') !== new URL(req.url).origin) return fail('Open this app directly.', 403)
    if (!/^application\/json(?:;|$)/i.test(req.headers.get('content-type') || ''))
      return fail('Expected a JSON request.', 415)
    const raw = await req.text()
    if (raw.length > 20000) return fail('This idea exceeds the form limits.', 413)
    let body: unknown
    try {
      body = JSON.parse(raw)
    } catch {
      return fail('Invalid JSON.', 400)
    }
    const parsed = inputSchema.safeParse(body)
    if (!parsed.success) return fail('Check the startup details and all eight ratings.', 400)
    if (limited(req)) return fail('Please wait a moment before requesting another analysis.', 429)
    const founder = profile.parse(parsed.data)
    const { score, classification, methodologyVersion, breakdown, ratingsSource, limitations } = evaluate(
      parsed.data,
    )
    const payload = {
      founder,
      deterministic: { score, classification, methodologyVersion, breakdown, ratingsSource, limitations },
      independentEvidence: 'NOT_PROVIDED',
    }
    const deadline = AbortSignal.timeout(75000)
    try {
      const options = {
        method: 'POST',
        signal: deadline,
        headers: { 'x-goog-api-key': key, 'Content-Type': 'application/json' },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: instructions }] },
          contents: [{ role: 'user', parts: [{ text: JSON.stringify(payload) }] }],
          generationConfig: {
            responseMimeType: 'application/json',
            responseJsonSchema: jsonSchema,
            maxOutputTokens: 6144,
          },
        }),
      }
      const endpoint = 'https://generativelanguage.googleapis.com/v1beta/models/' + model + ':generateContent'
      let res = await fetch(endpoint, options)
      if ([500, 502, 503].includes(res.status)) {
        await new Promise((resolve) => setTimeout(resolve, 900))
        res = await fetch(endpoint, options)
      }
      if (res.status === 429) return fail('Gemini reached its quota. Please try later.', 429)
      if (!res.ok) return fail('Gemini could not complete this report. Your score is saved.', 502)
      const candidate = (await res.json()).candidates?.[0]
      const text = candidate?.content?.parts
        ?.filter((p: { thought?: boolean }) => !p.thought)
        .map((p: { text?: string }) => p.text)
        .join('')
      if (!text || candidate.finishReason !== 'STOP')
        return fail('Gemini did not return a complete report. Try again later.', 502)
      const result = report.safeParse(JSON.parse(text))
      if (
        !result.success ||
        !breakdown.every(({ key, rating }) =>
          result.data.scoringCritique.some(
            (r) =>
              r.factor === key && r.founderRating === rating && r.evidenceAvailable === 'FOUNDER_INPUT_ONLY',
          ),
        ) ||
        result.data.assumptions.some((a) => a.evidenceAvailable !== 'FOUNDER_INPUT_ONLY')
      )
        return fail('The report did not match the saved evaluation. Please retry.', 502)
      return response({ modelName: model, report: result.data })
    } catch {
      return deadline.aborted
        ? fail('Gemini took too long. Your score is saved.', 504)
        : fail('Could not read a complete report from Gemini. Please try later.', 502)
    }
  },
}
