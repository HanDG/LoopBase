// The only login return target supported by this slice; never accept a URL from a notification.
const valid = value => typeof value === 'string' && /^[1-9][0-9]{0,18}$/.test(value);
const id = options => options && valid(options.noticeId) ? options.noticeId : '';
const query = noticeId => valid(noticeId) ? 'noticeId=' + encodeURIComponent(noticeId) : '';
const page = (noticeId, member, scene) => '/pages/notices/notices?member=' + (member ? '1' : '0') +
  (valid(noticeId) ? '&id=' + encodeURIComponent(noticeId) : '') + (scene ? '&scene=' + encodeURIComponent(scene) : '');
module.exports = { valid, id, query, page };
