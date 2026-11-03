# DSH 补验工具排障与精确操作补充

2026-11-03。承接[六项补验](2026-11-03-t-point-b1-dsh-final-gaps.md)。上一轮已停写。此单交给DSH后，DSH独占GUI、人工库与新证据写权；Codex只读。不要重做已过项；只补仍缺项，不配置新环境。

## 先让工具操作可复现

请先用你现有wechatide帮助/工具schema确认支持的页面读取、evaluate/受控mock、元素查询、tap、截图能力，保存实际工具名及参数样例（不存token/密钥）。Codex当前工具集中没有你的wechatide桥，PowerShell也未发现同名CLI，因此不要假设Codex可以接着执行未记录的命令。若它是虚拟命令/DSH插件，说明这一点即可。每个阻碍须附实际调用与具体错误；不要仅写“未构造/未找到稳定选择器”。

## 具体目标及选择器

1. **多诊所**：在联合多诊所客户本人首页，实际点“更换诊所 / 重新进入”。读取当前page.route、options（scene/choose）、`_chooseClinic`、fixtureIndex和当前材料label；选多诊所材料后再读一次。预期options.choose为字符串1，`_chooseClinic===true`。然后点`button[aria-label="重新登录核对"]`，在任何后续点击前截图诊所列表。若工具重进URL丢了choose，改从首页原按钮进入，不修改业务字段伪造正常流程；保留URL/选项证据。若实际选项正确仍直接进首页，再记录准确步骤及源码/运行文件哈希，不笼统判bug。
2. **原奖往返**：已知带原奖更正是patient4的entry **4**（原奖2，来自setup-evidence/samples.json第一对补加/扣减）。全部变动加载完后，实际点击`.member-points__entry[data-id="4"]`。若桥不支持属性选择器，查询所有`.member-points__entry`，读取各元素data-id属性后对目标元素tap，或实际滚动查找。详情读取`detail.originalEntryId`应为2，点击`button[aria-label="查看关联原奖励"]`，再点击`button[aria-label="返回上一页"]`。列表字段不一定带原奖id，不能据此说找不到。
3. **超范围**：老板给patient4补加填字符串`9223372036854775808`及人工原因，点击提交，预期正整数/范围错误、输入保留且余额仍80。超余额999已过不重做。牙医现有身份查看积分拒绝提示；老板`/pages/briefing/briefing`实际点`button[data-tab="overview"]`及`button[data-tab="settings"]`，不保存权限。积分来源在points详情/资料奖励区按既有入口；不要搜索不存在的按钮名。
4. **受控恢复/长文本**：允许在冻结页面的受控数据/读取响应层设置可见状态并恢复，标为“仅渲染模拟”。例如本人积分页在已加载状态保存原数据，展示`state:'error', busy:false, errorMessage:'人工模拟读取失败，请重试。'`；截图后实际点`button[aria-label="重新读取记录"]`，核对正常读取恢复。首页同理点原重试入口。busy/unknown及member无效入口/未开通、长姓名/诊所名/正负长数量，按实际字段保存→受控设置→截图→撤销；不能声称注入等于真实网络失败或真实保存。长数字保持字符串。不要直接调点击handler冒充tap。
5. **旧标题**：旧系统标签映射发生在notices.js的`display(row)`，原始字段为`row.content.title`。应在原页面读取响应的一个测试row设置原始title为`Point扣减`，让正常fetch→display→setData执行，再截图中文“扣减积分”，保存注入/恢复记录；**直接把页面title设置成中文不是映射验证**。若工具支持mock wx.request，仅拦选定只读GET一次，保留其他响应及恢复；不拦POST，不伪造业务成功。推荐/额外奖励隐私也优先现有本人正常通知，缺样本时明确受控响应展示范围。

新证据放`notes/miniapp-ui-evidence/T-POINT-B1/dsh-tooling-completion/`，包括工具能力说明、实际调用步骤、原图、恢复结果、SHA及两批分别的矩阵。已过分页、18位余额、999扣减错误和核心兑现取消不重跑。按此单补完后明确停写交回同一独立验收者。若确因工具无能力不能完成，给其准确错误/缺失能力和仍缺用例，不以未尝试代替工具限制；不改主计划、不commit/push、不B2、不真实调用/部署。
