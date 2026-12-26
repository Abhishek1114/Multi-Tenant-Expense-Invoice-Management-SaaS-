import { Outlet } from 'react-router'
import { useAuth } from '@/auth/AuthProvider'
import { Button } from '@/components/ui/button'

export function AppLayout() {
  const { user, logout } = useAuth()
  return (
    <>
      <header className="flex flex-wrap items-center justify-between gap-3 border-b border-border bg-card px-4 py-3">
        <strong>Expense and invoices</strong>
        <div className="flex items-center gap-3 text-sm">
          <span className="break-all">{user.email} ({user.role})</span>
          <Button variant="outline" onClick={logout}>Log out</Button>
        </div>
      </header>
      <main className="p-6"><Outlet /></main>
    </>
  )
}
