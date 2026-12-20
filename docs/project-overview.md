# 项目结构与下载流程

当前基线为上游 `v4.1.0`。下载器代码在 [ani-rss-plugin-openlist](https://github.com/KKKKeybird/ani-rss-plugin-openlist)，增强版通过官方 PluginService 加载。应用 POM 固定插件版本与 SHA-256，测试直接使用解包的发布类，生产包将完整插件 JAR 存入 `bundled/`。首次安装标记位于 `plugins/.openlist-initialized`，用户主动卸载后重启会尊重卸载结果。

## 模块

| 模块或目录 | 职责 |
| --- | --- |
| `ani-rss-application` | Java 25、Spring Boot 4.2.1 后端，HTTP API、RSS 订阅、下载管理、重命名、刮削及通知 |
| `ani-rss-ui` | Vue 3、Element Plus、Vite 前端，Maven 调用 Node/pnpm 构建后打包进应用 |
| `download` | `BaseDownload` 接口、内置下载器和可选合集能力。OpenList 来自外部 JAR |
| `util/other/TorrentUtil` | 按配置加载下载器 Bean，统一登录、下载、任务查询、标签、删除和保存位置操作 |
| `task` | RSS 检查、任务整理/通知、Bangumi 更新等循环任务，由 `TaskService` 启动 |
| `service/DownloadService` | 订阅下载策略、下载路径、完成通知等业务逻辑 |
| `service/CollectionService` | 上传种子的合集预览、过滤、集数和命名规则、合集下载分支 |
| `.github/workflows` | OpenList 回归与打包、手动发布 JAR 和镜像、上游仅在所有者明确要求时手动同步 |

## 普通 OpenList 下载

`TorrentUtil` → `OpenList.download` → 种子转磁力链接 → 创建独立暂存目录 → 提交 Driver 离线任务 → 轮询状态及重试 → 云端重命名和移动 → 验证文件可见 → 标记完成。

任务信息、标签和归档文件清单保存到配置目录的 `cache/openlist-tasks.json`。`OpenListUtil` 封装文件/任务 API，并检查 OpenList JSON 返回码和后台移动任务。`RenameTask` 周期调用任务查询、完成通知及配置允许的清理。

已有持久化归档计划的任务会先通过 OpenList 文件 API 检查目标目录。所有记录的目标文件均存在且大小符合记录后，保存完成状态并停止查询离线任务，避免 OpenList 清理任务历史后反复报 `task not found`。普通下载新计划记录每个文件的大小；旧版普通任务没有可靠的单文件大小，只按完整归档清单核对同名非空文件并重新统计大小。没有归档计划时不按相似文件名猜测完成状态。

完成任务统一检查自身记录的 `.ani-rss-openlist-<UUID>` 暂存目录，历史完成任务也会补做清理。递归确认没有任何文件后删除整个空目录树；排除文件或其他残留文件仍保留。清理使用原暂存路径，不受归档位置变更影响。清理结果持久化，非空目录或 API 失败最多每五分钟重查一次；清理失败不会回退下载完成状态。

## 合集下载

前端 `CollectionView` → `CollectionController` → `CollectionService.preview`。预览从 `TorrentMetadata` 读取文件及大小，应用匹配/排除规则，再通过 `RenameUtil` 生成目标名，支持集数偏移和字幕语言扩展名。

qBittorrent：暂停提交种子 → 查询种子文件 → 对排除文件设置优先级 0 → 按预览重命名 → 开始下载。

OpenList：先检查预览 → 提交整包离线任务到独立暂存目录 → 保存每个预览条目的源路径、目标名和大小 → 常规任务查询检测离线完成 → `OpenListCollectionOrganizer` 检查所有源文件与命名冲突 → 持久化整理计划 → 逐文件重命名和移动 → 核对目标文件大小 → 完成。服务重启后可以恢复已重命名或部分已移动的计划。

OpenList 的通用离线 API 没有种子内文件优先级，排除规则只控制归档，排除文件留在暂存目录。空预览、重复目标名、源文件缺失/不唯一、已有目标均不会覆盖归档文件。

## WebUI 任务清理

下载页按下载中、已完成、失败分组，支持单任务删除和失败任务批量清理。经鉴权的 `deleteDownloadTasks` 接口按服务端任务列表解析 ID（无 ID 时使用 hash），始终保留文件，并分别返回成功和失败的任务标识。批量清理会重新检查失败状态。OpenList 删除通过已完成及未完成任务列表确认远端是否存在；终态任务直接删除记录，活动任务先取消，远端已不存在时清理本地持久记录，接口失败则保留记录。删除中的普通下载线程发出取消信号，避免当前下载重试重新提交。

## 验证

```sh
mvn -B -pl ani-rss-application -am \
  -Dtest=SharedStrmPlaybackTest,SharedStrmDownloadTest,OpenListTaskStoreTest,OpenListUtilTest,OpenListCollectionOrganizerTest,OpenListCollectionServiceTest,OpenListUpstreamCompatibilityTest,OpenListCompletionVerifierTest,OpenListStagingCleanerTest,OpenListTaskDeletionTest,DownloadTaskDeletionTest,UpstreamBatchSubscriptionTest,OpenListRecoveryTest,OpenListOrdinaryPlanTest,UpstreamPinyinCompatibilityTest,UpstreamSubscriptionOverrideTest,UpstreamProcrastinatingTest,TorrentFilenameEncodingTest,CompletionNotificationDeliveryTest,NotificationResultTest,DownloadCompletionNotificationTest,RenameTaskNotificationTest,CompletionDispatchTest,OpenListCollectionNotificationTest,Upstream357CompatibilityTest,Upstream360NotificationTest,Upstream363LoginReminderTest,Upstream333CompatibilityTest,AuthUtilTest,WebFilterTest,ConfigControllerTest,RssSourceConverterTest,OffsetTest,DownloadPathResolverTest,BgmMetadataUtilTest,ItemsUtilTest,RenameUtilTest,Upstream339CompatibilityTest,AniRssApplicationTests#mailTest \
  -Dsurefire.failIfNoSpecifiedTests=false test
mvn -B package -DskipTests --file pom.xml
```

回归覆盖任务记录持久化、API 方法与错误处理、后台移动等待、合集多集及字幕归档、路径匹配、冲突与缺失文件、中断恢复、失效任务清理及删除失败保护、删除时中止当前下载，以及 qBittorrent 保留文件删除和上游配置兼容。

OpenList 合集独立保存通知所需的 Ani 快照，查询任务时提供给完成通知流程，不插入 `ANI_LIST`，也不触发 RSS 检查、刮削或订阅完结迁移。旧合集按已记录的任务名称、字幕组和实际目录提供通知上下文，不推断缺失元数据。新合集显式关闭通知时保留该设置，旧合集按当前全局完成渠道处理。完成标签和按渠道的持久化成功记录继续去重，未完成任务不发送。合集通知模板使用任务实际目录；缺失日期、季号及单集信息留空。云端合集不执行仅适用于本地文件的移动/上传通知渠道。`OpenListCollectionNotificationTest` 覆盖提交持久化、跨重启、旧任务补通知、关闭通知、完成确认、模板和模拟 SMTP 提交；不发送真实邮件。

上游 v3.2.52 的默认重命名设置启用剔除年份及 TMDB ID；已有配置中明确保存的开关继续保留，缺失字段沿用新默认值。新增回归通过真实配置加载流程检查 OpenList 设置保留及重命名结果。前端同步页面默认宽度 3200、AniBT 图标和依赖；Maven clean 插件清理 dist。

上游 v3.2.53–v3.2.57 增加 `offset` 策略包和 `OffsetTypeEnum`。旧配置缺少 `offsetType` 时使用 Auto，新配置可选择 Bangumi；主/备用 RSS 共用策略实例但分别计算偏移。Bangumi 首集缓存使用稳定条目 ID，剧集标题与进度关联按所选编号策略匹配。MCP 接收完整订阅对象用于预览、添加、编辑，文件删除默认关闭。新增 `Upstream357CompatibilityTest` 验证偏移（含半集及空 RSS）、策略缓存、主/备用 RSS、日期和合集通知快照重启、重命名、MCP 的覆盖及删除边界。

上游 v3.2.58–v3.2.60 新增 AstrBot 渠道及图文上传、通知管理界面和 AnimeGarden 图片接口调整。新渠道接入现有完成通知重试和持久化去重；旧渠道计算摘要时排除新增且与该渠道无关的 AstrBot 字段，以兼容已写入的成功记录。`Upstream360NotificationTest` 通过本地模拟 HTTP 服务验证文本、图片、API 失败及上传权限错误，并验证旧记录跨重启只重试失败渠道。Linux 安装/管理脚本及 docker/run.sh 补下载地址指向本 fork，脚本做语法验证，不在生产环境执行安装。

上游 v3.2.61–v3.2.63 将 WASM 播放器改为打开时动态加载，并在登录用户名和密码均为默认值时显示提示。后端在脱敏前计算提示状态，设置页支持直接定位安全页签。新增 `Upstream363LoginReminderTest`，覆盖旧配置及只修改用户名或密码的判断。发布使用 Maven 的 `windows` profile 打包 JAR 和 EXE，Temurin 和 OpenJ9 构建主动拉取基础镜像。

上游 v3.3.1–v3.3.3 将桌面端从 Java 主程序拆出，移除 Java 托盘、开机自启、独立 EXE/DMG 构建和系统通知渠道。新版 OpenList 合集界面继续显示整包下载与排除文件说明。内置更新检查指向 fork Release，应用版本比较忽略 OpenList 标签后缀。旧配置保留 `systemMsg` 字段供既有完成通知摘要使用，系统通知渠道正常跳过。发布继续提供 Temurin 和 OpenJ9 镜像，Release 附件为 JAR。

上游 v3.3.4 在单个 RSS 内处理同集洗版时，按发布时间保留最新条目。备用 RSS 的配置缺省值改为启用，旧配置保存的开关仍生效。`OpenListUpstreamCompatibilityTest` 覆盖两种 RSS 条目顺序、缺失日期及 OpenList 旧配置的备用 RSS 开关。

## 上游 v3.3.5–v3.3.9 同步（2026-12-13）

同步 Jellyfin 刷新兼容、在线主题、JVM 状态、统一 RSS 数据源与 MCP 查询、邮件模板、鉴权并发及后台任务退出机制。下载路径解析委托给上游的 `DownloadPathResolver`。新版下载器设置保留 OpenList Token、Driver、超时与重试配置，合集继续提示整包下载和筛选归档，下载列表保留失败分组、保留文件删除及清理。回归同时运行原有 OpenList 用例和上游新增核心业务测试。

## 4.0.2 插件兼容

下载器在清单 `params.fields` 中声明字段，配置按实现类名保存在 `downloadPluginParams`。旧字段供升级回填。插件通过 `supportsCollections()` 选择接受预览列表和临时种子，离开调用前须读取完毕。通知插件使用动态注册表，旧渠道回执忽略新增的插件参数。升级插件时更新 `ani-rss-application/pom.xml` 中的版本和摘要，运行上述回归与打包，再用插件仓库的 `python3 tests/smoke.py /path/to/ani-rss.jar` 验证增强版。

上游 v4.0.5–v4.0.6 统一重启等待、插件清单校验与主题管理，按 UTF-8 字节截断主文件名。增强版保留 OpenList 实时离线工具选项，并将随包插件更新到 v1.0.3，支持在回填旧配置后预填缺省值。

上游 v4.0.7–v4.1.0 新增 RSS 刷新进度、种子文件名清洗，并拆分服务信息和更新检查。增强版保留下载插件 v1.0.3 所需的类型，以及执行外部程序、文件移动和 OpenList 上传三个内置通知的设置和处理器。
