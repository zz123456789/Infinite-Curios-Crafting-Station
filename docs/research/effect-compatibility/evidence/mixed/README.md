# 三种效果在同一件融合物上的对照

Minecraft 1.20.1、Forge 47.4.10、Curios 5.14.1。三次正式 Forge 服务端运行加载相同的合成台发行包、探针和来源模组。每次都先测空装，再将猎宝者护符、普通鞘翅、刻有一级火焰箭的铜质法术书分别戴在护符、背部和法术书栏。三个原件同时佩戴时，地下有夜视，挖掘石头的事件速度为 1.30，Elytra Slot 的 `canFly` 返回真，Caelus 返回 `ALLOW`，法术选择器列出一级火焰箭。

探针使用生存模式测试角色点击合成台菜单取件两次，用同一个成品的 NBT 读回副本，分别测试三个栏位。每个角色只穿戴一件融合物。摘下后等待原效果自然到期，再与空装同条件比较。每行日志的 `matches_separate` 同时检查各项效果及只占一格，`matches_empty` 检查摘下后所有效果和占用格数。[服务端探针](MixedEffectsProbe.java)

| 运行配置 | 融合物夜视 / 挖掘 | 来源模组 canFly / Caelus 判定 | 可选法术 | 三栏与分开佩戴一致 |
| --- | --- | --- | --- | --- |
| [合成台 1.0.0](baseline.log) | 无 / 1.00 | 否 / DEFAULT | 空 | 0/3 |
| [加旧版 Curios 查询适配](legacy-only.log) | 有 / 1.30 | 否 / DEFAULT | 空 | 0/3 |
| [同时加三个适配器](all-adapters.log) | 有 / 1.30 | 是 / ALLOW | 火焰箭 | 3/3 |

全部九次摘下都恢复了空装读数。本组测到滑翔资格和可选法术。滑翔运动、耐久及实际施法由各自的[鞘翅实验](../elytra/)和[法术书实验](../spellbook/)检验。

## 本组加载的二进制文件

| 文件 | SHA-256 |
| --- | --- |
| 饰品无限合成台 1.0.0 | `9FC0C08924EB886D07CAB8D7F5C170D51B62AAE1DF826896EF7D116F05A80859` |
| 三件融合探针 icc_mixed_research.jar | `B4601520885EB7609B7C26C1CFDF0D5948E5E31506CB207F8983A31C1D4432A4` |
| Curios 旧查询适配 | `A305A7A18C963011111FC9F1B031E2A6E04B2E71A373DA5F235D1880B4CB582E` |
| Elytra Slot 适配 | `5E2F84AF235278B8BEC47949F3FE72FA27821D44CC90A46A44244D326D678D3A` |
| Iron’s Spells 法术选择适配 | `79541D9387279DF21DC39E266F6861B2A4BEC3C6CD7BFF7E4DD6B909025D4D2E` |

三份日志各自列有 Forge 实际加载的模组与版本。每次只提取探针输出的七行，完整运行日志保存在本机隔离实验目录 `build/research-effects-mixed`。该目录中的 `test.ps1` 接受 `baseline`、`legacy-only` 或 `all-adapters`，每次从测试目录移除上一轮适配器并按所选条件重新加载。
