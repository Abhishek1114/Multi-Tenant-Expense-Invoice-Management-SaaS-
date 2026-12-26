import { useMutation, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { parseError } from './errors'

// run(successMessage, fn). Reloads `key` afterwards, also on failure (the record may have changed).
export function useAction(key) {
  const queryClient = useQueryClient()
  const mutation = useMutation({
    mutationFn: ({ fn }) => fn(),
    onSuccess: (_, { done }) => toast.success(done),
    onError: (error) => toast.error(parseError(error).message),
    onSettled: () => queryClient.invalidateQueries({ queryKey: [key] }),
  })
  return { busy: mutation.isPending, run: (done, fn, onSuccess) => mutation.mutate({ done, fn }, { onSuccess }) }
}
