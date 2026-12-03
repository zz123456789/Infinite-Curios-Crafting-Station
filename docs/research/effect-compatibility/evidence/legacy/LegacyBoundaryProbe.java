package research.icc.legacy.boundary;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.infinitecurios.fusion.FusionData;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;

/** Separate harness, installed in a supplemental B run. Never bundled with the adapter. */
@Mod("icc_legacy_boundary_probe")
public final class LegacyBoundaryProbe {
    public LegacyBoundaryProbe() { MinecraftForge.EVENT_BUS.addListener(this::started); }

    @SuppressWarnings("removal")
    private void started(ServerStartedEvent event) {
        try {
            var p = new FakePlayer(event.getServer().overworld(), new GameProfile(UUID.randomUUID(), "LegacyBoundary"));
            var inv = CuriosApi.getCuriosInventory(p).resolve().orElseThrow();
            var ring = inv.getStacksHandler("ring").orElseThrow().getStacks();
            var charm = inv.getStacksHandler("charm").orElseThrow().getStacks();
            Item sought = item("mining_charm");
            ItemStack physicalOriginal = new ItemStack(sought);
            ItemStack fusion = FusionData.combine(new ItemStack(item("golden_ring")), new ItemStack(sought), p);
            ring.setStackInSlot(0, fusion);
            charm.setStackInSlot(0, physicalOriginal);
            var helper = CuriosApi.getCuriosHelper();
            boolean physicalFirst = helper.findEquippedCurio(sought, p).orElseThrow().getRight() == physicalOriginal;
            ItemStack sentinel = new ItemStack(item("enigmatic_amulet"));
            charm.setStackInSlot(0, sentinel);
            var found = helper.findEquippedCurio(stack -> stack.is(sought), p).orElseThrow();
            boolean live = found.getRight() == FusionData.components(fusion).get(1);
            found.getRight().getOrCreateTag().putInt("IccProbeCharge", 17);
            ItemStack loaded = ItemStack.of(fusion.save(new CompoundTag()));
            int saved = FusionData.components(loaded).get(1).getOrCreateTag().getInt("IccProbeCharge");
            var reread = inv.getStacksHandler(found.getLeft()).orElseThrow().getStacks().getStackInSlot(found.getMiddle());
            boolean otherItem = reread == sentinel;
            LogUtils.getLogger().info("LEGACY_BOUNDARY physicalFirst={} sameLiveStack={} serializedCharge={} returned=({}, {})"
                    + " physicalFusion=ring[0] physicalReread={} sentinelUnchanged={}",
                    physicalFirst, live, saved, found.getLeft(), found.getMiddle(),
                    ForgeRegistries.ITEMS.getKey(reread.getItem()), otherItem && !reread.getOrCreateTag().contains("IccProbeCharge"));
            if (!physicalFirst || !live || saved != 17 || !otherItem) throw new AssertionError("legacy boundary");
            ring.setStackInSlot(0, ItemStack.EMPTY);
            if (helper.findEquippedCurio(sought, p).isPresent()) throw new AssertionError("stale legacy result");
            p.discard();
            LogUtils.getLogger().info("LEGACY_BOUNDARY_PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("LEGACY_BOUNDARY_FAIL", failure);
        }
    }

    private static Item item(String name) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation("enigmaticlegacy", name));
    }
}
