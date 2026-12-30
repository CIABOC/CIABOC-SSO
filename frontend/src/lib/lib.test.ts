import { describe, expect, it } from 'vitest'
import { CATALOG } from '../test/server'
import { chooseRole, permissionNames, sameAccess, suggestRoleCode } from './access'
import { ticksFor } from './chart'
import { clientIdOf, safeContinue } from './continueTo'
import { formatDateTime, formatDay } from './format'

describe('the address people go back to after signing in', () => {
  const link = (target: string) => `?continue=${encodeURIComponent(target)}`

  it('is accepted when it is the authorize address of this SSO', () => {
    const target = '/oauth2/authorize?client_id=reception&state=a%20b'
    expect(safeContinue(link(target))).toBe(target)
    expect(clientIdOf(target)).toBe('reception')
  })

  it.each([
    'https://evil.example/oauth2/authorize?x', '//evil.example/oauth2/authorize?x', '/\\evil.example', 'javascript:alert(1)',
    '/oauth2/authorize.evil', '/admin', '',
  ])('is ignored when it is %j', (target) => {
    expect(safeContinue(link(target))).toBeNull()
  })

  it('may be missing', () => expect(safeContinue('')).toBeNull())
})

describe('access to applications', () => {
  const reception = CATALOG[1]
  const request = { applicationId: reception.id, roleId: 'role-receptionist', extraPermissionIds: ['view-vehicles'] }

  it('drops an extra permission that the new role already contains', () => {
    expect(chooseRole(request, reception.roles[1])).toEqual({ ...request, roleId: 'role-gate', extraPermissionIds: [] })
  })

  it('lists the permissions of the role and the extras', () => {
    expect(permissionNames(request, reception)).toEqual(['View visitors', 'View vehicles'])
  })

  it('compares without looking at the order', () => {
    const other = { applicationId: 'x', roleId: 'r', extraPermissionIds: ['1', '2'] }
    expect(sameAccess([request, other], [{ ...other, extraPermissionIds: ['2', '1'] }, request])).toBe(true)
    expect(sameAccess([request], [{ ...request, extraPermissionIds: [] }])).toBe(false)
  })

  it('suggests a code for a new role', () => {
    expect(suggestRoleCode('Front desk (night)')).toBe('FRONT_DESK_NIGHT')
    expect(suggestRoleCode('2nd officer')).toBe('ND_OFFICER')
  })
})

describe('the chart axis', () => {
  it.each([[0, [0, 1]], [3, [0, 1, 2, 3]], [9, [0, 5, 10]], [22, [0, 10, 20, 30]], [130, [0, 50, 100, 150]]])(
    'has whole, round steps up to %i', (max, ticks) => expect(ticksFor(max)).toEqual(ticks))
})

describe('dates', () => {
  it('are shown in Sri Lankan time', () => expect(formatDateTime('2026-12-28T20:00:00Z')).toContain('29 Dec 2026'))
  it('keep their calendar day', () => expect(formatDay('2026-12-28', true)).toBe('28 Dec'))
  it('say when there is none', () => expect(formatDateTime(null)).toBe('Never'))
})
