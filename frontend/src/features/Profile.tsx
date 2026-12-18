import type { Profile } from '../api/contracts'
export const fields = [
  ['startupName', 'Startup name', 'Give this idea a name.'],
  ['industry', 'Industry', 'Which sector are you in?'],
  [
    'problem',
    'Problem statement',
    'What goes wrong today? Describe who is affected, how often and what it costs them.',
  ],
  ['solution', 'Proposed solution', 'Describe your product and how it would change that experience.'],
  ['country', 'Target country', 'Where will you launch first?'],
  ['targetCustomers', 'Target customers', 'Who buys or uses the product?'],
  ['revenueModel', 'Revenue model', 'Who pays, for what and how often?'],
] as const
export function Details({ data }: { data: Profile }) {
  return (
    <dl className="details">
      {fields.map(([key, label]) => (
        <div key={key} className={key === 'problem' || key === 'solution' ? 'wide' : ''}>
          <dt>{label}</dt>
          <dd>{data[key]}</dd>
        </div>
      ))}
    </dl>
  )
}
