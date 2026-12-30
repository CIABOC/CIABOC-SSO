import type { PortalTile } from '../api/types'

/**
 * DEMO DATA: applications that do not exist yet, shown on the portal as "No access". They are only cards on that page:
 * not in the database, not in the administration, and nobody can open them.
 *
 * To remove one, delete its line. To remove all, delete this file and the two places in PortalPage.tsx that
 * use DEMO_APPLICATIONS.
 */
export const DEMO_APPLICATIONS: PortalTile[] = [
  demo('assets-inventory', 'boxes', 'Assets & Inventory Management', 'Equipment, furniture, stock and stores'),
  demo('human-resources', 'users', 'Human Resource Management', 'Staff records, leave and attendance'),
  demo('legal', 'scale', 'Legal Management', 'Court cases, legal files and hearing dates'),
  demo('administration', 'briefcase', 'Administration Division', 'Letters, circulars and office services'),
  demo('finance', 'wallet', 'Finance Division', 'Budgets, payments and accounts'),
  demo('it', 'monitor', 'IT Division', 'Support requests, devices and systems'),
  demo('policy-planning-training', 'graduation-cap', 'Policy, Planning & Training Division', 'Policies, action plans and training programmes'),
  demo('complaints', 'clipboard-list', 'Complaint Management Division', 'Receiving complaints and following their progress'),
  demo('declarations', 'file-text', 'Assets & Liabilities Declaration Division', 'Declarations of assets and liabilities'),
  demo('prevention', 'shield-check', 'Prevention Division', 'Awareness programmes and corruption prevention'),
]

function demo(id: string, icon: string, name: string, description: string): PortalTile {
  return { id: `demo-${id}`, icon, name, description, launchUrl: null, roleName: null, lastOpenedAt: null }
}
