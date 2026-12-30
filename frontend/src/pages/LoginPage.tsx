import { LogIn } from 'lucide-react'
import { useEffect, useState, type FormEvent } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { auth } from '../api/endpoints'
import { useAuth } from '../auth/AuthContext'
import { EntryPage } from '../components/EntryPage'
import { PasswordField, TextField } from '../components/forms'
import { Alert, Loading, Spinner } from '../components/ui'
import { browser, clientIdOf, safeContinue, startPage } from '../lib/continueTo'
import { useSubmit } from '../lib/hooks'

/** Sign-in for everything. With ?continue=, the person came from an application and goes back to it afterwards. */
export function LoginPage() {
  const { account } = useAuth()
  const { search, state } = useLocation()
  const target = safeContinue(search)

  if (!account) return <SignInForm clientId={target && clientIdOf(target)} />
  if (account.mustChangePassword) return <Navigate to={{ pathname: '/change-password', search: target ? search : '' }} replace />
  if (target) return <Leaving to={target} />
  return <Navigate to={startPage(account, (state as { from?: string } | null)?.from)} replace />
}

/** Hands the browser over to an address outside these pages. */
export function Leaving({ to }: { to: string }) {
  useEffect(() => browser.goTo(to), [to])
  return (
    <EntryPage title="Opening the application">
      <Loading />
    </EntryPage>
  )
}

function SignInForm({ clientId }: { clientId: string | null }) {
  const { login, sessionEnded } = useAuth()
  const { busy, problem, setProblem, submit } = useSubmit()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [application, setApplication] = useState<string | null>(null)

  useEffect(() => {
    if (!clientId) return
    // Only for the sentence above the form, so signing in must work without it.
    auth.application(clientId).then((found) => setApplication(found.name)).catch(() => setApplication(null))
  }, [clientId])

  const signIn = (event: FormEvent) => {
    event.preventDefault()
    if (!username.trim() || !password) {
      setProblem({ status: null, message: 'Enter your username and password.', fields: {} })
      return
    }
    void submit(() => login(username.trim(), password).catch((error: unknown) => {
      setPassword('')
      throw error
    }), () => undefined)
  }

  return (
    <EntryPage
      title="Sign in"
      intro={application ? <>to continue to <strong className="font-semibold text-ink">{application}</strong></> : 'One account for all CIABOC applications.'}
    >
      {problem ? (
        <Alert tone="error" className="mt-5">{problem.message}</Alert>
      ) : (
        sessionEnded && <Alert tone="warning" className="mt-5">Your session has ended. Please sign in again.</Alert>
      )}
      <form onSubmit={signIn} className="mt-6 space-y-5" noValidate>
        <TextField id="username" label="Username" required autoComplete="username" autoCapitalize="none" spellCheck={false} autoFocus
          value={username} onChange={setUsername} disabled={busy} />
        <PasswordField id="password" label="Password" required autoComplete="current-password"
          value={password} onChange={setPassword} disabled={busy} />
        <button type="submit" className="btn btn-primary w-full py-3 text-[15px]" disabled={busy}>
          {busy ? <Spinner /> : <LogIn className="h-4 w-4" aria-hidden="true" />}
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
      <p className="mt-5 text-xs text-muted">Forgotten your password? Ask an SSO administrator for a new one.</p>
    </EntryPage>
  )
}
