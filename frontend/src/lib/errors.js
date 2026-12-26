export function parseError(error) {
  const res = error?.response
  if (!res) return { message: 'Cannot reach the server. Check that the backend is running.', fields: [] }
  const data = res.data ?? {}
  if (res.status === 429) {
    const wait = res.headers['retry-after']
    return { message: `Too many attempts. Try again ${wait ? `in ${wait} seconds` : 'shortly'}.`, fields: [] }
  }
  return {
    message: data.detail || data.title || `Request failed (${res.status})`,
    code: data.code,
    fields: data.errors ?? [],
  }
}
