// Exact decimal strings at the Point boundary; never coerce a whole balance to Number.
const MAX = '9223372036854775807';
function compare(a, b) { return a.length === b.length ? (a === b ? 0 : a > b ? 1 : -1) : a.length > b.length ? 1 : -1; }
function valid(value) { return typeof value === 'string' && /^[1-9][0-9]*$/.test(value) && compare(value, MAX) <= 0; }
function preview(balance, amount, deduct) {
  if (!/^(0|[1-9][0-9]*)$/.test(balance) || !valid(amount) || (deduct && compare(balance, amount) < 0)) return null;
  const a = balance.split('').reverse(), b = amount.split('').reverse();
  let carry = 0, result = '';
  for (let i = 0; i < Math.max(a.length, b.length); i++) {
    let digit = Number(a[i] || 0) + (deduct ? -1 : 1) * Number(b[i] || 0) + carry;
    if (deduct) { carry = digit < 0 ? -1 : 0; if (digit < 0) digit += 10; }
    else { carry = digit >= 10 ? 1 : 0; digit %= 10; }
    result = digit + result;
  }
  if (carry > 0) result = carry + result;
  result = result.replace(/^0+(?=.)/, '');
  return compare(result, MAX) > 0 ? null : result;
}
module.exports = { valid, preview };
