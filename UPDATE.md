社区维护的 ANI-RSS OpenList fork，基于上游 v3.3.3，发布标签 v3.3.3-openlist。

- 同步 v3.3.1 至 v3.3.3，支持桌面端托管 JAR，优化合集、Bangumi 搜索、预览和订阅管理界面，更新依赖。
- 跟随上游调整发布方式，提供 JAR 和 Temurin、OpenJ9 多架构镜像。Windows 可通过 Java 25 运行 JAR。旧版本的 EXE 仍可在对应 Release 下载。
- 合集界面继续提示 OpenList 会下载整个种子。排除规则应用于归档，排除文件留在隔离暂存目录。
- 内置更新检查使用本 fork 的 Release，已有通知成功记录跨版本继续用于去重。旧系统通知渠道按已移除类型处理。

升级时保留配置、OpenList 任务记录、通知成功记录、种子缓存和下载文件。
