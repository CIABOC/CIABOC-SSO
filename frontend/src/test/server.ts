import { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios'
import { api } from '../api/client'
import type { CatalogEntry, Me, SsoPermission } from '../api/types'

type Answer = unknown | ((body: unknown, config: InternalAxiosRequestConfig) => unknown)

/** An answer with an error status, as the backend sends it. */
export class Refused {
  constructor(readonly status: number, readonly message: string, readonly fields: Record<string, string> = {}) {}
}

/** Stands in for the backend: answers by "METHOD /path" and remembers what was asked. */
export function serve(answers: Record<string, Answer>) {
  const calls: { request: string; body: unknown }[] = []
  document.cookie = 'SSO-XSRF-TOKEN=test'
  api.defaults.adapter = async (config) => {
    const request = `${config.method?.toUpperCase()} ${config.url}`
    const body: unknown = typeof config.data === 'string' ? JSON.parse(config.data) : config.data
    calls.push({ request, body })
    const answer = answers[request]
    const data = typeof answer === 'function' ? (answer as (b: unknown, c: unknown) => unknown)(body, config) : answer
    const respond = (status: number, content: unknown) => ({ data: content, status, statusText: '', headers: new AxiosHeaders(), config })
    if (data === undefined && !(request in answers)) throw new Error(`The test has no answer for ${request}`)
    if (data instanceof Refused) {
      throw new AxiosError('refused', undefined, config, null, respond(data.status, { message: data.message, fields: data.fields }))
    }
    return respond(200, data)
  }
  return { calls, sent: (request: string) => calls.filter((call) => call.request === request).map((call) => call.body) }
}

export function person(permissions: SsoPermission[] = [], more: Partial<Me> = {}): Me {
  return { id: 'me', username: 'nimal', fullName: 'Nimal Perera', mustChangePassword: false, roleName: null, permissions, ...more }
}

export const ADMINISTRATOR: SsoPermission[] = ['accounts.view', 'accounts.manage', 'applications.manage', 'audit.view', 'administrators.manage']

export const CATALOG: CatalogEntry[] = [
  {
    id: 'app-sso', clientId: 'sso', name: 'CIABOC SSO', description: null, icon: 'shield-check', enabled: true, builtIn: true,
    roles: [{ id: 'role-administrator', code: 'ADMINISTRATOR', name: 'Administrator', description: null, systemRole: true, permissionIds: [], people: 1 }],
    permissions: [],
  },
  {
    id: 'app-reception', clientId: 'reception', name: 'Reception', description: null, icon: 'door-open', enabled: true, builtIn: false,
    roles: [
      { id: 'role-receptionist', code: 'RECEPTIONIST', name: 'Receptionist', description: null, systemRole: false, permissionIds: ['view-visitors'], people: 0 },
      { id: 'role-gate', code: 'VEHICLE_MANAGER', name: 'Vehicle Manager', description: null, systemRole: false, permissionIds: ['view-vehicles'], people: 0 },
    ],
    permissions: [
      { id: 'view-visitors', code: 'visitors.view', name: 'View visitors', description: null },
      { id: 'view-vehicles', code: 'vehicles.view', name: 'View vehicles', description: null },
    ],
  },
]
