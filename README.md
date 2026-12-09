# ChorusFarmFixPlugin

服务端插件版 **ChorusFarmFix**：还原 **MC-113809**（紫颂花部分，Minecraft 20w12a / 1.16 修复）的旧行为 ——
**用 0-tick 装置替换紫颂花底部方块时，紫颂花像 1.16 之前那样瞬间生长一格**。

- 作者：**MineLune**
- 平台：**Spigot / Paper / PurPur**（只使用 Bukkit API）
- 版本：Minecraft **1.16 ~ 最新**（编译目标 Paper 26.3，已在 Paper 26.3 实测）
- Java：插件为 **Java 8 字节码**，1.16 起的服务端都能加载

## 原理

原版 1.16+ 的行为：

1. 紫颂花失去支撑 → `updateShape` 检测到 `!canSurvive` → 排定一个 1 tick 的计划刻；
2. 1 tick 后计划刻执行：**支撑没了就破坏花朵，支撑还在就什么都不做**。

1.16 之前，第 2 步的计划刻里还包含完整生长逻辑。所以只要在**同一个游戏刻内**用 0-tick 装置
把底部方块“移走再放回”，计划刻执行时支撑已经恢复，就会走生长分支，立即长高一格。

插件怎么做：

```java
// 1) 用 BlockPhysicsEvent 捕获“紫颂花此刻失去支撑”的瞬间
@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
public void onBlockPhysics(BlockPhysicsEvent event) { ... }

// 2) 用下一 tick 的任务代替原版计划刻
plugin.getServer().getScheduler().runTask(plugin, () -> {
    if (flower.getType() != Material.CHORUS_FLOWER) return;   // 已被破坏
    if (!ChorusGrowth.canSurvive(flower)) return;             // 支撑真的没了
    ChorusGrowth.grow(flower, random);                        // 支撑被换回来了 → 生长
});
```

`ChorusGrowth` 逐条对应原版 `ChorusFlowerBlock#canSurvive` / `randomTick`：
向上生长一格是确定性的（下方为末地石类支撑、上方两格为空），分支与枯死部分才带随机，
因此行为和 Fabric 版 **ChorusFarmFix** 一致。

## 使用

搭建和 1.12 时代相同的 0-tick 装置：在紫颂花下方用活塞在一个游戏刻内把支撑方块**移走再放回**
（例如末地石 ↔ 空气 ↔ 末地石），每次替换紫颂花都会立即长高一格。

安装：把 `ChorusFarmFixPlugin-1.0.0.jar` 放进服务端的 `plugins/` 目录并重启。

> 本插件只还原 MC-113809 的紫颂花部分。
> 0-tick 装置本身（如抖动沙子 MC-165034）属于另一个 BUG，与本效果没有因果关系，因此未包含。

## 构建

```powershell
# 需要 JDK 21+（编译目标是 Paper 26.3 的 API）
.\gradlew.bat build
```

产物：`build/libs/ChorusFarmFixPlugin-1.0.0.jar`

编译依赖 `io.papermc.paper:paper-api:26.3.build.273-stable`（来自 `https://repo.papermc.io`），
仅 `compileOnly`，不会打进插件。

## 验证记录

在 **Paper 26.3 (build 273)** 专用服务端上用临时自检脚本实测（脚本未包含在本仓库）：

| 场景 | 结果 |
| --- | --- |
| 启用插件，同一 tick 内把支撑末地石换成空气再换回 | 立即长高一格（原花朵位置变紫颂植物，上方生成新紫颂花） |
| 不注册监听器（对照组） | 不生长（原版 1.16+ 行为） |

日志片段（对照组）：

```
[selftest] 结果 below=END_STONE flower=CHORUS_FLOWER(0) above1=AIR above2=AIR
[selftest] RESULT grown=false
```

## 兼容性说明

- 只使用 1.16 就已存在的 Bukkit API：`BlockPhysicsEvent`、`BlockData`、`Ageable`、`MultipleFacing`、
  `Material`、`BukkitScheduler`，并在 `plugin.yml` 声明 `api-version: '1.16'`。
- 插件字节码为 Java 8（`major version 52`），1.16 服务端（Java 8/11/16）也能加载。
- 除 Paper 26.3 外，未在 1.16 ~ 1.21 的每个具体版本上逐一实测；如遇问题请附服务端版本与日志。

## 已知限制

- 只处理紫颂花；MC-113809 里的其它植物（甘蔗、仙人掌、竹子等）不在范围内。
- 支撑方块判定为末地石（对应原版 `#supports_chorus_flower` 标签当前唯一成员）。
- 依赖 `BlockPhysicsEvent`：若其它插件取消该事件，或服务端设置禁用了它，本效果不会触发。
- `BlockPhysicsEvent` 是高频事件，监听器只做 1~2 次方块查询，且仅在“紫颂花失去支撑”时才排定任务。
