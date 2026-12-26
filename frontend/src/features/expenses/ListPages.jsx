import { useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { listExpenses, listPending, useCategories, useUsers } from '@/api/expenses'
import { useAuth } from '@/auth/AuthProvider'
import { Pagination } from '@/components/Pagination'
import { Empty, ErrorState, Loading } from '@/components/States'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { words } from '@/lib/format'
import { ExpenseTable } from './ExpenseTable'

function Results({ query, onPage, empty }) {
  if (query.isPending) return <Loading />
  if (query.isError) return <ErrorState error={query.error} onRetry={query.refetch} />
  const { content, page } = query.data
  if (!content.length) return <Empty message={empty} />
  return <><ExpenseTable rows={content} /><Pagination page={page} onChange={onPage} /></>
}

export function ExpensesPage() {
  const { user } = useAuth()
  const staff = user.role !== 'EMPLOYEE'
  const { users } = useUsers()
  const categories = useCategories()
  const [filters, setFilters] = useState({ status: '', categoryId: '', from: '', to: '', submittedBy: staff ? user.id : '', page: 0 })
  const query = useQuery({ queryKey: ['expenses', 'list', filters], queryFn: () => listExpenses(filters), placeholderData: keepPreviousData })
  const bind = (name) => ({ value: filters[name], onChange: (e) => setFilters({ ...filters, [name]: e.target.value, page: 0 }) })
  return (
    <>
      <div className="mb-4 flex items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold">Expenses</h1>
        <Link to="/expenses/new" className="rounded-md bg-primary px-4 py-2 text-sm font-medium text-primary-foreground">New expense</Link>
      </div>
      <div className="mb-4 grid gap-3 text-sm sm:grid-cols-3 xl:grid-cols-5">
        <label>Status<Select {...bind('status')}><option value="">All</option>{['DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED', 'REIMBURSED'].map((s) => <option key={s} value={s}>{words(s)}</option>)}</Select></label>
        <label>Category<Select {...bind('categoryId')}><option value="">All</option>{categories.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</Select></label>
        {staff && <label>Submitted by<Select {...bind('submittedBy')}><option value={user.id}>Me</option><option value="">Everyone I can see</option>{users.filter((u) => u.id !== user.id).map((u) => <option key={u.id} value={u.id}>{u.email}</option>)}</Select></label>}
        <label>From<Input type="date" {...bind('from')} /></label>
        <label>To<Input type="date" {...bind('to')} /></label>
      </div>
      <Results query={query} empty="No expenses match these filters." onPage={(page) => setFilters({ ...filters, page })} />
    </>
  )
}

export function ApprovalsPage() {
  const [page, setPage] = useState(0)
  const query = useQuery({ queryKey: ['expenses', 'pending', page], queryFn: () => listPending(page), placeholderData: keepPreviousData })
  return (
    <>
      <h1 className="mb-4 text-2xl font-semibold">Approvals</h1>
      <Results query={query} onPage={setPage} empty="Nothing is waiting for your approval." />
    </>
  )
}
