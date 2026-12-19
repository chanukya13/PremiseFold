import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, TrendingUp, Target, Info } from 'lucide-react'
import { useEvaluation } from '../api/queries'
import { ProfileChart, Breakdown, ScoreRing } from '../components/Charts'
import { dateTime, Failure, Loading, NewButton, PageHeading } from '../components/Common'
import { Details } from '../features/Profile'
import { AnalysisAction } from '../features/AnalysisAction'

export default function Results() {
  const { id = '' } = useParams()
  const query = useEvaluation(id)
  const data = query.data
  const back = (
    <Link className="link back" to="/history">
      <ArrowLeft />
      Validation history
    </Link>
  )
  if (query.isError)
    return (
      <>
        {back}
        <Failure error={query.error} retry={query.refetch} />
      </>
    )
  if (!data) return <Loading>Loading saved evaluation…</Loading>
  const find = (key: string) => data.breakdown.find((r) => r.key === key)?.label ?? key
  return (
    <>
      {back}
      <PageHeading
        title={data.startupName}
        description={data.industry + ' · ' + data.country + ' · ' + dateTime(data.createdAt, true)}
      />
      <section className="panel pad result-top">
        <div>
          <span className="eyebrow">Validation score</span>
          <div className="result-score">
            <ScoreRing score={data.score} />
            <div>
              <h2>{data.classification}</h2>
              <p>Founder ratings · Methodology {data.methodologyVersion}</p>
            </div>
          </div>
          <div className="best-worst">
            <div>
              <TrendingUp />
              <span>Strongest</span>
              <strong>{find(data.strongestFactor)}</strong>
            </div>
            <div>
              <Target />
              <span>Weakest</span>
              <strong>{find(data.weakestFactor)}</strong>
            </div>
          </div>
        </div>
        <div className="chart-side">
          <ProfileChart rows={data.breakdown} />
          <p>Founder ratings out of 10</p>
        </div>
      </section>
      <div className="notice">
        <Info />
        <p>{data.limitations}</p>
      </div>
      <AnalysisAction key={data.id} id={data.id} />
      <section className="panel pad">
        <div className="panel-top">
          <h2>Score breakdown</h2>
          <Link className="link" to="/methodology">
            Methodology
          </Link>
        </div>
        <p>Points show how much each factor contributed to the total.</p>
        <Breakdown rows={data.breakdown} />
      </section>
      <section className="panel pad">
        <h2>Startup information</h2>
        <Details data={data} />
        <p className="id-text">Evaluation ID · {data.id}</p>
      </section>
      <div className="wizard-foot">
        {back}
        <NewButton />
      </div>
    </>
  )
}
