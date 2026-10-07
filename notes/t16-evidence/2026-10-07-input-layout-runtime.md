# 输入框裁切：运行时复核

日期：2026-10-07。起点 `99fc107`。用户明确反馈重新编译后仍裁切，并要求检查其他页面。Codex 当前主代理单写（模型未显式指定）；不扩大认证或平台功能。

## 根因与处理

- [用户截图](input-clipping-user-before.png)显示修改手机号输入框提示文字被裁切。
- 微信开发者工具实际输入框为 **22.3984375px 高、上下 padding 各 9px、字体 15px、border-box**。即使不扣边框，文字区域最多也只有 **4.3984375px**。当前源码已经是 88rpx 高、上下 padding=0；旧渲染值证明确实没有加载该修改。
- 按优先级排查编译缓存、重复项目加载关系、组件默认样式覆盖。只清理 `cleanCompileCache` 后刷新：同一项目 `D:\Project\LoopBase` 的“我的”输入框实际变为 **45px 高、padding=0/0**，确认编译缓存保留旧 WXSS 为本次现场根因。没有清除存储、微信授权或会话缓存。
- 全仓小程序共四处 input。staff/profile 已在前一提交设置上述尺寸；本次将 index 登录与 login-confirm 确认码的 input 同样设为 `border-box; height:88rpx; padding:0 20rpx`。不新增组件、依赖或业务逻辑。

## 可重复检查与结果

现成微信开发者工具 2.02.2609231 自带 wechatide-skill 0.3.11；用户完成工具所需的 Codex 连接授权。以该工具的原生元素 `size/style` 接口读取实际渲染尺寸，不用 Node 状态回归代替原生测量。

检查：[check-input-visible-height.ps1](check-input-visible-height.ps1)。当前页面具备目标输入框时在项目根运行：

```powershell
& notes/t16-evidence/check-input-visible-height.ps1 -Selector '#profile-new-phone'
```

检查计算真实框高减上下 padding 的可用高度上限，比较文字行高。`normal` 使用 1.4em 的保守估计，边框没有计入上限；这是几何条件检查，不能替代逐像素截图/字形验收。当前 45px 与所需 21/25.2px 间有充足余量。

- [捕获的旧运行值](input-layout-before.json)走同一检查得到 [RED](input-layout-red.txt)：最大文字区域 4.3984375px，小于估计文字行 21px。
- [我的](input-layout-green.txt)：45px、padding=0/0、文字行估计 21px，通过。
- [员工邀请](input-layout-staff-green.txt)：45px、padding=0/0、文字行估计 21px，通过。
- [登录](input-layout-login-green.txt)：45px、padding=0/0、文字行估计 21px，通过。
- [登录确认](input-layout-confirm-green.txt)：45px、padding=0/0、文字行估计 25.2px，通过。

我的/员工邀请使用真实现有老板会话，只读加载。当前已绑定、无管理员事务，因此登录/登录确认两页仅临时 setData 展示布局、禁用提交按钮；退出这些临时页面后数据随页面卸载丢弃。没有首绑、确认、拒绝、员工邀请或撤权提交，不能把这两个显示检查记成认证/管理员旅程通过。

既有页面补齐检查 18/18、T7 小程序状态机检查通过，差异空白检查通过；纯 WXSS 修正未重跑后端测试或重启后端。截图工具调用未得到有效画面（返回 aborted/APPID_ERROR），没有归档假 GREEN 截图；本轮归档的是原生实际尺寸/样式检查。

## 环境与交接

工具安装诊断初次因安装路径空格造成命令引用失败；使用同一目录的 Windows 短路径诊断后 compatible=true，再完成版本/登录状态检查与用户工具授权，未安装或更新工具。首次运行时查询超时，复用已开项目窗口后元素查询可用；刷新后的页栈变化导致一次 waitForSelector 取证超时，改在稳定页栈导航后读取，未把超时当业务故障。

其他 unknown dirty 文件保持原样，env/AppSecret 未读、未提交；只提交本次两处 WXSS、检查与证据/主记录，未 push。不改变 T16/T17、M5/GO/生产状态；真人前台、真机及管理员现场仍待补。
