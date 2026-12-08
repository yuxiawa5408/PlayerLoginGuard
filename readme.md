# PlayerLoginGuard

A MySQL-based player login, registration and account protection plugin for Minecraft 1.21.8.

[中文说明](#中文说明) | [English](#english)

---

## 中文说明

### 简介

这是一个适用于 **Paper / Spigot 1.21.8** 的轻量服务器插件。

主要功能：

- MySQL 玩家账户系统
- 注册、登录、重置密码
- 未登录传送到独立虚空世界并完全冻结
- 屏幕常驻登录大字、聊天栏 5 秒提示
- 登录后返回最后所在世界和坐标
- 未登录无敌、交互限制、60 秒超时踢出
- 登录失败锁定、注册冷却
- HikariCP 数据库连接池
- 审计日志、数据库版本管理
- 管理员账户管理命令
- 中英文提示文件
- 原有的速度显示、物品栏音效、进服播报、内存显示

**版本：** 2.1.1  
**作者：** yuxiluer  
**服务端：** Paper / Spigot 1.21.8  
**Java：** 21  
**数据库：** MySQL 8.0+

---

### 安装

1. 构建插件：

```bash
mvn clean package
```

2. 把 JAR 放入服务器 `plugins` 文件夹：

```text
target/PlayerLoginGuard-2.1.1.jar
```

3. 启动一次服务器。

会生成：

```text
plugins/PlayerLoginGuard/auth.yml
plugins/PlayerLoginGuard/messages.yml
```

4. 修改 `auth.yml` 里的 MySQL 配置。

5. 重启服务器。

插件会自动：

- 创建数据库（如果不存在）
- 创建 `mc_accounts` 表
- 创建 `auth_audit` 表
- 创建 `auth_schema` 表
- 创建 `mc_last_locations` 表
- 创建或加载 `PlayerLoginGuard_Void` 登录虚空世界
- 在控制台提示你检查配置

不要在生产环境使用默认密码 `change_me`。

---

### 配置文件

#### `auth.yml`

```yaml
mysql:
  host: 127.0.0.1
  port: 3306
  database: minecraft
  username: root
  password: "change_me"
  useSSL: false
  allowPublicKeyRetrieval: true
  pool-size: 10
  connection-timeout-ms: 5000

auth:
  language: zh
  timeout-seconds: 60
  prompt-interval-seconds: 5
  bcrypt-cost: 12
  max-login-attempts: 5
  lockout-seconds: 300
  login-cooldown-seconds: 1
  register-cooldown-seconds: 60
  audit-retention-days: 30
  audit-cleanup-interval-minutes: 360

login-world:
  enabled: true
  world-name: "PlayerLoginGuard_Void"
  x: 0.5
  y: 64.0
  z: 0.5
```

说明：

| 配置 | 作用 |
|---|---|
| `mysql.pool-size` | HikariCP 最大连接数 |
| `mysql.connection-timeout-ms` | 获取数据库连接的超时时间 |
| `auth.language` | `zh` 使用 `messages.yml`，`en` 使用 `messages_en.yml` |
| `auth.timeout-seconds` | 未登录踢出时间，默认 60 秒 |
| `auth.prompt-interval-seconds` | 登录提示刷新间隔，默认 5 秒 |
| `auth.bcrypt-cost` | BCrypt 计算强度，默认 12 |
| `auth.max-login-attempts` | 连续失败多少次后锁定 |
| `auth.lockout-seconds` | 锁定时长，默认 300 秒 |
| `auth.login-cooldown-seconds` | 两次登录尝试之间的冷却 |
| `auth.register-cooldown-seconds` | 注册冷却 |
| `auth.audit-retention-days` | 审计日志保留天数，0 表示不自动清理 |
| `auth.audit-cleanup-interval-minutes` | 审计清理任务间隔 |
| `login-world.enabled` | 是否启用虚空登录世界 |
| `login-world.world-name` | 虚空世界名称，默认 `PlayerLoginGuard_Void` |
| `login-world.x/y/z` | 虚空世界出生点 |

#### `messages.yml` / `messages_en.yml`

所有玩家可见提示都可以在这里修改。

修改后可以执行：

```text
/authadmin reload
```

只重载提示文件，数据库配置需要重启服务器。

---

### 命令详解

#### `/register <密码> <确认密码>`

- 作用：注册账户，绑定当前玩家 UUID。
- 前提：玩家未登录、未注册。
- 密码长度：6–64 位。
- 两次密码必须一致。
- 注册成功后 **不会自动登录**，需要再执行 `/login`。
- 同一 UUID 和同一 IP 有注册冷却，默认 60 秒。
- 已注册玩家再次执行会提示直接登录。
- 别名：`/reg`

示例：

```text
/register 123456 123456
```

#### `/login <密码>`

- 作用：登录当前账户。
- 前提：玩家已注册、未登录。
- 密码错误会提示剩余尝试次数。
- 连续失败达到 `max-login-attempts` 后临时锁定。
- 登录成功后：
  - 解除冻结
  - 从虚空世界返回最后所在世界和坐标
  - 恢复移动、行走速度、飞行速度、飞行权限和重力
  - 生存/冒险模式清除无敌，恢复摔落伤害；只有旁观模式保持无敌
  - 屏幕显示“登录成功！”，约 2 秒后清除大字
  - 移除旧版本遗留的“账户操作书”物品
- 别名：`/l`

示例：

```text
/login 123456
```

#### `/resetpwd <玩家ID> <原密码> <新密码>`

- 作用：重置自己的密码。
- 前提：必须已经登录。
- `<玩家ID>` 可以填自己的游戏名或 UUID。
- 只能重置自己的密码。
- 新密码长度 6–64 位。
- 重置成功后：
  - 立即退出登录状态
  - 重新冻结
  - 重新开始 60 秒登录倒计时
  - 必须使用新密码重新 `/login`

示例：

```text
/resetpwd Steve 123456 654321
```

#### `/authadmin status`

- 权限：`auth.admin`
- 作用：查看登录系统状态。
- 显示：
  - 当前在线人数
  - 已登录人数
  - 数据库 schema 版本
  - HikariCP 连接池状态

示例：

```text
/authadmin status
```

#### `/authadmin reset <玩家> <新密码>`

- 权限：`auth.admin`
- 作用：管理员重置指定玩家的密码。
- 支持在线玩家和离线玩家（按玩家名查询）。
- 新密码长度 6–64 位。
- 如果目标在线，会立即被冻结并要求重新登录。
- 会写入审计日志。

示例：

```text
/authadmin reset Steve 654321
```

#### `/authadmin unregister <玩家>`

- 权限：`auth.admin`
- 作用：删除指定玩家的账户。
- 支持在线和离线玩家。
- 如果目标在线，会立即回到未注册状态，需要重新 `/register`。
- 会写入审计日志。
- 此操作不可撤销，执行前请确认。

示例：

```text
/authadmin unregister Steve
```

#### `/authadmin audit [数量]`

- 权限：`auth.admin`
- 作用：查看最近的审计日志。
- 数量范围 1–50，默认 10。
- 显示：时间、玩家、操作类型、结果、IP。
- 记录的操作包括：
  - 注册成功/失败
  - 登录成功/密码错误/锁定
  - 重置密码成功/失败
  - 管理员重置密码
  - 管理员注销账号

示例：

```text
/authadmin audit
/authadmin audit 20
```

#### `/authadmin reload`

- 权限：`auth.admin`
- 作用：重新加载 `messages.yml`。
- 不会重载 MySQL 配置、连接池、语言文件选择。
- 修改数据库配置后仍需重启服务器。

示例：

```text
/authadmin reload
```

#### `/fun`

- 作用：查看或修改自己的功能设置。
- 不需要权限。
- 无参数时显示当前设置。
- 用法：

```text
/fun
/fun memory on
/fun memory off
/fun sound on
/fun sound off
/fun speed on
/fun speed off
```

效果：

| 功能 | 效果 |
|---|---|
| `memory` | 显示服务器内存使用率侧边栏 |
| `sound` | 切换物品栏时播放音效 |
| `speed` | 显示移动速度 ActionBar |
| `join` | 进服播报，全局功能，不能单独关闭 |

---

### 登录保护

未登录玩家会被：

- 传送到独立虚空世界 `PlayerLoginGuard_Void`
- 固定在虚空出生点，无法移动
- 保持无敌
- 取消移动
- 取消聊天
- 取消普通命令
- 禁止破坏/放置方块
- 禁止丢弃/拾取物品
- 禁止打开容器
- 禁止与实体交互
- 禁止使用水桶
- 禁止交换副手
- 禁止切换飞行
- 禁止食用物品
- 禁止操作盔甲架
- 禁止非登录系统传送
- 禁止使用传送门

只允许：

```text
/register
/login
/resetpwd
```

以及对应别名。

屏幕会常驻显示大字提示：

- 已注册：`请输入 /l 登录`
- 未注册：`请输入 /reg <密码> <密码> 注册`

聊天栏提示每 5 秒只发送给该玩家，不会广播给其他人。

注册成功后大字切换为登录提示，60 秒踢出倒计时重新开始。

60 秒内未登录会被踢出。

---

### 权限

| 权限 | 默认 | 作用 |
|---|---|---|
| `auth.admin` | OP | 允许使用 `/authadmin` |

普通注册、登录、重置密码不需要额外权限。

---

### 数据库表

| 表 | 作用 |
|---|---|
| `mc_accounts` | 玩家账户、UUID、BCrypt 密码哈希 |
| `auth_audit` | 登录/注册/重置/管理操作审计 |
| `auth_schema` | 数据库结构版本 |
| `mc_last_locations` | 玩家最后正常游玩位置，登录成功后返回 |

当前 schema 版本：`3`

---

### 安全说明

- 密码使用 BCrypt 哈希存储，不保存明文。
- 所有 SQL 使用 `PreparedStatement`。
- 数据库密码保存在 `auth.yml`，请限制文件权限，不要提交到公开仓库。
- 建议使用独立 MySQL 用户，不要直接用 root。
- `/login <密码>` 可能出现在客户端命令记录或服务器日志中；如果非常在意，可以后续改造成 GUI 输入。
- 不建议把 `auth.yml` 上传到 GitHub。

---

### 构建

需要 JDK 21 和 Maven：

```bash
mvn clean package
```

输出：

```text
target/PlayerLoginGuard-2.1.1.jar
```

---

### 更新日志

#### v2.1.1

本次更新主要围绕“虚空世界登录”和登录后的状态恢复。

**新增**

- 新增独立虚空登录世界 `PlayerLoginGuard_Void`
- 未登录玩家进服后传送到虚空，而不是在最后下线位置原地罚站
- 屏幕常驻大字提示登录/注册
- 已注册玩家显示 `请输入 /l 登录`
- 未注册玩家显示 `请输入 /reg <密码> <密码> 注册`
- 注册成功后大字立即切换为登录提示
- 登录成功后立即返回最后所在世界和坐标
- 登录成功时显示“登录成功！”，约 2 秒后自动清除
- 新增 `mc_last_locations` 表，保存玩家最后正常游玩位置
- 玩家在虚空内退出或被踢时，不会把虚空位置保存为返回点
- 新增 `login-world` 配置段
- 数据库 schema 版本升级到 3

**修复**

- 修复未登录玩家仍可横向移动、悬空飞行的问题
- 修复登录后没有摔落伤害的问题
- 修复创造模式登录后切回生存仍然永久无敌的问题
- 修复插件自身的传送拦截导致玩家无法进入虚空世界的问题
- 修复旧 `messages.yml` 缺少新增提示键时显示 `Missing message` 的问题
- 修复 Essentials `teleport-safety` 拒绝传送到无方块虚空的问题
- 虚空出生点下方增加 3×3 隐形屏障平台，视觉仍是虚空
- 修复登录后返回位置丢失的问题
- 修复注册成功后 60 秒踢出倒计时不重置的问题
- 修复登录成功后大字提示不消失的问题
- 修复登录后行走速度、飞行、重力等状态异常的问题

**行为变化**

- 未登录玩家不再固定在最后下线位置，而是统一进入虚空世界
- 登录成功后返回最后所在世界和坐标（主世界/下界/末地）
- 第一次注册的新玩家没有历史位置时，返回主世界出生点
- 生存/冒险模式登录后恢复摔落伤害
- 旁观模式保持无敌
- 聊天栏 5 秒提示仍然保留，但 Title 不再每 5 秒刷新，而是常驻显示

**升级说明**

- 直接替换 JAR 即可
- 首次启动会自动创建 `PlayerLoginGuard_Void` 世界
- 首次启动会自动创建 `mc_last_locations` 表
- 旧 `auth.yml` 没有 `login-world` 时使用默认配置
- 旧 `messages.yml` 缺少新键时自动使用 JAR 内默认提示

#### v2.1.0

- 新增 HikariCP 连接池
- 新增登录失败锁定
- 新增注册 UUID/IP 冷却
- 新增 `/authadmin status/reset/unregister/audit/reload`
- 新增 `auth.admin` 权限
- 新增 `auth_audit` 审计表
- 新增 `auth_schema` 数据库版本
- 新增审计日志自动清理
- 新增 `messages.yml` 和 `messages_en.yml`
- 新增 `auth.language` 中英文切换
- Paper 使用原生 `AsyncChatEvent`
- Spigot 自动回退到旧聊天事件
- 插件重载后在线玩家重新冻结
- 登录后恢复玩家原始速度、飞行、重力、无敌状态
- 修复登录后行走速度为 0 导致无法移动
- 清理旧版本“账户操作书”物品
- 补充实体交互、水桶、副手、飞行、食用、盔甲架、传送限制

#### v2.0.0

- 初始 MySQL 账户系统
- `/register`、`/login`、`/resetpwd`
- UUID 绑定
- 未登录冻结和无敌
- 5 秒提示、60 秒踢出
- BCrypt 密码哈希
- 自动建库建表

#### v1.0.0

- 速度显示
- 物品栏音效
- 进服播报
- 内存显示
- `/fun`

---

## English

### Overview

A lightweight Paper / Spigot 1.21.8 plugin providing:

- MySQL player accounts
- Register, login and password reset
- Void login world with complete freeze before login
- Persistent title prompt, 5-second chat prompt and 60-second timeout
- Return to the last world and coordinates after login
- Invulnerability and interaction blocking before login
- Login failure lockout and registration cooldowns
- HikariCP connection pool
- Audit logs and database schema versioning
- Admin account management
- Chinese and English message files
- Existing movement speed display, hotbar sounds, join broadcast and memory display

**Version:** 2.1.1  
**Author:** yuxiluer  
**Server:** Paper / Spigot 1.21.8  
**Java:** 21  
**Database:** MySQL 8.0+

---

### Installation

Build:

```bash
mvn clean package
```

Put the JAR into the server `plugins` folder:

```text
target/PlayerLoginGuard-2.1.1.jar
```

Start the server once. The plugin generates:

```text
plugins/PlayerLoginGuard/auth.yml
plugins/PlayerLoginGuard/messages.yml
```

Edit the MySQL settings in `auth.yml`, then restart the server.

On startup the plugin creates the configured database and these tables:

```text
mc_accounts
auth_audit
auth_schema
mc_last_locations
```

It also creates or loads the `PlayerLoginGuard_Void` login world.

---

### Configuration

```yaml
mysql:
  host: 127.0.0.1
  port: 3306
  database: minecraft
  username: root
  password: "change_me"
  useSSL: false
  allowPublicKeyRetrieval: true
  pool-size: 10
  connection-timeout-ms: 5000

auth:
  language: zh
  timeout-seconds: 60
  prompt-interval-seconds: 5
  bcrypt-cost: 12
  max-login-attempts: 5
  lockout-seconds: 300
  login-cooldown-seconds: 1
  register-cooldown-seconds: 60
  audit-retention-days: 30
  audit-cleanup-interval-minutes: 360

login-world:
  enabled: true
  world-name: "PlayerLoginGuard_Void"
  x: 0.5
  y: 64.0
  z: 0.5
```

`auth.language`:

- `zh` → `messages.yml`
- `en` → `messages_en.yml`

Changing the language requires a server restart. `/authadmin reload` only reloads the current message file.

---

### Commands

#### `/register <password> <confirm-password>`

Registers an account bound to the player UUID.

- Only for unauthenticated, unregistered players
- Password length: 6–64 characters
- Both passwords must match
- Does **not** log the player in automatically
- UUID and IP registration cooldowns apply
- Alias: `/reg`

#### `/login <password>`

Logs in the current account.

- Only for registered, unauthenticated players
- Wrong passwords show remaining attempts
- Too many failures trigger a temporary lockout
- On success: unfreezes the player, returns to the last world and coordinates, restores movement, walk/fly speed, flight permission and gravity
- Survival/adventure players have invulnerability cleared and fall damage restored; only spectator remains invulnerable
- Shows `Login successful!` for about 2 seconds, then clears the title
- Alias: `/l`

#### `/resetpwd <player-id> <old-password> <new-password>`

Resets your own password.

- Must be logged in
- `<player-id>` may be your name or UUID
- Only your own account can be reset
- New password length: 6–64 characters
- Success logs you out, freezes you and restarts the 60-second login timer
- You must log in again with the new password

#### `/authadmin status`

Permission: `auth.admin`

Shows online players, logged-in players, schema version and HikariCP pool status.

#### `/authadmin reset <player> <new-password>`

Permission: `auth.admin`

Resets a player's password by name. Works for online and offline players. If the target is online, they are frozen and must log in again. The action is written to the audit log.

#### `/authadmin unregister <player>`

Permission: `auth.admin`

Deletes a player account. If the target is online, they return to the unregistered state and must register again. The action is written to the audit log. This cannot be undone.

#### `/authadmin audit [limit]`

Permission: `auth.admin`

Shows recent audit records. Limit: 1–50, default 10.

Records include:

- Register success/failure
- Login success/wrong password/lockout
- Password reset success/failure
- Admin password reset
- Admin account deletion

#### `/authadmin reload`

Permission: `auth.admin`

Reloads the current `messages.yml` file. Database settings and language selection require a server restart.

#### `/fun`

Shows or changes your personal feature settings.

```text
/fun
/fun memory on|off
/fun sound on|off
/fun speed on|off
```

| Feature | Effect |
|---|---|
| `memory` | Server memory sidebar |
| `sound` | Hotbar switch sound |
| `speed` | Movement speed ActionBar |
| `join` | Global join broadcast, cannot be toggled per player |

---

### Pre-login Protection

Unauthenticated players are teleported to the `PlayerLoginGuard_Void` world and cannot:

- Move from the void spawn
- Take damage
- Chat
- Use normal commands
- Break or place blocks
- Drop or pick up items
- Open containers
- Interact with entities
- Use buckets
- Swap hands
- Toggle flight
- Consume items
- Manipulate armor stands
- Teleport outside the login system
- Use portals

Only these commands are allowed:

```text
/register
/login
/resetpwd
```

A persistent title is shown:

- Registered: `Please enter /l to log in`
- Unregistered: `Please enter /reg <password> <password>`

Chat prompts are sent only to the player every 5 seconds. After registration the title switches to the login prompt and the 60-second timeout restarts. Players are kicked after 60 seconds without logging in.

---

### Permissions

| Permission | Default | Purpose |
|---|---|---|
| `auth.admin` | OP | Access to `/authadmin` |

Normal register/login/reset commands require no permission.

---

### Security Notes

- Passwords are hashed with BCrypt.
- All SQL uses `PreparedStatement`.
- `auth.yml` contains the MySQL password in plaintext. Restrict access and never commit it to a public repository.
- A dedicated MySQL user is recommended instead of `root`.
- `/login <password>` can appear in client command history or server logs. A GUI input can be added later if needed.

---

### Build

```bash
mvn clean package
```

Output:

```text
target/PlayerLoginGuard-2.1.1.jar
```

---

### Changelog

#### v2.1.1

**Added**

- Independent `PlayerLoginGuard_Void` login world
- Unauthenticated players are moved to the void instead of being frozen at their logout point
- Persistent title prompt:
  - registered: `Please enter /l to log in`
  - unregistered: `Please enter /reg <password> <password>`
- Title switches to the login prompt immediately after registration
- Successful login returns the player to the last world and coordinates
- `Login successful!` title for about 2 seconds
- `mc_last_locations` table for the last valid player location
- `login-world` configuration section
- Database schema version 3

**Fixed**

- Unauthenticated players could still move horizontally or hover/fly
- Fall damage was missing after login
- Switching from creative back to survival kept permanent invulnerability
- The plugin's own teleport blocker prevented players from entering the void world
- Old `messages.yml` files showed `Missing message` for newly added keys
- Essentials `teleport-safety` rejected the empty void destination; an invisible 3×3 barrier platform is now placed below the spawn
- Login return location could be lost
- Registration did not reset the 60-second timeout
- The success title did not clear
- Walk speed, flight and gravity state could be restored incorrectly

**Behavior changes**

- Unauthenticated players always go to the void login world
- After login they return to the last world (Overworld, Nether or End) and coordinates
- Newly registered players without a saved location return to the main world spawn
- Survival/adventure players take fall damage after login
- Spectator mode remains invulnerable
- Chat prompts still refresh every 5 seconds; the title is persistent rather than refreshed every 5 seconds

**Upgrade**

- Replace the JAR only
- `PlayerLoginGuard_Void` and `mc_last_locations` are created automatically on first startup
- Existing `auth.yml` files without `login-world` use defaults
- Existing `messages.yml` files fall back to the JAR defaults for missing keys
