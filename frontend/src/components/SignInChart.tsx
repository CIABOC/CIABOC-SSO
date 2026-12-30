import { useState, type KeyboardEvent } from 'react'
import { ticksFor } from '../lib/chart'
import { formatDay } from '../lib/format'
import { cn } from './ui'

interface Day {
  date: string
  signIns: number
  failed: number
}

const SERIES = [
  { key: 'signIns', label: 'Sign-ins', color: 'bg-chart-ok' },
  { key: 'failed', label: 'Failed sign-ins', color: 'bg-chart-failed' },
] as const

/** Sign-ins per day as two thin columns. Point at a day, or use the arrow keys, for its figures. */
export function SignInChart({ days }: { days: Day[] }) {
  const [asTable, setAsTable] = useState(false)
  const [active, setActive] = useState<number | null>(null)

  const ticks = ticksFor(Math.max(...days.map((day) => Math.max(day.signIns, day.failed))))
  const top = ticks[ticks.length - 1]

  const onKey = (event: KeyboardEvent) => {
    const move = { ArrowLeft: -1, ArrowRight: 1 }[event.key]
    if (event.key === 'Escape') setActive(null)
    if (!move) return
    event.preventDefault()
    setActive((current) => Math.min(days.length - 1, Math.max(0, (current ?? days.length - 1) + move)))
  }

  return (
    <div>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <ul className="flex flex-wrap gap-4 text-xs text-ink">
          {SERIES.map(({ key, label, color }) => (
            <li key={key} className="flex items-center gap-1.5">
              <span className={cn('h-2.5 w-2.5 rounded-sm', color)} aria-hidden="true" /> {label}
            </li>
          ))}
        </ul>
        <button type="button" className="text-xs font-semibold text-navy-700 hover:underline" onClick={() => setAsTable((v) => !v)}>
          {asTable ? 'Show as chart' : 'Show as table'}
        </button>
      </div>

      {asTable ? (
        <table className="w-full text-sm">
          <thead className="border-b border-line text-left text-xs text-muted">
            <tr>
              <th className="py-2 font-semibold">Day</th>
              {SERIES.map(({ key, label }) => <th key={key} className="py-2 text-right font-semibold">{label}</th>)}
            </tr>
          </thead>
          <tbody className="divide-y divide-line tabular-nums">
            {days.map((day) => (
              <tr key={day.date}>
                <td className="py-1.5">{formatDay(day.date)}</td>
                {SERIES.map(({ key }) => <td key={key} className="py-1.5 text-right">{day[key]}</td>)}
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <div
          role="img"
          tabIndex={0}
          aria-label={`Sign-ins and failed sign-ins per day for the last ${days.length} days. Choose "Show as table" for the figures.`}
          onKeyDown={onKey}
          onFocus={() => setActive((current) => current ?? days.length - 1)}
          onBlur={() => setActive(null)}
          onMouseLeave={() => setActive(null)}
          className="flex gap-3 rounded"
        >
          <div className="relative h-52 w-6 shrink-0 text-right text-xs tabular-nums text-muted">
            {ticks.map((tick) => (
              <span key={tick} className="absolute right-0 translate-y-1/2" style={{ bottom: `${(tick / top) * 100}%` }}>{tick}</span>
            ))}
          </div>
          <div className="min-w-0 flex-1">
            <div className="relative h-52">
              {ticks.map((tick) => (
                <div key={tick} className={cn('absolute inset-x-0 border-t', tick === 0 ? 'border-slate-400' : 'border-line')} style={{ bottom: `${(tick / top) * 100}%` }} />
              ))}
              <div className="absolute inset-0 flex">
                {days.map((day, index) => (
                  <div
                    key={day.date}
                    onMouseEnter={() => setActive(index)}
                    className={cn('relative flex h-full flex-1 items-end justify-center gap-0.5 px-0.5', active === index && 'bg-navy-800/5')}
                  >
                    {SERIES.map(({ key, color }) => (
                      <div key={key} className={cn('w-full max-w-4 rounded-t', color)} style={{ height: `${(day[key] / top) * 100}%` }} />
                    ))}
                    {active === index && <Tooltip day={day} toLeft={index >= days.length / 2} />}
                  </div>
                ))}
              </div>
            </div>
            <div className="mt-2 flex text-xs text-muted">
              {days.map((day, index) => (
                // On narrow screens every second day has room for its label.
                <span key={day.date} className={cn('flex-1 whitespace-nowrap text-center', (days.length - 1 - index) % 2 === 1 && 'max-lg:invisible')}>
                  {formatDay(day.date, true)}
                </span>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

function Tooltip({ day, toLeft }: { day: Day; toLeft: boolean }) {
  return (
    <div className={cn('pointer-events-none absolute top-2 z-10 w-44 rounded-lg border border-line bg-white p-3 text-xs shadow-lg', toLeft ? 'right-full mr-1' : 'left-full ml-1')}>
      <p className="font-semibold text-navy-900">{formatDay(day.date)}</p>
      {SERIES.map(({ key, label, color }) => (
        <p key={key} className="mt-1.5 flex items-center gap-1.5 text-ink">
          <span className={cn('h-2.5 w-2.5 rounded-sm', color)} aria-hidden="true" />
          {label}
          <span className="ml-auto font-semibold tabular-nums">{day[key]}</span>
        </p>
      ))}
    </div>
  )
}
