import { DataTable } from './DataTable'
import { Pagination } from './Pagination'
import { Empty, ErrorState, Loading } from './States'

export function PagedResults({ query, columns, empty, onPage }) {
  if (query.isPending) return <Loading />
  if (query.isError) return <ErrorState error={query.error} onRetry={query.refetch} />
  const { content, page } = query.data
  if (!content.length) return <Empty message={empty} />
  return <><DataTable rows={content} columns={columns} /><Pagination page={page} onChange={onPage} /></>
}
