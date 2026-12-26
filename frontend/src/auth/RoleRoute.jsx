import { Link } from 'react-router'
import { useAuth } from './AuthProvider'

export function RoleRoute({ roles, children }) {
  const { user } = useAuth()
  if (roles.includes(user.role)) return children
  return (
    <>
      <h1 className="text-2xl font-semibold">No access</h1>
      <p className="mt-2">Your role ({user.role}) can’t open this page. <Link className="text-primary underline" to="/">Go to Home</Link></p>
    </>
  )
}
