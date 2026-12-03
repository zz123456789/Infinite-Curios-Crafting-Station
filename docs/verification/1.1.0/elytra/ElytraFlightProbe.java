package dev.infinitecurios.research.flighttest;

import com.illusivesoulworks.elytraslot.ElytraSlotCommonMod;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.nio.file.Path;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.caelus.api.CaelusApi;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.common.network.NetworkHandler;
import top.theillusivec4.curios.common.network.server.sync.SPacketSyncRender;

/** Client-only fixture. Drives Jump and observes the actual local client and integrated server. */
@Mod("iccs_elytra_flight_probe")
public final class ElytraFlightProbe {
    record Trial(String label, String slot, boolean fusion, boolean fragile) {}
    record Flight(boolean source, boolean equipped, String caelus, boolean flying, int ticks, int damage,
                  double y, double z, int longestFlight, List<Wear> wear) {}
    record Wear(int flightTick, int damage) {}
    static final List<Trial> TRIALS = List.of(new Trial("raw", "back", false, false),
            new Trial("fused-back", "back", true, false), new Trial("fused-ring", "ring", true, false),
            new Trial("fragile-ring", "ring", true, true));
    final Minecraft mc = Minecraft.getInstance();
    final boolean adapted = ModList.get().getModContainerById("infinitecurios").orElseThrow().getModInfo().getVersion().toString().equals("1.1.0");
    final List<Wear> samples = new ArrayList<>();
    volatile Flight observed;
    volatile Trial active;
    int lastDamage, maxFlight, index, age, clientFlightTicks;
    boolean opening, finished, photographed;
    String phase = "join";
    double startZ;
    CompletableFuture<?> pending;
    long started = System.currentTimeMillis();

    public ElytraFlightProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::client);
        MinecraftForge.EVENT_BUS.addListener(this::frame);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::observe);
    }
    void frame(TickEvent.RenderTickEvent e) {
        if (!adapted || photographed || finished || e.phase != TickEvent.Phase.END || active != TRIALS.get(1)
                || observed == null || observed.ticks < 28 || mc.player == null || !mc.player.isFallFlying()) return;
        try (var img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            img.writeToFile(Path.of("fused-back-gliding.png"));
            photographed = true;
            log("captured fused-back-gliding.png clientPose=" + mc.player.getPose() + " size=" + img.getWidth()+"x"+img.getHeight());
        } catch (java.io.IOException error) { throw new RuntimeException(error); }
    }
    static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    static void log(String message) { System.out.println("ELYTRA_FLIGHT " + message); }
    void stage(String next) { phase = next; age = 0; }

    static ICurioStacksHandler slot(ServerPlayer player, String name) {
        return CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getStacksHandler(name).orElseThrow();
    }
    static ItemStack wing(ItemStack stack) {
        if (stack.is(Items.ELYTRA)) return stack;
        return FusionData.components(stack).stream().filter(s -> s.is(Items.ELYTRA)).findFirst().orElse(ItemStack.EMPTY);
    }
    static ItemStack craft(ServerPlayer player, ItemStack wings) {
        var level = player.serverLevel();
        var station = player.blockPosition().below(2);
        var previousState = level.getBlockState(station);
        level.setBlockAndUpdate(station, InfiniteCurios.STATION.get().defaultBlockState());
        var provider = Objects.requireNonNull(level.getBlockState(station).getMenuProvider(level, station));
        var menu = (StationMenu)provider.createMenu(1, player.getInventory(), player);
        var ring = new ItemStack(Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(
                ResourceLocation.tryParse("ringsofascension:ring_water_breathing"))));
        menu.getSlot(0).set(ring);
        menu.getSlot(1).set(wings);
        menu.clicked(2, 0, ClickType.PICKUP, player);
        var made = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        check(FusionData.components(made).size() == 2 && !menu.getSlot(0).hasItem() &&
                !menu.getSlot(1).hasItem() && !menu.getSlot(2).hasItem(), "station result");
        level.setBlockAndUpdate(station, previousState);
        return made;
    }
    void setup(ServerPlayer player, Trial trial) {
        var level = player.serverLevel();
        active = null;
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        for (var h : CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getCurios().values()) {
            for (int i=0; i<h.getSlots(); i++) h.getStacks().setStackInSlot(i, ItemStack.EMPTY);
        }
        player.stopFallFlying();
        var wings = new ItemStack(Items.ELYTRA);
        if (trial.fragile) wings.setDamageValue(wings.getMaxDamage() - 2);
        var equipment = trial.fusion ? craft(player, wings) : wings;
        var selected = slot(player, trial.slot);
        check(selected.getStacks().isItemValid(0, equipment), "Curios rejected actual slot");
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        var context = new top.theillusivec4.curios.api.SlotContext(trial.slot, player, 0, false, true);
        check(!CuriosApi.getCurio(equipment).resolve().orElseThrow().canEquip(context), "chest conflict lost");
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        // A hidden functional curio must still fly. The visitor controls rendering separately.
        boolean visible = !trial.slot.equals("ring");
        selected.getRenders().set(0, visible);
        NetworkHandler.INSTANCE.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new SPacketSyncRender(player.getId(), trial.slot, 0, visible));
        selected.getStacks().setStackInSlot(0, equipment);
        player.connection.teleport(24.5, -20, -24.5, 0, 18);
        player.fallDistance = 0;
        samples.clear();
        lastDamage = wing(equipment).getDamageValue();
        maxFlight = 0;
        observed = null;
        active = trial;
    }
    void observe(TickEvent.PlayerTickEvent e) {
        Trial trial = active;
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || trial == null) return;
        ItemStack w = wing(slot(p, trial.slot).getStacks().getStackInSlot(0));
        int damage = w.isEmpty() ? -1 : w.getDamageValue();
        int ticks = p.getFallFlyingTicks();
        if (damage >= 0 && damage != lastDamage) {
            samples.add(new Wear(ticks, damage));
            lastDamage = damage;
        }
        maxFlight = Math.max(maxFlight, ticks);
        observed = new Flight(ElytraSlotCommonMod.canFly(p), ElytraSlotCommonMod.isEquipped(p),
                CaelusApi.getInstance().canFallFly(p).name(), p.isFallFlying(), ticks, damage, p.getY(), p.getZ(),
                maxFlight, List.copyOf(samples));
    }
    void remove(ServerPlayer player, Trial t) {
        var stacks = slot(player, t.slot).getStacks();
        var equipment = stacks.getStackInSlot(0);
        var original = wing(equipment);
        int damage = original.getDamageValue();
        check(wing(ItemStack.of(equipment.save(new CompoundTag()))).getDamageValue() == damage, "damage not persisted");
        if (t.fusion) check(FusionData.components(equipment).size() == 2, "lost sibling");
        stacks.setStackInSlot(0, ItemStack.EMPTY);
        player.getInventory().setItem(9, equipment);
    }
    ServerPlayer player() {
        return Objects.requireNonNull(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));
    }
    void client(TickEvent.ClientTickEvent e) {
        if (finished || e.phase != TickEvent.Phase.END) return;
        try {
            age++;
            if (age > 800 || System.currentTimeMillis()-started > 240000)
                throw new AssertionError("timeout " + phase + " state=" + observed);
            if (phase.equals("join")) {
                if (age % 80 == 0) log("waiting screen=" + mc.screen + " title=" + (mc.screen==null?null:mc.screen.getTitle().getString()) + " overlay=" + mc.getOverlay() + " opening=" + opening);
                if (!opening && mc.player == null && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                    opening = true;
                    mc.createWorldOpenFlows().loadLevel(mc.screen, "Flight110");
                }
                if (mc.player == null || mc.player.tickCount < 30 || mc.getOverlay()!=null) return;
                mc.options.pauseOnLostFocus = false;
                mc.options.renderDistance().set(8);
                mc.setScreen(null);
                log("release=" + ModList.get().getModContainerById("infinitecurios").orElseThrow().getModInfo().getVersion() + " real survival LocalPlayer + ServerPlayer, native Jump/Caelus packet");
                stage("setup");
                return;
            }
            if (pending != null) {
                if (!pending.isDone()) return;
                pending.join();
                pending = null;
            }
            var t = TRIALS.get(index);
            Flight state = observed;
            boolean shouldFly = adapted || !t.fusion;
            switch (phase) {
                case "setup" -> {
                    mc.options.keyJump.setDown(false);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    mc.gui.getChat().clearMessages(false);
                    mc.getToasts().clear();
                    clientFlightTicks = 0;
                    pending = mc.getSingleplayerServer().submit(() -> setup(player(), t));
                    stage("sync");
                }
                case "sync" -> {
                    if (state == null || age < 10 || mc.player.onGround() || mc.player.getY() < -40) return;
                    if (CaelusApi.getInstance().canFallFly(mc.player).name().equals("ALLOW") != shouldFly) return;
                    check(state.source == shouldFly && state.caelus.equals(shouldFly ? "ALLOW" : "DEFAULT"),
                            "server grant " + state);
                    if (shouldFly) check(state.equipped, "getEquipped lost original");
                    boolean rendered = ElytraSlotCommonMod.getElytraRender(mc.player).isPresent();
                    check(rendered == (shouldFly && !t.slot.equals("ring")), "visibility " + rendered);
                    log(t.label + " source=" + state.source + " equipped=" + state.equipped + " caelus=" + state.caelus
                            + " render=" + rendered + " chest-conflict=rejected");
                    startZ = state.z;
                    mc.options.keyJump.setDown(true);
                    stage("press");
                }
                case "press" -> {
                    if (age < 3) return;
                    mc.options.keyJump.setDown(false);
                    stage("fly");
                }
                case "fly" -> {
                    if (mc.player.isFallFlying()) clientFlightTicks++;
                    if (!shouldFly) {
                        if (age < 30) return;
                        check(state.longestFlight == 0 && clientFlightTicks == 0, "unexpected glide " + state);
                    } else if (t.fragile) {
                        if (state.source || state.flying || age < 35) return;
                        check(!mc.player.isFallFlying() && state.damage == 431 && state.longestFlight >= 18
                                && state.wear.size() == 1 && state.caelus.equals("DEFAULT"), "breaking " + state);
                    } else {
                        if (state.ticks < 62) return;
                        check(state.flying && clientFlightTicks >= 50 && state.z-startZ > 5 && state.damage==3
                                && state.wear.size() == 3, "flight or wear " + state);
                        for (int i=1; i<state.wear.size(); i++) {
                            check(state.wear.get(i).flightTick-state.wear.get(i-1).flightTick == 20, "wear interval");
                        }
                    }
                    log(t.label + " measured serverMaxFlightTicks=" + state.longestFlight + " clientFlyingSamples=" + clientFlightTicks
                            + " horizontalZ=" + Math.round((state.z-startZ)*10)/10.0 + " wear=" + state.wear
                            + " finalDamage=" + state.damage + " source=" + state.source + " caelus=" + state.caelus);
                    pending = mc.getSingleplayerServer().submit(() -> remove(player(), t));
                    stage("remove");
                }
                case "remove" -> {
                    if (age < 8 || state.damage != -1 || mc.player.isFallFlying()) return;
                    check(!state.source && !state.equipped && !state.flying && state.caelus.equals("DEFAULT"), "removal " + state);
                    log(t.label + " removed both flight states=false, source=false, Caelus=DEFAULT, persisted wear");
                    if (++index < TRIALS.size()) stage("setup");
                    else { finished=true; log("PASS"); mc.stop(); }
                }
            }
        } catch (Throwable err) {
            finished=true;
            mc.options.keyJump.setDown(false);
            err.printStackTrace();
            log("FAIL trial=" + index + " phase=" + phase + " latest=" + observed + " " + err);
            mc.stop();
        }
    }
}
