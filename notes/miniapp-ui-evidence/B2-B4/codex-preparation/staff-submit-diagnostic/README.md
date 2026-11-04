# staff邀请：CLI tap与原生点击对照

2026-11-04。执行工具Codex、现有微信开发者工具CLI及computer-use `@oai/sky`；模型具体标识未由本轮工具返回，不推断。本次为交回异常的定向诊断，不是B4独立验收。起点HEAD `45833f4`；DSH session-08已停写，只读保留。未修改产品、运行副本、配置或CLI桥，未创建邀请、撤权或换号。

## 可重复信号

Windows现有final工程停在OWNER的staff页。`cli-tap-probe.ps1`是仅Windows DevTools的诊断重放，不是后端/数据库脚本或CI测试：读取pendingInvitations，实际向`#staff-phone`输入123，CLI tap `form.staff__form button`，再读phone/errorMessage；期望校验“请输入正确的手机号”。连续两次执行均退出1且errorMessage为空，第二次结构化输出见`cli-tap-red.json`。该脚本会改变页面输入/反馈，不触发合法邀请；应只在该隔离现场重放。

运行态只读检查：按钮text=发送邀请、property(form-type)=submit、property(disabled)=false；outerWxml为`<button class="lb-btn lb-btn-primary" disabled="false" form-type="submit">发送邀请</button>`。源码formType在当前运行中已编译为form-type，未因此改产品。

## 单变量对照

输入保持123，选择`LoopBase-B234-final`原生窗口并激活；通过最新窗口截图定位“发送邀请”，用sky.click发送真实鼠标输入（不是handler、trigger submit、mock或用户亲点）。立即出现前端校验提示；CLI读回errorMessage同文案，见`native-click-validation.txt`及原图。再次正常输入123清空反馈，确认errorMessage为空，再原生点击，第二次得到同一提示，见`native-click-validation-repeat.txt`。sky窗口截图曾被Codex遮挡，激活目标并重新观察后才点击，未按遮挡图点击。

`invitations-after.txt`读回pendingInvitations=[]；全部动作只使用非法短号。未抓取网络，不声称已验合法邀请请求/服务端拒绝。当前末态OWNER、staff、输入123及校验提示；未清storage或重启。原始DSH报告中的“可能toast”不当成根因：本次成功反馈明确是页面errorMessage及可见提示。

## 判断与范围

证据支持**当前工具tap与原生鼠标点击的form submit行为不同**，尚无该按钮产品失效证据。CLI tap探针仍会红，本轮没有修复CLI桥，不称桥或业务功能已修复；恢复方案是合法表单提交使用原生点击/用户实际点击并读回结果。未验证其他表单/桥版本，不泛化所有tap；profile也是form提交，续跑换号前应同样核对真实提交。属性/禁用及误点假设已用运行态和文本核对，后端拒绝不能解释非法短号缺失前端反馈。

本轮不为适配工具新增bindtap或绕过表单事件，不加新业务测试；保留最小现场诊断和两种输入通道的结果。DSH本次6项原证据SHA另经复算通过，原图08-03与08-05同SHA，不重复算独立证据。原报告到执行卡链接层级不对，正确入口见[更新后的会话08卡](../../../../../docs/2026-11-04-b2-b4-dsh-session-08.md)。合法743邀请、非老板拒绝、撤甲后742邀请恢复均仍未验证。

技能：使用diagnosing-bugs复现/对照，computer-use完成原生点击。官方微信button/form网页本轮读取失败，未依据其他平台文档裁定WXML兼容性；以上结论以当前运行态为据。真实微信、手机号授权、LLM、真机、上传、部署及B5保持暂停。
