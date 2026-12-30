import { LayoutGrid, Settings } from 'lucide-react'
import { NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { cn, Emblem } from './ui'
import { UserMenu } from './UserMenu'

/** Top bar and footer around every page after sign-in. */
export function AppShell() {
  const { account } = useAuth()
  const nav = [
    { to: '/', label: 'Applications', icon: LayoutGrid, end: true },
    ...(account?.permissions.length ? [{ to: '/admin', label: 'Administration', icon: Settings, end: false }] : []),
  ]

  return (
    <div className="flex min-h-screen flex-col">
      <header className="sticky top-0 z-40 bg-navy-800 text-white shadow-md">
        <div className="mx-auto flex h-[72px] max-w-[1400px] items-center gap-4 px-4 sm:gap-6 sm:px-6">
          <NavLink to="/" className="flex min-w-0 items-center gap-3.5">
            <Emblem className="h-12 w-auto shrink-0" />
            <div className="min-w-0 leading-tight">
              <p className="truncate text-[15px] font-semibold tracking-tight">
                <span className="hidden xl:inline">Commission to Investigate Allegations of Bribery or Corruption</span>
                <span className="xl:hidden">CIABOC</span>
              </p>
              <p className="mt-0.5 whitespace-nowrap text-xs font-medium text-gold-400">Single Sign-On</p>
            </div>
          </NavLink>

          <nav className="ml-auto flex h-full items-stretch" aria-label="Main">
            {nav.map(({ to, label, icon: Icon, end }) => (
              <NavLink
                key={to}
                to={to}
                end={end}
                className={({ isActive }) =>
                  cn(
                    'relative flex items-center gap-2 px-3 text-sm font-medium transition-colors sm:px-4',
                    isActive ? 'text-white after:absolute after:inset-x-3 after:bottom-0 after:h-[3px] after:rounded-t after:bg-gold-500' : 'text-white/75 hover:text-white',
                  )
                }
              >
                <Icon className="h-4 w-4" aria-hidden="true" />
                <span className="max-md:sr-only">{label}</span>
              </NavLink>
            ))}
          </nav>

          <div className="flex items-center border-l border-white/15 pl-4 sm:pl-5">
            <UserMenu />
          </div>
        </div>
        <div className="h-[3px] bg-gold-500" />
      </header>

      <main className="mx-auto w-full max-w-[1400px] flex-1 px-4 py-8 sm:px-6">
        <Outlet />
      </main>

      <footer className="border-t border-line bg-white">
        <div className="mx-auto flex max-w-[1400px] flex-wrap items-center justify-between gap-2 px-4 py-3 text-xs text-muted sm:px-6">
          <span>© {new Date().getFullYear()} Commission to Investigate Allegations of Bribery or Corruption, Sri Lanka</span>
          <span>Authorised use only. All activity is recorded.</span>
        </div>
      </footer>
    </div>
  )
}
