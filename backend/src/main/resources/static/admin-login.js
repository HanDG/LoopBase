/* Passwords stay in this page's memory; stale requests never own a newer login. */
(() => {
  const $ = id => document.getElementById(id);
  let generation = 0, proof = null, busy = false;
  const token = () => localStorage.getItem(TOKEN_KEY);
  const owns = (seq, original) => generation === seq && token() === original;
  function message(id, text = '') { $(id).textContent = text; $(id).hidden = !text; }
  function pending(value) {
    busy = value;
    $('login-submit').disabled = value;
    $('change-submit').disabled = value;
    $('login-submit').textContent = value ? '正在登录…' : '登录 →';
    $('change-submit').textContent = value ? '正在保存…' : '保存密码并进入 →';
    $('login-form').setAttribute('aria-busy', String(value));
    $('change-form').setAttribute('aria-busy', String(value));
  }
  function clearPasswords() {
    proof = null;
    for (const id of ['password', 'new-password', 'confirm-password']) {
      $(id).value = ''; $(id).type = 'password';
    }
    document.querySelectorAll('[data-reveal]').forEach(button => {
      button.textContent = '显示'; button.setAttribute('aria-pressed', 'false');
      button.setAttribute('aria-label', '显示密码');
    });
  }
  function back() {
    generation++;
    clearPasswords(); pending(false);
    message('login-error'); message('change-error');
    $('change-view').hidden = true; $('login-view').hidden = false;
    $('password').focus();
  }
  function enter(result) {
    if (!result.token || result.requiresPasswordChange) throw new Error('登录结果不完整，请重新登录');
    clearPasswords();
    localStorage.setItem(TOKEN_KEY, result.token);
    location.assign('dashboard.html');
  }
  $('login-form').addEventListener('submit', async event => {
    event.preventDefault();
    if (busy || !$('login-form').reportValidity()) return;
    const seq = ++generation, original = token();
    const credentials = {username: $('username').value.trim(), password: $('password').value};
    message('login-error'); pending(true);
    try {
      const result = await api('/api/auth/admin/login', {method: 'POST', needAuth: false, body: credentials});
      if (!owns(seq, original)) return;
      if (result.requiresPasswordChange) {
        proof = credentials; $('password').value = '';
        $('login-view').hidden = true; $('change-view').hidden = false;
        $('new-password').focus();
      } else { enter(result); }
    } catch (error) {
      if (owns(seq, original)) message('login-error', error.status ? error.message : '暂时无法连接，请稍后重试');
    } finally { if (owns(seq, original)) pending(false); }
  });
  $('change-form').addEventListener('submit', async event => {
    event.preventDefault();
    if (busy || !proof || !$('change-form').reportValidity()) return;
    const password = $('new-password').value;
    if (password !== $('confirm-password').value) {
      message('change-error', '两次输入的密码不一致，请重新确认'); $('confirm-password').focus(); return;
    }
    if (password.length < 12 || password.length > 128 || !password.trim()) {
      message('change-error', '新密码需为 12–128 个字符'); return;
    }
    const seq = ++generation, original = token();
    const body = {username: proof.username, currentPassword: proof.password, newPassword: password};
    message('change-error'); pending(true);
    try {
      const result = await api('/api/auth/admin/initial-password', {method: 'POST', needAuth: false, body});
      if (!owns(seq, original)) return;
      enter(result);
    } catch (error) {
      if (owns(seq, original)) message('change-error', error.status ? error.message : '保存结果暂未确认，请返回并尝试用新密码登录');
    } finally { if (owns(seq, original)) pending(false); }
  });
  $('back-login').addEventListener('click', back);
  document.querySelectorAll('[data-reveal]').forEach(button => button.addEventListener('click', () => {
    const input = $(button.dataset.reveal), visible = input.type === 'password';
    input.type = visible ? 'text' : 'password';
    button.textContent = visible ? '隐藏' : '显示';
    button.setAttribute('aria-label', visible ? '隐藏密码' : '显示密码');
    button.setAttribute('aria-pressed', String(visible));
  }));
  window.addEventListener('storage', event => { if (event.key === TOKEN_KEY || event.key === null) back(); });
  window.addEventListener('pagehide', back);
})();
