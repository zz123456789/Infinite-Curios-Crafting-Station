# 融合法术书的选法、施法与写回

Minecraft 1.20.1、Forge 47.4.10、Curios 5.14.1+1.20.1、Iron’s Spells ’n Spellbooks 1.20.1-3.16.4、饰品无限合成台 1.0.0。两个专用服务器使用相同的发行 JAR 与探针。实验组额外安装选择器适配器。

## 实测

两组都以铭刻一级 `irons_spellbooks:firebolt` 的初学者日志（`irons_spellbooks:copper_spell_book`）作为原件。融合搭档为 `irons_spellbooks:mana_ring`。

| 场景 | 原生选择器与服务端结果 |
| --- | --- |
| 原件佩戴在法术书栏，两组分别测试 | 原生选择器各返回一级火焰箭。选中后法力由 100 降至 90，世界中实际生成一枚属于该玩家的火焰箭 |
| 发行版融合物佩戴在法术书栏、戒指栏 | 两次选择列表均为空 |
| 安装适配器，融合物佩戴在法术书栏、戒指栏 | 两次均能选中一级火焰箭。每次法力由 100 降至 90，各生成一枚火焰箭。卸下后列表为空 |
| 两本铜书再加一枚戒指，佩戴在同一戒指格 | 两本书都使用本书的第 0 法术格。分别选中第一本的火焰箭与第二本的冰锥后，前者消耗 10 法力并生成一枚火焰箭，后者消耗 12 法力并生成一枚冰锥 |
| 修改第二本书并保存 | 通过第二本书的选择来源取得真实原件，用来源模组的 `ISpellContainer` 将冰锥从一级改为二级。整个融合物经物品 NBT 存取并重新佩戴后，第一本仍为一级火焰箭，第二本为二级冰锥 |
| 两本书同时拥有火焰箭 | 原生去重保留一条二级火焰箭，来源指向持有二级法术的第二本书 |

探针对选法数据使用原模组的序列化和反序列化方法，随后调用选法包使用的服务端状态写入方法，以及施法包使用的 `Utils.serverSideInitiateCast`。由来源模组的 `MagicManager.tick` 完成施法，以扣除法力与服务器实体加入世界事件验证实际结果。测试运行在专用服务器，玩家由 Forge 的生存模式测试玩家提供。客户端滚轮菜单、真实网络延迟和客户端按键时序仍待核验。[发行版对照日志](control.log) · [适配实验日志](adapted.log) · [探针源码](probe/SpellbookProbe.java)

## 适配路径与边界

3.16.4 的选择器先读取物理 `spellbook` 第 0 格，再遍历其余可选法物品，遍历时排除逻辑栏位为 `spellbook` 的结果。实验在 `SpellSelectionManager.initCurioItems` 末尾枚举佩戴中的融合原件，将这些原本会被排除的书送回来源模组自己的 `initItem`。每本书的选择来源都以 `spellbook` 开头，因而沿用原模组的法术书施法类型、去重和法力消耗。[选择器适配源码](adapter/SelectionMixin.java)

选择来源由实际栏位名、栏号和原件顺序拼成。例如，两本书位于戒指第 0 格时，第二本的键为 `spellbook/icc/ring/0/1`。卸下后该键查询为空；再次换装则可能重用。探针用第二本的旧键重新查询同一格内的新融合物，读到了带 `replacement` 标记的一级火焰箭书，原第二本中持有的是二级冰锥。对编辑请求，服务端仍需核对客户端看到的融合物和原件身份，或使用与装备变更同步失效的标识。[原件查询源码](adapter/FusionBookAccess.java) · [换装观测](adapted.log)

原模组的单数接口 `Utils.getPlayerSpellbookStack(player)` 在两本书同戴戒指格时仍返回 `null`。本实验的定向写回按来源键解析原件，未覆盖原模组的书桌界面、单数 getter/setter、跨版本适配、多人同时编辑或存档中的旧选择迁移。

## 复验

实验使用 Java 17 与该工程构建使用的官方映射，将适配器、探针分别编译并使用与发行 JAR 相同的 MCP→SRG 映射重混淆。适配器清单的 `MixinConfigs` 为 `icc_research_books.mixins.json`。实验 JAR 位于工作区的 `build/spellbook-research/`。适配器文件为 `spellbook-selection-adapter.jar`，SHA-256 为 `79541D9387279DF21DC39E266F6861B2A4BEC3C6CD7BFF7E4DD6B909025D4D2E`，探针文件为 `spellbook-selection-probe.jar`。[混入配置](adapter/icc_research_books.mixins.json) · [适配器版本依赖](adapter/mods.toml)

将探针与上述模组及其前置放入隔离测试服。先在对照服保留发行模组运行一遍，再在实验服加入独立适配器运行一遍。探针会在完成后关闭测试服。两份日志中的 `PASS` 各自表示观测与该组预期相符，对照组的预期包含融合书选法列表为空。
