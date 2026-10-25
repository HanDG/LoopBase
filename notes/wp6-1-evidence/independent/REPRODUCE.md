# 独立验收证据与复跑

固定源码：07509f8d416d6e09940f2f1dd13936c968a5ef24..803d374c15bddd41c8e4b0e3665bb5bc6aa36606。包内不含产品源码或编译产物；引用仓库当前固定Head，不能在其他Head复跑后冒称本次结果。

本包解压到 `/tmp/wp61-independent-20261025` 可恢复既有绝对路径。先确保共享 `loopbase_test` 无其他测试写入，使用 WSL Ubuntu-Hermes / JDK17 / Node22，loopbase-pg 55432。补目录和只读源码符号链接：

```bash
mkdir -p /tmp/wp61-independent-20261025/notes/{wp5-2-evidence,wp5-3-evidence,wp6-1-evidence}
ln -s /mnt/d/Project/LoopBase/backend/src /tmp/wp61-independent-20261025/backend/src
```

只需恢复源码链接一次；已存在时不要重复创建。完整及专项命令见 report.md。`extra/tests/` 包含独立专项源码与仅用于测试复用的当前 AppointmentIT/AbstractPostgresIT，全部留在临时工程，不编入产品仓库。`extra/pom.xml` 指向固定仓库main源码和本临时tests。当前 independent* 共20项，历史实际执行分为19+1。

原始/合并统计：`surefire-full-first/` 为首轮769/0/1/0原报告；`backend/target/surefire-reports/` 保留其余首轮报告，仅NotificationIT被46/0/0/0重跑替换，所以当前集合769/0/0/0且23具体IT。两者不能相加。`surefire-extra-19/`与`extra/target/surefire-reports/`分别为独立19项和大版本1项。`counts.json`给出各集合计数。

Page只读入口重定向负例日志至/tmp；`fresh-http-page.cjs`将预约Page的id-http/scope-http读源替换成独立HTTP产物。`ownership-negative.log`的exit1是预期负例失败。编译首错日志只记录临时探针调用类型错误，未执行产品测试。

`snapshot-independent.json`仅查询本任务现场库15张业务表；不要将复跑测试指向此现场库。现场实际业务与真实公众号均未由独立验收者操作。
