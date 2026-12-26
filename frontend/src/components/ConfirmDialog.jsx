import { useEffect, useRef } from 'react'
import { Button } from '@/components/ui/button'

// Native <dialog>: focus trapping and Escape come from the browser.
export function ConfirmDialog({ open, title, message, confirmLabel, busy, onConfirm, onCancel }) {
  const ref = useRef(null)
  useEffect(() => {
    const dialog = ref.current
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  return (
    <dialog ref={ref} onCancel={(e) => { e.preventDefault(); if (!busy) onCancel() }}
      className="m-auto w-full max-w-sm rounded-lg border border-border bg-card p-5 text-foreground backdrop:bg-black/40">
      <h2 className="text-lg font-semibold">{title}</h2>
      <p className="mt-2 text-sm">{message}</p>
      <div className="mt-5 flex justify-end gap-2">
        <Button variant="outline" onClick={onCancel} disabled={busy}>Cancel</Button>
        <Button onClick={onConfirm} disabled={busy}>{confirmLabel}</Button>
      </div>
    </dialog>
  )
}
