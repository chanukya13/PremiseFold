import { useState } from 'react'
import { Link } from 'react-router-dom'
import {
  Activity,
  ArrowRight,
  ArrowUpRight,
  BookOpen,
  ChartPie,
  ChevronRight,
  CircleCheck,
  FileCheck2,
  Layers,
  ListChecks,
  Menu,
  Sparkles,
  X,
} from 'lucide-react'
import { browserMode } from '../api/client'
import { useExample, useCriteria } from '../api/queries'
import { Brand, Failure, Loading, StartButton } from '../components/Common'
import { ThemeToggle } from '../components/Preferences'
import { Waves } from '../components/Waves'
import { ScoreRing, ProfileChart } from '../components/Charts'
import { FactorGrid } from '../components/FactorGrid'

function Topbar() {
  const [open, set] = useState(false)
  return (
    <header
      className="topbar"
      onKeyDown={(e) => {
        if (e.key === 'Escape') set(false)
      }}
    >
      <div className="container-x">
        <Brand />
        <nav aria-label="Site" id="site-nav" className={open ? 'open' : ''} onClick={() => set(false)}>
          <a href="#features">Features</a>
          <a href="#how-it-works">How it works</a>
          <Link to="/methodology">Methodology</Link>
          <Link to="/dashboard" className="compact-only">
            Dashboard
          </Link>
        </nav>
        <div className="top-actions">
          <ThemeToggle />
          <Link to="/dashboard" className="dashboard-link">
            Dashboard
          </Link>
          <Link className="btn primary" to="/new">
            Get started <ArrowRight />
          </Link>
          <button
            className="icon-btn compact-only"
            aria-expanded={open}
            aria-controls="site-nav"
            aria-label="Toggle menu"
            onClick={() => set(!open)}
          >
            {open ? <X /> : <Menu />}
          </button>
        </div>
      </div>
    </header>
  )
}
function ExampleCard() {
  const query = useExample()
  const data = query.data
  return (
    <article className="example-card" aria-label="Illustrative validation report">
      {data ? (
        <>
          <div className="example-head">
            <div className="startup-icon">
              <Activity />
            </div>
            <div>
              <h2>{data.startupName}</h2>
              <p>
                {data.industry} · {data.country}
              </p>
            </div>
            <span className="sample-tag">Sample report</span>
          </div>
          <div className="example-viz">
            <div className="sample-score">
              <h3>Validation score</h3>
              <ScoreRing score={data.score} />
              <span className="pill good" title={data.classification}>
                <CircleCheck />
                {data.classification.split(' but ')[0]}
              </span>
            </div>
            <ProfileChart rows={data.breakdown} />
          </div>
          <div className="insight">
            <Sparkles />
            <div>
              <h3>Assumption to test</h3>
              <p>Will small clinics pay a monthly fee to reduce patient wait times?</p>
            </div>
          </div>
        </>
      ) : query.isError ? (
        <Failure error={query.error} retry={query.refetch} />
      ) : (
        <Loading>Loading the sample report…</Loading>
      )}
    </article>
  )
}
const features = [
  [
    ChartPie,
    'Explainable scoring',
    'See how eight founder ratings contribute to a single score. Check where demand and willingness to pay still need evidence.',
  ],
  [
    Sparkles,
    'AI business analysis',
    'Use optional Gemini analysis to explore strengths, weaknesses and threats. Challenge market estimates and look at alternatives your customers already use.',
  ],
  [
    ListChecks,
    'Validation roadmap',
    'Turn your riskiest assumptions into customer interviews, small pilots and pricing tests. Revisit saved reports as you learn.',
  ],
] as const
const steps = [
  ['Describe your idea', 'Identify the customer, problem and business model.'],
  ['Rate eight factors', 'Choose a rating that reflects what you know today.'],
  ['Review your score', 'Trace the result back to every weighted contribution.'],
  ['Challenge your assumptions', 'Use a customer interview or an optional Gemini critique to identify missing evidence.'],
  ['Test with customers', 'Run the suggested experiments before investing more.'],
]
export default function Landing() {
  const rules = useCriteria()
  return (
    <div className="landing">
      <Topbar />
      <main id="main" tabIndex={-1}>
        <section className="hero">
          <Waves />
          <div className="container-x hero-grid">
            <div className="hero-copy">
              <div className="badge">
                <Sparkles /> {browserMode ? 'Startup idea validation' : 'AI-powered startup validation'}
              </div>
              <h1>
                Validate before
                <br />
                <span>you build.</span>
              </h1>
              <p>
                Score your startup idea, uncover risky assumptions, and find out what to test before you
                invest time and money.
              </p>
              <div className="hero-actions">
                <StartButton />
                <Link className="btn secondary big" to="/methodology">
                  <BookOpen /> Explore methodology
                </Link>
              </div>
            </div>
            <ExampleCard />
          </div>
        </section>
        <section id="features" className="section container-x">
          <div className="section-title">
            <span className="eyebrow">Features</span>
            <h2>Know what to test first.</h2>
            <p>
              Before you commit to building, find the gaps between what you believe and what customers
              have shown you.
            </p>
          </div>
          <div className="feature-cards">
            {features.map(([Icon, title, text]) => (
              <article key={title}>
                <div className="glyph">
                  <Icon />
                </div>
                <h3>{title}</h3>
                <p>{text}</p>
              </article>
            ))}
          </div>
        </section>
        <section id="how-it-works" className="tinted">
          <div className="container-x section how">
            <div>
              <span className="eyebrow">How it works</span>
              <h2>From first idea to first experiment.</h2>
              <p>
                Building too soon can hide costly assumptions. Separate what you can score today from
                what you need to ask a buyer tomorrow.
              </p>
              <StartButton />
            </div>
            <ol>
              {steps.map(([title, text], i) => (
                <li key={title}>
                  <span>0{i + 1}</span>
                  <div>
                    <h3>{title}</h3>
                    <p>{text}</p>
                  </div>
                </li>
              ))}
            </ol>
          </div>
        </section>
        <section className="section container-x" id="factors">
          <div className="section-title">
            <span className="eyebrow">Methodology</span>
            <h2>What shapes your score?</h2>
            <p>
              Each factor has a different weight. Your ratings are estimates, and the score cannot
              predict startup success.
            </p>
          </div>
          {rules.data ? (
            <FactorGrid criteria={rules.data} />
          ) : rules.isError ? (
            <Failure error={rules.error} retry={rules.refetch} />
          ) : (
            <Loading />
          )}
          <Link className="link centered" to="/methodology#example">
            See how MediQueue is scored <ChevronRight />
          </Link>
        </section>
        <section className="last-cta">
          <Waves />
          <h2>Ready to test your idea?</h2>
          <StartButton />
        </section>
      </main>
      <footer className="container-x">
        <Brand />
        <div>
          <a href="#features">
            <Layers />
            Features
          </a>
          <Link to="/methodology">
            <FileCheck2 />
            Methodology
          </Link>
          <Link to="/dashboard">
            Dashboard <ArrowUpRight />
          </Link>
        </div>
      </footer>
    </div>
  )
}
