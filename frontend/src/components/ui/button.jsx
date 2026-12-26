import { cva } from 'class-variance-authority'
import { cn } from '@/lib/utils'

const styles = cva(
  'inline-flex h-10 items-center justify-center rounded-md px-4 text-sm font-medium focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary disabled:opacity-50',
  {
    variants: { variant: { default: 'bg-primary text-primary-foreground hover:opacity-90', outline: 'border border-border bg-card hover:bg-background' } },
    defaultVariants: { variant: 'default' },
  },
)

export const Button = ({ className, variant, ...props }) => (
  <button className={cn(styles({ variant }), className)} {...props} />
)
