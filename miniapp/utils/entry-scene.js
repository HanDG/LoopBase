// Decode at the external boundary only; a scene locates a clinic, never grants access.
function parse(value) {
  if (value === undefined) return '';
  if (typeof value !== 'string' || value.length > 240) return null;
  try {
    const decoded = decodeURIComponent(value);
    return /^[A-Za-z0-9_-]{1,80}$/.test(decoded) ? decoded : null;
  } catch (_) { return null; }
}
module.exports = { parse };
