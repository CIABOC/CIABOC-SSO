import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { EntryPage } from '../components/EntryPage'
import { PasswordForm } from '../components/PasswordForm'
import { safeContinue, startPage } from '../lib/continueTo'
import { Leaving } from './LoginPage'

/** The first sign-in with a temporary password ends up here and goes nowhere else until it is replaced. */
export function ChangePasswordPage() {
  const { account, refresh } = useAuth()
  const { search } = useLocation()
  const target = safeContinue(search)

  if (!account) return <Navigate to={{ pathname: '/login', search: target ? search : '' }} replace />
  if (!account.mustChangePassword) return target ? <Leaving to={target} /> : <Navigate to={startPage(account)} replace />
  return (
    <EntryPage title="Choose your own password" intro={`Welcome, ${account.fullName}. You signed in with a temporary password; replace it to continue.`}>
      <div className="mt-6">
        <PasswordForm askCurrent={false} button="Save and continue" onDone={() => void refresh()} />
      </div>
    </EntryPage>
  )
}
