import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { setSessionEndedHandler } from '../api/client'
import { auth } from '../api/endpoints'
import type { Me, SsoPermission } from '../api/types'
import { browser } from '../lib/continueTo'

interface AuthValue {
  /** null when nobody is signed in */
  account: Me | null
  status: 'loading' | 'ready' | 'unreachable'
  /** True when the session ran out while the pages were open */
  sessionEnded: boolean
  login: (username: string, password: string) => Promise<void>
  /** Signs out of the SSO and every application, then leaves the page so that nothing stays in memory. */
  logout: () => Promise<void>
  refresh: () => Promise<void>
  may: (permission: SsoPermission) => boolean
}

const AuthContext = createContext<AuthValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [account, setAccount] = useState<Me | null>(null)
  const [status, setStatus] = useState<AuthValue['status']>('loading')
  const [sessionEnded, setSessionEnded] = useState(false)

  const refresh = useCallback(async () => {
    try {
      setAccount(await auth.session())
      setStatus('ready')
    } catch {
      setStatus((current) => (current === 'ready' ? current : 'unreachable'))
    }
  }, [])

  useEffect(() => {
    void refresh()
    setSessionEndedHandler(() => {
      setAccount(null)
      setSessionEnded(true)
    })
    return () => setSessionEndedHandler(null)
  }, [refresh])

  const login = useCallback(async (username: string, password: string) => {
    setAccount(await auth.login(username, password))
    setSessionEnded(false)
  }, [])

  const logout = useCallback(async () => {
    await auth.logout()
    browser.goTo('/signed-out')
  }, [])

  const value = useMemo<AuthValue>(() => ({
    account, status, sessionEnded, login, logout, refresh,
    may: (permission) => account?.permissions.includes(permission) ?? false,
  }), [account, status, sessionEnded, login, logout, refresh])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthValue {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth must be used inside AuthProvider')
  return value
}
