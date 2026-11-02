# 运行来源补充核对

2026-11-02 复核 `supplement-evidence/comparison-manifest.json` 所列运行副本文件 SHA-256：baseline 79 项均与清单中的运行哈希一致；final 80 项中，79 项一致，唯一变化为允许本地覆盖的 `project.config.json`。产品源码冻结于 `3ac8173`；baseline 为 `ab330676f75064d43db2bafdf578603d8fd8872c`。原清单及 DSH 证据保持原样。

- final 配置原清单运行 SHA-256：`f0177fa27001c73396ca1624f30bf820c65274affe88a6439c83017d9dfeec19`。
- 本次实际运行 SHA-256：`83a5d68008c4d3461e5b00c3fe14fb0ea3138fb469d350068973236e0bfc4c03`，实际字节见同目录 `final-project.config.json`。
- 开发者工具后来补入 setting 默认值：`compileWorklet=false`、`uploadWithSourceMap=true`、`packNpmManually=false`、`minifyWXSS=true`、`minifyWXML=true`、`localPlugins=false`、`disableUseStrict=false`、`condition=false`。此项属于清单允许的本地配置覆盖，并非产品源码修改。不能再称所有运行文件与原清单哈希完全一致。

权限依据：`docs/superpowers/plans/2026-10-25-dental-appointments.md:27` 明确允许 OWNER 与 FRONTDESK 均维护开放范围、登记处理本诊所预约；客户只读可选范围。牙医看到开放设置符合该计划，不据此改产品权限。
