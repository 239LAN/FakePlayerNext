# FakePlayerNext beta 轮进展（FP-BETA-STATUS）

范围：命令入口收窄与版本号改版、权限模型重构、放置方块、脚本引擎。方案见 FP-PLAN.md。

## 当前状态

阶段：构建通过，实测进行中。三个包已产出：Bukkit 合并包 397075 字节、Fabric 1.21.1 236449 字节、Fabric 26.3 234726 字节，版本号 beta-1。

## 2026-12-12 开工记录

### 一、根命令与版本号

- plugin.yml（四个模块）里的根命令由 fakeplayer（别名 fp、bot）改为 bot，别名全部删除；三套 Bukkit 接线的 getCommand 同步改为 bot。
- Fabric 侧删掉 fakeplayer 的重定向注册，只保留 bot。
- 全仓 java 与 config.yml 里的 /fp、fp xxx 用法串统一改成 /bot。
- 版本号：build.gradle.kts 的 version 改为 beta-1，plugin.yml 与 fabric.mod.json 均由构建期注入，产物名随之为 beta-1。
- 权限节点保持 fakeplayer.command.*，未改为 bot.command.*（避免既有 LuckPerms 配置失效）。此项仍是 FP-PLAN 待确认第十一条。

### 二、权限模型

- 新增 fp-common/config/PermissionPolicy.java：三档 all / admin / deny，判定顺序 deny → all → 平台判定。
- 默认档位：spawn、kick、list、status、distance、tps、version 为 all；脚本只读子命令（get/show/list/validate）为 all；其余为 admin；另有 kick-others 一项控制踢他人假人，默认 admin。
- CommandDispatcher 接入策略，并能识别两级命令（script add 这类按「命令 子命令」查档位）。
- FakePlayerCore 增加 policy 字段与 setter，reload 时同步。
- 三个 Bukkit 配置类新增 permissions(section) 解析；config.yml 增加 permissions 段与注释。
- kick 增加归属判定：自己的假人直接踢，别人的看 kick-others 档位或 fakeplayer.command.kick.others 节点；控制台与命令方块放行。
- 新增文案 kick.not-owner（中英）。

### 三、放置方块

- BotBridge 新增 place(bot, x, y, z)，默认 -1；十个变体各实现一份：检查目标可替换、按上下北南东西找相邻可依托方块、算命中点、检查 4.5 格手臂距离、调原版 useItemOn。
- BotExtras 新增 holdItem(bot, itemId) 与 blockAt(bot, x, y, z)：三个 Bukkit 平台走 Material 与 World#getBlockAt，两个 Fabric 平台走 BuiltInRegistries。
- 新增 action/impl/PlaceAction：先记下原方块，下一 tick 复核，变了才算成功；读不回来时报「未核对」而不是谎报成功。
- 新增命令 place（五参数），文案 place.ok / rejected / failed / unverified / no-item / bad-item / bad-coords。

### 四、脚本引擎

- script/Json.java：自研 JSON 解析，截断与语法错误分开报。
- script/ScriptNode.java、Script.java、ScriptError.java：步骤模型与错误定位。
- script/ScriptParser.java：静态校验（版本号、操作名、必填与未知字段、取值范围、展开步数上限 5000、容器三层、调用目标存在、调用深度与环）。
- script/ScriptStore.java：原子写入、覆盖前留 .bak、列表与解析。
- script/ScriptRunner.java：作为 Action 放进假人行为队列执行；容器与 call 用执行栈；异步动作（走、寻路、放置）在内部持有一条子动作逐 tick 推，避开队列表头只能跑一个动作的限制。
- script/Arguments.java：把一步翻成命令参数；script/Steps.java、JsonWrite.java：命令编辑用。
- command/ScriptCommands.java：run 与 script 组（new、create、get、add、insert、set、remove、show、validate、delete、list、stop、reload）。
- 接线层把数据目录下的 scripts 子目录交给核心。
- 新增全部 script.* 文案（中英）。

### 五、与方案的偏差（已知）

- 循环容器的命令编辑（begin/end）本轮未实现：容器可手写 JSON 或用 create 写入，逐条编辑只支持普通步骤。方案第五节列了 begin/end，这里先记为未完成。
- ONERROR 的 skip 与 continue 目前语义相同（都跳过失败步骤继续），未区分「跳过剩余等待」。
- 脚本步骤里 look 只支持坐标，不支持看向玩家（取不到目标实体的坐标）。
- 权限节点的 kick.others 未写进 plugin.yml 的权限表（Bukkit 下按未注册节点处理，等同仅 OP）；需在下一轮补登记。

## 待办

1. 构建通过（fp-common 编译中）。
2. 九个服务端档位冒烟：/bot 全子命令可用、/fp 已失效、权限三档生效、kick 归属生效。
3. place 六种情形：正常、无物品、超距、目标被占、缺支撑、保护插件取消。
4. 脚本：create 三步脚本、截断报错、get/set 往返、容器 30 轮、call 与环检测。
5. 提交主线并发 Release（beta-1）。

## 2026-12-12 实测记录（Paper 1.21.11，端口 25693）

已确认：

- 启动日志出现「Enabling FakePlayerNext vbeta-1」「平台判定 paper」「命中变体 paper-1.21.11」。
- /bot version 回 beta-1；/fp 与 /fakeplayer 均为「Unknown or incomplete command」，别名删除生效。
- /bot create、list、clear、give、tp 正常。
- 放置：bot place 在三处修正后通过。三处修正分别是：holdItem 的「0 号槽」与「没找到」返回值冲突（改为 -3）；相邻方块命中面取反了（朝目标的方向与命中面方向弄反，导致点在了方块背面，原版拒绝）；1.18.2 没有 BlockState#canBeReplaced()，改用 getMaterial().isReplaceable()。
- 放置结果日志：place.ok（复核到方块已变），place.rejected（目标不可替换/无依托/超距），place.failed（调用返回但方块没变），place.unverified（读不回）。

脚本实测（同一台 Paper 1.21.11）：

- create 用「只写步骤数组」的形态建三步脚本，自动补版本号与名称，回报「3 步, 展开 3 次」。
- validate 通过；show 逐行显示；get 1 输出 `{"op":"place","x":1,...}`，set 改 x 后 get 回读为 2，往返一致且数字不再带小数点。
- run 执行三步（放置、发言、等待），假人动作队列按时推进。
- 截断：把同一份 JSON 砍掉结尾的 `]}`，报「JSON 不完整, 可能被聊天框截断 —— 改用编辑器写文件再 reload; 细节: 数组缺少右方括号, 位置 67」，且目录里没有生成文件。
- 未知操作名、缺必填字段分别报「不认识的操作: 第 1 步的 nosuchop」「第 1 步缺少整数字段 x」。
- 容器 + 调用：`call leaf` 加一个 count 3 的两步容器，校验回「2 步, 展开 7 次」，与 1+(1+1)×3 相符，运行正常。
- 环：`cyc` 调自己，报「脚本互相调用成环: cyc -> cyc」。
- 权限：测试服原 config.yml 是旧版没有 permissions 段，补上 `spawn: deny` 后 reload，`bot spawn Deny1` 回「你没有权限执行该命令」，假人没有被创建。

异常日志：整轮 run.log 里 SEVERE/Exception 计数为 0。

## 交付

- 提交：main 上 876725e（Round 23）。
- 发布：GitHub Release beta-1（prerelease），三个包 —— FakePlayerNext-bukkit-beta-1.jar 397075 字节、
  FakePlayerNext-fabric-beta-1+1.21.1.jar 233939 字节、FakePlayerNext-fabric-beta-1+26.3.jar 236111 字节。

## 未测与未做

- 只实测了 Paper 1.21.11 一档；Paper 1.18.2/1.20.1/1.21.1、Spigot 三档、Folia、Fabric 两档本版只做了构建，未跑。
- 1.18.2 的放置走了 Material.isReplaceable 分支，编译通过但没有实机验证。
- begin/end 两个容器编辑命令未实现。
- look 只支持坐标，不支持看向玩家。

## 2026-12-12 新增：脚本编写文档

- 新增 FP-SCRIPT-GUIDE.md（12533 字节），面向管理员与玩家，分「JSON 格式」「命令使用」两部分，末尾附完整例子与 beta-1 已知限制。
- 文档内容逐条对着代码核过（ScriptParser、Steps、ScriptCommands、Arguments），不按 FP-PLAN 的理想口径写，凡代码与方案不一致处按代码写。
- 核对中发现四处与方案的偏差，已写进文档或记在此处：
  1. script add 不支持 wait=/repeat=/onError=/note= 这类键值修饰，这些字段只能用 script set 逐项设置。方案第四节写的「可选修饰以键值写法接于末尾」未实现。
  2. spawn 操作并非「确保在线」：它调用 spawn 命令按发起者位置创建假人，同名已存在时报错，默认 onError=abort 会中止整段脚本。文档已按此说明，并给出 onError: continue 的写法。
  3. 方案里的 scripts.allow-command 配置开关未实现，cmd 步骤目前只受 fakeplayer.command.cmd 权限约束。文档按实际写明。
  4. begin/end 容器编辑命令仍未实现（沿用上一轮记录）。
- 未改动任何代码，未重新构建，未发布。

## 2026-12-12 十一档冒烟（beta-1，jar 397075 字节, sha256 69787743…）

测试机 220，脚本 /root/fp-smoke.sh（逐档：清插件与数据 → 起服 → 根命令 → 建人 → 用 setblock 在 y=150 造空中平台 → 五类放置 → 脚本创建/校验/读取/修改/执行 → 截断与坏 JSON → 容器与跨脚本调用 → 权限三档 → 数异常行），逐档日志 /root/smoke-<档>.log，总控 /root/smoke-all.sh，08:02 起跑、09:44 结束。

方法上的两处修正（第一版跑的作废）：放置测试原先依赖地形用 fill 造台，1.18.2 是普通地形、y=64 早已是实心方块，导致四条全 rejected，看着像插件坏；改成 setblock 在空中造平台后结果正常。另一个是把 place 的结果断言从「RCON 回话」改成「run.log 的 放置结果」——place 走动作队列，结果在下一 tick 回给发起者，RCON 那边连接已断，拿不到。

十一档结果（全部一致）：

| 档位 | 平台判定/变体 | 别名 /fp 已失效 | 五类放置 | 脚本 | 权限三档 | 异常 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| Paper 1.21.11 | paper / paper-1.21.11 | 是 | ok,rej,rej,rej,ok | 通过 | deny 拦住、all 放行、kick 成功 | 0 |
| Paper 1.21.1 | paper / paper-1.21.1 | 是 | 同上 | 通过 | 同上 | 0 |
| Paper 1.20.1 | paper / paper-1.20.1 | 是 | 同上 | 通过 | 同上 | 0 |
| Paper 1.18.2 | paper / paper-1.18.2 | 是 | 同上 | 通过 | 同上 | 0 |
| Spigot 1.21.1 | spigot / spigot-1.21.1 | 是 | 同上 | 通过 | 同上 | 0 |
| Spigot 1.21.11 | spigot / spigot-1.21.11 | 是 | 同上 | 通过 | 同上 | 0 |
| Spigot 26.3 | spigot / spigot-26.x | 是 | 同上 | 通过 | 同上 | 0 |
| Folia 26.3 | folia / folia-26.x | 是 | 同上 | 通过 | 按效果验证 | 1（原版 /give 的 NPE） |
| Lophine 26.3 | folia / folia-26.x | 是 | 同上 | 通过 | 按效果验证 | 0 |
| Fabric 1.21.1 | — | 是 | 同上 | 通过 | 无配置项，未测 | 0 |
| Fabric 26.3 | — | 是 | 同上 | 通过 | 无配置项，未测 | 0 |

五类放置指：正常（place.ok）、目标已占（rejected）、超距（rejected）、背包无该物品（no-item）、目标不可替换（rejected）；第五个 ok 是脚本里那一步放置之后，再对空格放置成功，用来证明前一步没把地占掉。

1.18.2 的关键：这是「Material.isReplaceable()」那条分支第一次真机跑通，之前只过编译。

本轮实测发现的三个问题：

1. place 的结算回话参数错位（真 bug，已改源码、未构建）：PlaceAction 传 (x,y,z,after) 四个参数，而 place.ok 文案是「假人 {0} 已放置方块于 {1} {2} {3}，现在该处是 {4}」五个占位，结果名字位显示成坐标。已把 bot.name() 补为第一个参数。
2. Folia/Lophine 上所有需要进区域线程的命令（spawn、place 等），回话在下一次区域 tick 才发出，RCON 连接已关闭，日志里看不到回执；按效果核对是对的（deny 后 list 里没有该假人，all 后有）。真实玩家不受影响。
3. Folia 上从控制台 /give 假人物品会抛原版 NPE：ServerLevel.getCurrentWorldData() 为 null（区域线程与全局线程的数据上下文不一致）。与本插件无关，但会影响用控制台发物品的用例，测试里改成先 give 再放。

未覆盖：Fabric 的权限三档（那边没有 config 文件，权限走内置默认）、图形设置菜单、跨重启续跑、长时间压测；另外 1.19.x 仍然没有对应档位可测。

## 2026-12-12 beta-2：修复 place.ok 回话参数并发布

- 源码：8f2e10a（Round 24）。改动两处 —— PlaceAction 第 79 行补 bot.name() 作第一个参数；build.gradle.kts 版本 beta-1 → beta-2。
- 发布前发现本地树与远端不一致：远端 876725e 的 plugin.yml 已含 place / run / script / kick.others 四个权限节点，本地工作树缺这 9 行。已用 git checkout origin/main 还原四份 plugin.yml，再从本地构建，避免发出去的包装不上这些节点。核对：jar 内 plugin.yml 有 54 条 fakeplayer.command 行、含 kick.others、version 为 beta-2。
- 构建：Bukkit 与 Fabric 1.21.1 用 Gradle 9.1；fabric26 单独用 Gradle 9.9.4（两个 Loom 不能同一次配置）。三包：397149 / 233955 / 236129 字节。
- 冒烟（Paper 1.21.11，本版唯一重跑的档位）：根命令、建人、五类放置、脚本创建/校验/读取/修改/执行、截断与坏 JSON、容器与跨调用、权限三档全部符合预期；SEVERE/Exception 计数 0。其余十档不重跑，理由是本次只改一个回话参数，未触碰平台相关路径。
- 修复的直接证据：javap -c 反编译 jar 内 PlaceAction，place.ok 处为 iconst_5 + anewarray，第 0 个参数来自 Bot.name()，第 1-3 个为 x/y/z 字段。
- 走查中修掉三处测试环境问题（不是插件问题）：冒烟脚本用 grep "Done" 等开服，被 PluginRemapper 的 "Done remapping" 提前命中，改为匹配 "Done (Ns)"；给 RCON 传了 server-port 25603 而非 rcon.port 25693，导致整轮命令空回；早前几条 setblock 报 "Could not set the block"，改坐标后正常。
- Release beta-2（id 479393205，prerelease）三个资产，digest 与本地 sha256 一致：bukkit ce01c443、fabric1.21.1 80aca7cc、fabric26 4ae930a2。
- 未做：Modrinth 未动（项目仍 processing，loaders 无 fabric，等你确认后再传 bukkit 三条）。

## 12-12 22:0x GitHub Release 资产改名（beta-2）

按要求把 beta-2 的两个 Fabric 资产名改为小写前缀加版本加游戏版本的形式，内容是同一份文件，未重新上传。

- FakePlayerNext-fabric-beta-2+1.21.1.jar -> fakeplayernext-fabric-beta-2+1.21.1.jar（asset 869712324，233955 字节不变）
- FakePlayerNext-fabric-beta-2+26.3.jar -> fakeplayernext-fabric-beta-2+26.3.jar（asset 869712459，236129 字节不变）
- Bukkit 包 FakePlayerNext-bukkit-beta-2.jar（869712115，397149 字节）保持原名

方式：PATCH /repos/239LAN/FakePlayerNext/releases/assets/{id}，只改 name 字段，文件字节与 digest 不变。下载地址里的加号被编码为 %2B，302 正常。

未动：发布说明里仍写着旧文件名（第 11、12 行）；更早发布（alpha 系列）的 Fabric 资产未改名。

## 12-12 22:4x GitHub Release 资产改名（全部版本，统一格式）

要求：所有版本的 Fabric 资产统一为 FakePlayerNext-fabric-{版本}+{游戏版本}.jar，其余不变。只改 name 字段（PATCH /releases/assets/{id}），文件字节与 digest 不变，未重新上传。

| Release | 原名 | 新名 | 字节 | sha256 前缀 |
| :--- | :--- | :--- | :--- | :--- |
| alpha-1.0.4 | FakePlayerNext-fabric-alpha-1.0.4.jar | FakePlayerNext-fabric-alpha-1.0.4+1.21.1.jar | 143379 | ed58a1ada91b |
| alpha-1.0.5 | FakePlayerNext-fabric-alpha-1.0.5.jar | FakePlayerNext-fabric-alpha-1.0.5+1.21.1.jar | 143382 | ecf3f64717fa |
| alpha-1.0.5 | FakePlayerNext-fabric26-alpha-1.0.5.jar | FakePlayerNext-fabric-alpha-1.0.5+26.3.jar | 145524 | d671ad839bc4 |
| alpha-1.0.6 | FakePlayerNext-fabric-alpha-1.0.6.jar | FakePlayerNext-fabric-alpha-1.0.6+26.3.jar | 146307 | fcd06bf7dd02 |
| alpha-1.0.7 | FakePlayerNext-fabric-alpha-1.0.7.jar | FakePlayerNext-fabric-alpha-1.0.7+26.3.jar | 178483 | e71585709e71 |
| beta-1 | FakePlayerNext-fabric-beta-1.1.21.1.jar | FakePlayerNext-fabric-beta-1+1.21.1.jar | 233939 | b9c7512fe7c6 |
| beta-1 | FakePlayerNext-fabric-beta-1.26.3.jar | FakePlayerNext-fabric-beta-1+26.3.jar | 236111 | c38aaa7123d3 |
| beta-2 | fakeplayernext-fabric-beta-2+1.21.1.jar | FakePlayerNext-fabric-beta-2+1.21.1.jar | 233955 | 80aca7ccd8dc |
| beta-2 | fakeplayernext-fabric-beta-2+26.3.jar | FakePlayerNext-fabric-beta-2+26.3.jar | 236129 | 4ae930a2e84e |

游戏版本不是从文件名猜的：解包每个 jar 读 fabric.mod.json 的 depends.minecraft 确认，alpha-1.0.4 与 alpha-1.0.5 是 1.21.1（java>=21），alpha-1.0.5 的 fabric26 及 1.0.6、1.0.7 是 >=26.3 <26.4（java>=25）。九个文件的 sha256 与本地 dist 构建产物逐个比对，全部一致。

两处与上一轮不同，已按本次要求覆盖：beta-1 原本是点号连写（fabric-beta-1.1.21.1.jar），歧义严重，改成加号形式；beta-2 上一轮是小写 fakeplayernext- 前缀，本次按给定格式改回大写 FakePlayerNext-。

下载验证：加号需编码为 %2B，实测 range 请求返回 206 与 1024 字节，说明路径可用；HEAD 请求在本机 curl -I 下返回 000（网络侧问题，不影响下载）。

未动：各 Release 的发布说明正文仍写着旧文件名（beta-2 的第 11、12 行等）；Bukkit 资产名一律未改。

## 12-12 复核（全链路状态检查）

按要求做了一次端到端复核，用 API 实际读回，不引用旧记录。结论与发现如下。

### 已确认无误

- GitHub 10 个 Release、25 个资产。beta-2 在最上（id 479393205），beta-1、alpha-1.0.7 …
- 九个 Fabric 资产名全部为 FakePlayerNext-fabric-{版本}+{游戏版本}.jar：1.0.4(+1.21.1)、1.0.5(+1.21.1)、1.0.5(+26.3)、1.0.6(+26.3)、1.0.7(+26.3)、beta-1(+1.21.1)、beta-1(+26.3)、beta-2(+1.21.1)、beta-2(+26.3)。Bukkit 资产名一律未动。
- beta-2 三个资产的 digest 与 dist/r24 本地文件 sha256 逐个相等：ce01c443 / 80aca7cc / 4ae930a2。
- 远端 main 头为 8f2e10ae（Round 24），tag beta-2 指向它，tag beta-1 指向 876725e1。8f2e10ae 的 diff 只有两处：build.gradle.kts 版本号、PlaceAction 第 79 行补 bot.name()，与记录一致。
- Modrinth 24 条 version，每条恰好 1 个文件，dependencies 全空。paper 条目声明五项、spigot 三项、folia 仅 26.3，与记录一致。项目仍为 processing，loaders 无 fabric。

### 本轮修掉

发布说明正文此前并未全部改名 —— 上一轮只改了 beta-2，其余四个 Release 仍写旧文件名，与记录里「8 份都改了」的说法不符。本轮已 PATCH 修正：
- alpha-1.0.7：fabric-alpha-1.0.7.jar → +26.3
- alpha-1.0.6：fabric-alpha-1.0.6.jar → +26.3；正文里引用 alpha-1.0.5 的旧名 → +1.21.1
- alpha-1.0.5：fabric-alpha-1.0.5.jar → +1.21.1；fabric26-alpha-1.0.5.jar → fabric-alpha-1.0.5+26.3（顺序上先替 fabric26- 再替 fabric-，否则会串）
- alpha-1.0.4：fabric-alpha-1.0.4.jar → +1.21.1

复核后全文扫描：所有 Release 正文里出现的 Fabric 文件名，要么与资产同名，要么是引用其他 Release 的正确新名，旧名残留 0。

### 本轮发现、未动

1. Modrinth 项目正文与本地最新版不一致。线上是 16342 字节、导航加完整英文的那一版，里面主命令仍写「/fakeplayer，亦可写作 /fp 或 /bot」，全部命令示例是 /fp，还有一句「详见平台与版本一节」的断引用（该节已删）。本地 modrinth/BODY-beta-1.md（14294 字节）是按 beta 口径重写、等你审的版本，尚未提交。
2. 本地 git 引用陈旧：HEAD 停在 876725e，origin/main 仍为 1e4268f，二者都落后于远端 8f2e10ae；Round 24 的两处改动只以未提交的工作区修改存在。内容层面已核对：两文件的 git hash-object 与远端 8f2e10ae 的 blob sha 完全相同（1339093 / 5f47d37），所以不是内容分叉，只是引用没更新。git fetch 在本机没能刷新 origin/main。
3. Modrinth 无 beta-1、beta-2 任何条目（Bukkit 三条未传），Fabric 两档仍无处可放。

## 2026-12-12 beta-3: 远程脚本

### 做了什么

- 新增 `script/RemoteScripts.java`: 两条来源, 任意 URL(默认关)与官方编辑器脚本 ID(默认开)。取正文单独放在守护线程里并给硬期限,
  因为 HttpURLConnection 的超时不管域名解析, DNS 卡住时命令回了「正在取」结果永远不来(本轮实测踩到)。
- 新增 `config/ScriptRemoteConfig.java`: 开关、ID 前缀、超时、体积上限、是否放行内网, 一处收口。
- 新命令: `bot script saveurl <名字> <URL> [confirm]`、`bot script saveid <名字> <ID> [confirm]`、
  `bot runurl <假人> <URL>`、`bot runid <假人> <ID>`。停止执行沿用 beta-1 的 `bot script stop <假人>`, 本轮实测仍可用。
- 取回来的内容与本地写的一样过完整校验; 保存路径把 name 改成目标名(远端名字与文件名对不上会被判 name-mismatch),
  只给步骤数组时补外层对象。直接执行时名字用内容里声明的。
- 安全: 只认 http/https; 默认拦回环与内网(含 IPv6 fc00::/7), 跳转逐跳复核; 体积超限即中断下载; 脚本 ID 只允许 [A-Za-z0-9_-]{1,64}。
- 配置: Bukkit 侧 config.yml 新增 `scripts.remote.*`; Fabric 侧新增 `scripts.properties`(首次启动写出模板)。
- 权限: runurl/runid 复用 `fakeplayer.command.run`, 另在 plugin.yml 登记 `fakeplayer.command.runurl` / `.runid` 并可单独收紧;
  `script saveurl/saveid` 默认 admin。

### 实测(220)

- Paper 1.21.11: 默认 URL 关(两条命令都被拒并有提示)→ 开 URL 后仍拦 127.0.0.1 → 放行内网后取到 95 字符并落盘 d1(name 被改成 d1)→
  validate 通过; 包装形状 {"script":"[...]"} 正常; 数组形状自动补外层; 560 KB 触发体积上限; 404 报状态码; ftp 报地址不合法;
  非对象报 not-object; 脚本 ID 关闭态有提示; bad-id 拒绝; runurl 执行后假人在聊天里说了 remote-hello; 放置 place.ok 回归通过。
- Paper 1.18.2 / Spigot 1.21.11 / Folia 26.3 / Fabric 26.3: 加载、版本、默认开关、建人、停止执行均正常, SEVERE/Exception 为 0。
- 四档(含 Fabric)都确认了「默认 URL 关、ID 开」在配置里的实际取值。

### 已知限制

- RCON 发起时异步结果回话会丢: 命令确实执行了, 但 RCON 连接在结果回来之前已断开。控制台与真实玩家不受影响。
  远程脚本的每步结果同时打一行控制台日志(「远程脚本: …」), 便于审计核对。
- 官方编辑器 fpscript.cxmc.net 还没上线, 当前域名不解析, 所以 runid/saveid 只能验到「取失败/被关闭/ID 非法」这几条分支;
  真正的取脚本成功路径是用本地 HTTP 服务代演的。
- Fabric 侧没有 reload, 改 scripts.properties 需要重启。

## 2026-12-12 beta-3 发布

- 提交 095fb744（Round 25），tag beta-3，Release id 479438971。
- 三个产物：FakePlayerNext-bukkit-beta-3.jar 413458 字节 sha256 a9816328、FakePlayerNext-fabric-beta-3+1.21.1.jar 250048 sha256 dbe7be44、
  FakePlayerNext-fabric-beta-3+26.3.jar 252240 sha256 f8a80b79。GitHub 侧的 digest 与本地逐一对上。
- 上传踩到的两个坑，记下来省下次时间：
  1. 资产上传接口现在只认 Content-Type: application/octet-stream 的原始体；用 application/java-archive 会被回
     「Multipart form data required」，用 -F multipart 则会被整段存进去（体积多出两百多字节，内容其实带上了分隔头）。
  2. 上传地址是 /releases/<id>/assets?name=<名字>，名字只能放在查询串里；塞进路径会被回「Bad Size」。
- 本地 dist/r25 与 220 上的 /opt/fp/out/b3 内容一致；二进制从 220 拉回时走了 base64，直接 cat 会被链路改写。

## 2026-12-25 beta-4：迁移到 26.4.1（Round 26 / 26b）

- 提交 134718a4（Round 26），tag 与 release beta-4；产物 FakePlayerNext-bukkit-beta-4.jar（413459 字节）
  与 FakePlayerNext-fabric-beta-4+26.4.1.jar（253632 字节）。
- Paper 与 Spigot 的 26.x 变体只换构建依赖（paperweight dev bundle 26.4.1.build.90-beta；Spigot 对着
  26.4.1 服务端 jar 与 spigot-api 重编），代码 0 改动；26.x 变体按 >=26 的区间匹配，26.3 上照常工作。
- Fabric 26.4 命令系统踩到三坑：Commands 在构造时就用当时的命令树定死解析结构（新增 CommandsMixin
  在构造时把 /bot 挂进去）；参数类型必须 SerializableArgument（Brigadier 的 greedyString 会让建树抛异常）；
  节点权限谓词必须 PermissionProviderCheck。
- 实测（220）：Paper 26.4.1-90、Spigot 26.4.1-4680、Fabric 26.4.1 全部通过、异常 0 行；同一 bukkit 包在
  Paper 26.3-273 与 Spigot 26.3 回归通过；Folia 未动（上游仍 26.3）。
- Round 26b：fabric.mod.json 的 minecraft 范围放宽为 >=26.4 <26.5，替换 beta-4 的 Fabric 附件（未新建版本），
  Fabric 26.4 实测通过。
- 更新规则（2026-12-25 用户定）：旧版本保留、只修缺陷，功能更新只进最新版本；Fabric 只维护最新版
  （1.21.1 模组自 beta-4 起停发，停在 beta-3）；每个服务端只留一个构建。

## 2026-12-25 alpha 改构建序号与 Modrinth 重排（Round 26d）

- GitHub：8 个 alpha Release 的标签、标题、附件名与正文里的版本号引用改为构建序号
  alpha-1 … alpha-8（原 alpha-1.0.0、v1.0.1、v1.0.2、alpha-1.0.3 … alpha-1.0.7），标签仍指原来的提交；
  附件逐个按本地 dist 的 sha256 核对后重传，字节未改。beta-2 正文里 alpha-1.0.5 的引用同步改为 alpha-6。
- Modrinth：36 条版本先全部删除，再按 alpha-1→alpha-8、beta-1→beta-4 的顺序重传，每个构建三条
  （Paper / Spigot / Folia），版本名改用短横线（如 alpha-1-Paper），附件名改为构建号
  （FakePlayerNext-paper-alpha-1.jar 等）。游戏版本范围不变：Paper 五档、Spigot 三档、Folia 只 26.3，
  beta-4 另含 26.4 与 26.4.1。
- Modrinth 项目文案：简介与正文重写，英文在前中文在后；已测试范围、版本号与更新规则、GitHub Releases
  提示三处更新，首段中英能力项对齐。
- 踩坑：GitHub 改 release 的 tag_name 会把新标签建在 target_commitish 上（记录的是 main），不是原标签的提交；
  要还原得用本地仓库的标签重新推 refs/tags。Modrinth 删到只剩一条会被审核校验拦住，先传新的再删旧的。
