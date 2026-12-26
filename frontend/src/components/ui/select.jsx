import { cn } from '@/lib/utils'

export const Select = ({ className, ...props }) => (
  <select className={cn('h-10 w-full rounded-md border border-border bg-card px-3 text-sm focus-visible:outline-2 focus-visible:outline-primary', className)} {...props} />
)
