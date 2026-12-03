package evidence.fourmods;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import io.netty.buffer.Unpooled;
import it.hurts.sskirillss.relics.items.relics.base.data.cast.misc.CastStage;
import it.hurts.sskirillss.relics.items.relics.base.data.cast.misc.CastType;
import it.hurts.sskirillss.relics.items.relics.base.data.cast.misc.RelicContainer;
import it.hurts.sskirillss.relics.network.packets.abilities.SpellCastPacket;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import vazkii.botania.api.mana.ManaItemHandler;

/** Only installed on the independent four-mod validation server. */
@Mod("icc_four_mod_probe")
public class FourModProbe {
    private static final List<String> ITEMS = List.of("botania:mana_ring", "relics:holy_locket", "nameless_trinkets:blindfold", "cataclysm:sturdy_boots");
    private static final List<String> SLOTS = List.of("ring", "necklace", "head", "feet");
    private static final BlockPos TABLE = new BlockPos(4, 20, 0);
    private FakePlayer player;
    private ServerLevel world;
    private NetworkEvent.Context context;
    private int bursts;
    private int crafts;
    private boolean ran;

    public FourModProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::entity);
        MinecraftForge.EVENT_BUS.addListener(this::tick);
    }

    private void entity(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && "botania:mana_burst".equals(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(e.getEntity().getType())))) bursts++;
    }

    private void tick(TickEvent.ServerTickEvent event) {
        if (ran || event.phase != TickEvent.Phase.END) return;
        ran = true;
        try {
            world = event.getServer().overworld();
            player = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "FourModProbe"));
            player.setPos(4.5, 20, 1.5);
            player.setGameMode(GameType.SURVIVAL);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            connection.setListener(new ServerGamePacketListenerImpl(event.getServer(), connection, player));
            var ctor = NetworkEvent.Context.class.getDeclaredConstructor(Connection.class, NetworkDirection.class, int.class);
            ctor.setAccessible(true);
            context = ctor.newInstance(connection, NetworkDirection.PLAY_TO_SERVER, 0);
            world.addNewPlayer(player);
            world.setBlockAndUpdate(TABLE, InfiniteCurios.STATION.get().defaultBlockState());
            LogUtils.getLogger().info("FOUR_MOD versions {}", List.of("infinitecurios","curios","botania","relics","nameless_trinkets","cataclysm")
                    .stream().map(id -> id + "=" + ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion()).toList());
            run();
            LogUtils.getLogger().info("FOUR_MOD_PASS");
        } catch (Throwable t) { LogUtils.getLogger().error("FOUR_MOD_FAIL", t); }
        finally { event.getServer().halt(false); }
    }

    private void run() {
        var empty = new Effects(0, 0, 0, false, false, false);
        var full = new Effects(1, 120, 1, true, true, true);
        require(measure("empty", null, null).equals(empty), "empty baseline");
        var separate = ITEMS.stream().map(this::item).toList();
        for (int i=0; i<SLOTS.size(); i++) wear(SLOTS.get(i), separate.get(i));
        tickEquipment();
        var benchmark = measure("four separate", separate.get(0), separate.get(1));
        require(benchmark.equals(full) && physical()==4, "independent items");
        for (var slot:SLOTS) wear(slot, ItemStack.EMPTY);
        tickEquipment();
        require(measure("raw removed",null,null).equals(empty), "raw removal");
        var fusion = item(ITEMS.get(0));
        for (int i=1;i<ITEMS.size();i++) fusion = craft(fusion, item(ITEMS.get(i)));
        require(crafts == 3, "normal takes");
        fusion = ItemStack.of(fusion.save(new CompoundTag()));
        var parts = FusionData.components(fusion);
        require(parts.stream().map(stack -> ForgeRegistries.ITEMS.getKey(stack.getItem()).toString()).toList().equals(ITEMS), "persisted sequence");
        for (String slot : SLOTS) {
            wear(slot, fusion);
            tickEquipment();
            require(physical() == 1, "physical count " + slot);
            require(measure("fused " + slot, parts.get(0), parts.get(1)).equals(benchmark), "effects " + slot);
            wear(slot, ItemStack.EMPTY);
            tickEquipment();
            require(physical() == 0 && measure("removed " + slot,null,null).equals(empty), "removal " + slot);
        }
        var persisted = FusionData.components(ItemStack.of(fusion.save(new CompoundTag())));
        require(persisted.get(0).getOrCreateTag().getInt("mana")==20 && persisted.get(1).getTag().getBoolean("toggled"), "save after four casts");
        LogUtils.getLogger().info("FOUR_MOD saves=2 takes={} manaRemaining={} beliefState={} order={}", crafts,
                persisted.get(0).getTag().getInt("mana"), persisted.get(1).getTag().getBoolean("toggled"), ITEMS);
    }

    private record Effects(int bursts, int manaSpent, int providers, boolean cast, boolean invisible, boolean powderSnow) {}

    private Effects measure(String label, ItemStack ring, ItemStack locket) {
        var providers = ManaItemHandler.instance().getManaAccesories(player);
        int before = ring == null ? 0 : ring.getOrCreateTag().getInt("mana");
        int previousBursts = bursts;
        var gun = item("botania:mana_gun");
        player.getCooldowns().removeCooldown(gun.getItem());
        player.setItemInHand(InteractionHand.MAIN_HAND,gun);
        player.gameMode.useItem(player, world, gun, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        int after = ring == null ? 0 : ring.getOrCreateTag().getInt("mana");
        boolean wasHoly = locket == null || !locket.getOrCreateTag().contains("toggled") || locket.getTag().getBoolean("toggled");
        var reference = RelicContainer.CURIOS.gatherAbilities().apply(player).stream().filter(ref -> ref.getId().equals("belief")).findFirst();
        if (reference.isPresent()) {
            require(reference.get().getSlot().gatherStack(player)==locket, "ability points at live pendant");
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                new SpellCastPacket(CastType.INSTANTANEOUS, CastStage.START, reference.get().serializeNBT()).toBytes(buf);
                new SpellCastPacket(buf).handle(() -> context);
            } finally { buf.release(); }
        }
        boolean toggled = reference.isPresent() && locket != null && locket.getTag().contains("toggled") && wasHoly != locket.getTag().getBoolean("toggled");
        var result = new Effects(bursts-previousBursts,before-after,providers.size(),toggled,player.isInvisible(),PowderSnowBlock.canEntityWalkOnPowderSnow(player));
        LogUtils.getLogger().info("FOUR_MOD {} physical={} mana={}->{} beliefBefore={} result={}", label,physical(),before,after,wasHoly,result);
        return result;
    }

    private int physical() {
        var equipped = CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getEquippedCurios();
        int count=0;
        for (int i=0; i<equipped.getSlots(); i++) if (!equipped.getStackInSlot(i).isEmpty()) count++;
        return count;
    }

    private void wear(String slot, ItemStack stack) {
        var holder = CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getStacksHandler(slot).orElseThrow().getStacks();
        require(stack.isEmpty() || holder.isItemValid(0,stack), "refused " + slot);
        holder.setStackInSlot(0,stack);
    }

    private void tickEquipment() {
        player.tickCount++;
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(player));
    }

    private ItemStack item(String name) {
        var stack = new ItemStack(Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(new ResourceLocation(name))));
        if (name.equals(ITEMS.get(0))) stack.getOrCreateTag().putInt("mana",500);
        return stack;
    }

    private ItemStack craft(ItemStack left, ItemStack right) {
        var menu = world.getBlockState(TABLE).getMenuProvider(world, TABLE).createMenu(1, player.getInventory(), player);
        menu.setCarried(left);
        menu.clicked(0,0,ClickType.PICKUP,player);
        menu.setCarried(right);
        menu.clicked(1,0,ClickType.PICKUP,player);
        menu.clicked(2,0,ClickType.PICKUP,player);
        var result = menu.getCarried();
        require(FusionData.isFused(result) && !menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem(), "craft #" + (crafts+1));
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(player);
        LogUtils.getLogger().info("FOUR_MOD tableTake={} inputsCleared=true leaves={}", ++crafts, FusionData.components(result).size());
        return result;
    }

    private static void require(boolean ok, String message) { if(!ok) throw new AssertionError(message); }
}
