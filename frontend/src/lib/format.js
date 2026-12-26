export const money = (amount, currency) => {
  try { return new Intl.NumberFormat('en-IN', { style: 'currency', currency }).format(amount) }
  catch { return `${currency} ${amount}` }
}
export const dateTime = (iso) => (iso ? new Date(iso).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' }) : '')
export const today = () => new Date().toLocaleDateString('en-CA') // local YYYY-MM-DD
export const words = (s = '') => s.charAt(0) + s.slice(1).toLowerCase().replaceAll('_', ' ')
