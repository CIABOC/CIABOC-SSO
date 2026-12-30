import { CircleHelp } from 'lucide-react'
import { Link } from 'react-router-dom'
import type { AuditEntry } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { ACTIVITY } from '../lib/activity'
import { formatDateTime } from '../lib/format'
import { cn } from './ui'

/** Entries of the activity log, newest first. */
export function ActivityTable({ entries, withAddress }: { entries: AuditEntry[]; withAddress?: boolean }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[640px]">
        <thead className="border-b border-line bg-page/60">
          <tr>
            <th className="th">Time</th>
            <th className="th">What happened</th>
            <th className="th">Who</th>
            <th className="th">Details</th>
            {withAddress && <th className="th">Address</th>}
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {entries.map((entry) => {
            const { label, icon: Icon, problem } = ACTIVITY[entry.action] ?? { label: entry.action, icon: CircleHelp }
            return (
              <tr key={entry.id}>
                <td className="td whitespace-nowrap text-muted">{formatDateTime(entry.occurredAt)}</td>
                <td className={cn('td whitespace-nowrap font-medium', problem ? 'text-red-800' : 'text-ink')}>
                  <Icon className={cn('mr-2 inline h-4 w-4 align-[-3px]', problem ? 'text-red-700' : 'text-navy-700')} aria-hidden="true" />
                  {label}
                </td>
                <td className="td"><Who entry={entry} /></td>
                <td className="td max-w-xl break-words text-muted">
                  {[entry.applicationName, entry.detail].filter(Boolean).join(': ') || '–'}
                </td>
                {withAddress && <td className="td whitespace-nowrap text-muted">{entry.ipAddress ?? '–'}</td>}
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}

/** The account it is about and, when somebody else did it, who that was. */
function Who({ entry }: { entry: AuditEntry }) {
  const about = <Person id={entry.accountId} name={entry.accountName} />
  const by = <Person id={entry.actorId} name={entry.actorName} />
  if (!entry.accountName) return entry.actorName ? by : <span className="text-muted">Unknown</span>
  if (!entry.actorName || entry.actorId === entry.accountId) return about
  return <>{about} <span className="whitespace-nowrap text-xs text-muted">by {by}</span></>
}

function Person({ id, name }: { id: string | null; name: string | null }) {
  const { may } = useAuth()
  return id && may('accounts.view')
    ? <Link to={`/admin/accounts/${id}`} className="font-medium text-navy-800 hover:underline">{name}</Link>
    : <>{name}</>
}
