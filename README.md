# FakePlayerNext

作者：239LAN_　｜　版本：beta-4　｜　许可：AGPL-3.0-only

---

# 第一部分　使用说明（面向服务器管理员）

## 一、项目概述

FakePlayerNext 是面向 Minecraft 服务端的一款假人插件。假人由服务端自身模拟，不依赖真人客户端，
但具备与真实玩家一致的登录、占位、移动、攻击、挖掘、使用物品与睡眠等行为。对服务端而言，假人是
普通玩家实体；对在线人数统计、第三方工具与外部查询，亦同样如此。

主要适用场景如下：

- 服务端空闲期间维持在线人数与区块活跃，避免因无人而停止刷新；
- 正式活动开始前占位与排队；
- 在接近真实玩家数量的负载下验证权限、插件与经济系统的表现；
- 截图、宣传与直播场景中的陪衬角色。

本插件仅承担假人功能，不包含网页面板，不自动下载更新，不连接任何外部服务，亦不需要任何密钥
或账号。

## 二、功能范围

创建与管理：支持创建、下线、改名、强制死亡与批量清空，并可列出当前全部假人。每个玩家可创建的
假人数量存在上限，该上限由服务器管理员在配置中设定。假人被下线或死亡后仍保留记录，可随时按原样
复活。

动作与交互：支持攻击指定目标、挖掘指定方块、使用手持物品、看向指定坐标或玩家、转向、潜行、
疾跑、跳跃、挥手，以及沿指定方向走动。所有动作均可中途停止。

背包与物品：支持查看假人背包与末影箱、切换手持栏位、交换主副手，并支持丢弃单件、整叠或整个
背包。

作息：支持让假人使用附近床铺入睡与起身，亦支持开启自动睡醒，由假人依世界时间自行入睡与起身。

身份与自动化：支持假人代玩家发言、代为执行任意命令。选定某一假人后，后续命令可省略名字，以
-s 指代。

放置方块：支持让假人把指定物品放到指定坐标，按原版逻辑判定可替换性、依托方块与手臂距离，并在
下一 tick 复核方块是否真的改变。

脚本：支持把一串动作写成脚本，由假人顺序执行，含等待、重复、循环与脚本间调用，失败策略可按步
设定。脚本可在游戏内用命令逐步拼装，也可直接改文件；另可从任意 URL（默认关闭）或官方脚本编辑器
按 ID（默认开启）取回。写法见仓库根目录的 FP-SCRIPT-GUIDE.md。

单假人设置：每个假人各有一份独立设置，可分别控制实体碰撞、拾取物品、无敌状态、无限饱食、自动
补货、自动钓鱼与模拟距离。设置以箱子界面呈现，点击即改，改动随即落盘；控制台或没有图形界面的
场合改用文字清单。自动补货指热键栏中的工具耐久将尽或整叠物品用尽时，从背包换上一份同类物品；
自动钓鱼指假人身边有水且手持鱼竿时自行抛竿、等待、收竿，并按原版等待区间与战利品权重结算渔获。

语言与运维：内置中文与英文两套提示，可在游戏内切换；支持重载配置、查询版本与查询服务器 TPS。

错误报告（遥测）：插件自身报错或功能走不通时，会把脱敏后的报告发到接收端，用于定位「只有某个
服务端版本才出现」的问题。默认开启，开服时会在控制台打一行警告说明如何关闭；采集范围、脱敏规则
与关闭方法见第七章第十条。

## 三、支持的平台与版本

Bukkit 系三个平台自 1.0.6 起合并为一份插件包：同一个 jar 同时支持 Paper、Spigot、Folia，
启动时按运行期平台自动选择对应接线，插件包之间不再需要区分。

- Paper：1.18.2、1.20.1、1.21.1、1.21.11、26.x（含 26.3、26.4、26.4.1）。
- Spigot：1.21.1、1.21.11、26.x（含 26.3、26.4、26.4.1）。
- Folia：26.3（正式版与实验版，Lophine 等区域化派生同样适用）；26.4 及以后要等上游发布，届时再适配。
- Fabric：26.4 / 26.4.1 一份独立模组，放进 mods 即可。本项目只维护最新的一个 Minecraft 版本
  （即这一份），1.21.1 的旧模组只留在旧版本发布里，不再更新。

更新规则：旧版本保留、只修缺陷，功能更新只进最新版本（改动不大时会顺手回填旧档）。每个服务端
版本原则上只有一份构建，不为旧版本另发分支。

一份 jar 只支持其中一类服务端：Bukkit 合并包用于 Paper / Spigot / Folia，Fabric 模组用于 Fabric，
不得混装。

版本区间内的中间版本（例如 1.19.x、1.20.4、1.21.3）未逐版本验证。此类版本通常可用，但请以实际
启动日志与测试结果为准。

## 四、安装

1. 将 jar 放入服务端的 plugins 目录，仅放一份（Bukkit 合并包通用；Fabric 则放入 mods）。
   从旧版本升级时务必先删掉原来的单平台包（FakePlayerNext-paper / -spigot / -folia 这类文件名也一并清掉）：
   两份同时存在时，两个类加载器会各定义一份同名类，启用阶段直接 LinkageError。
2. 重启服务端。启动日志中应出现插件已启用的记录、平台判定结果，以及命中的版本变体名称。
3. 在游戏内输入 /bot help 查看命令列表。

配置文件为 plugins/FakePlayerNext/config.yml，首次启动时自动生成。修改后执行 /bot reload 即可
生效，无需重启服务端。

## 五、常用命令

主命令为 /bot，没有其他别名（旧的 /fp 与 /fakeplayer 已在 beta-1 删除）。

/bot spawn 名字　　　　　创建一个假人
/bot list　　　　　　　　列出全部假人
/bot status 名字　　　　　查看血量、坐标、延迟等状态
/bot attack 名字 目标　　　攻击目标
/bot mine 名字 坐标　　　 挖掘方块
/bot place 名字 坐标 物品　在指定坐标放置方块
/bot invsee 名字　　　　　查看背包
/bot move 名字 方向 格数　 直线走一段
/bot goto 名字 坐标　　　　寻路走到指定位置
/bot ride 名字 实体　　　　骑乘指定实体（stop 表示下来）
/bot skin 名字 玩家　　　　沿用某在线玩家的皮肤（亦可给纹理值，reset 恢复默认）
/bot setping 名字 毫秒　　 伪造延迟（off 恢复真实值）
/bot menu 名字　　　　　　 打开该假人的设置菜单（控制台输出文字清单）
/bot set 名字 属性 值　　　修改运行期属性（无敌、碰撞、发光、隐身、飞行、拾取、饱食、补货、钓鱼、
　　　　　　　　　　　　　模拟距离、速度；list 查看当前值）
/bot config [玩家]　　　　 查看玩家的假人默认配置（set 键 值 修改，reset 清空）
/bot run 名字 脚本名　　　 让假人执行脚本
/bot script ...　　　　　　脚本的增删改查与执行控制（见 FP-SCRIPT-GUIDE.md）
/bot sleep 名字　　　　　　就近使用床铺入睡
/bot kickall　　　　　　　 清空全部假人
/bot tps　　　　　　　　　 查看服务器 TPS
/bot telemetry ...　　　　 查看或开关错误报告

完整清单请以 /bot help 的输出为准；脚本的写法与全部子命令见仓库根目录的 FP-SCRIPT-GUIDE.md。

## 六、权限

权限节点统一为 fakeplayer.command.命令名，与命令一一对应；Fabric 上没有权限节点，改用 OP 等级
（2 级）。另有一层三档准入（all / admin / deny），在 config.yml 的 permissions 段按命令或
「命令 子命令」配置，判定顺序固定为先 deny、再 all、最后才落到平台权限；写成 deny 的条目管理员
也不能用。

默认全开的命令为 spawn、kick、list、status、distance、tps、version，以及只读的脚本子命令
（script get、show、list、validate）；踢别人创建的假人由 kick-others 单独控制，默认仅管理员。
其余命令（攻击、挖掘、背包、清空、代执行命令与全部脚本写操作等）默认仅管理员可用。错误报告的
开关与查看同样仅管理员可用（fakeplayer.command.telemetry）。

## 七、注意事项与已知限制

第一，本版本处于 beta 阶段，接口与命令行为仍可能调整。重要服务端请先在测试环境验证。

第二，两类包互不通用：Paper / Spigot / Folia 合在同一个 Bukkit 合并包里，Fabric 单独一份模组，
选错平台会在启动时直接报错，不会静默失效。

第三，在 Folia 平台上，查看背包、查看末影箱与丢弃物品三类命令会返回「当前平台不支持」。该限制
源于 Folia 的区域线程不允许跨区域读取数据，后续版本将改为回调式实现。

第四，现有验证以单假人与分钟级为主。数十人并发已有初步数据（约每假人每 tick 0.2 毫秒），但
长时间高负载运行尚未完成完整压测。请依服务端实际承受能力谨慎设定人数上限。

第五，假人行为由服务端模拟，与真人客户端存在差异。涉及客户端预测、皮肤显示与复杂界面交互的
功能不完全等同于真人，反作弊系统亦可能对假人作出不同判断，启用前请连同反作弊配置一并评估。

第六，假人位移由插件按路点落位，不经过服务端物理模拟。其优点是速度可控、行为可解释；代价是
重力、击退与被活塞推动等效果对假人不生效。寻路功能不会主动入水、破坏方块或搭建方块，遇到封闭
区域时直接报告找不到路径。Folia 上跨区域方块无法读取，长距离寻路更易失败，建议配合较小的
path-max-distance 使用。

第七，更换皮肤仅修改服务端侧的玩家档案与玩家列表更新包，插件不会联网向 Mojang 校验或下载纹理。
在不支持的服务端版本上使用该命令时，将明确返回「当前服务端版本不支持换皮肤」，不会静默失败。

第八，伪造延迟修改的是服务端记录的延迟数值，对客户端显示与统计插件均生效；但假人并无真实往返，
该数值仅为展示用途，不代表任何真实网络质量。皮肤、伪造延迟与 fp set 设置的属性均写入插件目录
下的存档（data/bots.dat），假人下线重建（含 respawn）与服务器重启后自动恢复，无需重新设置。

第九，插件默认在开服约五秒后将上次关服时仍在线的假人按存档恢复上线。被手动下线的假人不会自行
上线，但其属性仍保留在存档中，同名重建时继续沿用。若不需要自动上线，请将 config.yml 中的
restore-on-start 改为 false。注意：自旧版本升级时，原有 config.yml 不会自动补上该键，需手动
添加，或删除配置文件使其重新生成。

第十，插件自身不连接数据库，也不保存第三方凭据；除下面这条错误报告之外，不向外部服务发送任何
内容。业务数据全部位于插件目录内，包括 config.yml 与 data/ 下的存档与配置文本，可直接备份与迁移。

第十三条，错误报告（遥测）默认开启。插件自身抛异常、启动失败、上次非正常退出（可看出崩溃）或单
次 tick 超过 50 毫秒时，会把一份脱敏报告发到 http://162.14.119.232:7801/report。报告只包含白名单
字段：插件版本、平台与 MC 版本、Java 版本、异常类名与消息、属于本插件的那几层栈帧、触发的命令名、
假人数量、以及本插件日志的最后两百行。不采集：玩家名（一律打码成 P1、P2）、UUID、聊天内容、IP、
服务器地址与名称、MOTD、世界名与坐标、文件路径（只保留文件名）、已装插件列表、配置内容。发送前
会对每个字段做二次清洗并自检，未通过的报告整条丢弃。

关闭方式有三种：把 config.yml 的 telemetry.enabled 改为 false 并重启；运行中执行 /bot telemetry off；
或删掉该段回落到默认值（默认开启）。查看将发送什么可执行 /bot telemetry preview，它打印的是真实
组装路径上生成的内容，只是不发送；每次真正发出的报告，插件目录 data/telemetry/reports 下都留有
一份同样的副本，可随时核对。同一问题在一个版本上只报一次，后续只累计次数并在关服时汇总；每台
服务端每小时最多三条、每次会话最多二十条。Fabric 版对应 config/fakeplayernext/telemetry.properties，
键名与含义相同。

需要提醒的是：这项功能会把本插件自己的日志片段上传到外部主机。若你的服务器有合规要求，请在部署
前将其关闭，或把 telemetry.endpoint 指向你自建的接收端（协议与字段见附录）。

第十一，假人的连接是桩，服务端不会为它派发原版玩家 tick，原版拾取路径因而不会自行启动。拾取功能
由插件在核心层实现：每秒扫描假人身边 1.5 格内的掉落物并收进背包，背包放不下的部分留在原地。
关闭拾取时既不扫描，也会取消平台层的拾取事件。同一原因，依赖玩家 tick 的机制（自然饥饿、自然
回血）对假人本就不生效，无限饱食的做法是每秒把饥饿值与饱和度直接写满，而不是加速原版食物条。

第十二，模拟距离在 Paper 与 Folia 上通过 per-player 模拟距离实现，实际取值会被服务端的
view-distance 截断（实测服务器 view-distance 为 4 时，请求 6 回读为 4）；Spigot 系没有 per-player
模拟距离这一概念，命令会返回「当前服务端不支持」。自动钓鱼的咬钩判定在原版由客户端完成，假人
没有客户端，因此等待时长与渔获按原版权重模拟，但抛竿与收竿是真实的物品使用，服务器内会真的出现
浮标实体。

## 八、许可与致谢

本项目以 AGPL-3.0-only 许可发布，使用、修改与再发布均须遵守该许可条款，完整文本见仓库根目录的
LICENSE 文件。

功能设计参考了 FakePlayer-CE 等同类插件的公开文档，实现上作了独立取舍；本项目不包含对方代码。

---

# 第二部分　技术说明（面向开发者）

## 一、工程结构

工程为 Gradle 多模块项目，按「公共层 — 版本适配层 — 平台层」三段划分。发行包对应 Paper、
Spigot、Folia 三个 Bukkit 系平台，另有独立的 Fabric 模组；每个包自带所需全部字节码，运行期仅依赖
服务端本身。

模块与职责如下：

- fp-common：全部平台无关逻辑，包括假人模型与登记表、动作队列与每 tick 预算、命令框架与分发器、
  配置、消息表、核心生命周期与 TPS 采样。字节码目标为 Java 8，供低版本档直接加载。
- fp-nms-mojmap：26.x 适配层，基于 paperweight 的 dev bundle 类型化编译，直接使用 Mojang 映射
  符号，热路径无反射。
- fp-nms-mc1182 / mc1201 / mc1211 / mc12111：1.18.2 至 1.21.11 四档现代适配层，逐版本对照各自的
  dev bundle 并用 javap 核对签名后编写，不共用同一份实现。
- fp-nms-spigot：Spigot 26.x 适配层，对照 spigot 服务端 jar 类型化编译。Spigot 1.21.1 与 1.21.11
  另有独立模块，因其服务端使用 Spigot 映射且类名带版本后缀。
- fp-platform-paper / folia / spigot：三套平台接线，包括调度器、执行者抽象、BotExtras 与命令台账的
  平台实现。自 1.0.6 起它们不再各自持有插件主类，而是各提供一个实现 PluginWire 的接线类
  （PaperWire / SpigotWire / FoliaWire），由合并包在运行期择一装配。
- fp-platform-bukkit：合并包。唯一入口 FakePlayerBukkitPlugin 只做三件事——判定运行期平台、
  反射装配对应接线、转发 Bukkit 的生命周期回调；打包时把三套接线、公共层、界面层与全部 NMS 变体
  拼进同一个 jar。平台判定与接线类名都是字符串，任何一处静态引用都会让别的平台在解析阶段就
  NoClassDefFoundError。
- fabric：Fabric 1.21.1 平台（旧版本分支，只保留不再更新），独立一套 Loom 构建与 Mojang 映射，入口是 FabricMod，命令注册、调度与
  BotExtras 实现都在这一层，产物为自包含的模组 jar。
- fabric26：Fabric 26.x 平台（当前对着 26.4.1，同时兼容 26.4）。26.x 起官方 jar 不再混淆，没有 mojang mappings 也没有 yarn，
  intermediary 是 0.0.0，因此这一支用一份空的 tiny 当 identity 映射（fabric26/mappings/identity.jar），
  编译期与运行期都是同一套官方类名（Identifier、getSelectedItem、swingAndResetAttackStrength 等），
  Mixin 无需 remap。其余结构与 fabric 一致，单独成模块是因为 Loom 一个工程只能锁定一个 Minecraft 版本。

公共层设有构建期门禁任务 guard：一旦 fp-common 中出现 org.bukkit、io.papermc、dev.folia、
net.minecraft 或 net.fabricmc 的符号，构建立即失败。该门禁已完成负向验证。

## 二、版本变体机制

单个 jar 内并存多个版本实现，由 variants.txt 清单在启动期择一：

- 清单位于 jar 内 /fakeplayer/variants.txt，每行形如「[平台:]标识=实现类全名」，顺序即优先级。
  平台取 paper / spigot / folia，省略则该条对任何平台都参与竞争（单平台发行包即此写法）。合并包必须
  打标签：变体只按版本号判断能否使用，而 Spigot 1.21.1 与 Paper 1.21.1 是同一代服务端，不打标签时
  Spigot 会先命中纸端那份 Mojang 映射实现，装配成功、第一次调用就 NoSuchMethodError。
- 启动时读取服务端版本，依次 Class.forName 并调用各变体的 accepts(版本)；首个返回真者胜出。
- 未命中的变体类不会被链接，因此同包混装安全；装配期仅做一次类加载，热路径无反射。
- 清单顺序按字节码版本从低到高排列，以避免低版本服务端先加载新变体并抛出无意义的
  UnsupportedClassVersionError。
- 26.x 变体为 Java 25 字节码，若平铺于 jar 根目录，会使 Paper 1.20.5 至 1.21.x 的 PluginRemapper
  整包失败，故打包为内嵌 jar，清单写作「内嵌jar#类名」，由专用最小类加载器按需 defineClass。
  合并包里纸端与 Spigot 端各有一份：fakeplayer/embedded/mc263.jar 与 mc263-spigot.jar。
- 版本不受支持时记录一条 severe 级日志，说明当前版本与支持范围，随后优雅禁用，不抛出连锁的
  NoSuchMethodError。

区间分配：mc1182 覆盖 [1.18, 1.20)，mc1201 覆盖 [1.20, 1.21)，mc1211 覆盖 [1.21, 1.21.11)，
mc12111 覆盖 [1.21.11, 1.26)，mojmap 覆盖 26 及以上。区间内中间版本未经逐版本实测，且尚未实现
启动期符号自检与「未充分验证」标注，此项为已知技术债。

## 三、构建要求

构建机需同时具备三套 JDK，并在 gradle.properties 中以 org.gradle.java.installations.paths 显式
列出：17 用于 1.18.2 与 1.20.1 的 paperweight 预处理，21 用于 1.21.x，25 用于 26.x 及 Java 25
字节码。

关键构建约束：

- 1.18.2、1.20.1、1.21.1 三档必须开启 reobf（REOBF_PRODUCTION），否则运行期会因 Mojang 映射与
  Spigot 映射不一致而出现 NoClassDefFoundError。
- 26.x 与 1.21.11 不需要 reobf。
- Paper 平台层的编译依赖为 paper-api 1.20.1，字节码目标为 Java 17，一份代码覆盖 1.18.2 至 26.x；
  1.18.2 缺少全局区域调度器 API，改由 Scheduler 接口的 repeating 方法与 LegacyPaperScheduler
  实现。
- 平台层不得直接调用服务端新增 API；凡版本间存在差异的方法，均下沉至变体或调度器实现。

构建命令（模块级）：

    gradle --no-daemon --console=plain :guard :fp-common:build
    gradle --no-daemon --console=plain :fp-platform-paper:build :fp-platform-spigot:build :fp-platform-folia:build
    gradle --no-daemon --console=plain :fabric:build      # Gradle 9.1 即可 (Loom 1.13.6)
    gradle --no-daemon --console=plain :fabric26:build    # 需要 Gradle 9.9 及以上 (Loom 1.20.1 的下限)

两个 Fabric 模块各用一套 Loom，不能在同一次配置里共存。settings.gradle.kts 里做了判断：Gradle 低于
9.9 时跳过 fabric26 并打印一行提示，其余模块照常构建；要出 26.3 的包，用 Gradle 9.9 以上跑一次即可。

产物位于各模块 build/libs 目录下。发布用的两个文件名是 FakePlayerNext-bukkit-beta-4.jar
（Bukkit 合并包）与 FakePlayerNext-fabric-beta-4+26.4.1.jar（Fabric 模组）。

## 四、配置文件

配置文件为 plugins/FakePlayerNext/config.yml，键名与旧版保持一致，以便沿用既有配置。

- i18n.locale：语言，默认 zh_CN，可选 en_US。
- player-limit：每个玩家可创建的假人上限，0 表示不限，默认 10。
- attack-interval：攻击动作间隔，单位为 tick，默认 12，接近真实玩家的攻击冷却。
- tick-budget-ms：所有假人每 tick 的总时间预算，默认 2 毫秒；超出后动作自动顺延至后续 tick。
- spawn-protection-ticks：出生保护时长，期间拒绝外部下线，默认 20。
- move-speed：位移速度，单位为「格每 tick」，默认 0.2，约合每秒四格，与原版步行相当。
- path-max-nodes：单次寻路的搜索节点上限，默认 4000。达到上限即判定为找不到路径，以避免单条
  命令长时间占用区域线程。
- path-max-distance：单次寻路的水平半径，同时是单次 goto 的最远距离，默认 48 格。
- restore-on-start：开服约五秒后，将上次关服时仍在线的假人按存档恢复上线，默认 true。改为 false
  后存档照常写入，仅不自动上线。
- messages：消息覆盖表，键值对形式，留空则使用内置文案。
- telemetry.enabled：是否上报错误报告，默认 true。
- telemetry.endpoint：接收端地址，默认 http://162.14.119.232:7801/report。
- telemetry.key：随包附带的防滥用口令。它不是机密，只用于挡住随手乱灌的脚本，不参与脱敏。
- telemetry.hourly-limit：每小时上报上限，默认 3。
- telemetry.session-limit：每次会话上报上限，默认 20。
- telemetry.include-log-tail：是否附带本插件日志的最后两百行，默认 true。关掉后报告仍可用，只是
  看不出出事前发生了什么。

## 五、命令与权限节点

权限节点统一为 fakeplayer.command.命令名，默认全开的为 list、status、distance、tps、version；
权限节点之上还有 permissions 段的三档准入（见第一部分第六章），节点判定只对 admin 档生效。
spawn 的权限节点另带子节点 create，以兼容旧配置。

命令入口共五十四个，按功能分组如下。其中 telemetry 用于查看与开关错误报告：status 查看状态与
计数，on / off 在本次运行内开关，preview 打印将要发送的内容，send 手工上报一句话，test 走完整链路
发一条自检报告。

- 创建与下线：spawn（别名 create、add）、kick（别名 delete、del、remove）、kickall、kill、killall、
  respawn、rename、select（别名 selection）。
- 查询：list、status、distance、tps、version、reload。
- 动作：attack、mine、use、look、turn、stop、sneak、sprint、jump、tp、tphere、say、cmd。
- 位移：move、goto、gotostop（别名 gstop）、ride。
- 背包：invsee、enderchest、drop、dropstack、dropinv、swap、hold。
- 作息与调度：sleep、wakeup、autosleep、tick。
- 外观与延迟：skin、setping。
- 运行期属性与默认配置：set、config。
- 设置菜单：menu（别名 settings、gui）。
- 语言：lang。
- 放置：place（在指定坐标放置方块）。
- 脚本：run、script（含 new / create / add / insert / set / remove / show / get / validate / list /
  reload / delete / stop / saveurl / saveid 等子命令）、runurl、runid，写法见 FP-SCRIPT-GUIDE.md。

其中 tick 用于暂停或恢复单个假人的推理与动作调度（tick off 后假人仍在线，但不消耗动作预算）；
autosleep 依赖平台提供世界时间读取能力，读取失败时返回不支持。

set 支持两类键。第一类是实体属性，由平台层写入实体：invincible、collide、glow、invisible、
fly、speed（0.05 至 1.0）。第二类由核心层按开关自行执行：pickup（是否拾取掉落物）、food（无限
饱食）、restock（自动补货）、fish（自动钓鱼）、simdistance（模拟距离，取值 2 至 32，off 表示
跟随服务器）。menu 打开同一批设置的图形界面，二者读写同一份数据。

move 的方向参数接受 north、south、east、west、ne、nw、se、sw、up、down，以及 forward、back、
left、right 及其首字母；forward 一类按假人当前朝向计算。

goto 使用网格 A 星寻路，仅经过可站立的格子：可上台阶一格，可下落差三格，不游泳、不破坏方块、
不搭建方块。无法通行时明确返回「找不到路径」，且不会绕行至超出半径。gotostop 用于中途停止。

ride 的目标可为任意实体名（含自定义名称），stop 表示从坐骑上下来。

skin 的第二个参数若为在线玩家名，则沿用该玩家的皮肤属性；若为一段 Base64 纹理值，则直接使用，
可再附加一个签名参数；reset 恢复默认皮肤。改动通过重建该玩家在玩家列表中的条目推送给在场客户端，
因此客户端会看到假人短暂闪动，属正常现象。

setping 将连接上的延迟字段改为给定毫秒数（0 至 3000），并将新的延迟推送给在场客户端；核心层
每 500 毫秒写回一次，以避免被服务端重算覆盖。off 表示停止伪造。

set 名字 list 列出全部键的当前取值与取值范围；各键的取值规则见上段。place 的最后一个参数是物品
ID，目标坐标须有可依托方块且在 4.5 格手臂距离内，结果按下一 tick 回读分四种：place.ok（方块已变）、
rejected（不可放置）、failed（调用返回但方块没变）、unverified（读不回来，不谎报成功）。

config 的键为 autosleep、tick、invincible、invisible、speed，作用于该玩家此后新建或重生的假人，
不回溯修改已在运行的假人；不带参数时查询自身配置。

## 六、存储与还原

落盘由 fp-common 的 BotStore 接口负责。当前实现为 FileBotStore，将数据写为插件目录下 data/ 的
两个文本文件：bots.dat（每个假人一行）与 prefs.dat（每个玩家的默认配置一行）。格式为「键 + 制表符
+ k=v&k=v」，键与值均做 URL 编码，因此中文名与 Base64 纹理值不会破坏分隔符。写盘采用「先写临时
文件再原子替换」的方式，进程被终止时不会留下半份文件。

选择文件后端而非 SQLite，是因为公共层不携带任何序列化或数据库依赖：单个假人仅十余个短字符串，
全量重写的代价远小于引入一个驱动。更换后端只需实现 BotStore（loadBots、saveBot、removeBot、
loadPrefs、savePrefs、flush 六个方法），核心层与命令层无需改动。

每个假人的记录包含名字、创建者、世界、坐标与朝向、皮肤纹理值与签名、伪造延迟、推理开关、自动
睡醒开关、六项运行期属性，以及 restore 标记。restore 表示「下次开服需要将该假人恢复上线」：
正常关服时写 1，手动下线或死亡时写 0。因此被下线的假人不会在重启后重新上线，但其属性仍保留，
同名重建时沿用。

还原流程：平台在 enable 时读取存档，若 restore-on-start 为真且存档中存在记录，则向核心层登记一个
倒计时；心跳每 tick 递减，到期后逐个按存档坐标投递至该区块所属的调度线程创建假人。采用投递而非
直接创建，是因为区域化服务端上写世界必须发生在目标区域线程内。单次失败将间隔五秒重试，最多五轮：
在 Folia 上，开服头几秒目标区域可能尚未开始 tick，首轮失败属正常现象，重试即可成功。

## 七、性能设计

每 tick 的总开销由 Budget 统一约束：所有假人的动作共享一个时间预算，游标轮转保证每个假人均能
获得调度，人数增加时不会线性抬高 MSPT。实测在 Paper 26.3 上，五十个假人时五秒均值 MSPT 约
11.0 毫秒（空服基线 0.4 毫秒），约合每假人每 tick 0.2 毫秒，且绝大部分来自服务端自身的玩家 tick，
公共层开销在预算之内。

TPS 采样由核心层自行记录 tick 时间戳，不读取服务端 API。原因是该 API 仅 Paper 系提供，Spigot 无
此方法。采样容量按十五分钟满帧计算，常驻约 144KB。统计窗口为 1 分钟、5 分钟与 15 分钟，算法为
窗口内 tick 数除以窗口内实际耗时；样本不足时返回 -1，而非给出虚高数值。

线程模型：命令执行与实体操作均在平台允许的线程上进行。Spigot 与 Paper 走主线程，Folia 走区域
线程；命令别名在路由入口统一归一化为主名，避免别名绕过线程路由而在全局线程操作实体（该问题已
在第十一轮修复）。

## 八、扩展点

BotExtras 为平台能力接口，全部方法带默认实现，默认行为为返回「当前平台不支持」或空结果。新增
平台能力时，先在 BotExtras 中添加方法并提供默认实现，再于需要支持的平台层覆盖；如此旧平台与
旧变体不会因缺少实现而编译失败。

NmsVariant 为变体接口，仅使用 JDK 类型（Host、Scheduler、BotBridge），不出现 net.minecraft 符号，
因此新增版本档只需新增模块与清单行。

## 九、验证状态

已完成真实服务端验证的组合：Paper 1.18.2-388、1.20.1-196、1.21.1-133、1.21.11-132、26.3-273、
26.4-71、26.4.1-90；Spigot 1.21.1、1.21.11、26.3、26.4-4678、26.4.1-4680；Folia 26.3-30（正式版）
与 26.3-6（实验版），含六人与二十人并发及 kickall 清零；Fabric 26.3、26.4 与 26.4.1（loader 0.20.1）。

上述基础验证覆盖创建、列出、挖掘、攻击、下线等主链路。第十轮之后新增的功能（状态查询、墓碑
复活、背包与丢弃、姿态、选中、自动睡醒、语言切换、TPS）已于 Paper 26.3、Spigot 26.3、Folia 26.3
三平台逐项断言通过。第十三轮新增的位移与寻路（move、goto、gotostop、ride）亦于三个 26.3 平台实测
通过，其中 Paper 上另做绕墙、绕坑、超距与中途停止的专项验证，寻路单次耗时在 60 毫秒以内，TPS 无
可见下降。第十四轮新增的换皮肤与伪造延迟（skin、setping）于三个 26.3 平台逐项断言通过：Paper 与
Spigot 上验证了「写入档案后从假人自身读回同一份纹理值」的闭环以及延迟续期，Folia 上以控制台日志
确认三项操作均在区域线程完成；三平台异常日志均为 0 行。

第十五轮的 set、config、每玩家默认配置与 BotStore 落盘于三个 26.3 平台逐项验证：属性、皮肤与延迟
同时写入存档，同名重建后逐项还原；每玩家默认配置在新建与重生的假人上生效；优雅关服后重启，脚本
断言「在线假人恢复、被下线的假人不恢复」，且恢复的假人属性与关服前一致；将 restore-on-start 改为
false 后重启则不再自动上线。Folia 上另验证了在区域线程写入属性与按存档还原。

第十六轮新增的每假人设置菜单与六项自动化（menu、set 的 pickup/food/restock/fish/simdistance）
于三个 26.3 平台逐项验证。Paper 26.3 上的断言最完整：拾取关闭时脚下的钻石三秒后仍在原地、背包为空，
打开后同一枚钻石与随后掉落的绿宝石均被收进背包；无限饱食开启后饱和度读数为 20.0；自动补货在热键栏
第 0 格放置一把耐久仅剩 1 的钻石镐、背包第 9 格放置一把新镐，三秒后第 0 格换成新镐、坏镐退到第 9 格
（NBT 读数为 minecraft:damage=1561）；自动钓鱼在 45 秒内钓到鳕鱼、河豚与鲑鱼；模拟距离请求 6 区块时
回读为 4（该测试服 view-distance 为 4，属服务端截断），请求 off 后回到世界默认值，请求 99 被拒绝并给
出范围提示；整轮异常日志 0 行，TPS 为 20.0/19.9/19.9。Spigot 26.3 上拾取、饱食、补货、钓鱼（钓到鳕鱼
与皮革）同样通过，模拟距离如实现所述返回「该服务端不支持 per-player 模拟距离」；该服日志中的四条
Mojang 服务超时与本插件无关。Folia 26.3 上拾取（掉落物收进背包）、自动钓鱼（钓到热带鱼）与模拟距离
均通过，模拟距离的回读存在一次调用的滞后（请求 6 回读 10、随后请求 10 回读 6），与其区域线程异步
的既有特性一致；Folia 上以控制台执行 /item、/data 等原版命令会因实体不属于当前区域而失败，相关
验证改用掉落物拾取与插件命令完成。

第十八轮把第三轮之后的新功能回填到旧版本档, 并补上两处只在旧档暴露的缺口。其一, 1.18.2 此前的
假人建得出来却进不了玩家列表: 这一代 Paper 的 placeNewPlayer 把「真正入列」推迟到
ServerGamePacketListenerImpl#playerJoinReady, 而那个 Runnable 只在连接 tick 里被取走, 假人没有真实网卡、
连接也不会被 tick, 于是永远留在 pendingPlayers。现在由桥接层每个 tick 替它消费一次该回调, 不驱动连接的
其余逻辑(心跳、超时), 假人既进了列表也不会被判超时。实测 Paper 1.18.2 上 invsee、status、菜单、拾取、
饱食、补货、自动钓鱼(45 秒内钓到鳕鱼)、换皮肤逐项通过, 异常日志 0 行。其二, Spigot 侧换皮肤会抛
IllegalAccessError: 编译用的是 Paper 开发包, 档案字段在那里被放宽成 public, 到真正的 Spigot 运行期是私有的
且双方类加载器不同。读改为公开方法 getGameProfile(), 1.21.11 上不可变属性表所需的整份换档改为按类型反射
查找字段并 setAccessible 后写入。Spigot 1.21.1 与 1.21.11 实测换皮肤与恢复默认均成功, 异常日志 0 行。
1.18.2 的 per-player 模拟距离仍不可用: Paper 1.18.2 的 CraftPlayer#setSimulationDistance 依赖
PlayerChunkLoader 中的登记数据, 而该登记只发生在正常登入路径上, 假人取不到, 调用直接抛
"Player is not attached to world"; 现在会把这个原因写进日志, 提示语也改成「这个服务端没有可用的
per-player 模拟距离」, 不再谎称是 Spigot 的限制。本轮另对 Paper 1.20.1 与 Spigot 1.21.1 做了精简回归
(建人、列表、菜单、拾取开关、饱食、补货、模拟距离、皮肤、kick), 均通过且异常日志 0 行。

本轮把回归范围扩到六档：Paper 1.18.2、1.20.1、1.21.1、1.21.11 与 Spigot 1.21.1、1.21.11 各跑一遍
建人、列表、菜单、拾取开关、无限饱食、自动补货、自动钓鱼、模拟距离、换皮肤与恢复默认。六档结果一致：
拾取关闭时脚下的钻石不进背包，打开后同一枚钻石与随后掉落的绿宝石都进包；自动补货把第 0 格耐久耗尽的镐
换成新镐、坏镐退到第 9 格；自动钓鱼在 45 秒内钓到鳕鱼、鲑鱼或河豚；换皮肤与恢复默认均成功；kick 后
列表归零。日志里只剩与本插件无关的噪声：1.21.x 上 flat 世界缺 generator-settings 的
"No key layers in MapLike[{}]"，以及 1.18.2 上一行 per-player 模拟距离的已知不可用（见上段）。Folia
26.3-6 本轮未重跑。

第二十一轮把三个 Bukkit 包合并成一个。三套接线从各自的插件主类里抽出来（PaperWire / SpigotWire /
FoliaWire，统一实现 fp-common 里的 PluginWire，接口参数一律用 Object 以守住公共层的平台符号门禁），
入口只剩一个 FakePlayerBukkitPlugin：先判定运行期平台，再按类名字符串反射装配对应接线。平台判定踩了
一个坑：最初拿 io.papermc.paper.threadedregions.scheduler.RegionScheduler 当 Folia 的判据，而 Paper
1.21.x 自带这个类（给要兼容 Folia 的插件编译用），结果 Paper 1.21.1 被判成 Folia、加载了错误接线，
插件报「没有适配 1.21.1 的变体」直接禁用；现在改成版本串优先、类探测只做兜底，Lophine 这类分支单列。
变体清单相应加了平台前缀（paper: / spigot: / folia:），因为变体只按版本号判断，不打标签时 Spigot
1.21.1 会先命中纸端那份 Mojang 映射实现。26.x 两档（纸端与 Spigot 端）都改成内嵌 jar：合并包里
摊平任何一份 Java 25 字节码都会让 Paper 1.20.5~1.21.x 的 PluginRemapper 整包失败。合并后的 jar 约
300 KB，摊平部分是 class 52/61/65，class 69 只出现在两个内嵌 jar 里。

九档实测（Paper 1.18.2-388 / 1.20.1-196 / 1.21.1-133 / 1.21.11-132、Spigot 1.21.1 / 1.21.11 / 26.3、
Folia 26.3-30、Lophine 26.3-1024）逐档跑建人、列表、status、look、sneak、菜单、拾取开关、无限饱食、
自动补货、自动钓鱼（45 秒）、模拟距离、换皮肤与恢复默认、kick。九档的平台判定与变体选择全部正确
（paper-1.18.2 / paper-1.20.1 / paper-1.21.1 / paper-1.21.11 / paper-26.x、spigot-1.21.1 /
spigot-1.21.11 / spigot-26.x、folia-26.x），异常日志除 1.18.2 上两条已知的 per-player 模拟距离 WARN
外均为 0 行；Lophine 与 Folia 都走内嵌 jar 取 26.x 变体，这条路径本轮是第一次在区域化服务端上跑通。
攻击在 1.18.2、1.21.1、Spigot 26.3 上断言通过；1.21.11 的自动脚本起初报「找不到目标实体」，查明是
这一代 SNBT 对 CustomName 的写法与前代不同（要写 CustomName:Tgt 才得到名字 Tgt，写成 CustomName:'"Tgt"'
得到的是带引号的名字），改用手工命令复核后攻击正常。

挖掘这一项本轮没有凑齐：1.18.2 与 1.21.1 上目标方块确实由 stone 变成 air；1.21.11 的 Paper 与 Spigot
两档都挖不动，改用 1.0.5 的 Spigot 单包复现出同样结果，说明与本次合并无关，是这一档既有的问题，原因
尚未查清；1.20.1 上本轮一次成功、一次失败，调整过手持栏位与等待时长仍不稳定，一并列为待查。26.x 三档
（Spigot 26.3、Folia、Lophine）没能拿到可靠断言：这几代 /data 与 /execute if block 的语法与前代不同，
测试脚本里的校验命令被服务端直接拒绝，需要另写一版断言再补。

Fabric 26.3 模组本轮只随版本号重打包，代码未改；在 26.3 服上做了冒烟（version、create、status、
kick、list，以及开服按存档还原），通过。

### Fabric 平台

新增 fabric/ 独立模块：Loom 构建、官方 Mojang 映射，目标 Minecraft 1.21.1、Java 21，产物
FakePlayerNext-fabric-<版本>+1.21.1.jar（当时为 alpha-1.0.5；1.21.1 支线自 beta-4 起停发）把公共层一并打进 jar，直接放进 mods 即可，不依赖任何 Bukkit 兼容层。
Fabric 上没有 Bukkit 那一层，因此命令改走 Brigadier（根命令 /bot，需 2 级权限；beta-1 起不再注册
/fakeplayer），但命令解析、
别名与文案仍复用公共层的 CommandDispatcher，两个平台只维护一份规则；生命周期由
MinecraftServer#loadLevel 结束后的 Mixin 回调接线，每 tick 驱动一次；假人的连接是一个占位实现
（FabricConnection），只提供发包所必需的 channel 与 listener。

已打通并实测通过的五个基础链路（Fabric 1.21.1，异常日志 0 行，只剩 flat 世界配置噪声）：建人
（create 后 joined the game、list 可见、status 可读）、驱动（tp、sneak、sprint、jump、turn，status
回读的坐标与姿态与命令一致）、攻击（1 点血的僵尸一击后消失）、挖掘（目标方块被移除）、下线（kick 后
list 归零、实体不再存在）。过程中曾出现「攻击与挖掘无效果」，查明不是代码问题：假人站在出生点保护
范围（spawn-protection=16）内，方块破坏被服务端拒绝，而满血 20 点的僵尸也不是空手一拳能打死的；关上
出生点保护、换成 1 点血的僵尸后即通过。

尚未迁移到 Fabric 的部分：箱子式图形设置菜单（回落为文字菜单）、跨版本（1.21.1 之外只有下节所述的
26.3）、其余命令在 Fabric 上的逐条回归，以及公共层里依赖 Bukkit 权限与事件的功能。

### Fabric 26.3

fabric26/ 是独立的第二个 Fabric 模块，目标 Minecraft 26.4.1（同时接受 26.4）、Java 25，产物
FakePlayerNext-fabric-<版本>+26.4.1.jar 同样是自包含模组。之所以另开模块而不是在原模块里加分支：
Loom 一个工程只能锁定一个 Minecraft 版本，而 26.x 的类名与 1.21.x 不是同一套。26.3 起官方 jar 不再
混淆，Mojang 也不再提供 mappings、Fabric 侧没有 yarn、intermediary 版本号为 0.0.0，因此这一支喂一份
空的 tiny 当 identity 映射：类名原样保留，编译期与运行期同名，Mixin 不需要 remap。构建用 Loom 1.20.1
加 Gradle 9.9.4（Loom 1.20.1 要求 Gradle ≥ 9.9）。

26.3 相对 1.21.x 的接口差异，这一轮逐条对着 javap 核对后改写，没有靠命名猜测：权限体系换成
PermissionSet（CommandSourceStack#hasPermission(int) 不存在了，改判 permissions().hasPermission(
Permissions.COMMANDS_GAMEMASTER)）；authlib 升到 10.x，GameProfile 变成 record，getName/getProperties
改成 name/properties；Inventory 的 selected 字段变私有，改用 getSelectedSlot/setSelectedSlot；
teleportTo 与 drop 都多了参数（Set<Relative> 与 Prediction）；Level 的 getMinBuildHeight/getMaxBuildHeight
改为 getMinY/getMaxY；setInvulnerable 移除，改走 abilities.invulnerable 加 onUpdateAbilities；
FoodData 去掉了 setExhaustion（无限饱食改为每 tick 顶满饥饿与饱和）；ChatFormatting 去掉了
isFormat()，按枚举序判断颜色与格式；ChatFormatting 的 § 解析、连接桩的 ProtocolInfo 协议注册也随
Connection 的新签名重写。

实测（Fabric 26.3 + fabric-loader 0.20.1，flat 世界，异常日志 0 行）：建人后 joined the game、list
可见、status 可读；驱动（tp、sneak、sprint、jump、turn）后 status 回读坐标 10/-59/10 与朝向 90/15，
与命令一致；攻击对 1 点血目标造成伤害（Health 由 1.0 降到 0.0）；挖掘后目标方块变 air；kick 后 list
归零、玩家实体不存在。另外通过了开关类命令：invincible、pickup、food、fly 三项设置后 status 回读为
「无敌 开 / 飞行 开 / 拾取 关 / 饱食∞ 开」，拾取关闭时脚下的钻石不进包，重新打开后同位置掉落的钻石
进包（x5）；menu 回落为文字菜单且能正确列出七项；tps 采样 2429 tick 为 20.0/20.0/20.0；重启服务端后
BotStore 自动还原了上一轮建的假人。

测试中有两处误导值得记下：一是同名怪物成群时，按名字解析目标会命中远处那一只（世界里有十几只刷怪
产生的 Zombie/Spider），表现为「攻击无效」，实际伤害已结算，后续测试改为清场后只留一只目标；二是
flat 世界正午时 1 点血的僵尸会在阳光下被烧死，看起来像「召唤即消失」，设 midnight 后才稳定。

第二十二轮新增错误报告（telemetry），接收端部署在 162（/opt/fp-telemetry，Python 标准库 + SQLite，
systemd 常驻，监听 7801）。客户端侧在 Paper 1.21.11、Paper 1.18.2、Spigot 1.21.11 与 Fabric 26.3 四档
逐项验证：四档启动均打出约定的警告行；status / preview / test 三条命令均可用；自检报告在接收端入库，
字段与预期一致，消息中的文件路径、IP、坐标、假人名分别被替换为 <path>/x.yml、<ip>、<xyz>、P1；同一
指纹重复上报只入库一次并计入「去重」；kill -9 后重启能识别非正常退出、上报 kind=crash 并带上上一段
的日志尾巴（四行，含 INFO）；把 enabled 改为 false 后重启既无警告也不发送；hourly-limit 置 0 时上报
被计入「限流」；运行期 off 后 test 拒发。接收端另测了口令错误返回 401、JSON 不合法返回 400、缺指纹
返回 400、healthz 与 stats 正常。

这一轮修掉的问题都来自实测，值得记下：自检报告一度被自己的会话 UUID 卡在脱敏自检（UUID 规则把自家
标识也拦了），改为白名单字段豁免；名字打码原先在发送前才登记，导致异常消息里的假人名漏了出去，
改为组装报告前刷新；崩溃报告的 previous_session 原样塞入 UUID，整条被自检拦下却只写了 FINE 日志，
现改为只取两个标量并让「被拦下」至少打一行 WARNING；开服阶段的区块加载被当成慢 tick 上报，改为前
200 tick 不报；Fabric 上 status 的两行在 RCON 下粘连，改成一行。

尚未覆盖：26.3 上其余四十余条命令未逐条回归；图形设置菜单仍是文字回落；Fabric 上模拟距离与碰撞
开关按原版能力如实回「不支持」；错误报告的接收端目前是明文 HTTP（载荷不含机密，但链路上可被读取与伪造），尚未做 TLS 与来源鉴权；
接收端只把超过阈值的指纹写入 alerts.log，尚未接告警推送；玩家名打码只在假人名上实测过，测试环境没有
真实客户端，在线玩家名那条路径仅做了代码核对。

另需说明：上述轮次均无真实客户端参与，因此「客户端确实渲染了新皮肤」「客户端所见延迟确为
250 毫秒」「关闭碰撞后其他玩家确实可穿过假人」等结论，仅验证至服务端发出的数据包与服务端记录，
未做客户端侧确认。Folia 上的命令回执仍时有时无（区域线程异步所致），该平台的断言以存档文件、
控制台日志与 list、status 轮询为准。

其他已知技术债：Folia 上的背包读取为跨区域访问，需改为回调式实现；中间版本缺少符号自检与验证
状态标注；并发与长时间存活压测尚不完整；Fabric 上图形设置菜单回落为文字清单。

### beta 轮（Round 23 至 26）

第二十三轮（beta-1）把根命令收窄为 /bot，删掉 /fp 与 /fakeplayer 两个别名，并重构权限模型：
config.yml 新增 permissions 段，按命令或「命令 子命令」给 all / admin / deny 三档，判定顺序为
deny、all、平台权限；默认全开的是 spawn、kick、list、status、distance、tps、version 与只读的脚本
子命令，踢他人假人由 kick-others 单独控制。同轮新增 place（放置方块）与脚本引擎（JSON 步骤、
等待、重复、容器与 call、展开步数上限 5000、环检测、校验与执行控制）。Paper 1.21.11 上实测：
/bot 全子命令可用，/fp 与 /fakeplayer 报未知命令，三档准入与 kick 归属生效；place 的 ok、rejected、
failed、unverified 四种结果分别验过；脚本的建、改、查、校验、截断报错、30 轮容器与环检测均通过，
异常日志 0 行；其余八档随后由十一档冒烟补齐（加载、版本、建人与停止执行正常）。

第二十四轮（beta-2）修掉 place.ok 文案参数错位（把坐标当成了假人名）。第二十五轮（beta-3）新增
远程脚本：任意 URL 默认关闭、官方脚本 ID 默认开启，取回的内容与本地脚本走同一套完整校验。
Paper 1.21.11 上验了默认关闭、拦回环与内网、放行内网后取回落盘、560KB 触发体积上限、404 与 ftp
报错、runurl 执行成功；另在 Paper 1.18.2、Spigot 1.21.11、Folia 26.3、Fabric 26.3 四档确认加载与
默认开关正常。RCON 发起的异步回话会丢属既有已知限制；官方编辑器 fpscript.cxmc.net 尚未上线，
成功的脚本 ID 路径用本地 HTTP 服务代演。

第二十六轮（beta-4）把 Paper、Spigot 两个 26.x 变体与 Fabric 模组迁到 26.4.1。Paper 侧换用
26.4.1 的 dev bundle、Spigot 侧对着 Spigot 26.4.1 重新编译，两边代码 0 改动；26.x 变体按 >=26
的版本区间匹配，同一份 Bukkit 包在 26.3 上照常工作。Fabric 26.4 重写了命令系统，踩到三处：
Commands 在构造时就用当时的命令树建好解析结构，之后注册的节点虽在却永远匹配不上；参数类型必须
是 SerializableArgument（Brigadier 的 greedyString 会让建树直接抛异常）；节点权限谓词必须是
PermissionProviderCheck。为此新增 CommandsMixin，在 Commands 构造时挂钩，并把 /bot 的命令挂进
解析树。实测：Paper 26.4.1-90、Spigot 26.4.1-4680、Fabric 26.4.1 与 Fabric 26.4（loader 0.20.1）
全部通过冒烟，异常日志 0 行；同一份 Bukkit 包在 Paper 26.3-273 与 Spigot 26.3 的回归亦通过。
Folia 保持 26.3 不变（上游尚未发布 26.4）；Fabric 1.21.1 模组自 beta-4 起停发，只留在旧版本发布里。
