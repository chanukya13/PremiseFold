import { useId } from 'react'

// One set of curves sweeps behind the sample, with its left edge fading below the text.
export function Waves() {
  const id = useId()
  return (
    <svg viewBox="0 0 1500 660" preserveAspectRatio="none" className="wave-art" aria-hidden="true">
      <defs>
        <linearGradient id={id} x1="0" x2="1" y1="0" y2="0">
          <stop stopColor="var(--wave)" stopOpacity=".16" />
          <stop offset=".25" stopColor="var(--wave)" stopOpacity=".28" />
          <stop offset=".53" stopColor="var(--wave)" stopOpacity=".78" />
          <stop offset="1" stopColor="var(--wave)" stopOpacity=".9" />
        </linearGradient>
      </defs>
      <g fill="none" stroke={'url(#' + id + ')'} strokeWidth=".95">
        {Array.from({ length: 42 }, (_, i) => (
          <path
            key={i}
            d={
              'M-20 ' +
              (538 + i * 4.7) +
              ' C 360 ' +
              (850 - i * 6.1) +
              ' 611 ' +
              (465 + i * 2.7) +
              ' 792 ' +
              (410 + i * 5) +
              ' S 1170 ' +
              (625 - i * 7.5) +
              ' 1530 ' +
              (65 + i * 9.4)
            }
          />
        ))}
      </g>
    </svg>
  )
}
