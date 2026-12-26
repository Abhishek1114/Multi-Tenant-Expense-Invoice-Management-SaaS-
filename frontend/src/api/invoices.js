import { useQuery } from '@tanstack/react-query'
import { api } from './client'

const data = (r) => r.data
const clean = (p) => Object.fromEntries(Object.entries(p).filter(([, v]) => v !== ''))

export const get = (url, params = {}) => api.get(url, { params: clean(params) }).then(data)
export const post = (url, body) => api.post(url, body).then(data)
export const del = (url) => api.delete(url)
export const save = (base, id, body) => (id ? api.put(`${base}/${id}`, body) : api.post(base, body)).then(data)
export const getPdf = (id) => api.get(`/invoices/${id}/pdf`, { responseType: 'blob' }).then(data)

// Dropdowns load the first 100 customers only.
export const useCustomerOptions = () =>
  useQuery({ queryKey: ['customers', 'options'], queryFn: () => get('/customers', { size: 100, sort: 'name,asc' }) })
