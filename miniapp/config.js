/**
 * 小程序全局配置（计划 T7 / D13、§6.6 v3.1）。
 *
 * baseUrl：Windows 本机后端，开发者工具与手机共用电脑的局域网地址。
 * 手机与电脑需在同一局域网；电脑 IP 变化时更新此值。
 * 需勾选「不校验合法域名」（调研 §1.6 补 2 等级 A）。
 *
 * fakeIdentity：仅 fake 联调构建置 true——
 *   - 渲染 index 页「模拟身份」面板（sim-admin / sim-boss / sim-frontdesk）；
 *   - 选中后登录/绑定 code 不再取 wx.login，而是 dev:openid:<所选>
 *     （后端 FakeMiniappSessionExchange 透出对应 openid，§6.6）；
 *   - 切换身份清除既有本地会话存储。
 *   默认 false：面板不渲染、不接管 wx.login（真实模式只接受真实微信授权）。
 */
module.exports = {
  baseUrl: 'http://192.168.88.61:8090',
  fakeIdentity: false,
  fakeMemberAuthorization: false,
  phoneAuthorizationEnabled: false, // Real phone capability is pending; do not ask for consent yet.
  memberFixtures: [],
  simIdentities: ['sim-admin', 'sim-boss', 'sim-frontdesk'],
  storage: {
    token: 'loopbase_token',
    simIdentity: 'loopbase_sim_identity'
  }
};
