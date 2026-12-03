# Elytra Slot 生存客户端实测

Minecraft 1.20.1、Forge 47.4.20、Curios 5.14.1、Elytra Slot 6.4.4、Caelus 3.2.0、Rings of Ascension 2.0.2。测试加载饰品无限合成台 1.1.0 发布 JAR，SHA-256 为 `78D75D576DB0BA060B1E5ECE2FBD98A1B1B2B9CA15F49E43C8E1A06970BBBF85`。

在独立生存存档中，将水下呼吸戒指和原版鞘翅放入合成台，通过普通取件得到融合饰品。每组由客户端按一次跳跃键，由游戏处理 Caelus 请求、飞行物理和磨损。服务器逐刻读取鞘翅原件，客户端独立记录滑翔姿态。普通鞘翅未附耐久魔咒。

| 佩戴条件 | 服务端滑翔时间 | 水平位移 | 原件损伤值 |
| --- | ---: | ---: | --- |
| 单戴鞘翅，背部栏 | 62 tick | 47.5 格 | 0 → 1 → 2 → 3 |
| 融合饰品，背部栏 | 62 tick | 47.6 格 | 0 → 1 → 2 → 3 |
| 融合饰品，戒指栏，外观关闭 | 62 tick | 47.6 格 | 0 → 1 → 2 → 3 |
| 濒坏鞘翅融合后戴在戒指栏 | 20 tick | 15.2 格 | 430 → 431，自动停飞 |

前三组都在第 20、40、60 个飞行 tick 各扣一点耐久。隐藏戒指栏外观会隐藏翅膀，滑翔仍可使用。胸甲槽已有鞘翅时，装备回调拒绝再穿一件。卸下融合饰品后，两端退出滑翔，Caelus 恢复 `DEFAULT`。原件的损伤和同件戒指均通过物品存档读回检查。

![背部栏佩戴融合饰品的生存玩家正在滑翔](fused-back-gliding.png)

[1.1.0 客户端和集成服记录](forge-client.log) · [实测源码](ElytraFlightProbe.java) · [1.0.0 的同场景负对照](../../../research/effect-compatibility/evidence/elytra/forge-client-control.log)
