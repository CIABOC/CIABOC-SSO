import type { AccessRequest, AccessView, CatalogEntry, Role } from '../api/types'

/** What the access editor starts with for an existing account. */
export function requestsOf(access: AccessView[]): AccessRequest[] {
  return access.map(({ applicationId, roleId, extraPermissionIds }) => ({ applicationId, roleId, extraPermissionIds }))
}

/** Same applications, roles and extra permissions, whatever the order. */
export function sameAccess(a: AccessRequest[], b: AccessRequest[]): boolean {
  const key = (access: AccessRequest[]) =>
    access.map((one) => [one.applicationId, one.roleId, ...[...one.extraPermissionIds].sort()].join()).sort().join(';')
  return key(a) === key(b)
}

export function withoutRole(access: AccessRequest[]): boolean {
  return access.some((one) => !one.roleId)
}

/** Choosing another role keeps the extra permissions, except those the new role already contains. */
export function chooseRole(request: AccessRequest, role: Role | undefined): AccessRequest {
  return {
    ...request,
    roleId: role?.id ?? '',
    extraPermissionIds: request.extraPermissionIds.filter((id) => !role?.permissionIds.includes(id)),
  }
}

/** The names of everything a person may do there: from the role and the extras. */
export function permissionNames(request: AccessRequest, application: CatalogEntry): string[] {
  const role = application.roles.find((one) => one.id === request.roleId)
  return application.permissions
    .filter(({ id }) => role?.permissionIds.includes(id) || request.extraPermissionIds.includes(id))
    .map(({ name }) => name)
}

/** "Front desk" becomes FRONT_DESK, as a first suggestion for a role's code. */
export function suggestRoleCode(name: string): string {
  return name.normalize('NFKD').replace(/[^A-Za-z0-9]+/g, '_').replace(/^[_0-9]+|_+$/g, '').toUpperCase().slice(0, 50)
}
