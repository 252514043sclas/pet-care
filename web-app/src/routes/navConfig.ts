import {
  Activity,
  Bot,
  CalendarClock,
  HeartPulse,
  Home,
  PawPrint,
  Pill,
  Scissors,
  Settings,
  ShieldCheck,
  Syringe,
  Utensils,
  type LucideIcon,
} from 'lucide-react'

export interface NavItem {
  label: string
  path: string
  icon: LucideIcon
  group: 'Overview' | 'Nutrition & Care' | 'Health & Reminders' | 'Account'
}

export const SIDEBAR_NAV_ITEMS: NavItem[] = [
  { label: 'Dashboard', path: '/', icon: Home, group: 'Overview' },
  { label: 'AI Pet Care', path: '/ai-chat', icon: Bot, group: 'Overview' },
  { label: 'Pet Profile', path: '/profile', icon: PawPrint, group: 'Overview' },

  { label: 'Diet & Meals', path: '/diet', icon: Utensils, group: 'Nutrition & Care' },
  { label: 'Safe vs Toxic Foods', path: '/diet/foods', icon: ShieldCheck, group: 'Nutrition & Care' },
  { label: 'Weight Tracker', path: '/diet/weight', icon: Activity, group: 'Nutrition & Care' },
  { label: 'Grooming & Care', path: '/care', icon: Scissors, group: 'Nutrition & Care' },

  { label: 'Health Score & Records', path: '/health', icon: HeartPulse, group: 'Health & Reminders' },
  { label: 'Vaccinations', path: '/reminders/vaccinations', icon: Syringe, group: 'Health & Reminders' },
  { label: 'Medications', path: '/reminders/medications', icon: Pill, group: 'Health & Reminders' },
  { label: 'Appointments', path: '/reminders/appointments', icon: CalendarClock, group: 'Health & Reminders' },

  { label: 'Settings', path: '/settings', icon: Settings, group: 'Account' },
]

export const MOBILE_TAB_ITEMS = [
  { label: 'Home', path: '/', icon: Home },
  { label: 'AI Care', path: '/ai-chat', icon: Bot },
  { label: 'Diet', path: '/diet', icon: Utensils },
  { label: 'Care', path: '/care', icon: Scissors },
  { label: 'Settings', path: '/settings', icon: Settings },
]
