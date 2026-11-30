// User-triggered device actions never write a contact result or finish a task.
function contactAction(kind, contact, isCurrent) {
  if (!isCurrent() || !contact || !['call', 'copy'].includes(kind)) return;
  const phone = String(contact.phone || '').trim();
  if (!/^[0-9]{6,20}$/.test(phone)) {
    wx.showToast({ title: '请先补充或更正联系电话', icon: 'none' });
    return;
  }
  const act = () => {
    if (!isCurrent()) return;
    if (kind === 'copy') {
      wx.setClipboardData({ data: phone });
      return;
    }
    wx.makePhoneCall({ phoneNumber: phone, fail: error => {
      if (isCurrent() && !/cancel/i.test(error.errMsg || ''))
        wx.showToast({ title: '未能拨号，可复制号码后联系', icon: 'none' });
    } });
  };
  if (kind === 'call' && contact.preference === 'DO_NOT_CONTACT') {
    wx.showModal({ title: '请确认本次联系', content: '这位联系人已表示不希望主动联系。请确认本次联系确有必要。', confirmText: '继续拨号', cancelText: '暂不联系', success: result => {
      if (result.confirm) act();
    } });
  } else act();
}
module.exports = contactAction;
