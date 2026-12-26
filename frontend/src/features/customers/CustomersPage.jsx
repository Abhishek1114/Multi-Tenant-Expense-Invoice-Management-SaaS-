import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { del, get, save } from '@/api/invoices'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { PagedResults } from '@/components/PagedResults'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { useAction } from '@/lib/useAction'

const BLANK = { name: '', email: '', billingAddress: '', taxId: '' }

function CustomerForm({ customer, busy, onSave, onCancel }) {
  const { register, handleSubmit, formState: { errors } } = useForm({
    defaultValues: Object.fromEntries(Object.keys(BLANK).map((k) => [k, customer[k] ?? ''])),
  })
  return (
    <form onSubmit={handleSubmit(onSave)} noValidate className="mb-4 grid max-w-2xl gap-3 rounded-md border border-border bg-card p-4 text-sm sm:grid-cols-2">
      <label>Name<Input {...register('name', { required: 'Enter a name', maxLength: { value: 200, message: 'Name is too long' } })} />
        {errors.name && <span className="text-destructive">{errors.name.message}</span>}</label>
      <label>Email<Input type="email" {...register('email', { pattern: { value: /^$|^\S+@\S+$/, message: 'Enter a valid email' } })} />
        {errors.email && <span className="text-destructive">{errors.email.message}</span>}</label>
      <label>Billing address<Input maxLength={1000} {...register('billingAddress')} /></label>
      <label>Tax ID<Input maxLength={64} {...register('taxId')} /></label>
      <div className="flex gap-2"><Button type="submit" disabled={busy}>Save customer</Button><Button type="button" variant="outline" onClick={onCancel}>Cancel</Button></div>
    </form>
  )
}

export default function CustomersPage() {
  const [search, setSearch] = useState({ q: '', page: 0 })
  const [editing, setEditing] = useState(null)
  const [deleting, setDeleting] = useState(null)
  const { run, busy } = useAction('customers')
  const query = useQuery({ queryKey: ['customers', search], queryFn: () => get('/customers', search) })
  return (
    <>
      <div className="mb-4 flex items-center justify-between"><h1 className="text-2xl font-semibold">Customers</h1><Button onClick={() => setEditing(BLANK)}>New customer</Button></div>
      {editing && <CustomerForm key={editing.id ?? 'new'} customer={editing} busy={busy} onCancel={() => setEditing(null)}
        onSave={(values) => run('Customer saved', () => save('/customers', editing.id, values), () => setEditing(null))} />}
      <form className="mb-3 flex max-w-md gap-2" onSubmit={(e) => { e.preventDefault(); setSearch({ q: new FormData(e.target).get('q').trim(), page: 0 }) }}>
        <Input name="q" aria-label="Search customers" placeholder="Search customers" /><Button type="submit" variant="outline">Search</Button>
      </form>
      <PagedResults query={query} empty="No customers found." onPage={(page) => setSearch({ ...search, page })} columns={[
        { key: 'name', header: 'Name' }, { key: 'email', header: 'Email' }, { key: 'taxId', header: 'Tax ID' },
        { key: 'actions', header: 'Actions', render: (c) => <span className="flex gap-2"><Button variant="outline" onClick={() => setEditing(c)}>Edit</Button><Button variant="outline" onClick={() => setDeleting(c)}>Delete</Button></span> },
      ]} />
      <ConfirmDialog open={Boolean(deleting)} title="Delete customer?" message={`${deleting?.name} will be removed from your customer list.`} confirmLabel="Delete customer" busy={busy}
        onCancel={() => setDeleting(null)} onConfirm={() => { run('Customer deleted', () => del(`/customers/${deleting.id}`)); setDeleting(null) }} />
    </>
  )
}
