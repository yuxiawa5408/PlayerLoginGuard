# PlayerLoginGuard v2.1.1

**Minecraft 1.21.8 · Paper / Spigot · Java 21 · MySQL 8+**

## 更新内容

### 新增

- 新增独立虚空登录世界 `PlayerLoginGuard_Void`
- 未登录玩家进服后传送到虚空，而不是在最后下线位置原地罚站
- 屏幕常驻显示登录/注册大字提示
- 已注册玩家显示 `请输入 /l 登录`
- 未注册玩家显示 `请输入 /reg <密码> <密码> 注册`
- 注册成功后大字立即切换为登录提示
- 登录成功后立即返回最后所在世界和坐标
- 登录成功显示“登录成功！”，约 2 秒后清除
- 新增 `mc_last_locations` 表，保存玩家最后正常游玩位置
- 玩家在虚空内退出或被踢时，不会把虚空位置保存为返回点
- 新增 `login-world` 配置段
- 数据库 schema 版本升级到 3

### 修复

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

### 行为变化

- 未登录玩家不再固定在最后下线位置，而是统一进入虚空世界
- 登录成功后返回最后所在世界和坐标（主世界/下界/末地）
- 第一次注册的新玩家没有历史位置时，返回主世界出生点
- 生存/冒险模式登录后恢复摔落伤害
- 旁观模式保持无敌
- 聊天栏 5 秒提示仍然保留，但 Title 不再每 5 秒刷新，而是常驻显示

## 升级说明

1. 停止服务器。
2. 替换 `plugins/PlayerLoginGuard-2.1.1.jar`。
3. 启动服务器。

首次启动会自动：

- 创建 `PlayerLoginGuard_Void` 世界
- 创建 `mc_last_locations` 表
- 升级数据库 schema 到 3

旧 `auth.yml` 没有 `login-world` 时使用默认配置。  
旧 `messages.yml` 缺少新键时自动使用 JAR 内默认提示，不需要删除原文件。

## 配置

```yaml
login-world:
  enabled: true
  world-name: "PlayerLoginGuard_Void"
  x: 0.5
  y: 64.0
  z: 0.5
```

说明：

- `enabled`：是否启用虚空登录世界
- `world-name`：虚空世界名称
- `x/y/z`：虚空世界出生点
- 虚空出生点下方会放置 3×3 隐形屏障，避免 Essentials 的 `teleport-safety` 取消传送

## 数据库

```text
mc_accounts
auth_audit
auth_schema
mc_last_locations
```

`auth_schema` 当前版本：`3`

## 命令

```text
/register <密码> <确认密码>
/login <密码>
/resetpwd <玩家ID> <原密码> <新密码>

/authadmin status
/authadmin reset <玩家> <新密码>
/authadmin unregister <玩家>
/authadmin audit [数量]
/authadmin reload

/fun
/fun memory on|off
/fun sound on|off
/fun speed on|off
```

别名：

```text
/reg
/l
```

## 注意

- 需要 Java 21。
- 需要 MySQL 8.0 或更高版本。
- MySQL 用户需要有创建数据库和数据表的权限。
- 不要使用默认密码 `change_me`。
- `auth.yml` 包含数据库明文密码，请勿提交到公开仓库。
- `/login <密码>` 可能出现在客户端命令记录或服务器日志中。
- 虚空世界是独立空世界，不是 Paper 的自定义维度；玩家体验上等同于一个虚空维度。
- 创造模式本身不会受到摔落伤害；从创造切回生存后插件会清除无敌标志。

## English Summary

PlayerLoginGuard v2.1.1 adds a void login world, persistent title prompts, last-location return and fixes for movement freezing, fall damage and teleport blocking.

Key changes:

- Unauthenticated players are moved to `PlayerLoginGuard_Void`.
- Persistent title: `/l` for registered players, `/reg <password> <password>` for new players.
- After registration, the title switches to login and the 60-second timeout restarts.
- Successful login returns the player to the last world and coordinates and shows `Login successful!` for about 2 seconds.
- Added `mc_last_locations` and database schema version 3.
- Fixed fall damage after login, especially after switching from creative to survival.
- Fixed the plugin's own teleport blocker preventing entry to the void world.
- Fixed `Missing message` when an existing `messages.yml` lacks new keys.

See `readme.md` for full Chinese and English documentation.
