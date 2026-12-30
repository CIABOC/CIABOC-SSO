import type { AccessRequest, CatalogEntry } from '../api/types'
import { chooseRole } from '../lib/access'
import { AppIcon } from './AppIcon'
import { SelectField, Switch } from './forms'
import { Badge, cn } from './ui'

/**
 * Which applications a person can open, with one role in each and, if needed, permissions on top of that role.
 * Used for new and existing accounts.
 */
export function AccessEditor({ catalog, value, onChange, isLocked, showMissing }: {
  catalog: CatalogEntry[]
  value: AccessRequest[]
  onChange: (value: AccessRequest[]) => void
  /** Applications that are shown but cannot be changed by the person looking at them */
  isLocked?: (application: CatalogEntry) => boolean
  /** Point out applications that are switched on without a role */
  showMissing?: boolean
}) {
  return (
    <ul className="space-y-4">
      {catalog.map((application) => {
        const request = value.find((one) => one.applicationId === application.id)
        const change = (next: AccessRequest | null) => {
          const others = value.filter((one) => one.applicationId !== application.id)
          onChange(next ? [...others, next] : others)
        }
        return (
          <ApplicationAccess
            key={application.id}
            application={application}
            request={request}
            onChange={change}
            locked={isLocked?.(application) ?? false}
            showMissing={showMissing}
          />
        )
      })}
    </ul>
  )
}

function ApplicationAccess({ application, request, onChange, locked, showMissing }: {
  application: CatalogEntry
  request: AccessRequest | undefined
  onChange: (request: AccessRequest | null) => void
  locked: boolean
  showMissing?: boolean
}) {
  const role = application.roles.find((one) => one.id === request?.roleId)
  const field = `access-${application.clientId}`
  return (
    <li className={cn('rounded-xl border bg-white', request ? 'border-navy-700/30' : 'border-line')}>
      <div className="flex items-center gap-4 p-4">
        <AppIcon name={application.icon} muted={!request} />
        <div className="min-w-0 flex-1">
          <p className="flex flex-wrap items-center gap-2 text-sm font-semibold text-ink">
            {application.name}
            {!application.enabled && <Badge tone="neutral">Switched off</Badge>}
          </p>
          <p className="text-xs text-muted">{application.description}</p>
        </div>
        <Switch
          id={field}
          label={`Access to ${application.name}`}
          checked={Boolean(request)}
          disabled={locked}
          onChange={(on) => onChange(on ? { applicationId: application.id, roleId: '', extraPermissionIds: [] } : null)}
        />
      </div>

      {request && (
        <div className="grid gap-6 border-t border-line p-4 md:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]">
          <SelectField
            id={`${field}-role`}
            label="Role"
            required
            disabled={locked}
            value={request.roleId}
            onChange={(id) => onChange(chooseRole(request, application.roles.find((one) => one.id === id)))}
            hint={role?.description}
            error={showMissing && !role ? 'Choose a role' : undefined}
          >
            <option value="">Choose a role</option>
            {application.roles.map((one) => <option key={one.id} value={one.id}>{one.name}</option>)}
          </SelectField>

          {application.permissions.length > 0 && (
            <fieldset disabled={locked || !role}>
              <legend className="label">Permissions</legend>
              {!role && <p className="text-xs text-muted">Choose a role first. You can then add single permissions to it.</p>}
              {role && (
                <ul className="grid gap-x-6 gap-y-2.5 lg:grid-cols-2">
                  {application.permissions.map((permission) => {
                    const fromRole = role.permissionIds.includes(permission.id)
                    const extra = request.extraPermissionIds.includes(permission.id)
                    return (
                      <li key={permission.id}>
                        <label className={cn('flex items-start gap-2.5 text-sm', fromRole || locked ? 'text-muted' : 'cursor-pointer text-ink')}>
                          <input
                            type="checkbox"
                            className="mt-0.5 h-4 w-4 shrink-0 accent-navy-800"
                            checked={fromRole || extra}
                            disabled={fromRole}
                            onChange={() => onChange({
                              ...request,
                              extraPermissionIds: extra
                                ? request.extraPermissionIds.filter((id) => id !== permission.id)
                                : [...request.extraPermissionIds, permission.id],
                            })}
                          />
                          <span>
                            {permission.name}
                            <span className="block text-xs text-muted">{fromRole ? 'Part of the role' : extra ? 'Extra permission' : permission.description}</span>
                          </span>
                        </label>
                      </li>
                    )
                  })}
                </ul>
              )}
            </fieldset>
          )}
        </div>
      )}
    </li>
  )
}
