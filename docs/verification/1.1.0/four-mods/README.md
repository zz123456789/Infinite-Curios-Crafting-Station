# 四个饰品模组同服的混合成品

使用饰品无限合成台 1.1.0 发布 JAR，在同一台 Minecraft 1.20.1、Forge 47.4.10 专服上同时加载 Curios 5.14.1、Botania 454、Relics 0.8.0.13、Nameless Trinkets 1.9.0 和 L_Ender’s Cataclysm 3.31。四件原件分别戴在自己的功能栏作为对照。随后，同一名生存测试玩家在实际工作方块的左右输入格依次放料、点击产物，连续三次取件获得含 2、3、4 件原件的产物。每次左右两份输入均已消耗。

| 原件 | 来源 | 触发与观测 |
| --- | --- | --- |
| 魔力戒指 `mana_ring` | Botania | 玩家用主手的魔力发射器发射，每次生成 1 个原模组魔力脉冲实体，戒指实际扣 120 魔力 |
| 神圣吊坠 `holy_locket` | Relics | 将“信仰”主动技能交给原生施法包编码、解码与服务端处理器；选中的吊坠原件在两种状态间切换 |
| 眼罩 `blindfold` | Nameless Trinkets | 通过装卸回调使玩家隐身，摘下恢复可见 |
| 坚固靴子 `sturdy_boots` | L_Ender’s Cataclysm | 原版细雪方块的可行走判定从否变为是，摘下恢复 |

将最终产物保存再读回，依次戴在戒指、项链、头部和脚部，每次仅占一个实际栏位。四栏均与分栏佩戴的四件原件一致。使用同一枚成品连续开火，魔力从 500 依次降至 380、260、140、20；吊坠状态切换四次后回到开启。每次摘下后，四项读数都回到空装基线。最后再次保存读回，戒指剩余 20 魔力、吊坠状态和原件顺序均保留。[服务器原始日志](forge-server.log) · [探针源码](FourModProbe.java) · [全部测试 JAR 校验值](SHA256.txt)

无名饰品使用作者发布的 1.9.0 文件。JAR 清单中的 `Implementation-Version` 为 `1.20.1-1.9.0`，该文件的 `mods.toml` 仍标为 `1.20.1-1.8.5`，故 Forge 日志沿用后者。先前从整合包取得的副本，其 124 个 class 文件和正式文件逐一相同，唯一内容差异是 `assets/nameless_trinkets/lang/zh_cn.json`。[作者发布文件 6337348](https://www.curseforge.com/minecraft/mc-mods/nameless-trinkets/files/6337348)

复跑时在项目的 Forge/Mojang 映射环境加入同版 Botania、Relics 和 Curios 编译依赖，将探针与[模组描述](probe-mods.toml)打包、重混淆，把描述放在 JAR 的 `META-INF/mods.toml`。安装校验清单中的模组与依赖，在独立测试世界启动，探针在首个服务端 tick 执行并自动关闭服务器。最终断言通过时写出 `FOUR_MOD_PASS`。
