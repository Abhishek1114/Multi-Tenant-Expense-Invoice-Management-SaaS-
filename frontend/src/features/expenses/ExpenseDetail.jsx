import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import * as expensesApi from '@/api/expenses'
import { useAuth } from '@/auth/AuthProvider'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { ErrorState, Loading } from '@/components/States'
import { StatusBadge } from '@/components/StatusBadge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { parseError } from '@/lib/errors'
import { dateTime, money, words } from '@/lib/format'

// Mirrors the backend's ApprovalPolicy. The server still checks every action.
function mayDecide(e, user) {
  if (e.status !== 'SUBMITTED' || e.submittedById === user.id) return false
  if (user.role === 'ADMIN') return true
  if (e.currentStage === 'FINANCE') return user.role === 'FINANCE'
  return user.role === 'MANAGER' && e.managerId === user.id
}

async function openReceipt(expense) {
  const tab = window.open('', '_blank') // open first, or the popup blocker stops it
  try {
    const url = URL.createObjectURL(await expensesApi.getReceipt(expense.id))
    if (tab) tab.location = url
    else Object.assign(document.createElement('a'), { href: url, download: expense.receiptFilename }).click()
    setTimeout(() => URL.revokeObjectURL(url), 60_000)
  } catch (error) {
    tab?.close()
    toast.error(parseError(error).message)
  }
}

export default function ExpenseDetail() {
  const { id } = useParams()
  const { user } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { nameOf } = expensesApi.useUsers()
  const [comment, setComment] = useState('')
  const [reference, setReference] = useState('')
  const [confirming, setConfirming] = useState(false)
  const query = useQuery({ queryKey: ['expenses', 'one', id], queryFn: () => expensesApi.getExpense(id) })
  const history = useQuery({ queryKey: ['expenses', 'history', id], queryFn: () => expensesApi.getHistory(id) })
  const action = useMutation({
    mutationFn: ({ run }) => run(),
    onSuccess: (_, { done }) => { toast.success(done); setComment('') },
    onError: (error) => toast.error(parseError(error).message),
    // Reload even after a failure: a 409 or 422 means the record changed.
    onSettled: (_, __, { gone }) => !gone && queryClient.invalidateQueries({ queryKey: ['expenses'] }),
  })
  const remove = () => action.mutate({
    gone: true,
    done: 'Draft deleted',
    run: async () => {
      await expensesApi.deleteExpense(id)
      navigate('/expenses')
      queryClient.removeQueries({ queryKey: ['expenses'] })
    },
  })

  if (query.isPending) return <Loading />
  if (query.isError) return <ErrorState error={query.error} />
  const e = query.data
  const busy = action.isPending
  const ownDraft = e.status === 'DRAFT' && e.submittedById === user.id
  const run = (done, fn) => action.mutate({ done, run: fn })
  const upload = (event) => {
    const file = event.target.files[0]
    event.target.value = ''
    if (!file) return
    if (file.size > 5 * 1024 * 1024) return toast.error('The file is larger than 5 MB')
    run('Receipt uploaded', () => expensesApi.uploadReceipt(id, file))
  }

  return (
    <div className="max-w-2xl space-y-6">
      <div>
        <h1 className="text-2xl font-semibold">{money(e.amount, e.currency)} <StatusBadge status={e.status} /></h1>
        <p>{e.categoryName}, {e.expenseDate}. Submitted by {nameOf(e.submittedById) ?? 'a colleague'}.</p>
        {e.description && <p className="mt-2">{e.description}</p>}
        {e.status === 'SUBMITTED' && <p className="mt-2 font-medium">Waiting for {words(e.currentStage)} approval</p>}
        {e.reimbursementReference && <p>Reimbursement reference: {e.reimbursementReference}</p>}
      </div>

      <section className="space-y-2">
        <h2 className="font-semibold">Receipt</h2>
        {e.hasReceipt ? (
          <div className="flex flex-wrap items-center gap-2 text-sm">
            <span className="break-all">{e.receiptFilename}</span>
            <Button variant="outline" onClick={() => openReceipt(e)}>View receipt</Button>
            {ownDraft && <Button variant="outline" disabled={busy} onClick={() => run('Receipt removed', () => expensesApi.removeReceipt(id))}>Remove</Button>}
          </div>
        ) : <p className="text-sm">No receipt attached.</p>}
        {ownDraft && <label className="block text-sm">Upload PDF, PNG or JPEG, up to 5 MB<input type="file" accept="application/pdf,image/png,image/jpeg" onChange={upload} disabled={busy} className="mt-1 block" /></label>}
      </section>

      {ownDraft && (
        <div className="flex gap-2">
          <Button disabled={busy} onClick={() => run('Expense submitted', () => expensesApi.act(id, 'submit'))}>Submit</Button>
          <Link to={`/expenses/${id}/edit`} className="rounded-md border border-border bg-card px-4 py-2 text-sm font-medium">Edit</Link>
          <Button variant="outline" disabled={busy} onClick={() => setConfirming(true)}>Delete draft</Button>
        </div>
      )}

      {mayDecide(e, user) && (
        <section className="space-y-2">
          <label className="block text-sm">Comment (required to reject)<Input value={comment} maxLength={1000} onChange={(ev) => setComment(ev.target.value)} /></label>
          <div className="flex gap-2">
            <Button disabled={busy} onClick={() => run('Expense approved', () => expensesApi.act(id, 'approve', { comment: comment.trim() || null }))}>Approve</Button>
            <Button variant="outline" disabled={busy || !comment.trim()} onClick={() => run('Expense rejected', () => expensesApi.act(id, 'reject', { comment: comment.trim() }))}>Reject</Button>
          </div>
        </section>
      )}

      {e.status === 'APPROVED' && ['ADMIN', 'FINANCE'].includes(user.role) && e.submittedById !== user.id && (
        <section className="space-y-2">
          <label className="block text-sm">Payment reference<Input value={reference} maxLength={100} onChange={(ev) => setReference(ev.target.value)} /></label>
          <Button disabled={busy} onClick={() => run('Marked as reimbursed', () => expensesApi.act(id, 'reimburse', { reference: reference.trim() || null }))}>Mark as reimbursed</Button>
        </section>
      )}

      <section>
        <h2 className="mb-2 font-semibold">History</h2>
        {history.isError && <ErrorState error={history.error} />}
        {history.data?.length === 0 && <p className="text-sm">Not submitted yet.</p>}
        <ol className="space-y-3 border-l-2 border-border pl-4 text-sm">
          {history.data?.map((h, i) => (
            <li key={i}>
              <strong>{words(h.action)}</strong>{nameOf(h.actorId) && ` by ${nameOf(h.actorId)}`}
              <div className="text-muted-foreground">{dateTime(h.at)}</div>
              {h.comment && <div>{h.comment}</div>}
            </li>
          ))}
        </ol>
      </section>

      <ConfirmDialog open={confirming} title="Delete draft?" message="This can’t be undone." confirmLabel="Delete draft" busy={busy}
        onCancel={() => setConfirming(false)} onConfirm={() => { setConfirming(false); remove() }} />
    </div>
  )
}
