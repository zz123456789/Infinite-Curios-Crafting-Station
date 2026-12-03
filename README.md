# Infinite Curios Crafting Station · 饰品无限合成台

Wear a ring and a necklace in one Curios slot. The crafting station fuses both accessories into one item that fits in either slot. Take it back to the station to add a third accessory, or fuse two finished pieces together.

![A five-part accessory in the output slot of the crafting station](docs/verification/multi-fusion/05-five-parts.png)

## Crafting and equipping

1. Place a **Nether Star** in the center of a crafting table and fill the eight surrounding squares with **wooden planks**. You can mix wood types.
2. Place the station, open it, and put one Curios accessory in each input. Taking the result consumes one item from each side.
3. Equip the result in any slot that accepts one of its parts. Hover over it and **scroll the mouse wheel** to read the original tooltips, starting with the left input. The icon gives each part an equal slice, even after repeated fusion.

Each part keeps its enchantments, durability, charges and other saved item data. Fusion has no fixed tier cap. If a result would exceed Minecraft’s item synchronization limit, the station keeps both ingredients.

## What works together?

| Tested combination | In game |
| --- | --- |
| Artifacts 9.5.19 · Crystal Heart | In a five-part fusion worn in one ring slot, the heart still raised maximum health from 20 to 30. |
| Botania 1.20.1-454 and 456 · Band of Mana and a pendant | The fused ring powered a Mana Blaster from either the ring or necklace slot. The ring spent mana and could recharge. |
| Elytra Slot 6.4.4 with Caelus 3.2.0 · elytra and a ring | The elytra glided from either slot, consumed durability in flight, and stopped working near breakage. |
| Iron’s Spells ’n Spellbooks 3.16.4 · two spellbooks | Both books could cast their spells. At the inscription table, right-click the book slot with an empty cursor to choose which book to edit. |

Stacking, cooldowns and equip conditions follow the source mod’s rules. Some accessories use their own keybinds or equipment checks. If an effect behaves differently after fusion, include the source mod version, both item names, the equipped slot and what happens when wearing the original by itself in your issue report.

## Installation

For **Minecraft Java 1.20.1** with **Java 17**, **Forge 47.4.10 or later in the 47.x series**, and **Curios API 5.14.1 or later in the 5.x series**. Install this mod and Curios on both the client and the server. Add the accessory mods you want to play with. [Curios API](https://modrinth.com/mod/curios)

## 中文说明

把一枚戒指和一条项链融合，成品便可任选戒指栏或项链栏佩戴，另一格可以留给别的饰品。想加入第三件时，把成品放回台上再合一次。两个已经融合过的饰品也能继续合成。

- **制作合成台**　在工作台中央放一颗下界之星，周围八格放木板，木板可以混用。
- **融合与翻页**　左右两格各放一件饰品，取走产物即消耗各一件。鼠标悬停在成品上时，滚动滚轮可从左到右逐件查看说明。图标按原件总数等宽拼接。
- **佩戴效果**　原件分别保存耐久、附魔和充能。实测中，五件饰品合为一件戴在戒指栏，生命水晶仍将生命上限从 20 提升到 30。属性叠加和冷却遵循来源模组的规则。
- **安装**　适用于 Minecraft Java 版 1.20.1、Java 17、Forge 47.4.10 起的 47.x 版本及 Curios API 5.14.1 起的 5.x 版本。客户端和服务端均需安装本模组与 Curios。

![Five accessories sharing one ring slot in the Curios inventory](docs/verification/multi-fusion/09-equipped.png)
