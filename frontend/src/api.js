export async function api(path, body) {
  const options = body === undefined ? {} : {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }
  let response
  try {
    response = await fetch('/api' + path, options)
  } catch {
    throw new Error('暂时无法连接服务器，请检查网络后重试。')
  }
  if (!response.ok) {
    const detail = await response.json().catch(() => null)
    const message = detail?.message || '请求失败，请检查输入或稍后重试。'
    throw Object.assign(new Error(message), { status: response.status })
  }
  return response.status === 200 ? response.json() : null
}

export function submitAction({ kind, row }, form) {
  const { name, category, unit, quantity, purpose, reason } = form
  switch (kind) {
    case 'create': return api('/admin/items', { name, category, unit })
    case 'receive': return api('/admin/items/' + row.id + '/receive', { quantity })
    case 'apply': return api('/requests', { itemId: row.id, quantity, purpose })
    case 'approve':
    case 'reject': return api('/admin/requests/' + row.id + '/review', { approved: kind === 'approve', reason })
    default: throw new Error('未知操作')
  }
}
