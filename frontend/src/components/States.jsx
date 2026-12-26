import { Button } from '@/components/ui/button'
import { parseError } from '@/lib/errors'

export const Loading = () => <p role="status" className="py-8 text-center text-muted-foreground">Loading…</p>

export const Empty = ({ message, action }) => (
  <div className="rounded-md border border-dashed border-border p-8 text-center">
    <p className="mb-3">{message}</p>
    {action}
  </div>
)

export const ErrorState = ({ error, onRetry }) => (
  <div role="alert" className="rounded-md border border-destructive p-4 text-destructive">
    <p>{parseError(error).message}</p>
    {onRetry && <Button variant="outline" className="mt-3" onClick={onRetry}>Try again</Button>}
  </div>
)
