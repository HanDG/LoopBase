-- 集成测试专用库（实施计划 D10）：仅首次初始化数据目录时由 postgres 镜像自动执行；
-- 已有数据的卷不会重跑本脚本（重建测试库走 Flyway clean，不重建卷）。
CREATE DATABASE loopbase_test;
