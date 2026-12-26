import axios from 'axios'
import { baseURL, clearSession, decode, getAccessToken, refresh } from '@/auth/tokenStore'

export const api = axios.create({ baseURL })

api.interceptors.request.use((config) => {
  const token = getAccessToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  config.sentToken = token
  return config
})

api.interceptors.response.use(undefined, async (error) => {
  const { config, response } = error
  if (response?.data?.code === 'ACCOUNT_DISABLED') clearSession()
  if (response?.status !== 401 || config.retried || response.data?.code === 'ACCOUNT_DISABLED') throw error
  const userBefore = decode(config.sentToken)?.id
  // Skip the refresh if another request already got a newer token.
  if (config.sentToken === getAccessToken()) await refresh()
  // Never replay a request as a different user (another tab may have logged in).
  if (decode(getAccessToken())?.id !== userBefore) throw error
  config.retried = true
  return api(config)
})
