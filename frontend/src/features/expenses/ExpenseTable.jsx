import { Link } from 'react-router'
import { DataTable } from '@/components/DataTable'
import { StatusBadge } from '@/components/StatusBadge'
import { useUsers } from '@/api/expenses'
import { money, words } from '@/lib/format'

export function ExpenseTable({ rows }) {
  const { nameOf } = useUsers()
  return <DataTable rows={rows} columns={[
    { key: 'expenseDate', header: 'Date', render: (r) => <Link className="text-primary underline" to={`/expenses/${r.id}`}>{r.expenseDate}</Link> },
    { key: 'categoryName', header: 'Category' },
    { key: 'by', header: 'Submitted by', render: (r) => nameOf(r.submittedById) ?? '—' },
    { key: 'amount', header: 'Amount', align: 'right', render: (r) => money(r.amount, r.currency) },
    { key: 'status', header: 'Status', render: (r) => <><StatusBadge status={r.status} />{r.status === 'SUBMITTED' && <span className="ml-2 text-xs">with {words(r.currentStage)}</span>}</> },
  ]} />
}
