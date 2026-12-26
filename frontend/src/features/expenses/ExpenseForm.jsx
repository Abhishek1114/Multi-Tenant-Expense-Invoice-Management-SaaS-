import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { getExpense, saveExpense, useCategories } from '@/api/expenses'
import { ErrorState, Loading } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { parseError } from '@/lib/errors'
import { today } from '@/lib/format'

export default function ExpenseForm() {
  const { id } = useParams()
  const expense = useQuery({ queryKey: ['expenses', 'one', id], queryFn: () => getExpense(id), enabled: Boolean(id) })
  const categories = useCategories()
  const failed = categories.error ?? expense.error
  if (failed) return <ErrorState error={failed} />
  if (categories.isPending || (id && expense.isPending)) return <Loading />
  return <Fields id={id} expense={expense.data} categories={categories.data} />
}

function Fields({ id, expense, categories }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { register, handleSubmit, setError, formState: { errors, isSubmitting } } = useForm({
    defaultValues: expense
      ? { categoryId: categories.find((c) => c.name === expense.categoryName)?.id ?? '', amount: expense.amount, currency: expense.currency, expenseDate: expense.expenseDate, description: expense.description ?? '' }
      : { categoryId: '', currency: 'INR', expenseDate: today() },
  })
  const submit = handleSubmit(async (values) => {
    try {
      const saved = await saveExpense(id, { ...values, currency: values.currency.toUpperCase() })
      await queryClient.invalidateQueries({ queryKey: ['expenses'] })
      toast.success('Draft saved')
      navigate(`/expenses/${saved.id}`)
    } catch (error) {
      const { message, fields } = parseError(error)
      fields.forEach((f) => setError(f.field, { message: f.message }))
      toast.error(message)
    }
  })
  const field = (name, label, control) => (
    <label className="block text-sm font-medium">{label}{control}
      {errors[name] && <span className="block text-destructive">{errors[name].message}</span>}
    </label>
  )
  const required = { required: 'This field is required' }
  return (
    <form onSubmit={submit} noValidate className="max-w-md space-y-4">
      <h1 className="text-2xl font-semibold">{id ? 'Edit expense' : 'New expense'}</h1>
      {field('categoryId', 'Category', <Select {...register('categoryId', required)}><option value="">Choose a category</option>{categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</Select>)}
      {field('amount', 'Amount', <Input type="number" step="0.01" min="0.01" {...register('amount', { ...required, min: { value: 0.01, message: 'Enter more than 0' }, pattern: { value: /^\d+(\.\d{1,2})?$/, message: 'Use at most 2 decimals' } })} />)}
      {field('currency', 'Currency', <Input maxLength={3} {...register('currency', { ...required, pattern: { value: /^[A-Za-z]{3}$/, message: 'Use a 3-letter code' } })} />)}
      {field('expenseDate', 'Expense date', <Input type="date" max={today()} {...register('expenseDate', required)} />)}
      {field('description', 'Description', <Input maxLength={1000} {...register('description')} />)}
      <div className="flex gap-2">
        <Button type="submit" disabled={isSubmitting}>Save draft</Button>
        <Button type="button" variant="outline" onClick={() => navigate(-1)}>Cancel</Button>
      </div>
    </form>
  )
}
