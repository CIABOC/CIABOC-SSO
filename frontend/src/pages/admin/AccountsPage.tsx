import { ChevronLeft, ChevronRight, UserPlus } from 'lucide-react'
import { useCallback } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { accounts, catalog } from '../../api/endpoints'
import type { Account, AccountStatus } from '../../api/types'
import { useAuth } from '../../auth/AuthContext'
import { AccountState } from '../../components/AccountParts'
import { FilterSelect, SearchBox } from '../../components/forms'
import { Empty, Loading, LoadProblem, PageHeader } from '../../components/ui'
import { formatDateTime, plural } from '../../lib/format'
import { useLoad, useSettled } from '../../lib/hooks'

const PAGE_SIZE = 20
const STATUSES: Record<AccountStatus, string> = {
  ALL: 'All accounts',
  ACTIVE: 'Active',
  DISABLED: 'Switched off',
  LOCKED: 'Locked',
  NEVER_SIGNED_IN: 'Never signed in',
}

const read = (params: URLSearchParams) => ({
  search: params.get('search') ?? '',
  status: ((params.get('status') ?? '') in STATUSES ? params.get('status') : 'ALL') as AccountStatus,
  applicationId: params.get('application') ?? '',
  page: Math.max(1, Number(params.get('page')) || 1),
})

/** Everybody with an account. The filters are kept in the address, so going back returns to the same list. */
export function AccountsPage() {
  const { may } = useAuth()
  const [params, setParams] = useSearchParams()
  const filter = read(params)
  const query = useSettled(params.toString())
  const load = useCallback(() => {
    const { page, ...rest } = read(new URLSearchParams(query))
    return accounts.list({ ...rest, page: page - 1, size: PAGE_SIZE })
  }, [query])
  const { data, problem, reload } = useLoad(load)
  const { data: applications } = useLoad(catalog)

  const set = (name: string, value: string) => setParams((current) => {
    const next = new URLSearchParams(current)
    if (value) next.set(name, value)
    else next.delete(name)
    if (name !== 'page') next.delete('page')
    return next
  }, { replace: true })

  const pages = Math.max(1, Math.ceil((data?.total ?? 0) / PAGE_SIZE))
  return (
    <>
      <PageHeader
        title="Accounts"
        intro="Every person signs in with one account. Here you decide which applications they can open, and as what."
        actions={may('accounts.manage') && (
          <Link to="/admin/accounts/new" className="btn btn-primary"><UserPlus className="h-4 w-4" aria-hidden="true" /> New account</Link>
        )}
      />
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <SearchBox value={filter.search} onChange={(value) => set('search', value)} placeholder="Search name, username or email" />
        <FilterSelect label="Status" value={filter.status} onChange={(value) => set('status', value === 'ALL' ? '' : value)}>
          {Object.entries(STATUSES).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </FilterSelect>
        <FilterSelect label="Application" value={filter.applicationId} onChange={(value) => set('application', value)}>
          <option value="">Any application</option>
          {applications?.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
        </FilterSelect>
        {data && <p className="text-sm text-muted sm:ml-auto">{plural(data.total, 'account')}</p>}
      </div>

      {problem && !data ? <LoadProblem problem={problem} onRetry={() => void reload()} /> : !data ? <Loading /> : (
        <div className="card overflow-hidden">
          {data.accounts.length === 0
            ? <Empty title="No account matches">Change the search or the filters.</Empty>
            : <AccountsTable accounts={data.accounts} />}
        </div>
      )}

      {pages > 1 && (
        <nav className="mt-4 flex items-center justify-end gap-3 text-sm" aria-label="Pages">
          <button type="button" className="btn btn-secondary btn-small" disabled={filter.page <= 1} onClick={() => set('page', String(filter.page - 1))}>
            <ChevronLeft className="h-4 w-4" aria-hidden="true" /> Previous
          </button>
          <span className="text-muted">Page {filter.page} of {pages}</span>
          <button type="button" className="btn btn-secondary btn-small" disabled={filter.page >= pages} onClick={() => set('page', String(filter.page + 1))}>
            Next <ChevronRight className="h-4 w-4" aria-hidden="true" />
          </button>
        </nav>
      )}
    </>
  )
}

function AccountsTable({ accounts }: { accounts: Account[] }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[760px]">
        <thead className="border-b border-line bg-page/60">
          <tr>
            <th className="th">Name</th>
            <th className="th">Can open</th>
            <th className="th">Status</th>
            <th className="th">Last sign-in</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {accounts.map((account) => (
            <tr key={account.id} className="relative transition-colors hover:bg-soft-50/60">
              <td className="td">
                {/* The link covers the whole row */}
                <Link to={`/admin/accounts/${account.id}`} className="font-semibold text-navy-900 after:absolute after:inset-0">{account.fullName}</Link>
                <p className="text-xs text-muted">{account.username}{account.email && ` · ${account.email}`}</p>
              </td>
              <td className="td">
                {account.access.length === 0 ? <span className="text-muted">Nothing yet</span> : (
                  <ul className="space-y-0.5">
                    {account.access.map((one) => (
                      <li key={one.applicationId}>
                        {one.applicationName} <span className="text-muted">as {one.roleName}{one.extraPermissionIds.length > 0 && ` + ${one.extraPermissionIds.length}`}</span>
                      </li>
                    ))}
                  </ul>
                )}
              </td>
              <td className="td"><AccountState account={account} /></td>
              <td className="td whitespace-nowrap text-muted">{formatDateTime(account.lastSignInAt)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
