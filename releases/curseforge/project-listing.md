# CurseForge 项目资料

## 项目与文件

| 表单字段 | 填写内容 |
| --- | --- |
| Project name | Infinite Curios Crafting Station |
| 中文名 | 饰品无限合成台 |
| Slug | `infinite-curios-crafting-station` |
| Project ID | `1846978` |
| 作者后台 | [项目文件管理](https://authors.curseforge.com/#/projects/1846978/files) |
| Game / project type | Minecraft / Mods |
| Primary category | Armor, Tools, and Weapons |
| Additional category | Utility & QoL |
| License | MIT License |
| Source Code | [GitHub](https://github.com/zz123456789/Infinite-Curios-Crafting-Station) |
| Logo | [完整合成台的透明物品图](project-icon.png) |
| Game version / mod loader | Minecraft Java Edition 1.20.1 / Forge |
| Java version | Java 17 |
| Environment | Client and server |
| CurseForge 第三方分发设置 | Don't allow distribution to 3rd party |
| 发布方式 | 审核通过后由作者手动发布 |
| Required dependency | [Curios API](https://www.curseforge.com/minecraft/mc-mods/curios) · Project ID `309927` |
| Release type / display name | Release / Infinite Curios Crafting Station 1.0.0 |
| 此次 CurseForge 提交 | [文件 9972093](https://authors.curseforge.com/#/projects/1846978/files/9972093)，包内许可证字段为 All Rights Reserved |
| CurseForge 文件 9972093 的 SHA-256 | `7144178411326E88589DA3EF0019B3323F31CEFEAA6934FB9ED0C6F9ABF5DD1D` |
| 首次提交 Modrinth 的 MIT 构建 | [Modrinth 版本 TFRgprTx](https://modrinth.com/mod/infinite-curios-crafting-station/version/TFRgprTx)，SHA-256 为 `EB238EDAE30513BBBAA49014FB5506FCF74BA1AD0C46076E858248050880CC5F` |

## Summary

Fuse Curios accessories into one wearable item, combine it again, and equip it in any slot accepted by one of its parts.

## Description

## Infinite Curios Crafting Station

Wear a ring and a necklace in one Curios slot. Fuse them at the station, then equip the result in either slot. Take it back to add another accessory, or join two pieces you have already fused.

![A three-part accessory and a two-part accessory in the station](https://raw.githubusercontent.com/zz123456789/Infinite-Curios-Crafting-Station/main/docs/verification/multi-fusion/05-five-parts.png)

### Crafting and equipping

1. Place a **Nether Star** in the center of a crafting table and fill the surrounding eight squares with **wooden planks**. You can mix wood types.
2. Place the station, open it, and put one Curios accessory in each input. Taking the result consumes one item from each side.
3. Equip the result in any slot accepted by one of its parts. Hover over it and **scroll the mouse wheel** to read the original tooltips, starting with the left input. Each part gets an equal slice of the icon.

Each part keeps its enchantments, durability and stored charges. You can repeat fusion until the resulting item reaches Minecraft’s synchronization limit. When that happens, the station keeps both ingredients.

### Tested in game

- **Artifacts 9.5.19.** A Crystal Heart in a five-part fusion raised maximum health from 20 to 30 while occupying one ring slot.
- **Botania 1.20.1-454 and 456.** A fused Band of Mana powered a Mana Blaster from either the ring or necklace slot and could recharge afterward.
- **Elytra Slot 6.4.4 with Caelus 3.2.0.** An elytra fused with a ring could glide from either slot, consuming durability in flight.
- **Iron’s Spells ’n Spellbooks 3.16.4.** Both books in a fusion could cast. At the inscription table, right-click the book slot with an empty cursor to select which book to edit.

Stacking, cooldowns and equip conditions follow the source mod’s rules. If an effect behaves differently after fusion, report both items, the slot used, the source mod version and what happens when wearing the original alone.

### Installation

Install on both client and server. Use Minecraft Java **1.20.1**, Java **17**, Forge **47.4.10 or later in the 47.x series**, and [Curios API](https://www.curseforge.com/minecraft/mc-mods/curios) **5.14.1 or later in the 5.x series**.

## 饰品无限合成台

把戒指和项链合在一起，成品可任选戒指栏或项链栏佩戴。想加入第三件时，把成品放回台上再合一次。两个融合过的饰品也可以继续合成。

- **制作合成台**　在工作台中央放一颗下界之星，周围八格放木板，木板可以混用。
- **融合与翻页**　左右各放一件饰品，取走产物即消耗各一件。鼠标悬停后滚动滚轮，可依次查看原件说明。每件原饰品在图标上各占等宽的一条。
- **佩戴效果**　原件分别保留耐久、附魔与充能。实测中，五件饰品合为一件戴在戒指栏，生命水晶仍将生命上限从 20 提升到 30。叠加和冷却遵循来源模组的规则。
- **安装**　客户端和服务端都需要安装本模组与 Curios。适用于 Minecraft 1.20.1、Java 17、Forge 47.4.10 起的 47.x 版本及 Curios 5.14.1 起的 5.x 版本。

![Five accessories sharing one ring slot in the Curios inventory](https://raw.githubusercontent.com/zz123456789/Infinite-Curios-Crafting-Station/main/docs/verification/multi-fusion/09-equipped.png)

## Release notes · 1.0.0

First release for Minecraft 1.20.1 Forge. Adds the Infinite Curios Crafting Station, repeatable accessory fusion, a choice of wearable slots, and scrollable tooltips for the original items. Requires Curios API.

首次发布，适用于 Minecraft 1.20.1 Forge。新增饰品无限合成台，支持反复融合饰品、跨栏佩戴和滚轮翻页查看原件说明。需要安装 Curios API。

## Gallery

| Image | English caption |
| --- | --- |
| [The station](../../docs/verification/multi-fusion/01-workstation.png) | The crafting station has a Nether Star set into its wooden top. |
| [Combining two fused items](../../docs/verification/multi-fusion/05-five-parts.png) | Fuse a three-part accessory with a two-part accessory to make a single wearable with five parts. |
| [Scrolling the tooltip](../../docs/verification/multi-fusion/07-middle-page.png) | Scroll through the five original tooltips. This is the third accessory’s description. |
| [Wearing the result](../../docs/verification/multi-fusion/09-equipped.png) | All five accessories share one ring slot. The Crystal Heart still grants its bonus to maximum health. |
