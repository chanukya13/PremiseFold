import { useState } from 'react'
import { BookOpen, Monitor, Moon, RotateCcw, Sun } from 'lucide-react'
import { browserMode, csrfToken, signOut } from '../api/client'
import { useExample, useCriteria, useReadiness } from '../api/queries'
import { usePreferences } from '../components/Preferences'
import { Breakdown, ScoreRing } from '../components/Charts'
import { Failure, Loading, PageHeading, StartButton } from '../components/Common'
import { FactorGrid } from '../components/FactorGrid'

export function Methodology() {
  const { data: rules, ...query } = useCriteria()
  const example = useExample()
  if (query.isError) return <Failure error={query.error} retry={query.refetch} />
  if (!rules) return <Loading>Loading scoring criteria…</Loading>
  return (
    <>
      <PageHeading
        title="Scoring methodology"
        description={'Version ' + rules.methodologyVersion + ' · Based on founder-provided ratings.'}
        action={<StartButton />}
      />
      <section className="panel pad">
        <h2>
          <BookOpen />
          How your score works
        </h2>
        <p>
          Give each factor a whole number from {rules.minRating} to {rules.maxRating}. Higher ratings
          represent stronger conditions. A factor with twice the weight can contribute twice as many
          points.
        </p>
        <p className="formula">Points per factor = (rating ÷ {rules.maxRating}) × weight</p>
        <p>
          Add all {rules.factors.length} contributions to get a score out of 100. Classification uses the
          unrounded total. A tie for strongest or weakest rating uses the first factor listed.
        </p>
        <div className="bands">
          {rules.classifications.map((b, i) => (
            <div key={b.minimumScore}>
              <strong>
                {b.minimumScore}
                {i ? ' to <' + rules.classifications[i - 1].minimumScore : '–100'}
              </strong>
              <span>{b.classification}</span>
            </div>
          ))}
        </div>
      </section>
      <h2 className="section-sub">The eight factors</h2>
      <FactorGrid criteria={rules} />
      <section className="panel pad worked" id="example">
        <h2>Worked example · MediQueue</h2>
        <p>
          A fictional appointment and queue management service for clinics in India. These sample ratings
          are unverified.
        </p>
        {example.data ? (
          <>
            <div className="example-summary">
              <ScoreRing score={example.data.score} />
              <div>
                <h3>{example.data.classification}</h3>
                <p>
                  {example.data.breakdown.map((r) => r.contribution).join(' + ')} = {example.data.score}{' '}
                  points
                </p>
              </div>
            </div>
            <Breakdown rows={example.data.breakdown} />
          </>
        ) : example.isError ? (
          <Failure error={example.error} retry={example.refetch} />
        ) : (
          <Loading />
        )}
      </section>
      <section className="panel pad">
        <h2>What this score can tell you</h2>
        <p>
          {rules.limitations} The weights are a heuristic. Changing country or industry alone does not
          change the points.
        </p>
        <p>
          Optional Gemini analysis uses the saved profile to identify risks and propose experiments. It
          cannot change the weighted score or independently verify market demand.
        </p>
      </section>
    </>
  )
}
const modes = [
  ['light', 'Light', Sun],
  ['dark', 'Dark', Moon],
  ['system', 'System', Monitor],
] as const

function WorkspaceStatus() {
  const status = useReadiness()
  return (
    <section className="panel pad" aria-labelledby="workspace-status">
      <div className="setting-row">
        <h2 id="workspace-status">Workspace status</h2>
        <button className="btn secondary" disabled={status.isFetching} onClick={() => void status.refetch()}>
          {status.isFetching ? 'Checking…' : 'Check again'}
        </button>
      </div>
      {status.isError ? (
        <Failure error={status.error} />
      ) : status.isPending ? (
        <Loading>{browserMode ? 'Checking storage and Gemini…' : 'Checking the backend and database…'}</Loading>
      ) : (
        <>
          <div className="setting-row">
            <h3>{browserMode ? 'Browser storage' : 'Backend and database'}</h3>
            <span className="pill good">Connected</span>
          </div>
          <div className="setting-row">
            <div>
              <h3>Gemini analysis</h3>
              <p>
                {status.data.gemini === 'CONFIGURED'
                  ? 'Settings are in place. This check sends no requests to Google.'
                  : 'Saved reports remain available. Check the backend settings before generating a new report.'}
              </p>
            </div>
            <span className={'pill ' + (status.data.gemini === 'CONFIGURED' ? 'good' : '')}>
              {status.data.gemini === 'CONFIGURED'
                ? 'Configured'
                : status.data.gemini === 'DISABLED' ? 'Disabled' : 'Check settings'}
            </span>
          </div>
        </>
      )}
    </section>
  )
}

export function Settings() {
  const { options, systemReduced, temporary, update } = usePreferences()
  const [reset, setReset] = useState(false)
  const [logout, setLogout] = useState<'idle' | 'pending' | 'failed'>('idle')
  return (
    <>
      <PageHeading title="Settings" description="Manage your display preferences and check workspace connections." />
      <section className="panel pad settings">
        <h2>Appearance</h2>
        <p>System follows your device’s color scheme.</p>
        <div className="theme-options">
          {modes.map(([value, label, Icon]) => (
            <button
              type="button"
              aria-pressed={value === options.theme}
              key={label}
              onClick={() => {
                update({ theme: value })
                setReset(false)
              }}
            >
              <span className={'theme-demo ' + value}>
                <span />
                <span />
                <span />
              </span>
              <span>
                <Icon />
                {label}
              </span>
            </button>
          ))}
        </div>
        <div className="setting-row">
          <div>
            <h3 id="motion">Reduce motion</h3>
            <p>
              {systemReduced
                ? 'Your device already requests reduced motion.'
                : 'Skip entrance animations and smooth scrolling.'}
            </p>
          </div>
          <input
            type="checkbox"
            role="switch"
            aria-labelledby="motion"
            checked={systemReduced || options.reduce}
            disabled={systemReduced}
            onChange={(e) => {
              update({ reduce: e.target.checked })
              setReset(false)
            }}
          />
        </div>
        <div className="setting-row">
          <p role="status">
            {temporary
              ? 'Storage unavailable. Preferences apply until you refresh.'
              : reset
                ? 'Display preferences reset.'
                : 'Changes save automatically.'}
          </p>
          <button
            type="button"
            className="btn secondary"
            onClick={() => {
              update(null)
              setReset(true)
            }}
          >
            <RotateCcw />
            Reset preferences
          </button>
        </div>
      </section>
      <WorkspaceStatus />
      <section className="panel pad">
        <h2>Workspace privacy</h2>
        <p>
          {browserMode
            ? 'Evaluations and reports stay in this browser. Clearing site data removes them. Anyone using this browser profile can see them. Only send non-sensitive examples to Gemini.'
            : 'Everyone with access to this workspace can read or delete its reports. Keep access private and use fictional or non-sensitive information.'}
        </p>
        {!browserMode && csrfToken() && (
          <button
            type="button"
            className="btn secondary"
            disabled={logout === 'pending'}
            onClick={() => {
              setLogout('pending')
              void signOut().catch(() => setLogout('failed'))
            }}
          >
            {logout === 'pending' ? 'Signing out…' : 'Sign out'}
          </button>
        )}
        {logout === 'failed' && <p role="alert">Could not sign out. Reload this page and try again.</p>}
      </section>
    </>
  )
}
