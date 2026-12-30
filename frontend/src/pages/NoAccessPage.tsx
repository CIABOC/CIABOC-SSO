import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { auth } from '../api/endpoints'
import { useAuth } from '../auth/AuthContext'
import { EntryPage } from '../components/EntryPage'
import { useSubmit } from '../lib/hooks'
import { Alert } from '../components/ui'

/** Shown instead of an application the signed-in person was not given access to. */
export function NoAccessPage() {
  const { account, logout } = useAuth()
  const [params] = useSearchParams()
  const { busy, problem, submit } = useSubmit()
  const [application, setApplication] = useState<{ name: string; enabled: boolean } | null>(null)
  const clientId = params.get('app')

  useEffect(() => {
    if (clientId) auth.application(clientId).then(setApplication).catch(() => setApplication(null))
  }, [clientId])

  const name = application?.name ?? 'this application'
  return (
    <EntryPage title={application?.enabled === false ? `${name} is switched off` : `You have no access to ${name}`}>
      <div className="mt-2 space-y-5 text-sm text-ink">
        {application?.enabled === false
          ? <p>An SSO administrator has switched it off for everybody. Ask them when it will be available again.</p>
          : <p>Ask an SSO administrator to give your account{account && <> <strong className="font-semibold">{account.username}</strong></>} access to it.</p>}
        {problem && <Alert tone="error">{problem.message}</Alert>}
        <div className="flex flex-wrap gap-3">
          <Link to="/" className="btn btn-primary">Go to my applications</Link>
          {account && (
            <button type="button" className="btn btn-secondary" disabled={busy} onClick={() => void submit(logout, () => undefined)}>
              Use another account
            </button>
          )}
        </div>
      </div>
    </EntryPage>
  )
}
