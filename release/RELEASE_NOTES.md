# PlayerLoginGuard v2.3.0

**Minecraft 1.21.8 / 1.21.11 / 26.1 / 26.2 / 26.3 / 26.4.1**  
**Paper / Spigot · Java 21 / 25 · MySQL 8+**

## 版本适配

本次统一适配以下 Minecraft 版本：

```text
1.21.8
1.21.11
26.1
26.2
26.3
26.4.1
```

明确不适配：

```text
1.21.9
1.21.10
26.1.1
26.1.2
26.4
```

说明：

- 1.21.8 / 1.21.11 使用 Java 21
- 26.1+ 使用 Java 25
- 插件字节码保持 Java 21 兼容
- 使用统一的 `PlayerLoginGuard-2.3.0.jar`
- Paper 官方没有发布 26.1 服务端；26.1 通过 Spigot 26.1 系列验证
- 26.1.2 只用于 26.1 系列兼容性验证，不作为单独的适配目标

## 修复

- 修复 Spigot/Paper 26.x 的 `GameRule` 重命名导致启动失败：
  - `DO_MOB_SPAWNING` → `SPAWN_MOBS`
  - `DO_WEATHER_CYCLE` → `ADVANCE_WEATHER`
  - `DO_DAYLIGHT_CYCLE` → `ADVANCE_TIME`
- 改为按 `GameRule.getName()` 动态查找规则，兼容 1.21.x 和 26.x
- 26.x 上插件可正常创建虚空世界

## 新增：版本更新检测

- 插件启动后异步检查 GitHub Releases 是否有新版本
- 有更新时在服务器控制台输出：
  - 新版本号
  - 当前版本
  - 下载链接
- 只输出到控制台，不广播给玩家
- 没有新版本时不刷屏
- 检查失败只记录警告，不影响插件运行
- 默认每 6 小时检查一次，启动后约 2 秒进行首次检查
- 优先使用 Release 中的 JAR 资源下载地址

## 新增配置

```yaml
update-check:
  enabled: true
  repo: "yuxiawa5408/PlayerLoginGuard"
  download-page: "https://github.com/yuxiawa5408/PlayerLoginGuard/releases"
  interval-hours: 6
```

说明：

- `enabled`：是否启用检查
- `repo`：GitHub 仓库，格式 `owner/repo`
- `download-page`：找不到 Release 资源时使用的下载页面
- `interval-hours`：检查间隔小时数

## 验证结果

| 版本 | 运行验证 |
|---|---|
| 1.21.8 | Paper 通过 |
| 1.21.11 | Paper 通过 |
| 26.1 | Spigot 26.1 系列验证通过 |
| 26.2 | Paper 通过 |
| 26.3 | Paper 通过 |
| 26.4.1 | Paper 通过 |

## 升级说明

1. 停止服务器。
2. 替换 `plugins/PlayerLoginGuard-2.3.0.jar`。
3. 启动服务器。

旧 `config.yml` 没有 `update-check` 时使用默认配置。  
旧 `auth.yml` 和 `messages.yml` 不需要删除。

## 注意

- 1.21.8 / 1.21.11 需要 Java 21。
- 26.1+ 需要 Java 25。
- 需要 MySQL 8.0 或更高版本。
- 不要使用默认密码 `change_me`。
- `auth.yml` 包含数据库明文密码，请勿提交到公开仓库。
- `/login <密码>` 可能出现在客户端命令记录或服务器日志中。
- 虚空世界是独立空世界，不是 Paper 自定义维度。

## English Summary

PlayerLoginGuard v2.3.0 supports Minecraft 1.21.8, 1.21.11, 26.1, 26.2, 26.3 and 26.4.1 on Paper/Spigot. It keeps 1.21.8 support and fixes Spigot/Paper 26.x GameRule renames by resolving gamerules dynamically.

It also adds asynchronous plugin update checking. When a newer GitHub release is found, the server console prints the new version and the release download link. The check never broadcasts to players and does not block the server thread.
