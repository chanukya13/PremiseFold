import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, FlaskConical, Info, Sparkles } from 'lucide-react'
import { useEvaluation } from '../api/queries'
import type { Analysis, Evaluation, Report } from '../api/contracts'
import { dateTime, Failure, Loading, PageHeading, toResult } from '../components/Common'
import { AnalysisAction } from '../features/AnalysisAction'

const sections = [
  ['summary', 'Summary'],
  ['assumptions', 'Assumptions'],
  ['risks', 'Risks'],
  ['experiments', 'Experiments'],
  ['verdict', 'Verdict'],
  ['business', 'Business analysis'],
  ['swot', 'SWOT'],
  ['ratings', 'Rating critique'],
  ['sources', 'Limitations'],
]
const groups = [
  ['problemAnalysis', 'Problem'],
  ['marketAnalysis', 'Market'],
  ['customerAnalysis', 'Customers'],
  ['competitiveAnalysis', 'Competition'],
  ['revenueModelAnalysis', 'Revenue model'],
] as const
const periods = [
  ['immediate', 'Start now'],
  ['firstWeek', 'First week'],
  ['firstMonth', 'First month'],
] as const
const readable = (x: string) => x[0] + x.slice(1).toLowerCase().replaceAll('_', ' ')
function Notes({ items }: { items: string[] }) {
  return (
    <ul className="notes">
      {items.map((v, i) => (
        <li key={i}>{v}</li>
      ))}
    </ul>
  )
}
function FullReport({
  evaluation: e,
  analysis: a,
  report: r,
}: {
  evaluation: Evaluation
  analysis: Analysis
  report: Report
}) {
  const summary = r.executiveSummary
  const byPriority = { HIGH: 0, MEDIUM: 1, LOW: 2 }
  return (
    <>
      <PageHeading
        title={e.startupName + ' · AI analysis'}
        description={a.modelName + ' · ' + dateTime(a.finishedAt ?? a.createdAt, true)}
      />
      <div className="notice">
        <Info />
        <p>
          These are AI hypotheses based on founder input. Verify market and competitor claims directly.
          The original score remains {e.score}/100.
        </p>
      </div>
      <nav aria-label="Report sections" className="report-nav">
        {sections.map(([id, name]) => (
          <a href={'#' + id} key={id}>
            {name}
          </a>
        ))}
      </nav>
      <div className="report">
        <section className="panel pad" id="summary">
          <h2>
            <Sparkles />
            Executive summary
          </h2>
          <p>{summary.summary}</p>
          <div className="summary-grid">
            {[
              [summary.mainOpportunity, 'Main opportunity'],
              [summary.mainConcern, 'Main concern'],
              [summary.validationReadiness, 'Validation readiness'],
            ].map(([value, key]) => (
              <div key={key}>
                <h3>{key}</h3>
                <p>{value}</p>
              </div>
            ))}
          </div>
        </section>
        <section className="panel pad" id="assumptions">
          <h2>Critical assumptions</h2>
          {[...r.assumptions]
            .sort((x, y) => byPriority[x.priority] - byPriority[y.priority])
            .map((item, i) => (
              <article className="finding" key={i}>
                <span className={'pill ' + item.priority}>{readable(item.priority)} priority</span>
                <h3>{item.statement}</h3>
                <p>{item.whyItMatters}</p>
                <dl className="details">
                  <div>
                    <dt>Available evidence</dt>
                    <dd>{readable(item.evidenceAvailable)}</dd>
                  </div>
                  <div>
                    <dt>Missing evidence</dt>
                    <dd>{item.evidenceMissing}</dd>
                  </div>
                </dl>
                <div className="insight">
                  <FlaskConical />
                  <div>
                    <h3>Suggested experiment</h3>
                    <p>{item.validationExperiment}</p>
                  </div>
                </div>
              </article>
            ))}
        </section>
        <section className="panel pad" id="risks">
          <h2>Critical risks</h2>
          {[...r.risks]
            .sort((x, y) => byPriority[x.severity] - byPriority[y.severity])
            .map((item, i) => (
              <article className="finding" key={i}>
                <div className="flex flex-wrap items-center gap-3">
                  <span className={'pill ' + item.severity}>{readable(item.severity)} severity</span>
                  <strong>{readable(item.category)}</strong>
                </div>
                <h3>{item.description}</h3>
                <p>{item.reason}</p>
                <p>
                  <b>How to reduce the risk</b> · {item.mitigation}
                </p>
              </article>
            ))}
        </section>
        <section className="panel pad" id="experiments">
          <h2>Validation roadmap</h2>
          <p>These are proposed experiment targets. Test them with actual customers.</p>
          <ol className="roadmap">
            {periods.map(([key, title], i) => (
              <li key={key}>
                <span>{i + 1}</span>
                <div>
                  <h3>{title}</h3>
                  <p>{r.validationRoadmap[key].action}</p>
                  <p>
                    <b>Experiment target</b> · {r.validationRoadmap[key].experimentTarget}
                  </p>
                </div>
              </li>
            ))}
          </ol>
        </section>
        <section className="panel pad verdict" id="verdict">
          <h2>AI verdict</h2>
          <h3>{r.aiVerdict.recommendation}</h3>
          <p>{r.aiVerdict.reasoning}</p>
          <Link className="link" to={toResult(e.id)}>
            Scoring engine · {e.score}/100 · {e.classification}
          </Link>
        </section>
        <section className="panel pad" id="business">
          <h2>Business analysis</h2>
          <p>
            Explore these ideas as research questions. Any competitors mentioned are unverified examples.
          </p>
          {groups.map(([key, title]) => (
            <details key={key}>
              <summary>{title}</summary>
              <p>{r[key]}</p>
            </details>
          ))}
        </section>
        <section className="panel pad" id="swot">
          <h2>SWOT analysis</h2>
          <div className="swot">
            {Object.entries(r.swotAnalysis).map(([key, values]) => (
              <article key={key}>
                <h3>{readable(key)}</h3>
                <Notes items={values} />
              </article>
            ))}
          </div>
        </section>
        <section className="panel pad" id="ratings">
          <h2>Founder rating critique</h2>
          <p>Expand a rating to see how to test it.</p>
          {r.scoringCritique.map((item) => {
            const factor = e.breakdown.find((b) => b.key === item.factor)
            return (
              <details key={item.factor}>
                <summary>
                  {factor?.label ?? item.factor} · {factor?.rating ?? item.founderRating}/10
                </summary>
                <dl className="details">
                  {[
                    ['Available evidence', readable(item.evidenceAvailable)],
                    ['Potential overconfidence', item.potentialOverconfidence],
                    ['Missing information', item.missingInformation],
                    ['How to validate', item.validationMethod],
                  ].map(([title, value]) => (
                    <div key={title}>
                      <dt>{title}</dt>
                      <dd>{value}</dd>
                    </div>
                  ))}
                </dl>
              </details>
            )
          })}
        </section>
        <section className="panel pad" id="sources">
          <h2>Limitations and report details</h2>
          <Notes items={r.limitations} />
          <dl className="details">
            {[
              ['Provider', a.provider],
              ['Model', a.modelName],
              ['Status', readable(a.status)],
              ['Created', dateTime(a.createdAt, true)],
              ['Methodology', e.methodologyVersion],
              ['Prompt', a.promptVersion],
              ['Schema', a.schemaVersion],
              ['Evaluation ID', a.evaluationId],
            ].map(([label, value]) => (
              <div key={label}>
                <dt>{label}</dt>
                <dd>{value}</dd>
              </div>
            ))}
          </dl>
        </section>
        <a className="link" href="#summary">
          Back to summary
        </a>
      </div>
    </>
  )
}
export default function AnalysisPage() {
  const { id = '' } = useParams()
  const evaluation = useEvaluation(id)
  const data = evaluation.data
  return (
    <>
      <Link className="link back" to={toResult(id)}>
        <ArrowLeft />
        Validation report
      </Link>
      {evaluation.isError ? (
        <Failure error={evaluation.error} retry={evaluation.refetch} />
      ) : data ? (
        <AnalysisAction
          key={id}
          id={id}
          render={(analysis, report) => (
            <FullReport evaluation={data} analysis={analysis} report={report} />
          )}
        />
      ) : (
        <Loading />
      )}
    </>
  )
}
