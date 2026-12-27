import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api } from '@/api/client'
import { get } from '@/api/invoices'
import { useAuth } from '@/auth/AuthProvider'
import { DataTable } from '@/components/DataTable'
import { Pagination } from '@/components/Pagination'
import { Empty, ErrorState, Loading } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { parseError } from '@/lib/errors'
import { money, today } from '@/lib/format'

const COLORS = ['#175c4c', '#c07a12', '#2f6690', '#a82a2a', '#6b4c9a', '#586875', '#7a9e3b', '#b0527a']
const yearAgo = () => { const d = new Date(); return new Date(d.getFullYear(), d.getMonth() - 11, 1).toLocaleDateString('en-CA') }

async function downloadCsv(name, params) {
  try {
    const { data } = await api.get(`/reports/${name}`, { params: { ...params, format: 'csv' }, responseType: 'blob' })
    const url = URL.createObjectURL(data)
    Object.assign(document.createElement('a'), { href: url, download: `${name}.csv` }).click()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  } catch (error) {
    toast.error(parseError(error).message)
  }
}

// Fetches one report and handles loading, errors and the CSV button.
function Report({ title, name, params = {}, enabled = true, children }) {
  const query = useQuery({ queryKey: ['reports', name, params], queryFn: () => get(`/reports/${name}`, params), enabled })
  return (
    <section className="rounded-md border border-border bg-card p-4">
      <div className="mb-3 flex items-center justify-between gap-3">
        <h2 className="text-lg font-semibold">{title}</h2>
        <Button variant="outline" disabled={!enabled} onClick={() => downloadCsv(name, params)}>Download CSV</Button>
      </div>
      {!enabled ? <p className="text-sm">Choose a start date on or before the end date.</p>
        : query.isPending ? <Loading />
        : query.isError ? <ErrorState error={query.error} onRetry={query.refetch} />
        : children(query.data)}
    </section>
  )
}

// One currency at a time: amounts in different currencies are never combined.
function ByCurrency({ rows, children }) {
  const [choice, setChoice] = useState('')
  const currencies = [...new Set(rows.map((r) => r.currency))].sort()
  if (!currencies.length) return <Empty message="No data for this period." />
  const currency = currencies.includes(choice) ? choice : currencies.includes('INR') ? 'INR' : currencies[0]
  return (
    <>
      <label className="mb-2 block w-32 text-sm">Currency<Select value={currency} onChange={(e) => setChoice(e.target.value)}>{currencies.map((c) => <option key={c}>{c}</option>)}</Select></label>
      {children(rows.filter((r) => r.currency === currency), currency)}
    </>
  )
}

function Chart({ data, x, series, currency, stacked }) {
  return (
    <ResponsiveContainer width="100%" height={280}>
      <BarChart data={data}>
        <CartesianGrid strokeDasharray="3 3" vertical={false} />
        <XAxis dataKey={x} tick={{ fontSize: 12 }} />
        <YAxis width={70} tick={{ fontSize: 12 }} tickFormatter={(v) => new Intl.NumberFormat('en-IN', { notation: 'compact' }).format(v)} />
        <Tooltip formatter={(v) => money(v, currency)} />
        <Legend />
        {series.map(([name, key], i) => <Bar key={name} name={name} dataKey={key} fill={COLORS[i % COLORS.length]} stackId={stacked ? 'all' : undefined} />)}
      </BarChart>
    </ResponsiveContainer>
  )
}

function Spend({ rows, currency }) {
  const months = {}
  rows.forEach((r) => {
    months[r.month] ??= { month: r.month, values: {} }
    months[r.month].values[r.category] = r.amount
  })
  const names = [...new Set(rows.map((r) => r.category))]
  return <Chart stacked currency={currency} x="month" data={Object.values(months).sort((a, b) => String(a.month).localeCompare(String(b.month)))}
    series={names.map((n) => [n, (d) => d.values[n] ?? 0])} />
}

function Stats({ items }) {
  return (
    <dl className="grid gap-3 sm:grid-cols-4">
      {items.map(([label, value]) => <div key={label} className="rounded-md border border-border p-3"><dt className="text-sm text-muted-foreground">{label}</dt><dd className="text-xl font-semibold tabular-nums">{value}</dd></div>)}
    </dl>
  )
}

const BUCKETS = [['Not due', 'notDue'], ['1-30 days', 'days1To30'], ['31-60 days', 'days31To60'], ['61-90 days', 'days61To90'], ['90+ days', 'days90Plus']]
const hours = (v) => (v == null ? '—' : `${Number(v).toFixed(1)} h`)

export default function ReportsPage() {
  const { user } = useAuth()
  const finance = ['ADMIN', 'FINANCE'].includes(user.role)
  const [range, setRange] = useState({ from: yearAgo(), to: today() })
  const [year, setYear] = useState(new Date().getFullYear())
  const [page, setPage] = useState(0)
  const valid = Boolean(range.from && range.to && range.from <= range.to)

  return (
    <div className="max-w-5xl space-y-5">
      <h1 className="text-2xl font-semibold">Reports</h1>
      <div className="flex flex-wrap gap-3 text-sm">
        <label>From<Input type="date" value={range.from} onChange={(e) => setRange({ ...range, from: e.target.value })} /></label>
        <label>To<Input type="date" value={range.to} onChange={(e) => setRange({ ...range, to: e.target.value })} /></label>
        {finance && <label>Profit and loss year<Select value={year} onChange={(e) => setYear(Number(e.target.value))}>{[0, 1, 2].map((n) => <option key={n}>{new Date().getFullYear() - n}</option>)}</Select></label>}
      </div>

      {finance && (
        <Report title="Outstanding invoices" name="outstanding-invoices" params={{ page, size: 10 }}>
          {(d) => !d.totalElements ? <Empty message="Nothing is outstanding." /> : (
            <div className="space-y-3">
              {d.totals.map((t) => <Stats key={t.currency} items={[[`Outstanding (${t.currency})`, money(t.outstanding, t.currency)], ['Invoices', t.count], ['Overdue', money(t.overdue, t.currency)], ['Overdue invoices', t.overdueCount]]} />)}
              <DataTable rowKey="invoiceId" rows={d.items} columns={[
                { key: 'number', header: 'Number', render: (i) => <Link className="text-primary underline" to={`/invoices/${i.invoiceId}`}>{i.number}</Link> },
                { key: 'customer', header: 'Customer' }, { key: 'dueDate', header: 'Due date' },
                { key: 'outstanding', header: 'Outstanding', align: 'right', render: (i) => money(i.outstanding, i.currency) },
              ]} />
              <Pagination page={{ number: d.page, totalElements: d.totalElements, totalPages: Math.ceil(d.totalElements / d.size) }} onChange={setPage} />
            </div>
          )}
        </Report>
      )}

      <Report title="Spend by category" name="spend-by-category" params={range} enabled={valid}>
        {(rows) => <ByCurrency rows={rows}>{(r, currency) => <Spend rows={r} currency={currency} />}</ByCurrency>}
      </Report>

      {finance && <>
        <Report title="Receivables aging (as of today)" name="receivables-aging">
          {(rows) => <ByCurrency rows={rows}>{([row], currency) => <Chart currency={currency} x="bucket" series={[['Amount', 'amount']]} data={BUCKETS.map(([bucket, key]) => ({ bucket, amount: row[key] }))} />}</ByCurrency>}
        </Report>
        <Report title={`Monthly profit and loss, ${year}`} name="monthly-pl" params={{ year }}>
          {(rows) => <ByCurrency rows={rows}>{(r, currency) => <Chart currency={currency} x="month" data={r} series={[['Income', 'income'], ['Expenses', 'expenses'], ['Net', 'net']]} />}</ByCurrency>}
        </Report>
        <Report title="Top customers" name="top-customers" params={{ ...range, limit: 10 }} enabled={valid}>
          {(rows) => <ByCurrency rows={rows}>{(r, currency) => <DataTable rowKey="customerId" rows={r} columns={[
            { key: 'rank', header: 'Rank' }, { key: 'customer', header: 'Customer' }, { key: 'invoiceCount', header: 'Invoices', align: 'right' },
            { key: 'invoiced', header: 'Invoiced', align: 'right', render: (c) => money(c.invoiced, currency) },
          ]} />}</ByCurrency>}
        </Report>
      </>}

      <Report title="Approval turnaround" name="approval-turnaround" params={range} enabled={valid}>
        {(d) => <Stats items={[['Decided', d.decided], ['Approved / rejected', `${d.approved} / ${d.rejected}`], ['Average', hours(d.averageHours)], ['Fastest / slowest', `${hours(d.minHours)} / ${hours(d.maxHours)}`]]} />}
      </Report>
    </div>
  )
}
