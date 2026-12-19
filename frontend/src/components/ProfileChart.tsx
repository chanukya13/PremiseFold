import { Radar, RadarChart, PolarAngleAxis, PolarGrid, PolarRadiusAxis } from 'recharts'
import { guide } from '../features/factors'
import type { Row } from '../api/contracts'

export default function ProfileChart({ rows }: { rows: Row[] }) {
  const points = rows.map((row) => ({ ...row, short: guide[row.key]?.short ?? row.label }))
  return (
    <div
      className="radar"
      role="img"
      aria-label={'Founder ratings out of 10. ' + rows.map((r) => r.label + ' ' + r.rating).join(', ')}
    >
      <RadarChart
        width={340}
        height={250}
        data={points}
        cx="50%"
        cy="50%"
        outerRadius={91}
        accessibilityLayer={false}
      >
        <PolarGrid gridType="polygon" stroke="var(--grid)" radialLines />
        <PolarAngleAxis
          dataKey="short"
          axisLine={false}
          tickLine={false}
          tick={{ fill: 'var(--muted)', fontSize: 12.5, fontWeight: 510 }}
          tickSize={13}
        />
        <PolarRadiusAxis domain={[0, 10]} ticks={[0, 2, 4, 6, 8, 10]} axisLine={false} tick={false} />
        <Radar
          dataKey="rating"
          stroke="var(--plot)"
          strokeWidth={2.4}
          fill="var(--plot)"
          fillOpacity={0.22}
          dot={{ r: 3.9, fill: 'var(--plot)', stroke: 'var(--surface)', strokeWidth: 1.4 }}
          isAnimationActive={false}
        />
      </RadarChart>
    </div>
  )
}
