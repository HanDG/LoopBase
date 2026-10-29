# WP7.1 双轴只读辅助审查原结论

冻结：300e7a3...08e4c063。两位辅助者无文件写入、测试、GUI、云或凭据读取；均未参与实现。以下为原返回意见，主审复现、定级及补证后的最终判断以[首轮独立报告](../2026-10-29-wp7-1-implementation-independent-review.md)为准。

## /root/wp71_implementation_acceptance/standards

Standards静态发现P2×1、P3×1；P1×0。

- P2：deploy/npm_route.py:47–49，语法检查失败且尚未commit时，无条件写回original。若检查期间NPM/管理员已更新2.conf，其新配置会被覆盖；违背README的并发修改停止/保留现场。建议测试回调改写文件后抛错复现，回退前核对仍为本次changed。
- P3：scripts/loopbase-release-check.cjs:5，仅校验hostname，非批准端口如https://techspacex.tech:444/loopbase仍通过；应校验完整批准origin。
- 其余前置guard、显式local/fake、IT夹具、PC前缀/旧401归属、新库恢复、SSH管道及known_hosts静态未见实质违例。

## /root/wp71_implementation_acceptance/spec

24组与需求21行齐全；Native、进程恢复、备份与R1–R9/915复用分层清楚，没有把计划PASS当实现PASS。无业务/DDL/小程序产品范围扩展。

- 原建议P2证据缺口：C02要求门限前不乱判，handoff称NotificationIT覆盖，但相关测试先改两分钟前再tick，未见门限前tick保持SENDING断言，建议主审补证。
- 原建议P2配置边界候选：release checker不比port，8443超出批准NPM路由；交主审复现裁定。
- 独立求和915/38/27、0失败错误跳过；E01–E03缺口保留，只支持本地子范围。

主审处理：C02已独立30s/61s探针通过，不保留为缺陷；port实际复现后定P3；NPM反例实际复现定P2。辅助报告没有覆盖主审后来新增的恢复约束文本比较，后者仍待核。
