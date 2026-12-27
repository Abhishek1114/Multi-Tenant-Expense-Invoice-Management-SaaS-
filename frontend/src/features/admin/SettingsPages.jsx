import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api } from '@/api/client'
import { del, get, post, save } from '@/api/invoices'
import { useAuth } from '@/auth/AuthProvider'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { DataTable } from '@/components/DataTable'
import { PagedResults } from '@/components/PagedResults'
import { Empty, ErrorState, Loading } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { dateTime, words } from '@/lib/format'
import { useAction } from '@/lib/useAction'

const Title = ({ children }) => <h1 className="mb-4 text-2xl font-semibold">{children}</h1>
const field = (form, name) => new FormData(form).get(name).trim()

export function CategoriesPage() {
  const [editing, setEditing] = useState(null)
  const [deleting, setDeleting] = useState(null)
  const { run, busy } = useAction('categories')
  const query = useQuery({ queryKey: ['categories', 'all'], queryFn: () => get('/expense-categories', { includeInactive: true }) })
  const submit = (e) => {
    e.preventDefault()
    const form = e.target
    const name = field(form, 'name')
    if (!name) return toast.error('Enter a category name')
    run('Category saved', () => save('/expense-categories', editing?.id, { name, active: editing?.active ?? true }), () => { setEditing(null); form.reset() })
  }
  return (
    <div className="max-w-2xl">
      <Title>Categories</Title>
      <form key={editing?.id ?? 'new'} onSubmit={submit} className="mb-4 flex gap-2">
        <Input name="name" maxLength={100} aria-label="Category name" placeholder="Category name" defaultValue={editing?.name} />
        <Button type="submit" disabled={busy}>{editing ? 'Save' : 'Add'}</Button>
        {editing && <Button type="button" variant="outline" onClick={() => setEditing(null)}>Cancel</Button>}
      </form>
      {query.isPending ? <Loading /> : query.isError ? <ErrorState error={query.error} /> : !query.data.length ? <Empty message="No categories yet." /> : (
        <DataTable rows={query.data} columns={[
          { key: 'name', header: 'Name' },
          { key: 'active', header: 'State', render: (c) => (c.active ? 'Active' : 'Inactive') },
          { key: 'actions', header: 'Actions', render: (c) => <span className="flex flex-wrap gap-2">
            <Button variant="outline" onClick={() => setEditing(c)}>Rename</Button>
            <Button variant="outline" disabled={busy} onClick={() => run('Category updated', () => save('/expense-categories', c.id, { name: c.name, active: !c.active }))}>{c.active ? 'Deactivate' : 'Activate'}</Button>
            <Button variant="outline" onClick={() => setDeleting(c)}>Delete</Button>
          </span> },
        ]} />
      )}
      <ConfirmDialog open={Boolean(deleting)} title="Delete category?" message={`${deleting?.name} will be removed.`} confirmLabel="Delete category" busy={busy}
        onCancel={() => setDeleting(null)} onConfirm={() => { run('Category deleted', () => del(`/expense-categories/${deleting.id}`)); setDeleting(null) }} />
    </div>
  )
}

export function BillingPage() {
  const { user } = useAuth()
  const { run, busy } = useAction('billing')
  const plan = useQuery({ queryKey: ['billing', 'plan'], queryFn: () => get('/billing/plan') })
  const usage = useQuery({ queryKey: ['billing', 'usage'], queryFn: () => get('/billing/usage'), staleTime: 0 })
  const error = plan.error ?? usage.error
  if (error) return <ErrorState error={error} />
  if (plan.isPending || usage.isPending) return <Loading />
  const u = usage.data
  const mb = (bytes) => `${(bytes / 1048576).toFixed(1)} MB`
  const meters = [['Users', u.users, String], ['Invoices this month', u.invoicesThisMonth, String], ['Storage', u.storageBytes, mb]]
  return (
    <div className="max-w-lg space-y-4">
      <Title>Billing</Title>
      <p>Current plan: <strong>{u.plan}</strong> ({plan.data.currency} {plan.data.price}). {plan.data.requestsPerMinute} requests per minute.</p>
      {meters.map(([label, m, show]) => (
        <label key={label} className="block text-sm">{label}: {show(m.used)} of {show(m.limit)}
          <progress className="block w-full accent-primary" value={Math.min(m.used, m.limit)} max={m.limit || 1} />
        </label>
      ))}
      {u.overLimit.length > 0 && <p role="alert" className="text-destructive">Over limit: {u.overLimit.join(', ')}</p>}
      {user.role === 'ADMIN' && (
        <form className="grid gap-2 text-sm" onSubmit={(e) => {
          e.preventDefault()
          const body = { planName: field(e.target, 'planName'), paymentToken: field(e.target, 'paymentToken') || null }
          run('Plan changed', () => api.put('/billing/plan', body))
        }}>
          <label>New plan<Select key={u.plan} name="planName" defaultValue={u.plan}>{['FREE', 'PRO', 'ENTERPRISE'].map((p) => <option key={p}>{p}</option>)}</Select></label>
          <label>Payment token (test token: tok_ok)<Input name="paymentToken" /></label>
          <Button type="submit" disabled={busy}>Change plan</Button>
        </form>
      )}
    </div>
  )
}

export function BrandingPage() {
  const { run, busy } = useAction('branding')
  const query = useQuery({ queryKey: ['branding'], queryFn: () => get('/branding') })
  if (query.isPending) return <Loading />
  if (query.isError) return <ErrorState error={query.error} />
  const b = query.data
  const upload = (e) => {
    const file = e.target.files[0]
    e.target.value = ''
    if (!file) return
    if (file.size > 512 * 1024) return toast.error('The logo is larger than 512 KB')
    const form = new FormData()
    form.append('file', file)
    run('Logo uploaded', () => api.put('/branding/logo', form))
  }
  return (
    <div className="max-w-lg space-y-4 text-sm">
      <Title>Branding</Title>
      <p>These details appear on invoice PDFs for <strong>{b.name}</strong>.</p>
      <form className="space-y-2" onSubmit={(e) => { e.preventDefault(); const address = field(e.target, 'address'); run('Address saved', () => api.put('/branding', { address })) }}>
        <label className="block">Address<Input name="address" defaultValue={b.address ?? ''} /></label>
        <Button type="submit" disabled={busy}>Save address</Button>
      </form>
      <label className="block">{b.hasLogo ? 'Replace logo' : 'Upload logo'} (PNG or JPEG, up to 512 KB)<input type="file" accept="image/png,image/jpeg" onChange={upload} disabled={busy} className="mt-1 block" /></label>
    </div>
  )
}

export function FailedMailPage() {
  const [page, setPage] = useState(0)
  const { run, busy } = useAction('emails')
  const query = useQuery({ queryKey: ['emails', page], queryFn: () => get('/emails', { status: 'FAILED', page }) })
  return (
    <>
      <Title>Failed mail</Title>
      <PagedResults query={query} empty="No failed emails." onPage={setPage} columns={[
        { key: 'createdAt', header: 'Created', render: (m) => dateTime(m.createdAt) },
        { key: 'type', header: 'Type', render: (m) => words(m.type) },
        { key: 'recipient', header: 'Recipient' }, { key: 'attempts', header: 'Attempts', align: 'right' },
        { key: 'lastError', header: 'Last error' },
        { key: 'retry', header: 'Action', render: (m) => <Button variant="outline" disabled={busy} onClick={() => run('Queued for retry', () => post(`/emails/${m.id}/retry`))}>Retry</Button> },
      ]} />
    </>
  )
}
