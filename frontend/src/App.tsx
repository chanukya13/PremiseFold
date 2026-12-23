import { lazy, Suspense, useEffect } from 'react'
import { browserMode } from './api/client'
import { Link, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { Loading } from './components/Common'
import Shell from './layouts/Shell'
import Landing from './pages/Landing'
import { Overview, History } from './pages/Dashboard'
import { Methodology, Settings } from './pages/Information'

const Wizard = lazy(() => import('./pages/Wizard'))
const Results = lazy(() => import('./pages/Results'))
const AnalysisPage = lazy(() => import('./pages/AnalysisPage'))

function Navigation() {
  const { pathname, hash } = useLocation()
  useEffect(() => {
    const titles: Record<string, string> = {
      '/': 'Startup validation',
      '/new': 'New validation',
      '/dashboard': 'Overview',
      '/history': 'Validation history',
      '/settings': 'Settings',
      '/methodology': 'Methodology',
    }
    document.title =
      (titles[pathname] ?? (pathname.endsWith('/analysis') ? 'AI analysis' : 'Validation report')) +
      ' | PremiseFold'
    if (hash) {
      const element = document.getElementById(hash.slice(1))
      if (element) element.scrollIntoView()
      else {
        const observer = new MutationObserver(() => {
          const target = document.getElementById(hash.slice(1))
          if (target) {
            target.scrollIntoView()
            observer.disconnect()
          }
        })
        observer.observe(document.body, { childList: true, subtree: true })
        return () => observer.disconnect()
      }
    } else {
      window.scrollTo({ top: 0, behavior: 'instant' })
      document.getElementById('main')?.focus({ preventScroll: true })
    }
  }, [pathname, hash])
  return null
}
export default function App() {
  return (
    <>
      <a href="#main" className="skip">
        Skip to content
      </a>
      <Navigation />
      <Routes>
        <Route path="/" element={<Landing />} />
        {browserMode && <Route path="login" element={<Navigate to="/" replace />} />}
        <Route element={<Shell />}>
          <Route path="dashboard" element={<Overview />} />
          <Route
            path="new"
            element={
              <Suspense fallback={<Loading />}>
                <Wizard />
              </Suspense>
            }
          />
          <Route
            path="evaluations/:id"
            element={
              <Suspense fallback={<Loading />}>
                <Results />
              </Suspense>
            }
          />
          <Route
            path="evaluations/:id/analysis"
            element={
              <Suspense fallback={<Loading />}>
                <AnalysisPage />
              </Suspense>
            }
          />
          <Route path="history" element={<History />} />
          <Route path="methodology" element={<Methodology />} />
          <Route path="settings" element={<Settings />} />
          <Route
            path="*"
            element={
              <div className="empty">
                <h1>Page not found</h1>
                <Link className="link" to="/dashboard">
                  Go to overview
                </Link>
              </div>
            }
          />
        </Route>
      </Routes>
    </>
  )
}
