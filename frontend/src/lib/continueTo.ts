import type { Me } from '../api/types'

/**
 * The first page after signing in to the SSO itself. SSO administrators always start on the overview; everybody else,
 * also account managers and auditors, on the page they asked for or else the portal. Only the role Administrator has
 * the permission to manage administrators, unless somebody adds it to another role.
 */
export function startPage(account: Me, askedFor = '/'): string {
  return account.permissions.includes('administrators.manage') ? '/admin' : askedFor
}

/**
 * After signing in, people go back to the application that sent them here. The address comes from the page's own URL,
 * which anybody can put into a link, so only this SSO's authorize address is accepted; it checks the rest itself.
 */
export function safeContinue(search: string): string | null {
  const target = new URLSearchParams(search).get('continue')
  return target?.startsWith('/oauth2/authorize?') ? target : null
}

/** The application behind that address, for "Sign in to continue to ...". */
export function clientIdOf(target: string): string | null {
  return new URLSearchParams(target.slice(target.indexOf('?') + 1)).get('client_id')
}

/** Leaves the pages of the SSO. Kept in one place so that tests can replace it. */
export const browser = {
  goTo(address: string) {
    window.location.assign(address)
  },
}
