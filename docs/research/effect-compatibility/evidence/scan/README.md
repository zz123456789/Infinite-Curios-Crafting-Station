# 12 个模组的 Curios 装备调用点

扫描使用与[扩展测试](../../../../verification/multi-fusion/README.md)相同版本的 12 个 Forge 发行 JAR，共读取 2,684 个模组自有类。下表计数来自编译后的调用指令，同一款模组可以出现在多个类别。每份 JAR 的 SHA-256、各模组的计数和调用方签名可供复核。[逐模组计数](summary.tsv) · [调用方举例](examples.tsv) · [样本和包名](samples.tsv)

| 类别 | 命中的模组 | 调用点 | 判断依据 |
| --- | ---: | ---: | --- |
| QUERY | 10 | 48 | Curios 的 `findFirstCurio`、`findCurios`、`isEquipped` |
| LEGACY | 1 | 2 | 两处均为神秘遗物的 `findEquippedCurio` |
| EL_HELPER | 2 | 248 | 神秘遗物本体 101 处、扩展 147 处调用 `SuperpositionHandler.hasCurio/getCurioStack`；两个方法在 2.30.1 均直接委托上述旧接口 |
| SLOTS | 6 | 68 | 获取 Curios 已装备容器、实际槽组、功能或装饰栈，或按槽名和下标取得物品；包括只获取容器的指令 |
| WRITE | 4 | 5 | Curios 接口的槽写入，本次命中的方法为 `setEquippedCurio`、`setStackInSlot` |
| FORGE_READ_UNKNOWN | 5 | 48 | Forge 通用物品容器的 `getStackInSlot`；字节码调用方使用的容器可能属于工作台、背包或饰品栏 |
| FORGE_WRITE_UNKNOWN | 5 | 21 | Forge 通用物品容器的设置、插入或提取；需要回溯容器来源及是否仅模拟操作 |

**同一模组可以混用几种入口。** Elytra Slot 的 `ForgeElytraPlatform.getEquipped` 使用按谓词查询，`processSlots` 却逐层取得 Curios 槽组、功能栈和实际槽内物品。只检查第一条调用无法判断滑翔行为。神秘遗物扩展虽然没有直接调用旧接口，却通过本体的两个方法依赖旧接口。相关实服对照见[鞘翅实验](../elytra/)和[神秘遗物实验](../legacy/README.md)。

**五处定向写入各有不同含义。** Artifacts 的自动佩戴、铁魔法的设置玩家法术书和传送护符处理、神秘遗物的强制装备，以及扩展的冒险护符装备事件，均会设置真实 Curios 槽位。是否应该改写融合物内的某个原件，取决于具体操作。灵性饰品的两处通用 Forge 写入则都位于 `SuperWorkbenchMenu.updateResult`，与工作台合成输出有关。

## 复跑

需要 JDK 17、ASM 9.8 和[样本清单](samples.tsv)中的 JAR。按清单第二列命名并放入同一目录。以下 PowerShell 命令从项目根目录执行，例中使用正式服已有的 ASM 库。若 JDK 17 工具已在 PATH，可直接使用 `javac` 和 `java`。

```powershell
$evidence = 'docs/research/effect-compatibility/evidence/scan'
$work = 'build/research-scan'
$asm = 'build/production-smoke/libraries/org/ow2/asm/asm/9.8/asm-9.8.jar'
New-Item -ItemType Directory -Force "$work/classes" | Out-Null
javac -cp $asm -encoding UTF-8 -d "$work/classes" "$evidence/CuriosCalls.java"
java -cp "$work/classes;$asm" CuriosCalls "$work/input" "$evidence/samples.tsv" "$work/check"
java -cp "$work/classes;$asm" CuriosCalls "$work/input" "$evidence/samples.tsv" "$work/detail" --all
```

程序只解析清单指定包名下的 class 文件，计普通方法调用与标准 Java LambdaMetafactory 的目标方法引用。默认生成汇总与每个类别最多两个调用方示例；`--all` 保留全部调用方。同一调用方法和目标签名之间出现多条指令时，`sites` 列给出其数量。内嵌依赖 JAR、反射、未列入的方法、未经识别的第三方委托及容器来源的数据流不在此次扫描范围。仅实现 Curios 装卸或周期回调的饰品也可能在查询列得到 0。扫描适用于选择下一项对照实验；调用点数量本身无法换算为兼容的效果数、饰品数或兼容率。
