# Ani-RSS 与 OpenList 的兼容路线评估

当前基线：Ani-RSS `v3.3.9`。本 fork 的原生 OpenList 下载器从 `v3.2.38` 建立，维护者已持续在实际 OpenList 环境中测试，确认可正常使用。

## 结论

优先在本 fork 维护现有的 `OpenList` 下载器。将 OpenList 包装成 Aria2 JSON-RPC 服务虽然可以接收下载任务，但无法只靠外部插件保留 Ani-RSS 的重命名、完成通知和部分资源格式行为。若仍需修改 Ani-RSS，直接维护原生下载器的代码面更小，现有配置也可以原样沿用。

## 路线 A：Aria2 JSON-RPC 兼容服务

Ani-RSS 的 `Aria2` 后端调用 `getGlobalStat`、`addTorrent`、`tellActive`、`tellWaiting`、`tellStopped`、`removeDownloadResult` 和 `changeGlobalOption`。兼容服务需要把这些方法映射到 OpenList API，并持久保存 Aria2 GID 与 OpenList 任务 ID 的对应关系。查询任务时，还必须构造 Ani-RSS 预期的 `bittorrent.info.name`、`dir`、`files`、`infoHash` 和状态。

下载器选择由 `ConfigService` / `CronConfig` 按 `ani.rss.download.<名称>` 加载 Spring Bean；当前没有可独立安装的下载器插件接口。这里的“插件”实际只能是对外冒充 Aria2 的 RPC 服务。

仅实现 RPC 仍有以下缺口：

1. `Aria2.download()` 拒绝 `.txt` 磁力链接；现有 `OpenList.download()` 会从种子取得磁力链接后提交到 OpenList。
2. `Aria2.rename()` 只在完成后操作本地 `File`，并检查文件存在和大小；现有 OpenList 后端通过 OpenList API 重命名、移动云端文件。RPC 服务无法改变 Ani-RSS 的这段本地文件逻辑。
3. `Aria2.addTags()` 固定返回 `false`，而通用下载完成通知需要先成功添加完成标签；因此外部 RPC 服务无法保持现有 Ani-RSS 完成通知行为。
4. `Aria2.setSavePath()` 不执行操作，且删除任务只调用 `removeDownloadResult`，与 OpenList 的云端任务及文件语义不同。

若选择此路线，仍需修改 Ani-RSS 的 Aria2 后端，并维护一个带持久状态的 RPC 服务。它不再是独立于 Ani-RSS 的简单插件。CloudDrive 等挂载可能让本地文件重命名碰巧可用，但不能作为等价实现的前提。

## 路线 B：维护原生 OpenList 下载器

`v3.2.38` 已有 `OpenList.java`、`OpenListUtil.java`、OpenList 配置和任务/文件实体。下载流程已经处理提交离线任务、等待状态、重试、云端重命名、移动文件及完成通知。沿用此路线不需要转换既有的 `config.v2.json` 和 `ani.v2.json`。

已在本 fork 实现：

1. 按 OpenList `v4.2.6` 的 API 修正任务重试的 `tid` 查询参数、浮点进度与 `total_bytes` 整数类型，并检查 JSON 返回码和批量删除的逐项错误。
2. 将 Ani-RSS 创建的任务 ID、保存路径、标签、进度与输出文件清单持久保存到配置目录的 `cache/openlist-tasks.json`，供任务列表、完成通知、删除与路径调整使用。该文件只记录本 fork 创建的任务，不会导入 OpenList 中其他任务。
3. 下载轮询增加间隔。离线任务成功后等待文件出现，调用云端重命名和移动，并等待移动任务及目标文件可见后才标记完成。暂存目录使用独立名称；只在确认没有剩余文件时清理。
4. 完成标签经任务记录去重，沿用 Ani-RSS 通用完成通知。原先按文件名模糊匹配并删除备用 RSS 文件的逻辑已移除，改由通用任务清理流程处理。

使用状态与能力边界：

维护者已持续实测并确认可正常使用。重命名或多文件移动中途进程退出时，会根据持久化的预期文件清单继续处理暂存目录中剩余文件。

OpenList 没有 qBittorrent 的做种比率、上传速度、全局 Tracker 等通用 API。这些选项由具体 Driver 决定，不能在此后端等价实现。

后续维护重点：

1. 保留下载器选择入口及相关配置字段，避免合并上游改动时把 OpenList 实现或 UI 选项删掉。
2. 为自建镜像使用固定版本或摘要，并在合并上游版本时运行兼容检查。上游移除 OpenList 后，后续合并可能产生冲突，需要由本 fork 维护。

## OpenList API 核对

以官方 [API 文档入口](https://doc.oplist.org/api/apidocs) 和 `v4.2.6` 对应实现为准：[任务接口](https://github.com/OpenListTeam/OpenList/blob/v4.2.6/server/handles/task.go)、[离线下载接口](https://github.com/OpenListTeam/OpenList/blob/v4.2.6/server/handles/offline_download.go)、[文件移动接口](https://github.com/OpenListTeam/OpenList/blob/v4.2.6/server/handles/fsmanage.go)。

## 源码依据

- `ani-rss-application/src/main/java/ani/rss/download/Aria2.java`
- `ani-rss-application/src/main/java/ani/rss/entity/torrent/Aria2RpcBody.java`
- `ani-rss-application/src/main/java/ani/rss/entity/torrent/Aria2TorrentsInfo.java`
- `ani-rss-application/src/main/java/ani/rss/task/RenameTask.java`
- `ani-rss-application/src/main/java/ani/rss/service/DownloadService.java`
- `ani-rss-application/src/main/java/ani/rss/service/ConfigService.java`
- `ani-rss-application/src/main/java/ani/rss/config/CronConfig.java`
- `ani-rss-application/src/main/java/ani/rss/download/OpenList.java`
- `ani-rss-application/src/main/java/ani/rss/util/other/OpenListUtil.java`

本 fork 沿用既有 OpenList 配置和任务记录格式。

## 合集下载兼容（2026-10-06）

`CollectionService` 按下载器分支，将 OpenList 合集预览条目交给 `OpenList.downloadCollection`。提交完整种子的磁力链接，普通任务轮询负责等待离线完成、重试及整理。`OpenListCollectionOrganizer` 按完整相对路径及大小定位每个文件，先检查所有文件和冲突再持久化整理计划；逐文件重命名、等待移动及确认目标文件可见后才完成。重启后继续处理已重命名、部分已移动的任务。

匹配、排除、字幕扩展名、集数偏移和重命名模板沿用原有预览逻辑。通用 OpenList 离线接口不支持种子文件优先级，因此被排除的文件仍会下载，保留于独立暂存目录；用户明确删除任务及文件时也会删除该暂存目录。归档文件及暂存文件都只属于本程序提交的任务。

自动回归覆盖多集及字幕、嵌套路径、缺失文件、重复目标名、已存在的目标、移动失败和重启后部分归档恢复。

## 上游 v3.2.43 同步（2026-10-07）

合入上游 `v3.2.43`，保留原生 OpenList 下载器、合集整理、任务持久化和下载器选择入口。同步上游配置初始化重构、种子保存路径调整、界面优化、半集刮削与自动偏移修复及依赖更新；Docker 运行时跟随上游升级到 JDK 27，Java 编译目标仍为 25。

配置默认值继续保留 OpenList Driver、超时和重试设置。新增回归覆盖默认配置、保存配置中的 OpenList 选项，以及旧版和新版种子路径的读取。

## 上游 v3.2.44 与 WebUI 任务清理（2026-10-08）

合入上游多收件人邮件通知和下载列表样式调整，保留原生 OpenList 实现。下载页增加单任务删除及失败任务批量清理，始终保留文件。OpenList 删除前通过已完成、未完成任务列表确认状态；远端已不存在时删除本地持久记录，终态任务不要求取消成功，网络或权限错误保留记录。批量清理在服务端重新检查失败状态，避免删除已恢复或已完成的任务；单条失败不阻断其他任务。

## 上游 v3.2.45 同步（2026-10-10）

同步批量订阅编辑、确认和失败重试界面，以及按每个备用 RSS 分别计算自动偏移的后端逻辑。上游移除了自动复制主 RSS 到备用 RSS 的旧开关，备用 RSS 由批量选择或显式配置传入；既有订阅记录保留。增加独立 RSS 偏移、半集、主 RSS 空列表、关闭自动偏移及旧单 RSS 请求的回归检查。保留下载时间排序、消失暂存目录的容错，以及 OpenList 任务清理和合集功能。

## OpenList 失败任务完成恢复（2026-10-11）

普通种子提交时记录独立 ordinaryFiles 计划，保持合集和普通任务的重试策略分离。失败状态不阻止核对任务目录；完整源文件通过源路径、大小及唯一性检查后，复用合集归档器的冲突检查、持久化归档计划、重命名与移动验证。文件完成核对优先于离线状态和重试，已有任务恢复跟踪而非直接返回成功。历史无计划任务尝试从配置目录 torrents 中按 hash 查找并校验原种子；缓存缺失或磁力缺少元数据时保留记录，不扫描无关云盘目录猜测文件归属。归档过程可从部分重命名或部分移动后恢复。

## 上游 v3.2.47 同步（2026-10-12）

完整合入 v3.2.46 的 WASM 播放器、多音字词典和 v3.2.47 的封面标题提示调整。上游删除 OpenList 下载支持的变更在本 fork 保留原实现，包括默认配置、旧 Alist 配置迁移、下载器选择、云端 API 和任务实体。保留上游未知下载器回退机制并将 OpenList 加入允许列表，避免已配置 OpenList 的实例升级后被切换至 qBittorrent。OpenList 文件完成恢复、合集、任务清理及手动发布流程保持兼容。

## 上游 v3.2.48 同步（2026-10-13）

合入手动、单条和批量添加的统一解析编辑流程，以及按字幕组选择匹配规则。重复订阅的覆盖行为由每次请求的 override 明确决定，默认拒绝覆盖，移除旧全局 replace 开关；MCP 创建订阅也默认不覆盖。原生 OpenList 下载器、配置入口、任务恢复和归档实现保留。新增重复 ID、相同标题与季号的拒绝和明确覆盖回归，并在浏览器验证批量匹配规则、取消覆盖和确认覆盖流程。

## 上游 v3.2.49 同步（2026-10-13）

编辑订阅和备用 RSS 显式启用 fillMode，选择字幕组与匹配规则后回填父组件；新增订阅仍进入统一添加确认。首页编辑、删除和导入以可选列表刷新回调避免保存后报错。原生 OpenList 下载器、配置及任务生命周期没有改动。

## 上游 v3.2.50–v3.2.51 同步（2026-10-15）

合入移动端备用 RSS 表格与批量弹窗宽度约束，更新 Vue 和构建依赖。摸鱼检测移到下载处理和当前集数更新后；已知总集数且已达到时跳过提醒，未知总集数及尚未完结仍按原规则检测，主 RSS 限定继续生效。OpenList 生命周期和合集实现保留。新增完结、未完结、未知总集数、计数模式及主 RSS 检测回归。

## 文件名与完成通知修复（2026-10-18）

修复元数据 UTF-8 单文件名、多文件路径和 v2 树键解码，同时保留原始 info 哈希；优先使用 name.utf-8/path.utf-8。历史未归档乱码计划仅按原目录、唯一文件名和准确大小恢复。区分远端 task not found 与权限/网络错误，持久化五分钟退避并保留文件恢复入口。完成通知按渠道返回值重试，成功记录持久化；只有全部有效渠道成功或显式配置跳过后才打完成标签，清理任务等待确认。旧完成标签不自动重放，外部渠道接收后进程突然退出等情况下无法保证严格 exactly-once。

## OpenList 合集独立完成通知（2026-10-20，r2）

修复独立添加的合集没有 RSS 订阅而持续提示“完成通知暂缓：未匹配订阅”的问题。新合集将通知信息快照保存到原任务记录，重启后仍可通知；不创建占位 RSS 订阅，不调用订阅刮削或完结迁移。旧合集使用任务已有的名称、字幕组和保存路径，按当前全局“下载完成”渠道处理，缺失元数据留空。只有归档核验完成才进入通知，按渠道重试、成功记录持久化和清理等待机制保持不变；历史已有完成标签不重放。仅适用于本地目录的文件移动、OpenList 上传渠道明确跳过，避免将云盘路径当成本地文件目录。

## 上游 v3.2.52 同步（2026-10-22）

完整合入默认重命名剔除年份/TMDB ID、页面默认最大宽度 3200、AniBT 图标、前端依赖及 Maven 清理/插件配置调整。明确保存的旧重命名开关和浏览器宽度设置继续生效，缺失配置项按新默认值补齐。原生 OpenList 配置字段和下载器入口、严格文件归档与重启恢复、UTF-8 恢复和缺失任务退避、独立合集完成通知及按渠道持久化去重均保留。新增回归通过真实配置加载检查既有 OpenList 设置及所有重命名开关组合；完整合集和重启恢复测试继续运行。自动上游同步和自动合并保持关闭。

## 上游 v3.2.53–v3.2.57 同步（2026-11-10）

合入 MCP 编辑/删除及完整订阅对象工作流、Bangumi 日期兼容、重命名保留 +NCOPED、新的 Bangumi 自动偏移策略和首页删除刷新。新偏移模式按目标首集计算各 RSS 的独立偏移，跨季连续编号按上游规则设为第 1 季；旧配置缺失策略时保持 Auto 默认。Bangumi 缓存改按稳定条目 ID 保存，避免订阅的季号或偏移改变导致缓存失效。剧集标题及进度关联跟随所选编号策略。OpenList 配置迁移、任务所有权、严格归档核验、合集与跨重启恢复、r1/r2 通知修复均保留。完整回归名单扩展覆盖新行为；手动发布与自动同步/合并关闭状态保持不变。

## 上游 v3.2.58–v3.2.60 同步（2026-11-15）

完整合入 AstrBot 及封面图文通知、通知管理页面状态/布局改进、AnimeGarden 新封面接口和依赖更新。ASTRBOT 注册到现有通知映射，沿用失败重试、持久化成功记录和完成后清理确认；没有封面的历史合集使用文本。旧渠道摘要排除新增 AstrBot 字段，避免格式补默认值导致已成功渠道重发，跨重启回归覆盖成功渠道跳过及失败渠道补发。脚本 main 地址修复同时使用本 fork 的 JAR 和脚本，避免安装或缺失 JAR 时下载不含 OpenList 的上游版。OpenList 生命周期、严格文件匹配、合集与重启恢复及既有通知/偏移修复保留；自动同步和自动合并保持关闭。

AstrBot 配置测试额外校验发送返回值，失败返回不会被测试按钮当作成功；模拟 API 回归覆盖该行为。

## 上游 v3.2.61–v3.2.63 同步（2026-11-22）

同步 WASM 播放器按需加载、默认登录提醒、Spring Boot 4.2.0 和 Spring AI 2.1.0-M1。原生 OpenList 的配置、合集和普通下载任务的持久化及恢复逻辑继续沿用现有实现。手动发布使用 Maven 的 `windows` profile，Temurin 和 OpenJ9 构建主动拉取基础镜像。

## 上游 v3.3.1–v3.3.3 同步（2026-12-01）

同步桌面端托管、合集界面和依赖更新，保留 OpenList 合集的整包下载提示、筛选预览和原有归档流程。旧系统通知字段继续参与既有完成通知的去重摘要，已移除的系统通知渠道按不支持处理。Release 发布 JAR，容器继续提供 Temurin 和 OpenJ9 两种多架构镜像。

## 上游 v3.3.4 同步（2026-12-07）

同步同一 RSS 内的同集发布时间优先规则，以及备用 RSS 的启用默认值。回归验证已有 OpenList 配置明确关闭备用 RSS 时仍保持关闭，并覆盖 RSS 倒序和缺少发布时间的条目。

## 上游 v3.3.5–v3.3.9 同步（2026-12-13）

同步 Jellyfin 刷新兼容、在线主题、JVM 状态、统一 RSS 数据源与 MCP 查询、邮件模板、鉴权并发及后台任务退出机制。下载路径解析委托给上游的 `DownloadPathResolver`。新版下载器设置保留 OpenList Token、Driver、超时与重试配置，合集继续提示整包下载和筛选归档，下载列表保留失败分组、保留文件删除及清理。回归同时运行原有 OpenList 用例和上游新增核心业务测试。
