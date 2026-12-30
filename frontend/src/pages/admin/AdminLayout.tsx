import { ChartColumn, LayoutGrid, ScrollText, Users } from 'lucide-react'
import { Navigate, NavLink, Outlet } from 'react-router-dom'
import type { SsoPermission } from '../../api/types'
import { useAuth } from '../../auth/AuthContext'
import { cn } from '../../components/ui'

const SECTIONS: { to: string; label: string; icon: typeof Users; anyOf: SsoPermission[] }[] = [
  { to: '/admin/overview', label: 'Overview', icon: ChartColumn, anyOf: ['accounts.view'] },
  { to: '/admin/accounts', label: 'Accounts', icon: Users, anyOf: ['accounts.view'] },
  { to: '/admin/applications', label: 'Applications and roles', icon: LayoutGrid, anyOf: ['applications.manage', 'administrators.manage'] },
  { to: '/admin/activity', label: 'Activity log', icon: ScrollText, anyOf: ['audit.view'] },
]

function useSections() {
  const { may } = useAuth()
  return SECTIONS.filter((section) => section.anyOf.some(may))
}

/** Tabs of the administration area; everybody sees only the sections their SSO role opens. */
export function AdminLayout() {
  const sections = useSections()
  return (
    <>
      <nav className="-mt-2 mb-7 flex gap-1 overflow-x-auto border-b border-line" aria-label="Administration">
        {sections.map(({ to, label, icon: Icon }) => (
          <NavLink
            key={to}
            to={to}
            className={({ isActive }) =>
              cn(
                'flex shrink-0 items-center gap-2 border-b-[3px] px-4 py-2.5 text-sm font-medium transition-colors',
                isActive ? 'border-gold-500 text-navy-900' : 'border-transparent text-muted hover:text-navy-800',
              )
            }
          >
            <Icon className="h-4 w-4" aria-hidden="true" />
            {label}
          </NavLink>
        ))}
      </nav>
      <Outlet />
    </>
  )
}

/** /admin opens the first section the person may see. */
export function AdminStart() {
  return <Navigate to={useSections()[0]?.to ?? '/'} replace />
}
