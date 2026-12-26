import { cn } from '@/lib/utils'

export const Input = ({ className, ...props }) => (
  <input className={cn('h-10 w-full rounded-md border border-border bg-card px-3 text-base focus-visible:outline-2 focus-visible:outline-primary aria-invalid:border-destructive', className)} {...props} />
)
