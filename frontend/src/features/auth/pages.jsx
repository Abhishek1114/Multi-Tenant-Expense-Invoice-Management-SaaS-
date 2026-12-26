import { useAuth } from '@/auth/AuthProvider'
import { AuthForm } from './AuthForm'

export function LoginPage() {
  const { login } = useAuth()
  return (
    <AuthForm title="Log in" submitLabel="Log in" onSubmit={login}
      fields={[
        { name: 'subdomain', label: 'Company subdomain', autoComplete: 'organization' },
        { name: 'email', label: 'Email', type: 'email', autoComplete: 'username' },
        { name: 'password', label: 'Password', type: 'password', autoComplete: 'current-password' },
      ]}
      footer={{ text: 'New company?', link: 'Register it', to: '/register' }} />
  )
}

export function RegisterPage() {
  const { register } = useAuth()
  return (
    <AuthForm title="Register your company" submitLabel="Register company" onSubmit={register}
      fields={[
        { name: 'companyName', label: 'Company name' },
        { name: 'subdomain', label: 'Subdomain', rules: { pattern: { value: /^[a-z0-9-]{3,63}$/, message: 'Use 3-63 lowercase letters, digits or hyphens' } } },
        { name: 'adminEmail', label: 'Your email', type: 'email', autoComplete: 'email' },
        { name: 'adminPassword', label: 'Password', type: 'password', autoComplete: 'new-password', rules: { minLength: { value: 8, message: 'Use at least 8 characters' }, maxLength: { value: 100, message: 'Use at most 100 characters' } } },
      ]}
      footer={{ text: 'Already registered?', link: 'Log in', to: '/login' }} />
  )
}
