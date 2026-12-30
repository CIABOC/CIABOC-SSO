import { Link } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { EntryPage } from '../components/EntryPage'
import { Alert, Spinner } from '../components/ui'
import { useSubmit } from '../lib/hooks'

/** The end of a session. An application that could not prove whose sign-out it asks for leads here too: then we ask. */
export function SignedOutPage() {
  const { account, logout } = useAuth()
  const { busy, problem, submit } = useSubmit()

  if (!account) {
    return (
      <EntryPage title="You are signed out" intro="You have been signed out of the SSO and of the applications you had open.">
        <Link to="/login" className="btn btn-primary mt-6 w-full py-3">Sign in again</Link>
      </EntryPage>
    )
  }
  return (
    <EntryPage title="Sign out?" intro={`You are still signed in as ${account.fullName}. Signing out also closes the applications you have open.`}>
      {problem && <Alert tone="error" className="mt-5">{problem.message}</Alert>}
      <div className="mt-6 flex flex-wrap gap-3">
        <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void submit(logout, () => undefined)}>
          {busy && <Spinner />} Sign out
        </button>
        <Link to="/" className="btn btn-secondary">Stay signed in</Link>
      </div>
    </EntryPage>
  )
}
