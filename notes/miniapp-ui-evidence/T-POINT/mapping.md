# T-POINT 旧文案 → 新文案清单

由替换映射表生成；每条规则执行时均断言命中次数等于「次数」列。路径前缀：`miniapp/pages/`（小程序）、`backend/src/main/java/com/loopbase/kernel/`（服务端）。

合计 118 条规则、125 处替换、21 个源文件；另有测试断言 1 处（见末行）。

| # | 文件 | 旧 | 新 | 次数 | 类别 |
|---|---|---|---|---|---|
| 1 | briefing/briefing.js | `Point仍按独立权限。` | `积分仍按独立权限。` | 1 | 弹窗/提示 |
| 2 | briefing/briefing.wxml | `>Point 概况</button>` | `>积分概况</button>` | 1 | 标题/正文 |
| 3 | briefing/briefing.wxml | `Point是独立开关。` | `积分是独立开关。` | 1 | 标题/正文 |
| 4 | briefing/briefing.wxml | `<view class="title">Point 查看权限</view>` | `<view class="title">积分查看权限</view>` | 1 | 标题/正文 |
| 5 | briefing/briefing.wxml | `设置 Point 查看权限` | `设置积分查看权限` | 1 | 标题/正文 |
| 6 | briefing/briefing.wxml | `Point 概况 · 累计 / 当前` | `积分概况 · 累计 / 当前` | 1 | 标题/正文 |
| 7 | briefing/briefing.wxml | `{{detail.points.balance}} Point<` | `{{detail.points.balance}} 分<` | 1 | 数量单位 |
| 8 | briefing/briefing.wxml | `老板尚未开放Point查看。` | `老板尚未开放积分查看。` | 1 | 错误/权限提示 |
| 9 | briefing/briefing.wxml | `累计Point概况` | `累计积分概况` | 1 | 标题/正文 |
| 10 | briefing/briefing.wxml | `{{item.remaining}} Point{{` | `{{item.remaining}} 分{{` | 1 | 数量单位 |
| 11 | briefing/briefing.wxml | `也不冻结Point。` | `也不冻结积分。` | 1 | 标题/正文 |
| 12 | exchanges/exchanges.js | `正整数 Point，勿填小数或零。` | `正整数积分数量，勿填小数或零。` | 1 | 错误/权限提示 |
| 13 | exchanges/exchanges.js | `' Point，通过'` | `' 分，通过'` | 1 | 弹窗/提示 |
| 14 | exchanges/exchanges.js | `' Point？'` | `' 分？'` | 1 | 弹窗/提示 |
| 15 | exchanges/exchanges.json | `"Point 兑换"` | `"积分兑换"` | 1 | 标题/正文 |
| 16 | exchanges/exchanges.wxml | `'我的 Point 兑换' : '诊所 Point 处理'` | `'我的积分兑换' : '诊所积分处理'` | 1 | 标题/正文 |
| 17 | exchanges/exchanges.wxml | `{{balance}} Point<` | `{{balance}} 分<` | 1 | 数量单位 |
| 18 | exchanges/exchanges.wxml | `{{activeRequest.pending}} Point 申请中` | `{{activeRequest.pending}} 分申请中` | 1 | 数量单位 |
| 19 | exchanges/exchanges.wxml | `item.points : item.actualPoints}} Point<` | `item.points : item.actualPoints}} 分<` | 1 | 数量单位 |
| 20 | exchanges/exchanges.wxml | `item.pending + ' Point'` | `item.pending + ' 分'` | 1 | 数量单位 |
| 21 | exchanges/exchanges.wxml | `item.redeemed + ' Point'` | `item.redeemed + ' 分'` | 1 | 数量单位 |
| 22 | exchanges/exchanges.wxml | `item.originalPoints + ' Point'` | `item.originalPoints + ' 分'` | 1 | 数量单位 |
| 23 | exchanges/exchanges.wxml | `{{detail.points}} Point<` | `{{detail.points}} 分<` | 1 | 数量单位 |
| 24 | exchanges/exchanges.wxml | `{{detail.redeemed}} Point<` | `{{detail.redeemed}} 分<` | 1 | 数量单位 |
| 25 | exchanges/exchanges.wxml | `{{detail.pending}} Point<` | `{{detail.pending}} 分<` | 1 | 数量单位 |
| 26 | exchanges/exchanges.wxml | `{{item.actualPoints}} Point（` | `{{item.actualPoints}} 分（` | 1 | 数量单位 |
| 27 | exchanges/exchanges.wxml | `{{detail.actualPoints}} Point<` | `{{detail.actualPoints}} 分<` | 1 | 数量单位 |
| 28 | exchanges/exchanges.wxml | `{{detail.originalPoints}} Point<` | `{{detail.originalPoints}} 分<` | 1 | 数量单位 |
| 29 | exchanges/exchanges.wxml | `{{item.pointsAfter}} Point<` | `{{item.pointsAfter}} 分<` | 1 | 数量单位 |
| 30 | exchanges/exchanges.wxml | `<label>Point · 必填` | `<label>积分数量 · 必填` | 1 | 标题/正文 |
| 31 | exchanges/exchanges.wxml | `aria-label="本次兑换 Point"` | `aria-label="本次兑换积分数量"` | 1 | 无障碍 |
| 32 | exchanges/exchanges.wxml | `{{activeRequest.pending}} Point。` | `{{activeRequest.pending}} 分。` | 1 | 数量单位 |
| 33 | exchanges/exchanges.wxml | `{{preview}} Point；` | `{{preview}} 分；` | 1 | 数量单位 |
| 34 | exchanges/exchanges.wxml | `? 'Point' : ''` | `? '分' : ''` | 1 | 数量单位 |
| 35 | member-home/member-home.wxml | `>剩余 Point<` | `>剩余积分<` | 1 | 标题/正文 |
| 36 | member-home/member-home.wxml | `查看 Point 明细` | `查看积分明细` | 2 | 无障碍 |
| 37 | member-home/member-home.wxml | `正在读取您的 Point…` | `正在读取您的积分…` | 1 | 标题/正文 |
| 38 | member-home/member-home.wxml | `{{activeRequest.pending}} Point 申请中` | `{{activeRequest.pending}} 分申请中` | 1 | 数量单位 |
| 39 | member-home/member-home.wxml | `aria-label="重新读取 Point"` | `aria-label="重新读取积分"` | 1 | 无障碍 |
| 40 | member-points/member-points.json | `"我的 Point"` | `"我的积分"` | 1 | 标题/正文 |
| 41 | member-points/member-points.wxml | `'Point 记录' : '我的 Point'` | `'积分记录' : '我的积分'` | 1 | 标题/正文 |
| 42 | member-points/member-points.wxml | `'Point 变动'` | `'积分变动'` | 1 | 标题/正文 |
| 43 | member-points/member-points.wxml | `{{item.signedDelta}} Point<` | `{{item.signedDelta}} 分<` | 1 | 数量单位 |
| 44 | member-points/member-points.wxml | `aria-label="加载更多 Point 记录"` | `aria-label="加载更多积分记录"` | 1 | 无障碍 |
| 45 | member-points/member-points.wxml | `{{detail.signedDelta}} Point<` | `{{detail.signedDelta}} 分<` | 1 | 数量单位 |
| 46 | member-points/member-points.wxml | `{{detail.balanceBefore}} Point<` | `{{detail.balanceBefore}} 分<` | 1 | 数量单位 |
| 47 | member-points/member-points.wxml | `{{detail.balanceAfter}} Point<` | `{{detail.balanceAfter}} 分<` | 1 | 数量单位 |
| 48 | notices/notices.js | `也不改变 Point 或申请。` | `也不改变积分或申请。` | 1 | 弹窗/提示 |
| 49 | notices/notices.wxml | `{{item.content.signedDelta}} Point<` | `{{item.content.signedDelta}} 分<` | 1 | 数量单位 |
| 50 | notices/notices.wxml | `{{item.content.requested}} Point<` | `{{item.content.requested}} 分<` | 1 | 数量单位 |
| 51 | notices/notices.wxml | `{{detail.content.signedDelta}} Point<` | `{{detail.content.signedDelta}} 分<` | 1 | 数量单位 |
| 52 | notices/notices.wxml | `{{detail.content.balance}} Point<` | `{{detail.content.balance}} 分<` | 1 | 数量单位 |
| 53 | notices/notices.wxml | `{{detail.content.actualPoints}} Point<` | `{{detail.content.actualPoints}} 分<` | 1 | 数量单位 |
| 54 | notices/notices.wxml | `{{detail.content.requested}} Point ·` | `{{detail.content.requested}} 分 ·` | 1 | 数量单位 |
| 55 | notices/notices.wxml | `{{detail.content.redeemed}} Point<` | `{{detail.content.redeemed}} 分<` | 1 | 数量单位 |
| 56 | notices/notices.wxml | `{{detail.content.pending}} Point ·` | `{{detail.content.pending}} 分 ·` | 1 | 数量单位 |
| 57 | notices/notices.wxml | `{{detail.content.activePending}} Point，` | `{{detail.content.activePending}} 分，` | 1 | 数量单位 |
| 58 | patients/patients.wxml | `aria-label="客户 Point"` | `aria-label="客户积分"` | 1 | 无障碍 |
| 59 | patients/patients.wxml | `>Point ›<` | `>积分 ›<` | 1 | 标题/正文 |
| 60 | points/points.js | `ADD: '补加 Point', DEDUCT: '扣减 Point'` | `ADD: '补加积分', DEDUCT: '扣减积分'` | 1 | 系统标签 |
| 61 | points/points.js | `老板尚未开放 Point 查看权限。` | `老板尚未开放积分查看权限。` | 1 | 错误/权限提示 |
| 62 | points/points.js | `\|\| 'Point 记录'` | `\|\| '积分记录'` | 1 | 系统标签 |
| 63 | points/points.js | `重新填写本次 Point。` | `重新填写本次积分数量。` | 1 | 错误/权限提示 |
| 64 | points/points.js | `至少填写一项正整数 Point，` | `至少填写一项正整数积分数量，` | 1 | 错误/权限提示 |
| 65 | points/points.js | `请填写正整数 Point 和调整原因。` | `请填写正整数积分数量和调整原因。` | 1 | 错误/权限提示 |
| 66 | points/points.js | `'Point 已登记。'` | `'积分已登记。'` | 1 | 弹窗/提示 |
| 67 | points/points.json | `"Point 与奖励"` | `"积分与奖励"` | 1 | 标题/正文 |
| 68 | points/points.wxml | `>Point 明细</button>` | `>积分明细</button>` | 1 | 标题/正文 |
| 69 | points/points.wxml | `>当前剩余 Point<` | `>当前剩余积分<` | 1 | 标题/正文 |
| 70 | points/points.wxml | `只记录 Point 数量，` | `只记录积分数量，` | 1 | 标题/正文 |
| 71 | points/points.wxml | `<view class="title">调整 Point</view>` | `<view class="title">调整积分</view>` | 1 | 标题/正文 |
| 72 | points/points.wxml | `aria-label="补加 Point"` | `aria-label="补加积分"` | 1 | 无障碍 |
| 73 | points/points.wxml | `aria-label="扣减 Point"` | `aria-label="扣减积分"` | 1 | 无障碍 |
| 74 | points/points.wxml | `'奖励' : 'Point 记录'` | `'奖励' : '积分记录'` | 1 | 标题/正文 |
| 75 | points/points.wxml | `item.delta + ' Point'` | `item.delta + ' 分'` | 1 | 数量单位 |
| 76 | points/points.wxml | `{{recipient.points}} Point<` | `{{recipient.points}} 分<` | 1 | 数量单位 |
| 77 | points/points.wxml | `本次登记后余额 {{item.balanceAfter}} Point<` | `本次登记后余额 {{item.balanceAfter}} 分<` | 3 | 数量单位 |
| 78 | points/points.wxml | `'补加 Point' : '扣减 Point'` | `'补加积分' : '扣减积分'` | 1 | 标题/正文 |
| 79 | points/points.wxml | `aria-label="直接推荐奖励 Point"` | `aria-label="直接推荐奖励积分数量"` | 1 | 无障碍 |
| 80 | points/points.wxml | `aria-label="额外推荐奖励 Point"` | `aria-label="额外推荐奖励积分数量"` | 1 | 无障碍 |
| 81 | points/points.wxml | `placeholder="本次 Point，可留空"` | `placeholder="本次积分数量，可留空"` | 2 | 占位 |
| 82 | points/points.wxml | `当前余额 {{balance}} Point{{` | `当前余额 {{balance}} 分{{` | 1 | 数量单位 |
| 83 | points/points.wxml | `仍未兑现的 Point，` | `仍未兑现的积分，` | 1 | 标题/正文 |
| 84 | points/points.wxml | `<label>Point · 必填` | `<label>积分数量 · 必填` | 1 | 标题/正文 |
| 85 | points/points.wxml | `aria-label="调整 Point 数量"` | `aria-label="调整积分数量"` | 1 | 无障碍 |
| 86 | points/points.wxml | `{{previewBalance}} Point，` | `{{previewBalance}} 分，` | 1 | 数量单位 |
| 87 | points/points.wxml | `aria-label="保存 Point"` | `aria-label="保存积分"` | 1 | 无障碍 |
| 88 | points/points.wxml | `aria-label="取消 Point 表单"` | `aria-label="取消积分表单"` | 1 | 无障碍 |
| 89 | points/points.wxml | `<view class="title">Point 已登记</view>` | `<view class="title">积分已登记</view>` | 1 | 标题/正文 |
| 90 | points/points.wxml | `{{item.name}}：{{item.delta}} Point<` | `{{item.name}}：{{item.delta}} 分<` | 1 | 数量单位 |
| 91 | points/points.wxml | `当前 Point</button>` | `当前积分</button>` | 1 | 标题/正文 |
| 92 | points/points.wxml | `'推荐带来的额外奖励'}}：{{item.delta}} Point<` | `'推荐带来的额外奖励'}}：{{item.delta}} 分<` | 1 | 数量单位 |
| 93 | points/points.wxml | `查看领取人 Point<` | `查看领取人积分<` | 1 | 标题/正文 |
| 94 | points/points.wxml | `{{detail.delta}} Point<` | `{{detail.delta}} 分<` | 1 | 数量单位 |
| 95 | points/points.wxml | `{{detail.balanceAfter}} Point<` | `{{detail.balanceAfter}} 分<` | 1 | 数量单位 |
| 96 | points/points.wxml | `{{item.kindLabel}} {{item.delta}} Point<` | `{{item.kindLabel}} {{item.delta}} 分<` | 1 | 数量单位 |
| 97 | points/points.wxml | `牙医的 Point 查看权限` | `牙医的积分查看权限` | 1 | 标题/正文 |
| 98 | points/points.wxml | `本诊所 Point 及内部来源` | `本诊所积分及内部来源` | 1 | 标题/正文 |
| 99 | points/points.wxml | `允许牙医查看 Point` | `允许牙医查看积分` | 2 | 无障碍 |
| 100 | workbench/workbench.wxml | `{{item.remaining}} Point<` | `{{item.remaining}} 分<` | 1 | 数量单位 |
| 101 | workbench/workbench.wxml | `查看 Point 概况` | `查看积分概况` | 1 | 标题/正文 |
| 102 | workbench/workbench.wxml | `Point / 申请概况` | `积分 / 申请概况` | 1 | 标题/正文 |
| 103 | workbench/workbench.wxml | `Point 查看权限` | `积分查看权限` | 2 | 无障碍 |
| 104 | briefing/DatabaseSummarySource.java | `"Point计算依据"` | `"积分计算依据"` | 1 | 系统标签 |
| 105 | ledger/MemberPointService.java | `"Point 补加":"Point 扣减"` | `"补加积分":"扣减积分"` | 1 | 系统标签 |
| 106 | ledger/PointExchangeService.java | `"老板尚未开放 Point 查看权限"` | `"老板尚未开放积分查看权限"` | 1 | 错误/权限提示 |
| 107 | ledger/PointExchangeService.java | `"当前 Point 余额不足，本次未保存"` | `"当前积分余额不足，本次未保存"` | 2 | 错误/权限提示 |
| 108 | ledger/PointExchangeService.java | `"当前 Point 余额不足，请按当前余额申请"` | `"当前积分余额不足，请按当前余额申请"` | 1 | 错误/权限提示 |
| 109 | ledger/PointService.java | `"仅老板可登记或调整 Point"` | `"仅老板可登记或调整积分"` | 1 | 错误/权限提示 |
| 110 | ledger/PointService.java | `"老板尚未开放 Point 查看权限"` | `"老板尚未开放积分查看权限"` | 1 | 错误/权限提示 |
| 111 | ledger/PointService.java | `"Point 只接受正整数，请勿填写小数或零"` | `"积分数量只接受正整数，请勿填写小数或零"` | 1 | 错误/权限提示 |
| 112 | ledger/PointService.java | `"Point 数量超出可保存范围"` | `"积分数量超出可保存范围"` | 1 | 错误/权限提示 |
| 113 | ledger/PointService.java | `"当前 Point 余额不足，本次未保存，请另行处理"` | `"当前积分余额不足，本次未保存，请另行处理"` | 1 | 错误/权限提示 |
| 114 | ledger/PointService.java | `"请至少填写一位推荐人的正整数 Point"` | `"请至少填写一位推荐人的正整数积分数量"` | 1 | 错误/权限提示 |
| 115 | ledger/PointService.java | `"请填写正整数 Point"` | `"请填写正整数积分数量"` | 1 | 错误/权限提示 |
| 116 | memory/BriefingService.java | `"老板尚未开放Point查看"` | `"老板尚未开放积分查看"` | 1 | 错误/权限提示 |
| 117 | notification/NoticeEvents.java | `"Point补加"` | `"补加积分"` | 1 | 系统标签 |
| 118 | notification/NoticeEvents.java | `"Point扣减"` | `"扣减积分"` | 1 | 系统标签 |
| T1 | backend/src/test/.../channel/member/MemberPointIT.java:112 | `"Point 补加"` | `"补加积分"` | 1 | 测试断言（同步 MemberPointService 标签） |

按类别统计：弹窗/提示 5，标题/正文 32，数量单位 43，错误/权限提示 17，无障碍 14，系统标签 6，占位 1
