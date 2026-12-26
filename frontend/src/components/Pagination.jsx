import { Button } from '@/components/ui/button'

// page: the backend's { number, totalElements, totalPages }
export function Pagination({ page, onChange }) {
  if (!page || page.totalElements === 0) return null
  return (
    <div className="mt-3 flex items-center justify-between text-sm">
      <span>Page {page.number + 1} of {page.totalPages} ({page.totalElements} total)</span>
      <span className="flex gap-2">
        <Button variant="outline" disabled={page.number === 0} onClick={() => onChange(page.number - 1)}>Previous</Button>
        <Button variant="outline" disabled={page.number + 1 >= page.totalPages} onClick={() => onChange(page.number + 1)}>Next</Button>
      </span>
    </div>
  )
}
