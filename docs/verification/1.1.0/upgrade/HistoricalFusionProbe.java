package dev.infinitecurios.verify;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.infinitecurios.fusion.FusionData;
import io.netty.buffer.Unpooled;
import java.io.File;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;

@Mod("icc_upgrade_probe")
public final class HistoricalFusionProbe {
    public HistoricalFusionProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::verify);
    }

    private void verify(ServerStartedEvent e) {
        try {
            ItemStack old = ItemStack.of(NbtIo.readCompressed(new File("256-leaves.nbt")));
            var parts = FusionData.components(old);
            require(parts.size() == 256 && FusionData.identity(old, false).isEmpty());
            for (int i = 0; i < 256; i++) {
                var part = parts.get(i);
                require(part.getTag() != null && part.getTag().getInt("TestSourceIndex") == i);
                String path = i % 2 == 0 ? "ring_water_breathing" : "ring_fire_resistance";
                require(ResourceLocation.tryParse("ringsofascension:" + path).equals(ForgeRegistries.ITEMS.getKey(part.getItem())));
            }
            var player = new FakePlayer(e.getServer().overworld(), new GameProfile(UUID.randomUUID(), "UpgradeCheck"));
            var worn = CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getStacksHandler("ring").orElseThrow().getStacks();
            require(worn.isItemValid(0, old));
            worn.setStackInSlot(0, old);
            var id = FusionData.identity(old, true).orElseThrow();
            ResourceLocation lastItem = ForgeRegistries.ITEMS.getKey(parts.get(255).getItem());
            require(FusionData.resolveComponent(old, id, 255, lastItem).orElseThrow() == parts.get(255));
            parts.get(0).shrink(1);
            parts.get(127).shrink(1);
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                buf.writeItem(old);
                for (var restored : new ItemStack[]{ItemStack.of(old.save(new CompoundTag())), buf.readItem()}) {
                    require(FusionData.components(restored).size() == 254);
                    for (int i = 0; i < 256; i++) {
                        var expected = ForgeRegistries.ITEMS.getKey(parts.get(i).getItem());
                        var live = FusionData.resolveComponent(restored, id, i, expected);
                        if (i == 0 || i == 127) require(live.isEmpty());
                        else require(live.orElseThrow().getTag().getInt("TestSourceIndex") == i);
                    }
                }
            } finally {
                buf.release();
            }
            LogUtils.getLogger().info("HISTORICAL_FUSION_PASS origin=1.0.0 originals=256 removedOrdinals=[0,127] surviving=254 diskAndWire=true");
        } catch (Throwable ex) {
            LogUtils.getLogger().error("HISTORICAL_FUSION_FAIL", ex);
        } finally {
            e.getServer().halt(false);
        }
    }

    private static void require(boolean condition) {
        if (!condition) throw new AssertionError("Historical item mismatch");
    }
}
