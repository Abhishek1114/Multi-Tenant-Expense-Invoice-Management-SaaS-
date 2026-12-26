// Single list of pages: the sidebar and the route guards both read it.
const ALL = ['ADMIN', 'FINANCE', 'MANAGER', 'EMPLOYEE']
const STAFF = ['ADMIN', 'FINANCE', 'MANAGER']
const MONEY = ['ADMIN', 'FINANCE']
const ADMIN = ['ADMIN']

export const PAGES = [
  { path: '/expenses', label: 'My expenses', roles: ALL },
  { path: '/approvals', label: 'Approvals', roles: STAFF },
  { path: '/customers', label: 'Customers', roles: MONEY },
  { path: '/invoices', label: 'Invoices', roles: MONEY },
  { path: '/recurring-invoices', label: 'Recurring invoices', roles: MONEY },
  { path: '/reports', label: 'Reports', roles: STAFF }, // managers get only two reports (step 5)
  { path: '/billing', label: 'Billing', roles: MONEY }, // finance is view only (step 6)
  { path: '/users', label: 'Users', roles: ADMIN },
  { path: '/categories', label: 'Categories', roles: MONEY },
  { path: '/branding', label: 'Branding', roles: ADMIN },
  { path: '/failed-mail', label: 'Failed mail', roles: ADMIN },
]
