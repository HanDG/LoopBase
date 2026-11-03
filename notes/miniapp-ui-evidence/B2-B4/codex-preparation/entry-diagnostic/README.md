# 入口有界诊断（2026-11-03）

DSH 停写后，Codex 唯一写入者仅接管 final 运行副本，十次 CLI 调用及脱敏结果见 [calls.json](calls.json)；[实际工作台截图](workbench-owner.jpg)。未读取 token 或私有配置。

起始 tenants 的 state=ready、kind=PLATFORM、errorMessage 为空，merchants 中 tenantId 1/2 均 OWNER；该页 data 本无顶层 roleType。对完整 `button[data-tenant-id='1']` 元素实际 tap 一次后，currentPage 由 `pages/tenants/tenants` 进入 `pages/workbench/workbench`，workbench 的 roleType=OWNER。工作台 `aiScope=1:1:OWNER`，该字段由 briefing-context 的 actorId:tenantId:role 组装，因此显示 tenantId=1；这是页面作用域读回，不是另行调用 /api/me。截图为 592×1280 像素，非 CSS 宽度证明。

此次复现成功支持之前的定位/断言问题，不证明之前具体点击为何未跳转，也不能由此排除其他产品缺陷或判 UI PASS。只做诊所选择与读取，未做客户、积分、预约、邀请、换号写入；未进行真实微信、手机号授权、LLM、真机或部署。核验的 tenants JS/WXML 与 workbench JS 哈希见 calls.json，均与 final Git blob 清单一致。当前已停止 GUI 操作。
