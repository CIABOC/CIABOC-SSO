import { BrowserRouter, Route, Routes } from 'react-router-dom'
import { AuthProvider, useAuth } from './auth/AuthContext'
import { RequireAccount, RequirePermission } from './auth/guards'
import { AppShell } from './components/AppShell'
import { ToastProvider } from './components/Toast'
import { Loading, LoadProblem } from './components/ui'
import { AccountPage } from './pages/admin/AccountPage'
import { AccountsPage } from './pages/admin/AccountsPage'
import { ActivityPage } from './pages/admin/ActivityPage'
import { AdminLayout, AdminStart } from './pages/admin/AdminLayout'
import { ApplicationPage } from './pages/admin/ApplicationPage'
import { ApplicationsPage } from './pages/admin/ApplicationsPage'
import { NewAccountPage } from './pages/admin/NewAccountPage'
import { NewApplicationPage } from './pages/admin/NewApplicationPage'
import { OverviewPage } from './pages/admin/OverviewPage'
import { ChangePasswordPage } from './pages/ChangePasswordPage'
import { LoginPage } from './pages/LoginPage'
import { MyAccountPage } from './pages/MyAccountPage'
import { NoAccessPage } from './pages/NoAccessPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { PortalPage } from './pages/PortalPage'
import { SignedOutPage } from './pages/SignedOutPage'

export function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <ToastProvider>
          <Pages />
        </ToastProvider>
      </AuthProvider>
    </BrowserRouter>
  )
}

/** The backend must know these addresses too, see PagesConfig.java. */
function Pages() {
  const { status, refresh } = useAuth()
  if (status === 'loading') return <Loading />
  if (status === 'unreachable') {
    return <LoadProblem problem={{ status: null, message: 'The SSO server cannot be reached. Check the network connection.', fields: {} }} onRetry={() => void refresh()} />
  }
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/change-password" element={<ChangePasswordPage />} />
      <Route path="/no-access" element={<NoAccessPage />} />
      <Route path="/signed-out" element={<SignedOutPage />} />

      <Route element={<RequireAccount />}>
        <Route element={<AppShell />}>
          <Route index element={<PortalPage />} />
          <Route path="account" element={<MyAccountPage />} />

          <Route path="admin" element={<AdminLayout />}>
            <Route index element={<AdminStart />} />
            <Route element={<RequirePermission anyOf={['accounts.view']} />}>
              <Route path="overview" element={<OverviewPage />} />
              <Route path="accounts" element={<AccountsPage />} />
              <Route path="accounts/:id" element={<AccountPage />} />
            </Route>
            <Route element={<RequirePermission anyOf={['accounts.manage']} />}>
              <Route path="accounts/new" element={<NewAccountPage />} />
            </Route>
            <Route element={<RequirePermission anyOf={['applications.manage', 'administrators.manage']} />}>
              <Route path="applications" element={<ApplicationsPage />} />
              <Route path="applications/:id" element={<ApplicationPage />} />
            </Route>
            <Route element={<RequirePermission anyOf={['applications.manage']} />}>
              <Route path="applications/new" element={<NewApplicationPage />} />
            </Route>
            <Route element={<RequirePermission anyOf={['audit.view']} />}>
              <Route path="activity" element={<ActivityPage />} />
            </Route>
          </Route>
        </Route>
      </Route>

      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}
