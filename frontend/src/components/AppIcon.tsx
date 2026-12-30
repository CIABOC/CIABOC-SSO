import {
  AppWindow, Archive, BookOpen, Boxes, Briefcase, CalendarDays, CarFront, ChartColumn, ClipboardList, Database, DoorOpen, FileText,
  Fingerprint, FolderOpen, Gavel, GraduationCap, Landmark, Mail, Map, Monitor, Package, Phone, Scale, ShieldCheck, Users, Wallet,
  type LucideIcon,
} from 'lucide-react'
import { cn } from './ui'

/** The icons an application can have. The names are stored in the database, so do not rename them. */
export const APP_ICONS: Record<string, LucideIcon> = {
  'app-window': AppWindow, archive: Archive, 'book-open': BookOpen, boxes: Boxes, briefcase: Briefcase, 'calendar-days': CalendarDays,
  'car-front': CarFront, 'chart-column': ChartColumn, 'clipboard-list': ClipboardList, database: Database, 'door-open': DoorOpen,
  'file-text': FileText, fingerprint: Fingerprint, 'folder-open': FolderOpen, gavel: Gavel, 'graduation-cap': GraduationCap,
  landmark: Landmark, mail: Mail, map: Map, monitor: Monitor, package: Package, phone: Phone, scale: Scale, 'shield-check': ShieldCheck,
  users: Users, wallet: Wallet,
}

export function AppIcon({ name, muted, large }: { name: string; muted?: boolean; large?: boolean }) {
  const Icon = APP_ICONS[name] ?? AppWindow
  return (
    <span
      className={cn(
        'flex shrink-0 items-center justify-center',
        large ? 'h-12 w-12 rounded-xl' : 'h-9 w-9 rounded-lg',
        muted ? 'bg-slate-100 text-slate-500' : 'bg-navy-800 text-gold-400',
      )}
    >
      <Icon className={large ? 'h-6 w-6' : 'h-[18px] w-[18px]'} aria-hidden="true" />
    </span>
  )
}
