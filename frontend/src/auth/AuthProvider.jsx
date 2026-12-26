import { createContext, useContext, useEffect, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { hasSession, refresh, signIn, signOut, subscribe } from './tokenStore'

const AuthContext = createContext(null)
export const useAuth = () => useContext(AuthContext)

export function AuthProvider({ children }) {
  const queryClient = useQueryClient()
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(hasSession)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    let lastId
    const unsubscribe = subscribe((next) => {
      if (next?.id !== lastId) queryClient.clear() // never show another user's cached data
      lastId = next?.id
      setUser(next)
    })
    if (hasSession()) {
      refresh().catch(() => setFailed(true)).finally(() => setLoading(false))
    }
    return unsubscribe
  }, [queryClient])

  const value = {
    user,
    loading,
    offline: failed && !user && hasSession(),
    login: (body) => signIn('/auth/login', body),
    register: (body) => signIn('/auth/register-tenant', body),
    logout: signOut,
  }
  return <AuthContext value={value}>{children}</AuthContext>
}
