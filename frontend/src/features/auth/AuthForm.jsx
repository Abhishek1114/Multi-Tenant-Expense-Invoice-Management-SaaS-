import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { parseError } from '@/lib/errors'

export function AuthForm({ title, fields, submitLabel, onSubmit, footer }) {
  const { register, handleSubmit, setError, formState: { errors, isSubmitting } } = useForm()

  const submit = handleSubmit(async (values) => {
    try {
      await onSubmit(values)
    } catch (error) {
      const { message, fields: invalid } = parseError(error)
      invalid.forEach((f) => setError(f.field, { message: f.message }))
      setError('root', { message })
    }
  })

  return (
    <main className="mx-auto max-w-sm px-4 py-12">
      <h1 className="mb-6 border-b-4 border-double border-primary pb-3 text-2xl font-semibold">{title}</h1>
      <form onSubmit={submit} noValidate className="space-y-4">
        {fields.map(({ name, label, rules, ...input }) => (
          <label key={name} className="block text-sm font-medium">
            {label}
            <Input className="mt-1" aria-invalid={Boolean(errors[name])} {...input} {...register(name, { required: `Enter ${label.toLowerCase()}`, ...rules })} />
            {errors[name] && <span className="mt-1 block text-destructive">{errors[name].message}</span>}
          </label>
        ))}
        {isSubmitting && <p role="status" className="text-sm text-muted-foreground">Please wait. A sleeping server can take about a minute to wake.</p>}
        {errors.root && <p role="alert" className="text-sm text-destructive">{errors.root.message}</p>}
        <Button type="submit" className="w-full" disabled={isSubmitting}>{submitLabel}</Button>
      </form>
      <p className="mt-4 text-sm text-muted-foreground">
        {footer.text} <Link className="font-medium text-primary underline" to={footer.to}>{footer.link}</Link>
      </p>
    </main>
  )
}
