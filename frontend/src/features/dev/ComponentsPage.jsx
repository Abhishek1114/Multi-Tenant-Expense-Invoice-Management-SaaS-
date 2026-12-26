import { useState } from 'react'
import { toast } from 'sonner'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { DataTable } from '@/components/DataTable'
import { Pagination } from '@/components/Pagination'
import { Empty, ErrorState, Loading } from '@/components/States'
import { StatusBadge } from '@/components/StatusBadge'
import { Button } from '@/components/ui/button'

// Development only: sample data to check the shared components.
const ROWS = ['DRAFT', 'SUBMITTED', 'PARTIALLY_PAID', 'PAID', 'REJECTED'].map((status, i) => ({ id: i, status, amount: (i + 1) * 250 }))
const COLUMNS = [
  { key: 'status', header: 'Status', render: (r) => <StatusBadge status={r.status} /> },
  { key: 'amount', header: 'Amount', align: 'right' },
]

export default function ComponentsPage() {
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState(false)
  return (
    <div className="max-w-xl space-y-5">
      <div>
        <DataTable columns={COLUMNS} rows={ROWS.slice(page * 2, page * 2 + 2)} />
        <Pagination page={{ number: page, totalPages: 3, totalElements: 5 }} onChange={setPage} />
      </div>
      <Loading />
      <Empty message="No expenses yet." />
      <ErrorState error={{}} onRetry={() => toast('Retried')} />
      <Button onClick={() => setOpen(true)}>Open dialog</Button>
      <ConfirmDialog open={open} title="Delete draft?" message="This can’t be undone." confirmLabel="Delete draft"
        onCancel={() => setOpen(false)} onConfirm={() => { setOpen(false); toast.success('Draft deleted') }} />
    </div>
  )
}
