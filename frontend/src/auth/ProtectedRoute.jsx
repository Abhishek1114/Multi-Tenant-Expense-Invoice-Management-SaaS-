import { Navigate, Outlet } from 'react-router'
import { useAuth } from './AuthProvider'

export function ProtectedRoute() {
  const { user, loading, offline } = useAuth()
  if (loading) return <p className="p-6">Loading…</p>
  if (offline) return <p className="p-6">Could not restore your session. Wait a moment, then reload.</p>
  return user ? <Outlet /> : <Navigate to="/login" replace />
}

export function GuestRoute() {
  const { user, loading } = useAuth()
  if (loading) return <p className="p-6">Loading…</p>
  return user ? <Navigate to="/" replace /> : <Outlet />
}
