import { useQuery } from '@tanstack/react-query'
import { api } from './client'
import { useAuth } from '@/auth/AuthProvider'

const data = (r) => r.data
const clean = (params) => Object.fromEntries(Object.entries(params).filter(([, v]) => v !== ''))

export const listExpenses = (params) => api.get('/expenses', { params: clean({ sort: 'expenseDate,desc', ...params }) }).then(data)
export const listPending = (page) => api.get('/expenses/pending-approval', { params: { page } }).then(data)
export const getExpense = (id) => api.get(`/expenses/${id}`).then(data)
export const getHistory = (id) => api.get(`/expenses/${id}/history`).then(data)
export const saveExpense = (id, body) => (id ? api.put(`/expenses/${id}`, body) : api.post('/expenses', body)).then(data)
export const deleteExpense = (id) => api.delete(`/expenses/${id}`)
export const act = (id, action, body) => api.post(`/expenses/${id}/${action}`, body).then(data)
export const removeReceipt = (id) => api.delete(`/expenses/${id}/receipt`)
export const getReceipt = (id) => api.get(`/expenses/${id}/receipt`, { responseType: 'blob' }).then(data)
export function uploadReceipt(id, file) {
  const form = new FormData()
  form.append('file', file)
  return api.post(`/expenses/${id}/receipt`, form).then(data)
}

export const useCategories = () =>
  useQuery({ queryKey: ['categories'], queryFn: () => api.get('/expense-categories').then(data) })

// Employees may not read /users. Only the first 100 users are mapped.
export function useUsers() {
  const { user } = useAuth()
  const query = useQuery({
    queryKey: ['users', 'names'],
    queryFn: () => api.get('/users', { params: { size: 100 } }).then(data),
    enabled: user.role !== 'EMPLOYEE',
  })
  const users = query.data?.content ?? []
  const nameOf = (id) => (id === user.id ? 'You' : users.find((u) => u.id === id)?.email)
  return { users, nameOf }
}
