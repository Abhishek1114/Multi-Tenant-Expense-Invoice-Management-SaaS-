import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { del, get, post } from '@/api/invoices'
import { api } from '@/api/client'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { PagedResults } from '@/components/PagedResults'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { words } from '@/lib/format'
import { useAction } from '@/lib/useAction'

const ROLES = ['ADMIN', 'FINANCE', 'MANAGER', 'EMPLOYEE']
const options = ROLES.map((r) => <option key={r} value={r}>{words(r)}</option>)

export default function UsersPage() {
  const [page, setPage] = useState(0)
  const [disabling, setDisabling] = useState(null)
  const { run, busy } = useAction('users')
  const { register, handleSubmit, reset, formState: { errors } } = useForm({ defaultValues: { email: '', password: '', role: 'EMPLOYEE' } })
  const query = useQuery({ queryKey: ['users', page], queryFn: () => get('/users', { page }) })
  // Manager choices and existing lines: first 100 of each.
  const all = useQuery({ queryKey: ['users', 'names'], queryFn: () => get('/users', { size: 100 }) })
  const lines = useQuery({ queryKey: ['users', 'lines'], queryFn: () => get('/reporting-lines', { size: 100 }) })
  const managers = all.data?.content.filter((u) => u.enabled && ['MANAGER', 'ADMIN'].includes(u.role)) ?? []
  const managerOf = (id) => lines.data?.content.find((l) => l.employeeId === id)?.managerId ?? ''
  const patch = (u, body, done) => run(done, () => api.patch(`/users/${u.id}`, body))
  const setManager = (u, managerId) => run('Manager updated', () => (managerId ? api.put(`/reporting-lines/${u.id}`, { managerId }) : del(`/reporting-lines/${u.id}`)))

  return (
    <>
      <h1 className="mb-4 text-2xl font-semibold">Users</h1>
      <form noValidate className="mb-4 grid items-start gap-3 rounded-md border border-border bg-card p-4 text-sm sm:grid-cols-4"
        onSubmit={handleSubmit((v) => run('User added', () => post('/users', v), () => reset()))}>
        <label>Email<Input type="email" {...register('email', { required: 'Enter an email' })} /><span className="text-destructive">{errors.email?.message}</span></label>
        <label>Password<Input type="password" autoComplete="new-password" {...register('password', { required: 'Enter a password', minLength: { value: 8, message: 'At least 8 characters' } })} /><span className="text-destructive">{errors.password?.message}</span></label>
        <label>Role<Select {...register('role')}>{options}</Select></label>
        <Button type="submit" className="mt-5" disabled={busy}>Add user</Button>
      </form>
      <PagedResults query={query} empty="No users." onPage={setPage} columns={[
        { key: 'email', header: 'Email' },
        { key: 'role', header: 'Role', render: (u) => <Select aria-label={`Role of ${u.email}`} value={u.role} disabled={busy} onChange={(e) => patch(u, { role: e.target.value }, 'Role updated')}>{options}</Select> },
        { key: 'manager', header: 'Manager', render: (u) => <Select aria-label={`Manager of ${u.email}`} value={managerOf(u.id)} disabled={busy || lines.isPending} onChange={(e) => setManager(u, e.target.value)}><option value="">None</option>{managers.filter((m) => m.id !== u.id).map((m) => <option key={m.id} value={m.id}>{m.email}</option>)}</Select> },
        { key: 'enabled', header: 'Access', render: (u) => <Button variant="outline" disabled={busy} onClick={() => (u.enabled ? setDisabling(u) : patch(u, { enabled: true }, 'User enabled'))}>{u.enabled ? 'Disable' : 'Enable'}</Button> },
      ]} />
      <ConfirmDialog open={Boolean(disabling)} title="Disable user?" message={`${disabling?.email} will no longer be able to log in.`} confirmLabel="Disable user" busy={busy}
        onCancel={() => setDisabling(null)} onConfirm={() => { patch(disabling, { enabled: false }, 'User disabled'); setDisabling(null) }} />
    </>
  )
}
