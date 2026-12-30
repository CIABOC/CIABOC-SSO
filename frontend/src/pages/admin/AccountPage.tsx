import { Activity, CircleCheck, CirclePower, KeyRound, LayoutGrid, LockKeyholeOpen, LogOut, UserRound } from 'lucide-react'
import { useCallback, useState, type ReactNode } from 'react'
import { useParams } from 'react-router-dom'
import { accounts, audit, catalog } from '../../api/endpoints'
import type { Account, CatalogEntry } from '../../api/types'
import { useAuth } from '../../auth/AuthContext'
import { AccessEditor } from '../../components/AccessEditor'
import { AccountState, DetailsFields, TemporaryPasswordDialog } from '../../components/AccountParts'
import { ActivityTable } from '../../components/ActivityTable'
import { AppIcon } from '../../components/AppIcon'
import { ConfirmDialog } from '../../components/dialogs'
import { useToast } from '../../components/Toast'
import { Alert, DetailItem, Empty, Loading, LoadProblem, PageHeader, SectionTitle, Spinner } from '../../components/ui'
import { permissionNames, requestsOf, sameAccess, withoutRole } from '../../lib/access'
import { formatDateTime } from '../../lib/format'
import { useLoad, useSubmit } from '../../lib/hooks'

/** One person: details, access, password and state. */
export function AccountPage() {
  const { id = '' } = useParams()
  const { account: me, may } = useAuth()
  const { data: account, setData: setAccount, problem, reload } = useLoad(useCallback(() => accounts.get(id), [id]))
  const { data: applications, problem: catalogProblem, reload: reloadCatalog } = useLoad(catalog)

  if (problem && !account) return <LoadProblem problem={problem} onRetry={() => void reload()} />
  if (catalogProblem && !applications) return <LoadProblem problem={catalogProblem} onRetry={() => void reloadCatalog()} />
  if (!account || !applications) return <Loading />

  const isMe = account.id === me?.id
  const managesSso = account.access.some((one) => applications.find(({ id: appId }) => appId === one.applicationId)?.builtIn)
  const protectedFromMe = managesSso && !may('administrators.manage')
  const editable = may('accounts.manage') && !protectedFromMe

  return (
    <>
      <PageHeader
        back={{ to: '/admin/accounts', label: 'Accounts' }}
        title={<span className="flex flex-wrap items-center gap-3">{account.fullName} <AccountState account={account} /></span>}
        intro={isMe ? `${account.username} (this is you)` : account.username}
        actions={editable && <Actions account={account} isMe={isMe} onChange={setAccount} />}
      />
      {may('accounts.manage') && protectedFromMe && (
        <Alert tone="info" className="mb-6">This person has access to the SSO itself. Only an administrator can change this account.</Alert>
      )}

      <section className="card mb-6 p-6">
        <SectionTitle icon={UserRound}>Person</SectionTitle>
        {editable ? <DetailsForm key={account.id} account={account} onSaved={setAccount} /> : (
          <dl className="grid gap-5 sm:grid-cols-3">
            <DetailItem label="Full name">{account.fullName}</DetailItem>
            <DetailItem label="Username">{account.username}</DetailItem>
            <DetailItem label="Email">{account.email ?? 'Not entered'}</DetailItem>
          </dl>
        )}
        <dl className="mt-6 grid gap-5 border-t border-line pt-5 sm:grid-cols-3">
          <DetailItem label="Last sign-in">{formatDateTime(account.lastSignInAt)}</DetailItem>
          <DetailItem label="Account created">{formatDateTime(account.createdAt)}</DetailItem>
        </dl>
      </section>

      <section className="card mb-6 p-6">
        <SectionTitle icon={LayoutGrid} note={editable && 'When you change the access to an application, the person is signed out of it and gets the new role at the next sign-in.'}>
          Applications, roles and permissions
        </SectionTitle>
        {editable
          ? <AccessForm key={account.id} account={account} applications={applications} isMe={isMe} onSaved={setAccount} />
          : <AccessList account={account} applications={applications} />}
      </section>

      {may('audit.view') && <RecentActivity account={account} />}
    </>
  )
}

function DetailsForm({ account, onSaved }: { account: Account; onSaved: (account: Account) => void }) {
  const notify = useToast()
  const { busy, problem, submit } = useSubmit()
  const saved = { username: account.username, fullName: account.fullName, email: account.email ?? '' }
  const [details, setDetails] = useState(saved)
  const changed = JSON.stringify(details) !== JSON.stringify(saved)

  return (
    <form
      noValidate
      onSubmit={(event) => {
        event.preventDefault()
        void submit(() => accounts.update(account.id, details), (updated) => {
          onSaved(updated)
          setDetails({ username: updated.username, fullName: updated.fullName, email: updated.email ?? '' })
          notify('The details were saved.')
        })
      }}
    >
      <DetailsFields value={details} onChange={setDetails} errors={problem?.fields ?? {}} />
      {problem && <Alert tone="error" className="mt-5">{problem.message}</Alert>}
      <SaveBar busy={busy} changed={changed} onUndo={() => setDetails(saved)}>Save details</SaveBar>
    </form>
  )
}

function AccessForm({ account, applications, isMe, onSaved }: {
  account: Account
  applications: CatalogEntry[]
  isMe: boolean
  onSaved: (account: Account) => void
}) {
  const { may } = useAuth()
  const notify = useToast()
  const { busy, problem, setProblem, submit } = useSubmit()
  const saved = requestsOf(account.access)
  const [access, setAccess] = useState(saved)
  const [showMissing, setShowMissing] = useState(false)

  const save = () => {
    if (withoutRole(access)) {
      setShowMissing(true)
      setProblem({ status: null, message: 'Choose a role in every application you switched on.', fields: {} })
      return
    }
    void submit(() => accounts.changeAccess(account.id, access), (updated) => {
      onSaved(updated)
      setAccess(requestsOf(updated.access))
      setShowMissing(false)
      notify('The access was saved.')
    })
  }

  return (
    <form
      noValidate
      onSubmit={(event) => {
        event.preventDefault()
        save()
      }}
    >
      {isMe && may('administrators.manage') && (
        <Alert tone="info" className="mb-5">Your own access to the SSO can only be changed by another administrator.</Alert>
      )}
      <AccessEditor
        catalog={applications.filter((application) => !application.builtIn || may('administrators.manage'))}
        value={access}
        onChange={setAccess}
        isLocked={(application) => application.builtIn && isMe}
        showMissing={showMissing}
      />
      {problem && <Alert tone="error" className="mt-5">{problem.message}</Alert>}
      <SaveBar busy={busy} changed={!sameAccess(access, saved)} onUndo={() => { setAccess(saved); setProblem(null) }}>Save access</SaveBar>
    </form>
  )
}

function SaveBar({ busy, changed, onUndo, children }: { busy: boolean; changed: boolean; onUndo: () => void; children: ReactNode }) {
  return (
    <div className="mt-5 flex flex-wrap items-center justify-end gap-3">
      {changed && <button type="button" className="btn btn-secondary" onClick={onUndo}>Undo changes</button>}
      <button type="submit" className="btn btn-primary" disabled={busy || !changed}>{busy && <Spinner />} {children}</button>
    </div>
  )
}

function AccessList({ account, applications }: { account: Account; applications: CatalogEntry[] }) {
  if (account.access.length === 0) return <Empty title="This person cannot open any application yet" />
  return (
    <ul className="divide-y divide-line">
      {account.access.map((one) => {
        const application = applications.find(({ id }) => id === one.applicationId)
        return (
          <li key={one.applicationId} className="flex items-start gap-4 py-4 first:pt-0 last:pb-0">
            <AppIcon name={one.icon} />
            <div className="min-w-0 text-sm">
              <p className="font-semibold text-ink">{one.applicationName}</p>
              <p className="text-ink">{one.roleName}</p>
              {application && <p className="mt-0.5 text-xs text-muted">{permissionNames(one, application).join(', ')}</p>}
            </div>
          </li>
        )
      })}
    </ul>
  )
}

type Question = 'reset' | 'sign-out' | 'disable'

function Actions({ account, isMe, onChange }: { account: Account; isMe: boolean; onChange: (account: Account) => void }) {
  const notify = useToast()
  const { busy, problem, submit } = useSubmit()
  const [question, setQuestion] = useState<Question | null>(null)
  const [password, setPassword] = useState<string | null>(null)
  const close = () => setQuestion(null)

  return (
    <>
      {problem && <Alert tone="error" className="w-full">{problem.message}</Alert>}
      {account.locked && (
        <button type="button" className="btn btn-secondary" disabled={busy} onClick={() => void submit(() => accounts.unlock(account.id), (updated) => {
          onChange(updated)
          notify('The account was unlocked.')
        })}>
          <LockKeyholeOpen className="h-4 w-4" aria-hidden="true" /> Unlock
        </button>
      )}
      {!isMe && (
        <button type="button" className="btn btn-secondary" onClick={() => setQuestion('reset')}>
          <KeyRound className="h-4 w-4" aria-hidden="true" /> Reset password
        </button>
      )}
      {account.enabled && (
        <button type="button" className="btn btn-secondary" onClick={() => setQuestion('sign-out')}>
          <LogOut className="h-4 w-4" aria-hidden="true" /> Sign out everywhere
        </button>
      )}
      {!isMe && (account.enabled ? (
        <button type="button" className="btn btn-secondary text-red-700" onClick={() => setQuestion('disable')}>
          <CirclePower className="h-4 w-4" aria-hidden="true" /> Switch off
        </button>
      ) : (
        <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void submit(() => accounts.setEnabled(account.id, true), (updated) => {
          onChange(updated)
          notify('The account was switched on.')
        })}>
          <CircleCheck className="h-4 w-4" aria-hidden="true" /> Switch on
        </button>
      ))}

      {question === 'reset' && (
        <ConfirmDialog title="Reset the password?" confirm="Reset password" onClose={close}
          action={() => accounts.resetPassword(account.id)}
          onDone={(temporaryPassword) => {
            close()
            setPassword(temporaryPassword)
          }}
        >
          <p>{account.fullName} gets a new temporary password, which is shown to you next. The old one stops working.</p>
          <p>They are signed out of the SSO and of every application.</p>
        </ConfirmDialog>
      )}
      {question === 'sign-out' && (
        <ConfirmDialog title="Sign out everywhere?" confirm="Sign out" onClose={close}
          action={() => accounts.signOut(account.id)}
          onDone={() => {
            close()
            notify(`${account.fullName} was signed out everywhere.`)
          }}
        >
          <p>{isMe ? 'You are' : `${account.fullName} is`} signed out of the SSO and of every application, on all computers. The account stays active.</p>
        </ConfirmDialog>
      )}
      {question === 'disable' && (
        <ConfirmDialog title="Switch this account off?" confirm="Switch off" danger onClose={close}
          action={() => accounts.setEnabled(account.id, false)}
          onDone={(updated) => {
            close()
            onChange(updated)
            notify('The account was switched off.')
          }}
        >
          <p>{account.fullName} is signed out everywhere and cannot sign in any more. Nothing is deleted, and you can switch the account on again.</p>
        </ConfirmDialog>
      )}
      {password && (
        <TemporaryPasswordDialog fullName={account.fullName} username={account.username} password={password}
          onClose={() => {
            setPassword(null)
            void accounts.get(account.id).then(onChange).catch(() => undefined)
          }}
        />
      )}
    </>
  )
}

function RecentActivity({ account }: { account: Account }) {
  const { data } = useLoad(useCallback(
    () => audit({ kind: 'ALL', search: '', from: '', to: '', accountId: account.id, size: 10 }),
    // Any saved change creates a new object, and with it a new entry to show.
    [account],
  ))
  return (
    <section className="card overflow-hidden">
      <div className="px-6 pt-6"><SectionTitle icon={Activity}>Latest activity</SectionTitle></div>
      {data && (data.entries.length > 0 ? <ActivityTable entries={data.entries} withAddress /> : <Empty title="Nothing recorded yet" />)}
    </section>
  )
}
