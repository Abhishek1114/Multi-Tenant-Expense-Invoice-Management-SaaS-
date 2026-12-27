import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router'
import { Toaster } from 'sonner'
import { PAGES } from '@/auth/access'
import { GuestRoute, ProtectedRoute } from '@/auth/ProtectedRoute'
import { RoleRoute } from '@/auth/RoleRoute'
import { AppLayout } from '@/components/AppLayout'
import { Loading } from '@/components/States'
import { LoginPage, RegisterPage } from '@/features/auth/pages'
import { HomePage } from '@/features/home/pages'
import ExpenseDetail from '@/features/expenses/ExpenseDetail'
import ExpenseForm from '@/features/expenses/ExpenseForm'
import CustomersPage from '@/features/customers/CustomersPage'
import InvoiceForm from '@/features/invoices/InvoiceForm'
import { InvoiceDetailPage, InvoicesPage, RecurringPage } from '@/features/invoices/InvoicePages'
import { ApprovalsPage, ExpensesPage } from '@/features/expenses/ListPages'

import UsersPage from '@/features/admin/UsersPage'
import { BillingPage, BrandingPage, CategoriesPage, FailedMailPage } from '@/features/admin/SettingsPages'

const guard = (path, element) => <RoleRoute roles={PAGES.find((p) => p.path === path).roles}>{element}</RoleRoute>

const ReportsPage = lazy(() => import('@/features/reports/ReportsPage'))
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
            <Route path="/customers" element={guard('/customers', <CustomersPage />)} />
            <Route path="/invoices" element={guard('/invoices', <InvoicesPage />)} />
            <Route path="/invoices/new" element={guard('/invoices', <InvoiceForm />)} />
            <Route path="/invoices/:id" element={guard('/invoices', <InvoiceDetailPage />)} />
            <Route path="/invoices/:id/edit" element={guard('/invoices', <InvoiceForm />)} />
            <Route path="/recurring-invoices" element={guard('/recurring-invoices', <RecurringPage />)} />
            <Route path="/recurring-invoices/new" element={guard('/recurring-invoices', <InvoiceForm key="recurring" recurring />)} />
            <Route path="/reports" element={guard('/reports', <Suspense fallback={<Loading />}><ReportsPage /></Suspense>)} />
            <Route path="/users" element={guard('/users', <UsersPage />)} />
            <Route path="/categories" element={guard('/categories', <CategoriesPage />)} />
            <Route path="/billing" element={guard('/billing', <BillingPage />)} />
            <Route path="/branding" element={guard('/branding', <BrandingPage />)} />
            <Route path="/failed-mail" element={guard('/failed-mail', <FailedMailPage />)} />
            {ComponentsPage && <Route path="/dev/components" element={<Suspense fallback={<Loading />}><ComponentsPage /></Suspense>} />}
          </Route>
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
      <Toaster richColors position="top-right" />
    </>
  )
}
