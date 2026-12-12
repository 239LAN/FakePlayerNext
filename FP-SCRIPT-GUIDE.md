# FakePlayerNext 脚本编写指南

适用版本 beta-1。读者对象：服主与有权限的玩家。

脚本是描述「假人按什么顺序做什么」的 JSON 文件。写脚本有两条路：直接改文件，或在游戏里用 /bot script 命令逐条拼。两条路写出来的是同一种东西，用哪条按手边方便来定——写两三个动作用命令最快，写十几步带循环的用编辑器改文件省事。

## 目录与基本概念

脚本存放位置：Bukkit 系为 plugins/FakePlayerNext/scripts/，Fabric 系为 config/fakeplayernext/scripts/。目录在首次用到脚本功能时自动建立。

一个脚本一个文件，文件名即脚本名，只允许字母、数字、下划线与短横，例如 demo、dig-1、test_2。

假人不写进脚本。执行时用 /bot run <假人> <脚本名> 指定，脚本里所有涉及假人的动作都落在那个假人身上。同一份脚本可以给不同假人跑，不需要改内容。

脚本里的操作与命令一一对应，参数含义、成功判定、提示文案都相同。所以会打命令就会写脚本，反过来也一样。

三步以上、或含长台词与长命令的脚本，请在编辑器里改文件，再用 /bot script reload 重载。游戏聊天框单条只有 256 字符，塞不下长脚本。

## 第一部分：JSON 格式

### 整体结构

```json
{
  "schema": 1,
  "name": "demo",
  "description": "放三支火把，挖两格，然后说一句",
  "permission": "fakeplayer.command.run",
  "steps": [
    { "op": "place", "x": 100, "y": 64, "z": 200, "item": "torch" },
    { "op": "place", "x": 101, "y": 64, "z": 200, "item": "torch" },
    { "op": "place", "x": 102, "y": 64, "z": 200, "item": "torch" },
    { "op": "wait", "ticks": 20 },
    { "op": "mine", "x": 100, "y": 63, "z": 200 },
    { "op": "mine", "x": 100, "y": 62, "z": 200, "onError": "continue" },
    { "op": "say", "text": "digging done" }
  ]
}
```

根对象五个字段：

| 字段 | 必填 | 说明 |
| :--- | :--- | :--- |
| schema | 否 | 格式版本，当前为 1，省略时按 1 处理 |
| name | 否 | 脚本名。省略时取文件名；写了就必须与文件名一致，不一致会报错 |
| description | 否 | 一行说明，上限 200 字符，显示在列表里 |
| permission | 否 | 额外权限门禁。写了以后，执行者除了各步命令权限，还要具备这个权限节点 |
| steps | 是 | 步骤数组，一到五千项（按展开后的动作数算） |

JSON 不支持注释。要给自己留话，用步骤里的 note 字段，执行时会被忽略。

### 单个步骤

公共字段：

| 字段 | 默认 | 说明 |
| :--- | :--- | :--- |
| op | 必填 | 操作名，见下表 |
| wait | 0 | 这一步做完之后等待多少 tick，0 到 1200。20 tick 约合一秒 |
| repeat | 1 | 这一步原样重复几次，1 到 1000 |
| onError | abort | 这一步失败时怎么办：abort 中止整个脚本，skip 跳过这一步继续，continue 继续 |
| note | 无 | 给人看的备注，上限 200 字符 |

操作与各自需要的参数：

| 操作 | 参数 | 说明 |
| :--- | :--- | :--- |
| spawn | 无 | 以发起者所在位置创建该假人。同名假人已存在时会报错 |
| kick | 无 | 让该假人下线 |
| move | direction、distance | 沿直线走。direction 只接受 north、south、east、west、up、down |
| goto | x、y、z | 寻路走过去，需要能走通 |
| tp | x、y、z 或 target | 传送，要么给坐标要么给玩家名 |
| turn | yaw、pitch | 转向。yaw 取 -360 到 360，pitch 取 -90 到 90 |
| look | x、y、z 或 target | 看向坐标。目前只支持坐标 |
| attack | target | 攻击指定名字的实体 |
| mine | x、y、z | 挖掘指定方块 |
| place | x、y、z、item | 在指定坐标放置物品。假人需在 4.5 格内，且背包里有该物品 |
| use | 无 | 使用手持物品一次，对着脚下右键 |
| hold | slot 或 item | 切换手持。slot 为 0 到 8，或按物品 ID |
| sneak | state | 潜行开关，true 或 false |
| sprint | state | 疾跑开关，true 或 false |
| jump | 无 | 跳一次 |
| sleep | 无 | 就近找床入睡 |
| wakeup | 无 | 起身 |
| say | text | 以假人身份说一句话，上限 256 字符 |
| cmd | command | 以假人身份执行一条命令，上限 256 字符，不能含换行 |
| wait | ticks | 空等若干 tick，1 到 1200 |
| call | script | 调用另一个脚本，见「模块化」 |

坐标写整数。物品 ID 可以带命名空间（minecraft:torch），也可以不带（torch）。

### 循环

需要重复一组动作时，用容器：一个步骤带 steps 子数组与 count，表示这组动作重复几轮。

```json
{
  "op": "",
  "count": 30,
  "steps": [
    { "op": "move", "direction": "north", "distance": 1 },
    { "op": "mine", "x": 100, "y": 62, "z": 199 },
    { "op": "wait", "ticks": 4 }
  ]
}
```

规则：count 取 1 到 100；容器最多嵌套三层；容器里不能再写 op。容器本身只占一个序号，展开后的动作总数计入五千上限——上例是 (1+1+1)×30 = 90 次动作。

序号：容器内部用两级写法定位，3.2 表示第 3 个容器里的第 2 个动作。查看与修改都用这个写法。

### 模块化

把常用的一段动作单独存成脚本，在别处用 call 调用：

```json
{ "op": "call", "script": "common-look-north" }
```

执行到这里会把被调用脚本的步骤接进来跑完，再回到调用点继续。限制：调用最多五层；不允许成环，自调用和互调用在保存时就会被拒绝，并给出环的路径（如 a -> b -> a）；被调用的脚本本身也必须能过校验，它坏了主脚本就存不进去。

被调用的脚本同样不写假人名，沿用执行时传入的那个。

### 校验规则

保存与运行前都会做一次静态校验，全部通过才落盘、才运行。校验内容包括：schema 版本、steps 是否存在且非空、操作名是否认识、必填字段是否齐、参数类型与范围、有没有拼错的字段名、展开后的总动作数、容器层数、调用目标是否存在与是否成环。

字段名拼错会直接报错而不是忽略——把 distance 写成 distence，静默忽略只会让动作悄悄不按预期执行。

保存是原子的：先写临时文件再替换，失败回滚。磁盘上不会出现半个文件，也不会存进一个跑不起来的脚本。每次覆盖前会留一份 .bak。

## 第二部分：命令使用

根命令是 /bot。/fakeplayer 与 /fp 两个别名自 beta-1 起取消。

### 执行

/bot run <假人> <脚本名> 让指定假人开始执行脚本。假人必须已经在线，不在线会直接拒绝、不做任何动作。同一假人同一时刻只能跑一个脚本，重复执行会提示正在运行。

/bot script stop <假人> 中途停止，回报停在第几步。

### 新建与整体写入

/bot script new <脚本名> 建一个空脚本，只有版本号与名称，还没有动作。之后用 add 一步步加。

/bot script create <脚本名> <单行 JSON> 一次写入内容，适合两三个动作的短脚本。JSON 可以是完整的根对象，也可以只写步骤数组（以 [ 开头即可），此时版本号与名称由命令自动补齐，能省下三十来个字符：

```
/bot script create dig3 [{"op":"mine","x":100,"y":63,"z":200},{"op":"mine","x":100,"y":62,"z":200},{"op":"say","text":"done"}]
```

同名脚本已存在时会被拒绝；确实要覆盖，在末尾加 confirm。命令与控制台不受聊天框长度限制，可以写稍长一些。

如果 JSON 被聊天框截断，提示会明确说是「JSON 不完整，可能被聊天框截断」，并建议改用编辑器写文件再 reload；此时不会生成文件，原文件也不受影响。

### 逐条编辑

/bot script add <脚本名> <操作> [参数...] 在末尾追加一步。参数顺序与命令一致，不带键名：

```
/bot script add demo place 100 64 200 torch
/bot script add demo move north 3
/bot script add demo say 挖完了
```

/bot script insert <脚本名> <序号> <操作> [参数...] 插到指定位置，原序号及其后的步骤顺延。序号超出范围会报错，并告诉你当前可用的范围。

/bot script set <脚本名> <序号> <字段> <值> 修改某一步的某个字段，也用来给步骤加等待、重复与错误策略：

```
/bot script set demo 3 wait 20
/bot script set demo 3 repeat 5
/bot script set demo 3 onError continue
/bot script set demo 1 x 101
```

/bot script remove <脚本名> <序号> 删掉一步，其后步骤序号前移。

注意序号是位置不是编号：删掉中间一步之后，原来的第 5 步变成第 4 步。每次追加、插入、删除、保存之后，回复里都会给出当前总步数与展开后的动作数，照那个数字继续操作即可。

### 查看与检查

/bot script show <脚本名> 按步一行列出，带序号、紧凑 JSON 与备注。加 raw 参数输出文件原文。

/bot script get <脚本名> <序号> 只看一步，默认紧凑格式，加 pretty 输出带缩进的版本。

/bot script validate <脚本名> 只做校验不改文件。手工改过文件之后，先跑一次这个比较稳妥。

/bot script list 列出全部脚本与步数。

/bot script reload 重新读磁盘。在编辑器里改完文件后用这条，不需要重启服务端。

/bot script delete <脚本名> confirm 删除整个脚本，必须带 confirm。

### 编号与提示

序号从 1 开始，不采用 0 起。显示出来的序号就是插入、修改、删除时该用的序号，不需要换算。重复与容器只占一个序号，改重复次数不会让后面的序号偏移。

越界、非整数、在非容器上写两级序号，都会报错并给出当前可用范围，不会自动取边界值。

## 第三部分：从网络取脚本（beta-3）

脚本除了写在本地，还可以从网络取回来。两条来源分开控制，因为风险不一样：

| 来源 | 命令 | 默认 | 说明 |
| :--- | :--- | :--- | :--- |
| 任意 URL | bot script saveurl / bot runurl | 关闭 | 由调用者给地址，等于让服务器去访问任意地址 |
| 脚本 ID | bot script saveid / bot runid | 开启 | 只能拼到官方编辑器前缀 https://fpscript.cxmc.net/id/ 后面 |

四条命令：

  bot script saveurl <脚本名> <URL> [confirm]    取回来存成本地脚本
  bot script saveid  <脚本名> <脚本ID> [confirm] 同上，走官方编辑器
  bot runurl <假人> <URL>                        取回来直接执行，不落盘
  bot runid  <假人> <脚本ID>                     同上

保存时脚本会以你给的名字为准：远端的 name 字段会被改成本地名字，只给步骤数组时会自动补外层对象。直接执行则不改内容，脚本名取内容里声明的名字。

打开 URL 来源：Bukkit 侧改 config.yml 的 scripts.remote.url-enabled，Fabric 侧改 config/scripts.properties 的 url-enabled，然后 /bot reload（Fabric 需要重启）。

安全边界（默认值都在配置里可改）：

只接受 http 与 https；默认拒绝访问回环与内网地址（127.0.0.1、10.x、192.168.x、fc00::/7 等），确需访问再把 allow-private 打开；重定向逐跳复核，最多三层；单份脚本超过体积上限（默认 256 KB）立即中断下载；脚本 ID 只允许字母、数字、下划线与短横，最长 64 位。

取回来的内容和本地写的一样要过完整校验，不通过就整份拒绝，磁盘上不留半截文件。

先把脚本 stop 掉：bot script stop <假人> 可以中止正在执行的脚本，循环跑很多轮时用得上。

## 权限与安全

各命令的准入由配置文件的 permissions 段决定，三档：all 所有人可用，admin 需权限节点或 OP，deny 彻底关闭。默认情况下 spawn、kick、list、status 等基础命令对所有玩家开放，run 与 script 编辑命令默认仅管理员。

执行脚本时，每一步都按发起者的身份判定该步对应命令的权限，并且逐步实时查询：跑一半被撤销权限，后续步骤立刻按 onError 处理。由控制台发起的执行视为全权。

cmd 步骤让假人执行任意命令，风险等同于交出假人身份，请只交给可信任的人。它目前没有单独的配置开关，受 fakeplayer.command.cmd 权限约束（默认 admin）。

写脚本不等于能跑脚本：编辑脚本的权限和执行的权限分开判定，管理员可以替普通玩家准备脚本。

## 一个完整的例子

把常用动作拆成两个文件。先建公共脚本 common-dig，内容是一轮「走一步、挖一格」：

```json
{
  "schema": 1,
  "name": "common-dig",
  "description": "向前走一步并挖掉脚下前方一格",
  "steps": [
    { "op": "move", "direction": "north", "distance": 1 },
    { "op": "mine", "x": 100, "y": 62, "z": 199, "onError": "continue" }
  ]
}
```

再建主脚本 tunnel，把它跑 10 轮：

```json
{
  "schema": 1,
  "name": "tunnel",
  "description": "挖十格长的隧道",
  "permission": "fakeplayer.command.run",
  "steps": [
    { "op": "hold", "item": "diamond_pickaxe" },
    { "op": "", "count": 10, "steps": [ { "op": "call", "script": "common-dig" } ] },
    { "op": "say", "text": "tunnel done" }
  ]
}
```

执行：先 /bot spawn Pa1 把假人建出来，再 /bot run Pa1 tunnel。第一轮先把钻石镐换到手上，然后十轮「走一步、挖一格」，最后说一句话。

关于 spawn：run 本身要求假人已经在线，所以普通用法是先建再跑，脚本里不必写 spawn。spawn 留在脚本里的场景是「假人在执行过程中被踢掉之后重新拉起」，此时它按发起者所在位置创建假人；假人已经在线时这一步会因同名报错，默认 onError 是中止，需要「没有就建、有就继续」时写成 { "op": "spawn", "onError": "continue" }。

## 已知限制（beta-1）

循环容器只能手写 JSON 或用 create 一次写入，还没有逐条往容器里加动作的命令。

onError 的 skip 与 continue 目前效果相同，都是跳过失败步骤继续。

look 只接受坐标，不支持看向某个玩家。

脚本运行进度不跨重启保存，重启后需要重新执行。

同一假人同时只能跑一个脚本；脚本数量与总步数受上限约束，见上文。
