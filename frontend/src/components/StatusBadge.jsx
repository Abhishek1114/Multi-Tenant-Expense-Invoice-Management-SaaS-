import { cn } from '@/lib/utils'

const grey = 'bg-slate-200 text-slate-800'
const amber = 'bg-amber-100 text-amber-900'
const green = 'bg-emerald-100 text-emerald-900'
const red = 'bg-red-100 text-red-900'
const blue = 'bg-sky-100 text-sky-900'

const COLORS = {
  DRAFT: grey, VOID: grey,
  SUBMITTED: amber, PARTIALLY_PAID: amber, PENDING: amber,
  SENT: blue, APPROVED: blue,
  PAID: green, REIMBURSED: green,
  REJECTED: red, OVERDUE: red,
}

export function StatusBadge({ status }) {
  const text = status.charAt(0) + status.slice(1).toLowerCase().replaceAll('_', ' ')
  return <span className={cn('inline-block rounded px-2 py-0.5 text-xs font-medium', COLORS[status] ?? grey)}>{text}</span>
}
