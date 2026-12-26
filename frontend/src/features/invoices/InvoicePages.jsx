import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { Link, useParams } from 'react-router'
import { toast } from 'sonner'
import { del, get, getPdf, post, useCustomerOptions } from '@/api/invoices'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { DataTable } from '@/components/DataTable'
import { PagedResults } from '@/components/PagedResults'
import { ErrorState, Loading } from '@/components/States'
import { StatusBadge } from '@/components/StatusBadge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { parseError } from '@/lib/errors'
import { dateTime, money, words } from '@/lib/format'
import { useAction } from '@/lib/useAction'

const primaryLink = 'rounded-md bg-primary px-4 py-2 text-sm font-medium text-primary-foreground'
const badges = (i) => <span className="flex gap-1"><StatusBadge status={i.status} />{i.overdue && <StatusBadge status="OVERDUE" />}</span>

export function InvoicesPage() {
  const [filters, setFilters] = useState({ status: '', customerId: '', overdue: '', page: 0 })
  const customers = useCustomerOptions()
  const query = useQuery({ queryKey: ['invoices', 'list', filters], queryFn: () => get('/invoices', filters) })
  const bind = (name) => ({ value: filters[name], onChange: (e) => setFilters({ ...filters, [name]: e.target.value, page: 0 }) })
  return (
    <>
      <div className="mb-4 flex items-center justify-between"><h1 className="text-2xl font-semibold">Invoices</h1><Link to="/invoices/new" className={primaryLink}>New invoice</Link></div>
      <div className="mb-4 grid max-w-2xl gap-3 text-sm sm:grid-cols-3">
        <label>Status<Select {...bind('status')}><option value="">All</option>{['DRAFT', 'SENT', 'PARTIALLY_PAID', 'PAID', 'VOID'].map((s) => <option key={s} value={s}>{words(s)}</option>)}</Select></label>
        <label>Customer<Select {...bind('customerId')}><option value="">All</option>{customers.data?.content.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</Select></label>
        <label>Due<Select {...bind('overdue')}><option value="">All</option><option value="true">Overdue only</option></Select></label>
      </div>
      <PagedResults query={query} empty="No invoices match these filters." onPage={(page) => setFilters({ ...filters, page })} columns={[
        { key: 'number', header: 'Number', render: (i) => <Link className="text-primary underline" to={`/invoices/${i.id}`}>{i.number ?? 'Draft'}</Link> },
        { key: 'customerName', header: 'Customer' }, { key: 'dueDate', header: 'Due date' },
        { key: 'total', header: 'Total', align: 'right', render: (i) => money(i.total, i.currency) },
        { key: 'balanceDue', header: 'Balance', align: 'right', render: (i) => money(i.balanceDue, i.currency) },
        { key: 'status', header: 'Status', render: badges },
      ]} />
    </>
  )
}

function PaymentForm({ invoice, busy, onPay }) {
  const { register, handleSubmit } = useForm({ defaultValues: { amount: invoice.balanceDue, method: 'BANK_TRANSFER', reference: '' } })
  return (
    <form onSubmit={handleSubmit(onPay)} className="grid items-end gap-2 text-sm sm:grid-cols-4">
      <label>Amount<Input type="number" step="0.01" min="0.01" required {...register('amount')} /></label>
      <label>Method<Select {...register('method')}>{['CASH', 'BANK_TRANSFER', 'CARD', 'CHEQUE', 'OTHER'].map((m) => <option key={m} value={m}>{words(m)}</option>)}</Select></label>
      <label>Reference<Input maxLength={100} {...register('reference')} /></label>
      <Button type="submit" disabled={busy}>Record payment</Button>
    </form>
  )
}

async function downloadPdf(invoice) {
  try {
    const url = URL.createObjectURL(await getPdf(invoice.id))
    Object.assign(document.createElement('a'), { href: url, download: `${invoice.number ?? 'invoice'}.pdf` }).click()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  } catch (error) {
    toast.error(parseError(error).message)
  }
}

export function InvoiceDetailPage() {
  const { id } = useParams()
  const [voiding, setVoiding] = useState(false)
  const { run, busy } = useAction('invoices')
  const query = useQuery({ queryKey: ['invoices', 'one', id], queryFn: () => get(`/invoices/${id}`) })
  const payments = useQuery({ queryKey: ['invoices', 'payments', id], queryFn: () => get(`/invoices/${id}/payments`) })
  if (query.isPending) return <Loading />
  if (query.isError) return <ErrorState error={query.error} />
  const i = query.data
  const cash = (v) => money(v, i.currency)
  return (
    <div className="max-w-3xl space-y-5">
      <div>
        <h1 className="flex flex-wrap items-center gap-3 text-2xl font-semibold">{i.number ?? 'Draft invoice'} {badges(i)}</h1>
        <p>{i.customerName}. Issued {i.issueDate}, due {i.dueDate}.</p>
        {i.notes && <p>{i.notes}</p>}
      </div>
      <div className="flex flex-wrap gap-2">
        {i.status === 'DRAFT' && <><Button disabled={busy} onClick={() => run('Invoice sent', () => post(`/invoices/${id}/send`))}>Send</Button><Link to={`/invoices/${id}/edit`} className="rounded-md border border-border bg-card px-4 py-2 text-sm font-medium">Edit</Link></>}
        {['DRAFT', 'SENT'].includes(i.status) && <Button variant="outline" disabled={busy} onClick={() => setVoiding(true)}>Void</Button>}
        <Button variant="outline" onClick={() => downloadPdf(i)}>Download PDF</Button>
      </div>
      <DataTable rows={i.lineItems} columns={[
        { key: 'description', header: 'Description' }, { key: 'quantity', header: 'Qty', align: 'right' },
        { key: 'unitPrice', header: 'Unit price', align: 'right', render: (l) => cash(l.unitPrice) },
        { key: 'taxRate', header: 'Tax %', align: 'right' },
        { key: 'lineSubtotal', header: 'Subtotal', align: 'right', render: (l) => cash(l.lineSubtotal) },
      ]} />
      <dl className="ml-auto grid w-64 grid-cols-2 text-right text-sm tabular-nums">
        {[['Subtotal', i.subtotal], ['Tax', i.tax], ['Total', i.total], ['Paid', i.amountPaid], ['Balance due', i.balanceDue]].map(([k, v]) => <div key={k} className="contents"><dt>{k}</dt><dd>{cash(v)}</dd></div>)}
      </dl>
      {['SENT', 'PARTIALLY_PAID'].includes(i.status) && <PaymentForm key={i.balanceDue} invoice={i} busy={busy} onPay={(v) => run('Payment recorded', () => post(`/invoices/${id}/payments`, v))} />}
      <section>
        <h2 className="mb-2 font-semibold">Payments</h2>
        {payments.isError && <ErrorState error={payments.error} />}
        {payments.data?.length === 0 && <p className="text-sm">No payments yet.</p>}
        {payments.data?.length > 0 && <DataTable rows={payments.data} columns={[
          { key: 'paidAt', header: 'Paid at', render: (p) => dateTime(p.paidAt) },
          { key: 'method', header: 'Method', render: (p) => words(p.method) }, { key: 'reference', header: 'Reference' },
          { key: 'amount', header: 'Amount', align: 'right', render: (p) => cash(p.amount) },
        ]} />}
      </section>
      <ConfirmDialog open={voiding} title="Void this invoice?" message="A void invoice can’t be reopened." confirmLabel="Void invoice" busy={busy}
        onCancel={() => setVoiding(false)} onConfirm={() => { run('Invoice voided', () => post(`/invoices/${id}/void`)); setVoiding(false) }} />
    </div>
  )
}

export function RecurringPage() {
  const [page, setPage] = useState(0)
  const [deleting, setDeleting] = useState(null)
  const { run, busy } = useAction('recurring')
  const customers = useCustomerOptions()
  const query = useQuery({ queryKey: ['recurring', page], queryFn: () => get('/recurring-invoices', { page }) })
  return (
    <>
      <div className="mb-4 flex items-center justify-between"><h1 className="text-2xl font-semibold">Recurring invoices</h1><Link to="/recurring-invoices/new" className={primaryLink}>New recurring invoice</Link></div>
      <PagedResults query={query} empty="No recurring invoices yet." onPage={setPage} columns={[
        { key: 'customerId', header: 'Customer', render: (r) => customers.data?.content.find((c) => c.id === r.customerId)?.name ?? '—' },
        { key: 'frequency', header: 'Repeats', render: (r) => words(r.frequency) },
        { key: 'nextRunDate', header: 'Next run' }, { key: 'currency', header: 'Currency' },
        { key: 'active', header: 'State', render: (r) => (r.active ? 'Active' : 'Paused') },
        { key: 'actions', header: 'Actions', render: (r) => <span className="flex gap-2">
          <Button variant="outline" disabled={busy} onClick={() => run(r.active ? 'Paused' : 'Resumed', () => post(`/recurring-invoices/${r.id}/${r.active ? 'pause' : 'resume'}`))}>{r.active ? 'Pause' : 'Resume'}</Button>
          <Button variant="outline" onClick={() => setDeleting(r)}>Delete</Button>
        </span> },
      ]} />
      <ConfirmDialog open={Boolean(deleting)} title="Delete recurring invoice?" message="No more invoices will be created from it." confirmLabel="Delete" busy={busy}
        onCancel={() => setDeleting(null)} onConfirm={() => { run('Deleted', () => del(`/recurring-invoices/${deleting.id}`)); setDeleting(null) }} />
    </>
  )
}
