import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Overview, SsoPermission } from './api/types'
import { App } from './App'
import { browser } from './lib/continueTo'
import { ADMINISTRATOR, CATALOG, person, Refused, serve } from './test/server'

const AUTHORIZE = '/oauth2/authorize?client_id=reception&state=1'
const OVERVIEW: Overview = {
  accounts: { total: 1, active: 1, disabled: 0, locked: 0, neverSignedIn: 0 },
  days: [{ date: '2026-12-29', signIns: 1, failed: 0 }], applications: [], recent: [],
}
const goTo = vi.spyOn(browser, 'goTo').mockImplementation(() => undefined)

function open(path: string, answers: Record<string, unknown>) {
  window.history.replaceState(null, '', path)
  const server = serve(answers)
  render(<App />)
  return { ...server, user: userEvent.setup() }
}

async function signIn(user: ReturnType<typeof userEvent.setup>) {
  await user.type(await screen.findByLabelText('Username'), 'nimal')
  await user.type(screen.getByLabelText('Password'), 'Some-pass-1')
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
}

beforeEach(() => goTo.mockClear())

describe('signing in', () => {
  it('opens the portal', async () => {
    const { user } = open('/', {
      'GET /auth/session': { account: null },
      'POST /auth/login': { account: person() },
      'GET /portal/applications': [
        { id: '1', name: 'Reception', description: null, icon: 'door-open', launchUrl: 'http://reception/start', roleName: 'Receptionist', lastOpenedAt: null },
        { id: '2', name: 'Case Files', description: null, icon: 'folder-open', launchUrl: null, roleName: null, lastOpenedAt: null },
      ],
    })
    await signIn(user)
    expect((await screen.findByRole('link', { name: /Reception/ })).getAttribute('href')).toBe('http://reception/start')
    expect(screen.queryByRole('link', { name: /Case Files/ })).toBeNull()
    expect(screen.getByText('Case Files').closest('li')?.textContent).toContain('No access')
    expect(screen.queryByRole('link', { name: 'Administration' })).toBeNull()
  })

  it.each(['/', '/login', '/account', '/admin/accounts'])('opens the overview for an administrator who came to %s', async (path) => {
    const { user } = open(path, {
      'GET /auth/session': { account: null }, 'POST /auth/login': { account: person(ADMINISTRATOR) }, 'GET /admin/overview': OVERVIEW,
    })
    await signIn(user)
    expect(await screen.findByRole('heading', { name: 'Overview' })).toBeTruthy()
    expect(window.location.pathname).toBe('/admin/overview')
  })

  it('opens the overview after an administrator replaced the temporary password', async () => {
    let account = person(ADMINISTRATOR, { mustChangePassword: true })
    const { user } = open('/', {
      'GET /auth/session': () => ({ account }), 'GET /admin/overview': OVERVIEW,
      'POST /account/password': () => {
        account = person(ADMINISTRATOR)
        return null
      },
    })
    await user.type(await screen.findByLabelText('New password'), 'Own-password-1')
    await user.type(screen.getByLabelText('New password again'), 'Own-password-1')
    await user.click(screen.getByRole('button', { name: 'Save and continue' }))
    expect(await screen.findByRole('heading', { name: 'Overview' })).toBeTruthy()
  })

  it.each([
    ['an account manager', ['accounts.view', 'accounts.manage']],
    ['an auditor', ['accounts.view', 'audit.view']],
  ] as [string, SsoPermission[]][])('opens the portal for %s', async (_role, permissions) => {
    const { user } = open('/login', {
      'GET /auth/session': { account: null }, 'POST /auth/login': { account: person(permissions) }, 'GET /portal/applications': [],
    })
    await signIn(user)
    expect(await screen.findByText(/Welcome/)).toBeTruthy()
    expect(window.location.pathname).toBe('/')
  })

  it('returns everybody else to the page they asked for', async () => {
    const { user } = open('/account', {
      'GET /auth/session': { account: null }, 'POST /auth/login': { account: person() },
      'GET /account': { username: 'nimal', fullName: 'Nimal Perera', email: null, roleName: null, signedInAt: '2026-12-29T10:00:00Z' },
    })
    await signIn(user)
    await waitFor(() => expect(window.location.pathname).toBe('/account'))
  })

  it('returns to the application that asked for it', async () => {
    const { user } = open(`/login?continue=${encodeURIComponent(AUTHORIZE)}`, {
      'GET /auth/session': { account: null },
      'GET /auth/application': { name: 'Reception', icon: 'door-open', enabled: true },
      'POST /auth/login': { account: person() },
    })
    expect(await screen.findByText('Reception')).toBeTruthy()
    await signIn(user)
    await waitFor(() => expect(goTo).toHaveBeenCalledWith(AUTHORIZE))
  })

  it('never leaves for another site', async () => {
    open(`/login?continue=${encodeURIComponent('https://evil.example/')}`, {
      'GET /auth/session': { account: person() }, 'GET /portal/applications': [],
    })
    expect(await screen.findByText(/Welcome/)).toBeTruthy()
    expect(goTo).not.toHaveBeenCalled()
  })

  it('shows why it failed and empties the password', async () => {
    const { user } = open('/login', {
      'GET /auth/session': { account: null }, 'POST /auth/login': new Refused(401, 'The username or password is not correct.'),
    })
    await signIn(user)
    expect((await screen.findByRole('alert')).textContent).toContain('not correct')
    expect((screen.getByLabelText('Password') as HTMLInputElement).value).toBe('')
  })

  it('asks for an own password first, then goes on to the application', async () => {
    let account = person([], { mustChangePassword: true })
    const { user, sent } = open(`/login?continue=${encodeURIComponent(AUTHORIZE)}`, {
      'GET /auth/session': () => ({ account }),
      'POST /account/password': () => {
        account = person()
        return null
      },
    })
    await user.type(await screen.findByLabelText('New password'), 'Own-password-1')
    await user.type(screen.getByLabelText('New password again'), 'Own-password-2')
    await user.click(screen.getByRole('button', { name: 'Save and continue' }))
    expect(screen.getByText('The two passwords are not the same')).toBeTruthy()
    expect(sent('POST /account/password')).toHaveLength(0)

    await user.type(screen.getByLabelText('New password again'), '{Backspace}1')
    await user.click(screen.getByRole('button', { name: 'Save and continue' }))
    await waitFor(() => expect(goTo).toHaveBeenCalledWith(AUTHORIZE))
    expect(sent('POST /account/password')).toEqual([{ newPassword: 'Own-password-1' }])
  })

  it('is asked for again when the session has ended', async () => {
    open('/account', { 'GET /auth/session': { account: person() }, 'GET /account': new Refused(401, 'Sign in first.') })
    expect(await screen.findByText(/Your session has ended/)).toBeTruthy()
  })
})

describe('the administration', () => {
  it('shows only the sections a role may use', async () => {
    open('/admin/activity', { 'GET /auth/session': { account: person(['accounts.view', 'audit.view']) }, 'GET /admin/audit': { entries: [], more: false } })
    const tabs = await screen.findByRole('navigation', { name: 'Administration' })
    expect(within(tabs).getAllByRole('link').map((link) => link.textContent)).toEqual(['Overview', 'Accounts', 'Activity log'])
  })

  it('is closed to everybody else', async () => {
    open('/admin/accounts', { 'GET /auth/session': { account: person() }, 'GET /portal/applications': [] })
    expect(await screen.findByText(/Welcome/)).toBeTruthy()
  })

  it('creates an account with applications, roles and extra permissions', async () => {
    const { user, sent } = open('/admin/accounts/new', {
      'GET /auth/session': { account: person(ADMINISTRATOR) },
      'GET /admin/catalog': CATALOG,
      'POST /admin/accounts': { id: 'new', temporaryPassword: 'Kx7m-Pq2v-Rt9w' },
    })
    await user.type(await screen.findByLabelText('Full name'), 'Dilini Senanayake')
    await user.type(screen.getByLabelText('Username'), 'dilini')
    await user.click(screen.getByRole('switch', { name: 'Access to Reception' }))
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(sent('POST /admin/accounts')).toHaveLength(0)   // no role chosen yet
    expect(document.activeElement).toBe(screen.getByLabelText('Role'))

    await user.selectOptions(screen.getByLabelText('Role'), 'Receptionist')
    expect((screen.getByRole('checkbox', { name: /View visitors/ }) as HTMLInputElement).disabled).toBe(true)
    await user.click(screen.getByRole('checkbox', { name: /View vehicles/ }))
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect((await screen.findByLabelText('Temporary password') as HTMLInputElement).value).toBe('Kx7m-Pq2v-Rt9w')
    expect(sent('POST /admin/accounts')).toEqual([{
      details: { fullName: 'Dilini Senanayake', username: 'dilini', email: '' },
      access: [{ applicationId: 'app-reception', roleId: 'role-receptionist', extraPermissionIds: ['view-vehicles'] }],
    }])
  })

  it('lets only administrators give access to the SSO itself', async () => {
    open('/admin/accounts/new', { 'GET /auth/session': { account: person(['accounts.view', 'accounts.manage']) }, 'GET /admin/catalog': CATALOG })
    expect(await screen.findByRole('switch', { name: 'Access to Reception' })).toBeTruthy()
    expect(screen.queryByRole('switch', { name: 'Access to CIABOC SSO' })).toBeNull()
  })

  it('shows the secret of a newly connected application', async () => {
    const { user } = open('/admin/applications/new', {
      'GET /auth/session': { account: person(ADMINISTRATOR) },
      'POST /admin/applications': { id: 'app-files', clientSecret: 'one-time-secret' },
    })
    await user.click(await screen.findByRole('button', { name: 'Connect application' }))
    expect((await screen.findByRole('textbox', { name: 'Client secret' }) as HTMLInputElement).value).toBe('one-time-secret')
  })

  it('shows which field the backend refused', async () => {
    const { user } = open('/admin/accounts/new', {
      'GET /auth/session': { account: person(ADMINISTRATOR) }, 'GET /admin/catalog': CATALOG,
      'POST /admin/accounts': new Refused(400, 'Check the highlighted fields.', { 'details.username': 'Enter a username' }),
    })
    await user.click(await screen.findByRole('button', { name: 'Create account' }))
    expect(await screen.findByText('Enter a username')).toBeTruthy()
    expect(document.activeElement).toBe(screen.getByLabelText('Username'))
  })
})
