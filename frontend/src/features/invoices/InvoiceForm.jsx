import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useFieldArray, useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { get, save, useCustomerOptions } from '@/api/invoices'
import { ErrorState, Loading } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { parseError } from '@/lib/errors'
import { today, words } from '@/lib/format'

const LINE = { description: '', quantity: '1', unitPrice: '', taxRate: '18' }
const inDays = (n) => new Date(Date.now() + n * 86_400_000).toLocaleDateString('en-CA')

// One form for invoices and for recurring templates.
export default function InvoiceForm({ recurring = false }) {
  const { id } = useParams()
  const customers = useCustomerOptions()
  const invoice = useQuery({ queryKey: ['invoices', 'one', id], queryFn: () => get(`/invoices/${id}`), enabled: Boolean(id) })
  const error = customers.error ?? invoice.error
  if (error) return <ErrorState error={error} />
  if (customers.isPending || (id && invoice.isPending)) return <Loading />
  return <Fields id={id} recurring={recurring} invoice={invoice.data} customers={customers.data.content} />
}

function Fields({ id, recurring, invoice, customers }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const base = recurring ? '/recurring-invoices' : '/invoices'
  const { register, control, handleSubmit, formState: { errors, isSubmitting } } = useForm({
    defaultValues: invoice
      ? { ...invoice, notes: invoice.notes ?? '', lineItems: invoice.lineItems.map(({ description, quantity, unitPrice, taxRate }) => ({ description, quantity, unitPrice, taxRate })) }
      : { customerId: '', currency: 'INR', notes: '', issueDate: today(), dueDate: inDays(15), startDate: today(), endDate: '', frequency: 'MONTHLY', dueDays: 15, autoSend: false, lineItems: [LINE] },
  })
  const { fields, append, remove } = useFieldArray({ control, name: 'lineItems' })

  const submit = handleSubmit(async (v) => {
    const common = { customerId: v.customerId, currency: v.currency.toUpperCase(), notes: v.notes, lineItems: v.lineItems }
    const body = recurring
      ? { ...common, frequency: v.frequency, startDate: v.startDate, endDate: v.endDate || null, dueDays: Number(v.dueDays), autoSend: v.autoSend }
      : { ...common, issueDate: v.issueDate, dueDate: v.dueDate, version: invoice?.version }
    try {
      const saved = await save(base, id, body)
      await queryClient.invalidateQueries({ queryKey: [recurring ? 'recurring' : 'invoices'] })
      toast.success(recurring ? 'Recurring invoice created' : 'Invoice saved')
      navigate(recurring ? base : `${base}/${saved.id}`)
    } catch (error) {
      const { message, fields: invalid } = parseError(error)
      toast.error([message, ...invalid.map((f) => `${f.field}: ${f.message}`)].join('. '))
    }
  })
  const req = { required: true }
  return (
    <form onSubmit={submit} noValidate className="max-w-3xl space-y-4 text-sm">
      <h1 className="text-2xl font-semibold">{recurring ? 'New recurring invoice' : id ? 'Edit invoice' : 'New invoice'}</h1>
      {Object.keys(errors).length > 0 && <p role="alert" className="text-destructive">Fill in the highlighted fields.</p>}
      <div className="grid gap-3 sm:grid-cols-2">
        <label>Customer<Select aria-invalid={Boolean(errors.customerId)} {...register('customerId', req)}><option value="">Choose a customer</option>{customers.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</Select></label>
        <label>Currency<Input maxLength={3} aria-invalid={Boolean(errors.currency)} {...register('currency', { required: true, pattern: /^[A-Za-z]{3}$/ })} /></label>
        {recurring ? <>
          <label>Repeats<Select {...register('frequency')}>{['WEEKLY', 'MONTHLY', 'QUARTERLY', 'YEARLY'].map((f) => <option key={f} value={f}>{words(f)}</option>)}</Select></label>
          <label>Days until due<Input type="number" min="0" max="365" aria-invalid={Boolean(errors.dueDays)} {...register('dueDays', { required: true, min: 0, max: 365 })} /></label>
          <label>Start date<Input type="date" aria-invalid={Boolean(errors.startDate)} {...register('startDate', req)} /></label>
          <label>End date (optional)<Input type="date" {...register('endDate')} /></label>
          <label className="flex items-center gap-2"><input type="checkbox" {...register('autoSend')} />Send automatically</label>
        </> : <>
          <label>Issue date<Input type="date" aria-invalid={Boolean(errors.issueDate)} {...register('issueDate', req)} /></label>
          <label>Due date<Input type="date" aria-invalid={Boolean(errors.dueDate)} {...register('dueDate', req)} /></label>
        </>}
      </div>
      <h2 className="font-semibold">Line items</h2>
      {fields.map((field, i) => {
        const line = (name, label, rules, props) => <label>{label}<Input aria-invalid={Boolean(errors.lineItems?.[i]?.[name])} {...props} {...register(`lineItems.${i}.${name}`, rules)} /></label>
        return (
          <div key={field.id} className="grid items-end gap-2 sm:grid-cols-[1fr_6rem_8rem_6rem_auto]">
            {line('description', 'Description', req, { maxLength: 500 })}
            {line('quantity', 'Quantity', { required: true, validate: (v) => Number(v) > 0 }, { type: 'number', step: 'any' })}
            {line('unitPrice', 'Unit price', { required: true, min: 0 }, { type: 'number', step: 'any' })}
            {line('taxRate', 'Tax %', { min: 0, max: 100 }, { type: 'number', step: 'any' })}
            <Button type="button" variant="outline" disabled={fields.length === 1} onClick={() => remove(i)}>Remove</Button>
          </div>
        )
      })}
      <Button type="button" variant="outline" onClick={() => append(LINE)}>Add line</Button>
      <label className="block">Notes<Input maxLength={2000} {...register('notes')} /></label>
      <p className="text-muted-foreground">The server calculates totals when you save.</p>
      <div className="flex gap-2"><Button type="submit" disabled={isSubmitting}>Save</Button><Button type="button" variant="outline" onClick={() => navigate(-1)}>Cancel</Button></div>
    </form>
  )
}
