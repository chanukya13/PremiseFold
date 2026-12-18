import { useEffect, useRef } from 'react'
import {
  Target,
  ChartNoAxesCombined,
  Wallet,
  Layers,
  CodeXml,
  BriefcaseBusiness,
  Users,
  Flag,
} from 'lucide-react'
import type { Criteria } from '../api/contracts'
import { guide } from '../features/factors'

const icons = [Target, ChartNoAxesCombined, Wallet, Layers, CodeXml, BriefcaseBusiness, Users, Flag]
export function FactorGrid({ criteria }: { criteria: Criteria }) {
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => {
    const el = ref.current
    if (!el || !('IntersectionObserver' in window)) return
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting) {
        el.classList.add('reveal')
        observer.disconnect()
      }
    })
    observer.observe(el)
    return () => observer.disconnect()
  }, [])
  return (
    <div className="factor-grid" ref={ref}>
      {criteria.factors.map((factor, i) => {
        const Icon = icons[i]
        return (
          <article key={factor.key} style={{ animationDelay: i * 50 + 'ms' }}>
            <div className="flex justify-between items-center">
              <Icon />
              <strong>{factor.weight}%</strong>
            </div>
            <h3>{factor.label}</h3>
            <p>{guide[factor.key]?.question}</p>
          </article>
        )
      })}
    </div>
  )
}
