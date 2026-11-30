// Presentation helpers only. Dates remain empty until the user chooses one.
const followupStates = { OPEN: '待跟进', DONE: '已结束', CANCELLED: '已取消' };
const pad = n => String(n).padStart(2, '0');
function chinaDate(days = 0, now = Date.now()) {
  const date = new Date(now + 8 * 60 * 60 * 1000);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}
function timestamp(value) {
  if (!value) return '';
  const text = String(value), instant = Date.parse(text.replace(' ', 'T').replace(/([+-]\d{2})$/, '$1:00'));
  if (!Number.isFinite(instant)) return text;
  const date = new Date(instant + 8 * 60 * 60 * 1000);
  return `${date.getUTCFullYear()}-${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())} ${pad(date.getUTCHours())}:${pad(date.getUTCMinutes())}`;
}
function task(row) {
  return { ...row, stateText: followupStates[row.state] || '状态待核对',
    history: (row.history || []).map(item => ({ ...item, displayTime: timestamp(item.recordedAt) })) };
}
module.exports = { chinaDate, timestamp, task };
