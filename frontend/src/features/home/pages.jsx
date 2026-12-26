import { useAuth } from '@/auth/AuthProvider'
import { Empty } from '@/components/States'

export function HomePage() {
  const { user } = useAuth()
  return <><h1 className="text-2xl font-semibold">Home</h1><p className="mt-2">Signed in as {user.email}.</p></>
}

export const ComingSoon = ({ title }) => (
  <><h1 className="mb-4 text-2xl font-semibold">{title}</h1><Empty message="This page is not built yet." /></>
)
