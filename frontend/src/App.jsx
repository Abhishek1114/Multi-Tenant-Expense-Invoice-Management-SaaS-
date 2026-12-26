import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router'
import { Toaster } from 'sonner'
import { PAGES } from '@/auth/access'
import { GuestRoute, ProtectedRoute } from '@/auth/ProtectedRoute'
import { RoleRoute } from '@/auth/RoleRoute'
import { AppLayout } from '@/components/AppLayout'
import { Loading } from '@/components/States'
import { LoginPage, RegisterPage } from '@/features/auth/pages'
import { ComingSoon, HomePage } from '@/features/home/pages'
import ExpenseDetail from '@/features/expenses/ExpenseDetail'
import ExpenseForm from '@/features/expenses/ExpenseForm'
import { ApprovalsPage, ExpensesPage } from '@/features/expenses/ListPages'

const ComponentsPage = import.meta.env.DEV ? lazy(() => import('@/features/dev/ComponentsPage')) : null

export default function App() {
  return (
    <>
      <Routes>
        <Route element={<GuestRoute />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
        </Route>
        <Route element={<ProtectedRoute />}>
          <Route element={<AppLayout />}>
            <Route index element={<HomePage />} />
            <Route path="/expenses" element={<ExpensesPage />} />
            <Route path="/expenses/new" element={<ExpenseForm />} />
            <Route path="/expenses/:id" element={<ExpenseDetail />} />
            <Route path="/expenses/:id/edit" element={<ExpenseForm />} />
            <Route path="/approvals" element={<RoleRoute roles={PAGES.find((p) => p.path === '/approvals').roles}><ApprovalsPage /></RoleRoute>} />
            {PAGES.filter((p) => !['/expenses', '/approvals'].includes(p.path)).map((p) => (
              <Route key={p.path} path={`${p.path}/*`} element={<RoleRoute roles={p.roles}><ComingSoon title={p.label} /></RoleRoute>} />
            ))}
            {ComponentsPage && <Route path="/dev/components" element={<Suspense fallback={<Loading />}><ComponentsPage /></Suspense>} />}
          </Route>
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
      <Toaster richColors position="top-right" />
    </>
  )
}
