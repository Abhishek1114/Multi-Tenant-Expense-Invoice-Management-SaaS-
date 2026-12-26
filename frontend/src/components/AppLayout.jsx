import { NavLink, Outlet } from 'react-router'
import { useAuth } from '@/auth/AuthProvider'
import { PAGES } from '@/auth/access'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

const linkClass = ({ isActive }) =>
  cn('block whitespace-nowrap rounded-md px-3 py-2 text-sm', isActive ? 'bg-primary text-primary-foreground' : 'hover:bg-background')

export function AppLayout() {
  const { user, logout } = useAuth()
  const pages = [{ path: '/', label: 'Home' }, ...PAGES.filter((p) => p.roles.includes(user.role))]
  return (
    <div className="min-h-screen">
      <header className="flex flex-wrap items-center justify-between gap-3 border-b border-border bg-card px-4 py-3">
        <strong>Expense and invoices</strong>
        <div className="flex items-center gap-3 text-sm">
          <span className="break-all">{user.email} ({user.role})</span>
          <Button variant="outline" onClick={logout}>Log out</Button>
        </div>
      </header>
      <div className="md:flex">
        <nav aria-label="Main" className="flex gap-1 overflow-x-auto border-b border-border bg-card p-2 md:min-h-screen md:w-52 md:shrink-0 md:flex-col md:border-r md:border-b-0">
          {pages.map((p) => <NavLink key={p.path} to={p.path} end={p.path === '/'} className={linkClass}>{p.label}</NavLink>)}
        </nav>
        <main className="min-w-0 flex-1 p-6"><Outlet /></main>
      </div>
    </div>
  )
}
