import { useCallback, useState } from 'react'
import { audit } from '../../api/endpoints'
import type { AuditKind } from '../../api/types'
import { ActivityTable } from '../../components/ActivityTable'
import { FilterSelect, SearchBox } from '../../components/forms'
import { Alert, Empty, Loading, LoadProblem, PageHeader, Spinner } from '../../components/ui'
import { useLoad, useSettled, useSubmit } from '../../lib/hooks'

const KINDS: Record<AuditKind, string> = {
  ALL: 'Everything',
  SIGN_INS: 'Sign-ins',
  CHANGES: 'Changes by administrators',
  PROBLEMS: 'Problems only',
}

/** Who signed in and who changed what. Entries cannot be edited or deleted. */
export function ActivityPage() {
  const [kind, setKind] = useState<AuditKind>('ALL')
  const [search, setSearch] = useState('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const text = useSettled(search)
  const { data, setData, problem, reload } = useLoad(useCallback(() => audit({ kind, search: text, from, to }), [kind, text, from, to]))
  const { busy, problem: moreProblem, submit } = useSubmit()

  const showMore = (shown: NonNullable<typeof data>) =>
    submit(() => audit({ kind, search: text, from, to, before: shown.entries[shown.entries.length - 1].id }), (older) =>
      // Unless the filters were changed in the meantime
      setData((current) => (current === shown ? { entries: [...shown.entries, ...older.entries], more: older.more } : current)))

  return (
    <>
      <PageHeader title="Activity log" intro="Who signed in, and who changed what. Entries cannot be edited or deleted." />
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <SearchBox value={search} onChange={setSearch} placeholder="Search name, application or address" />
        <FilterSelect label="Kind" value={kind} onChange={(value) => setKind(value as AuditKind)}>
          {Object.entries(KINDS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </FilterSelect>
        <DateFilter label="From" value={from} max={to} onChange={setFrom} />
        <DateFilter label="To" value={to} min={from} onChange={setTo} />
      </div>

      {problem ? <LoadProblem problem={problem} onRetry={() => void reload()} /> : !data ? <Loading /> : (
        <>
          <div className="card overflow-hidden">
            {data.entries.length === 0
              ? <Empty title="Nothing matches">Change the search or the filters.</Empty>
              : <ActivityTable entries={data.entries} withAddress />}
          </div>
          {moreProblem && <Alert tone="error" className="mt-4">{moreProblem.message}</Alert>}
          {data.more && (
            <div className="mt-4 text-center">
              <button type="button" className="btn btn-secondary" disabled={busy} onClick={() => void showMore(data)}>
                {busy && <Spinner />} Show older entries
              </button>
            </div>
          )}
        </>
      )}
    </>
  )
}

function DateFilter({ label, ...input }: { label: string; value: string; min?: string; max?: string; onChange: (value: string) => void }) {
  return (
    <label className="flex items-center gap-2 text-sm text-muted">
      {label}
      <input type="date" className="input w-auto py-2 text-sm" {...input} onChange={(e) => input.onChange(e.target.value)} />
    </label>
  )
}
