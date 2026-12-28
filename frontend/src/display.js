export const statuses = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }

const formatter = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
})

export function formatDate(value) {
  return value ? formatter.format(new Date(value)).replaceAll('/', '-') : '—'
}

export function serial(id) {
  return '#' + String(id).padStart(4, '0')
}

export function matches(query, ...values) {
  const term = query.trim().toLowerCase()
  return !term || values.some(value => value != null && String(value).toLowerCase().includes(term))
}
