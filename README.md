# Timeless & Classics Guns: Zero——枪械物理穿透

<p align="center">
  <img src="src/main/resources/logo.png" width="180" alt="枪械物理穿透图标">
</p>

> 让每一发子弹都按真实护甲穿透值决定：能打碎什么、能贯穿多少、还能保留多少伤害。

- 作者：华铭苑
- mod id：`hmarmorpen`
- 适用版本：Minecraft 1.20.1 / Forge 47.x
- 前置：TaCZ 1.2.0+、TaCZ Tweaks 2.15.0+
- 许可证：GPL-3.0-only

## 简介

《枪械物理穿透》是面向 TaCZ（Timeless & Classics Guns: Zero）的弹道增强扩展。子弹命中方块时，会读取枪械的**实际护甲穿透值（含配件加成）**，自动决定子弹能破坏什么等级的方块、能贯穿多少块、每穿过一块损失多少伤害。

模组不新增枪械、弹药或物品，只把原版数据包里写死的穿透档位改成运行时动态计算。

## 护甲穿透档位

| 实际护甲穿透 | 子弹档位 |
| --- | --- |
| 10% – 29% | 木镐档 |
| 30% – 49% | 石镐档 |
| 50% – 69% | 铁镐档 |
| ≥ 70% | 钻石镐档 |

- 100% 也属于钻石镐档。
- 低于 10% 的普通枪械无法破坏方块。
- 护甲穿透为 0.0 的爆炸类武器沿用数据包原来的独立档位。
- 配件变化会直接影响穿透判定。

## 贯穿规则

伤害衰减每次相乘，不是线性扣减：每穿过一块，子弹伤害就在上一段伤害的基础上乘一次对应系数。

| 子弹档位 | 方块档位 | 最多贯穿 | 每穿过一块的伤害系数 | 穿满后剩余伤害 |
| --- | --- | --- | --- | --- |
| 石镐档 | 木镐级 | 1 块 | ×0.25（-75%） | 25% |
| 铁镐档 | 石镐级 | 1 块 | ×0.55（-45%） | 55% |
| 铁镐档 | 木镐级 | 4 块 | ×0.75（-25%） | 31.6% |
| 钻石镐档 | 铁镐级 | 3 块 | ×0.67（-33%） | 30.1% |
| 钻石镐档 | 石镐级 | 5 块 | ×0.82（-18%） | 37.1% |
| 钻石镐档 | 木镐级 | 8 块 | ×0.94（-6%） | 60.9% |

- 木镐档没有贯穿能力，只能破坏木镐级方块。
- 同一档位或更高档位的方块不会贯穿：子弹打完这一块就停。
- 每种方块档位的贯穿次数分别计数。
- 到达上限后，下一块方块不再贯穿；这一发仍会正常结算该方块的破坏（方块可以被打碎），但子弹会停在这里，也就是“局部破坏”。
- 改变后的伤害会作用于子弹后续造成的伤害。

## 羊毛与保护方块

- 所有枪械的子弹都能直接穿过羊毛。
- 穿透羊毛不消耗贯穿次数，不降低伤害，也不会破坏羊毛。
- 基岩、屏障、命令方块、结构方块、拼图方块不会被破坏或贯穿。
- 黑曜石、矿石、矿物块等不再单独保护，按档位规则判定。

## 适用范围

当前规则覆盖数据包列出的以下标签内的方块：

- `#minecraft:mineable/pickaxe`
- `#minecraft:mineable/shovel`
- `#minecraft:mineable/axe`
- `#minecraft:mineable/hoe`
- `#minecraft:wool`

不在以上标签内的方块保持 TaCZ Tweaks 原本的弹道处理方式。

## 安装

1. 安装 TaCZ 与 TaCZ Tweaks。
2. 将 `hmarmorpen-*.jar` 放入 `mods`。
3. 将配套数据包 [huamingyuan_bullet_break](https://github.com/huamingyuan668/huamingyuan_bullet_break) 放入 `saves/<存档>/datapacks/`，或放入 `config/openloader/data/`。
4. 进入游戏后执行 `/reload`，或重启游戏。

本模组需要搭配数据包使用：动态判定逻辑在 mod 里，枪械分组和基础方块列表由数据包提供。

## 构建

需要 JDK 17。项目内已经包含 `libs/` 下的 TaCZ 和 TaCZ Tweaks 编译依赖。

```bash
./gradlew build
```

Windows：

```bat
gradlew.bat build
```

构建产物在 `build/libs/`。`build/`、`.gradle/`、`run/` 已被 `.gitignore` 忽略。

## 目录结构（核心部分）

```text
src/main/java/com/huamingyuan/hmarmorpen/
├── HmArmorPen.java
└── mixin/
    └── BulletInteractionManagerMixin.java
src/main/resources/
├── hmarmorpen.mixins.json
├── logo.png
└── META-INF/
    └── mods.toml
```

## 许可证

本项目使用 **GPL-3.0-only** 许可证，完整文本见 [LICENSE](LICENSE)。TaCZ Tweaks 本身使用 GPLv3，本模组通过 Mixin 修改其方块交互逻辑。

Forge MDK 自带的许可证保留在 [LICENSE-FORGE.txt](LICENSE-FORGE.txt)。
