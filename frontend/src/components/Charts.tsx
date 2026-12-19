import { useId, lazy, Suspense } from 'react'
import type { Row } from '../api/contracts'

export function ScoreRing({ score }: { score: number }) {
  const id = useId()
  return (
    <div className="score-ring" role="img" aria-label={'Validation score ' + score + ' out of 100'}>
      <svg viewBox="0 0 160 160" aria-hidden="true">
        <defs>
          <linearGradient id={id} x1="0" y1="0" x2="1" y2="1">
            <stop stopColor="var(--ring-start)" />
            <stop offset="1" stopColor="var(--ring-end)" />
          </linearGradient>
        </defs>
        <circle cx="80" cy="80" r="70" stroke="var(--track)" />
        <circle
          cx="80"
          cy="80"
          r="70"
          pathLength="100"
          stroke={'url(#' + id + ')'}
          strokeDasharray={score + ' 100'}
          strokeLinecap={score === 0 ? 'butt' : 'round'}
          transform="rotate(-90 80 80)"
        />
      </svg>
      <div>
        <strong className={score.toString().length > 3 ? 'decimal' : ''}>{score}</strong>
        <span>out of 100</span>
      </div>
    </div>
  )
}
const Chart = lazy(() => import('./ProfileChart'))
export function ProfileChart({ rows }: { rows: Row[] }) {
  return (
    <Suspense fallback={<div className="radar" aria-label="Loading chart" />}>
      <Chart rows={rows} />
    </Suspense>
  )
}
export function Breakdown({ rows }: { rows: Row[] }) {
  const scale = Math.max(...rows.map((r) => r.weight))
  return (
    <div className="table-scroll">
      <table className="breakdown">
        <caption className="sr-only">
          Founder ratings, factor weights and points toward the score
        </caption>
        <thead>
          <tr>
            <th>Evaluation factor</th>
            <th>Rating</th>
            <th>Weight</th>
            <th>Points</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((r) => (
            <tr key={r.key}>
              <th scope="row">{r.label}</th>
              <td>
                {r.rating}
                <span className="soft">/10</span>
              </td>
              <td>{r.weight}%</td>
              <td>
                <div>
                  <span className="bar" aria-hidden="true">
                    <span style={{ width: (r.contribution / scale) * 100 + '%' }} />
                  </span>
                  {r.contribution.toFixed(1)}
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
