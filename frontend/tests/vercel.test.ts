// @vitest-environment node
import { describe, it, vi, expect } from 'vitest'
import { resolve } from 'node:path'
import sample from '../../src/test/resources/mediqueue.json'
import preset from '../src/api/mediqueue.json'
import example from '../../src/test/resources/ai/mock-mediqueue-report.json'
import { evaluate, rules } from '../src/api/scoring'

describe('browser scoring v1.0', () => {
  it('matches MediQueue and keeps the first tie', () => {
    expect(preset).toEqual(sample)
    expect(evaluate(sample)).toMatchObject({
      score: 75,
      classification: 'Promising but requires improvement',
      strongestFactor: 'problemSeverity',
      weakestFactor: 'competitiveDifferentiation',
    })
    expect(evaluate(sample).breakdown.map((row) => row.contribution)).toEqual([18, 16, 10.5, 9, 8, 7, 3, 3.5])
  })
  it.each([
    [0, 0, 2],
    [5, 50, 2],
    [6, 60, 1],
    [8, 80, 0],
    [10, 100, 0],
  ])('classifies uniform %d ratings', (rating, score, band) => {
    const ratings = Object.fromEntries(rules.factors.map((f) => [f.key, rating]))
    expect(evaluate({ ...sample, ratings })).toMatchObject({
      score,
      classification: rules.classifications[band].classification,
      strongestFactor: 'problemSeverity',
      weakestFactor: 'problemSeverity',
    })
  })
  it('rejects unexpected fields in ratings and incomplete input', () => {
    expect(() => evaluate({ ...sample, ratings: { ...sample.ratings, extra: 8 } })).toThrow()
    expect(() => evaluate({ ...sample, ratings: {} })).toThrow()
  })
})

describe('Vercel Gemini gateway', async () => {
  const root = resolve('..')
  const cwd = vi.spyOn(process, 'cwd').mockReturnValue(root)
  const api = (await import('../../api/gemini')).default
  cwd.mockRestore()
  const origin = 'https://example.com'
  const request = (body: unknown = sample, site = origin) =>
    new Request(origin + '/api/gemini', {
      method: 'POST',
      headers: { origin: site, 'content-type': 'application/json' },
      body: JSON.stringify(body),
    })
  it('defaults to off, without a model call', async () => {
    vi.stubEnv('GEMINI_ENABLED', 'false')
    const send = vi.fn()
    vi.stubGlobal('fetch', send)
    expect(await (await api.fetch(new Request(origin + '/api/gemini'))).json()).toEqual({
      gemini: 'DISABLED',
    })
    expect((await api.fetch(request())).status).toBe(503)
    expect(send).not.toHaveBeenCalled()
  })
  it('blocks third parties and malformed profiles before generation', async () => {
    vi.stubEnv('GEMINI_ENABLED', 'true')
    vi.stubEnv('GEMINI_API_KEY', 'test-key-only')
    const send = vi.fn()
    vi.stubGlobal('fetch', send)
    expect((await api.fetch(request(sample, 'https://elsewhere.invalid'))).status).toBe(403)
    expect((await api.fetch(request({ ratings: {} }))).status).toBe(400)
    expect(send).not.toHaveBeenCalled()
  })
  it('recomputes the score, accepts a matching response and limits repeats', async () => {
    vi.stubEnv('GEMINI_ENABLED', 'true')
    vi.stubEnv('GEMINI_API_KEY', 'test-key-only')
    const send = vi.fn().mockResolvedValue(
      Response.json({
        candidates: [{ finishReason: 'STOP', content: { parts: [{ text: JSON.stringify(example) }] } }],
      }),
    )
    vi.stubGlobal('fetch', send)
    const res = await api.fetch(request({ ...sample, score: 100 }))
    expect(res.status).toBe(200)
    const input = JSON.parse(JSON.parse(send.mock.calls[0][1].body).contents[0].parts[0].text)
    expect(input.deterministic.score).toBe(75)
    expect(JSON.stringify(await res.json())).not.toContain('test-key-only')
    expect((await api.fetch(request())).status).toBe(429)
    expect(send).toHaveBeenCalledTimes(1)
  })
})
