import { Navigate, Outlet, useLocation } from 'react-router-dom'
import type { SsoPermission } from '../api/types'
import { useAuth } from './AuthContext'

/*
 * These decide only which page is shown. The backend checks every request again, so nothing depends on them for
 * security.
 */

export function RequireAccount() {
  const { account } = useAuth()
  const { pathname, search } = useLocation()
  if (!account) return <Navigate to="/login" replace state={{ from: pathname + search }} />
  if (account.mustChangePassword) return <Navigate to="/change-password" replace />
  return <Outlet />
}

export function RequirePermission({ anyOf }: { anyOf: SsoPermission[] }) {
  const { may } = useAuth()
  return anyOf.some(may) ? <Outlet /> : <Navigate to="/" replace />
}
