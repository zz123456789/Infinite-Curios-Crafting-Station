package dev.infinitecurios.verification.botania;

import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationMenu;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import vazkii.botania.api.mana.ManaItemHandler;

/** Isolated client test fixture using a genuine survival player on its integrated server. */
@Mod("iccs_botania_probe")
public class BotaniaProbe {
    final String version = ModList.get().getModContainerById("infinitecurios").orElseThrow().getModInfo().getVersion().toString();
    final boolean fixed = version.equals("1.1.0");
    final Path restart = Path.of("botania-restart-"+version+".flag");
    final long started = System.currentTimeMillis();
    final Minecraft mc = Minecraft.getInstance();
    volatile boolean done;
    int bursts, ticks, step;
    boolean opening;
    final boolean secondRun = Files.isRegularFile(restart);
    final boolean recoil = Boolean.getBoolean("iccs.botania.recoil");
    volatile int serverTrial = -1, clientShot = -1;
    volatile double horizontalKick;
    int clientWait, shotWait, initialBursts;
    boolean photo;
    ItemStack previousGear = ItemStack.EMPTY;
    Set<Integer> projectilesBeforeShot = Set.of();

    public BotaniaProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::joined);
        MinecraftForge.EVENT_BUS.addListener(this::client);
        MinecraftForge.EVENT_BUS.addListener(this::test);
        MinecraftForge.EVENT_BUS.addListener(this::frame);
    }
    void joined(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && "botania:mana_burst".equals(
                String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(e.getEntity().getType())))) bursts++;
    }
    void client(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (done) { mc.stop(); return; }
        if (System.currentTimeMillis()-started > 150000) {
            log("FAIL timeout step="+step+" screen="+mc.screen); done=true; return;
        }
        if (mc.player == null && !opening && mc.screen instanceof TitleScreen && mc.getOverlay()==null) {
            opening=true; mc.createWorldOpenFlows().loadLevel(mc.screen, "Archive256");
        }
        if(recoil && mc.player!=null && mc.level!=null && serverTrial>=0 && serverTrial!=clientShot) {
            var gun=mc.player.getMainHandItem();
            var tablet=mc.player.getInventory().getItem(9);
            if(!gun.hasTag() || gun.getTag().getInt("trialId")!=serverTrial+1
                    || !tablet.hasTag() || tablet.getTag().getInt("mana")!=500 || ++clientWait<12) return;
            projectilesBeforeShot = mc.level.getEntities(mc.player,mc.player.getBoundingBox().inflate(20),
                    this::isBurst).stream().map(net.minecraft.world.entity.Entity::getId).collect(Collectors.toSet());
            var before=mc.player.getDeltaMovement();
            mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);
            horizontalKick=mc.player.getDeltaMovement().subtract(before).horizontalDistance();
            log("client trial="+serverTrial+" instant horizontal impulse="+horizontalKick);
            clientWait=0;
            clientShot=serverTrial;
        }
    }
    boolean isBurst(net.minecraft.world.entity.Entity entity) {
        return "botania:mana_burst".equals(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType())));
    }
    void frame(TickEvent.RenderTickEvent e) {
        if (!recoil || !fixed || photo || e.phase!=TickEvent.Phase.END || clientShot!=2 || mc.player==null) return;
        var entities=mc.level.getEntities(mc.player,mc.player.getBoundingBox().inflate(20),
                ent->isBurst(ent) && !projectilesBeforeShot.contains(ent.getId()));
        if(entities.isEmpty()) return;
        try(var pic=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            pic.writeToFile(Path.of("botania-mana-burst.png")); photo=true;
            log("captured client frame with tracked mana burst at distance "+entities.get(0).distanceTo(mc.player));
        } catch(java.io.IOException error) { throw new RuntimeException(error); }
    }
    static void check(boolean value, String info) { if (!value) throw new AssertionError(info); }
    static void log(String line) { System.out.println("BOTANIA_PROBE "+line); }
    static ItemStack item(String id) {
        return new ItemStack(Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse("botania:"+id))));
    }
    static IDynamicStackHandler slot(ServerPlayer p, String id) {
        return CuriosApi.getCuriosInventory(p).resolve().orElseThrow().getStacksHandler(id).orElseThrow().getStacks();
    }
    static void put(ServerPlayer p, String id, int i, ItemStack stack) {
        var handler=slot(p,id); check(stack.isEmpty()||handler.isItemValid(i,stack),"invalid "+id);
        handler.setStackInSlot(i,stack);
    }
    static void clear(ServerPlayer p) {
        p.getInventory().clearContent();
        for (var h : CuriosApi.getCuriosInventory(p).resolve().orElseThrow().getCurios().values())
            for (int i=0; i<h.getSlots(); i++) h.getStacks().setStackInSlot(i, ItemStack.EMPTY);
        p.clearFire();
    }
    static ItemStack capacitor() {
        var stack=item("mana_ring");
        stack.getOrCreateTag().putInt("mana",500);
        stack.getOrCreateTag().putString("Witness","original-ring");
        return stack;
    }
    static int charge(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        var tag=Objects.requireNonNull(stack.getTag());
        check(tag.getString("Witness").equals("original-ring"),"lost original identity");
        return tag.getInt("mana");
    }
    static ItemStack manaPart(ItemStack fused) {
        var parts=FusionData.components(fused);
        check(parts.stream().map(s->ForgeRegistries.ITEMS.getKey(s.getItem()).getPath()).toList()
                .equals(List.of("mana_ring","super_lava_pendant","reach_ring")),"lost order or sibling");
        return parts.get(0);
    }
    static ItemStack craft(ServerPlayer p, ItemStack a, ItemStack b) {
        var pos=p.blockPosition().below(2);
        var world=p.serverLevel(); world.setBlockAndUpdate(pos,InfiniteCurios.STATION.get().defaultBlockState());
        var provider=Objects.requireNonNull(world.getBlockState(pos).getMenuProvider(world,pos));
        var m=(StationMenu)provider.createMenu(1,p.getInventory(),p);
        check(m.getSlot(0).mayPlace(a)&&m.getSlot(1).mayPlace(b),"invalid source");
        m.getSlot(0).set(a); m.getSlot(1).set(b);
        m.clicked(2,0,ClickType.PICKUP,p);
        var made=m.getCarried(); m.setCarried(ItemStack.EMPTY);
        check(FusionData.isFused(made)&&!m.getSlot(0).hasItem()&&!m.getSlot(1).hasItem()&&!m.getSlot(2).hasItem(),"failed normal take");
        return made;
    }
    void equipFusion(ServerPlayer p,String id) {
        clear(p);
        var made=craft(p,craft(p,capacitor(),item("super_lava_pendant")),item("reach_ring"));
        put(p,id,0,made);
    }
    void measure(ServerPlayer player,String label,ItemStack mana,boolean protectedFromFire,boolean canUseMana, int initial) {
        check(charge(mana)==initial,"incorrect starting mana "+charge(mana));
        var handler=ManaItemHandler.instance();
        var providers=handler.getManaAccesories(player);
        check(providers.size()==(canUseMana?1:0),"wrong mana provider count "+providers);
        if (canUseMana) check(providers.get(0)==mana,"detached mana source");
        var gun=item("mana_gun");
        player.setItemInHand(InteractionHand.MAIN_HAND,gun);
        int old=bursts;
        player.gameMode.useItem(player,player.serverLevel(),gun,InteractionHand.MAIN_HAND);
        int fired=bursts-old;
        int afterShot=charge(mana);
        var manaDelta=handler.dispatchMana(new ItemStack(Items.STICK),player,7,true);
        int afterCharge=charge(mana);
        player.setHealth(20); player.invulnerableTime=0; player.clearFire();
        player.hurt(player.damageSources().lava(),6);
        float damage=20-player.getHealth();
        double reach=player.getAttributeValue(ForgeMod.BLOCK_REACH.get());
        log(label+" providers="+providers.size()+" burstEntities="+fired+" mana="+initial+"->"+afterShot
                +"->"+afterCharge+" recharge="+manaDelta+" lavaDamage="+damage+" reach="+reach);
        check(fired==(canUseMana?1:0) && afterShot==initial-(canUseMana?120:0),"wrong actual shot or debit");
        check(manaDelta==(canUseMana?7:0) && afterCharge==afterShot+manaDelta,"credit not written through");
        check(damage==(protectedFromFire?0:6),"incorrect lava health loss");
        check(!protectedFromFire || Math.abs(reach-8.0)<0.001,"reach missing");
        check(protectedFromFire || Math.abs(reach-4.5)<0.001,"reach not removed");
    }
    void recoilTrial(ServerPlayer p,int trial) {
        clear(p);
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        var tablet=item("mana_tablet"); tablet.getOrCreateTag().putInt("mana",500); p.getInventory().setItem(9,tablet);
        var gun=item("mana_gun"); gun.getOrCreateTag().putInt("trialId",trial+1); p.setItemInHand(InteractionHand.MAIN_HAND,gun);
        switch(trial) {
            case 1 -> put(p,"belt",0,item("knockback_belt"));
            case 2,3 -> {
                previousGear=craft(p,item("knockback_belt"),item("reach_ring"));
                put(p,trial==2?"belt":"ring",0,previousGear);
            }
            case 4 -> p.getInventory().setItem(10,previousGear);
        }
        p.connection.teleport(8.5,-59,-8.5,0,0);
        p.inventoryMenu.broadcastChanges(); initialBursts=bursts; shotWait=0; serverTrial=trial;
    }
    void recoilTick(ServerPlayer p) {
        if(serverTrial<0) {
            p.setGameMode(GameType.SURVIVAL);
            p.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL,true);
            var level=p.serverLevel(); level.setDayTime(6000);
            for(int x=3;x<15;x++) for(int y=-60;y<-53;y++)
                level.setBlockAndUpdate(new BlockPos(x,y,8),Blocks.STONE_BRICKS.defaultBlockState());
            log("release="+version+" actual client use, unchanged mana tablet, same position and heading");
            recoilTrial(p,0); return;
        }
        if(clientShot!=serverTrial || ++shotWait<2) return;
        int charge=p.getInventory().getItem(9).getOrCreateTag().getInt("mana");
        int fired=bursts-initialBursts;
        boolean stopped=serverTrial==1 || (fixed && (serverTrial==2 || serverTrial==3));
        log(List.of("empty","raw-belt","fusion-belt","fusion-ring","removed-in-inventory").get(serverTrial)
                +" burstEntities="+fired+" sourceMana=500->"+charge+" horizontalImpulse="+horizontalKick);
        check(fired==1 && charge==380,"missing actual shot");
        check(stopped?horizontalKick<0.000001:horizontalKick>0.01,"wrong recoil "+horizontalKick);
        if(serverTrial<4) recoilTrial(p,serverTrial+1);
        else { check(!fixed || photo,"no observed shot frame"); log("PASS native client recoil and actual server shots"); done=true; }
    }
    void test(TickEvent.ServerTickEvent e) {
        if(done || e.phase!=TickEvent.Phase.END || e.getServer().getPlayerList().getPlayers().isEmpty()) return;
        var p=e.getServer().getPlayerList().getPlayers().get(0);
        if(p.tickCount<120 || ++ticks%8 != 0) return;
        try {
            if(recoil) { recoilTick(p); return; }
            if(secondRun) {
                if(step==0) {
                    log("release="+version+" phase=reopened-world actual PlayerList player "+p.getUUID());
                    check(p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL,"not survival");
                    measure(p,"world-reload-necklace",manaPart(slot(p,"necklace").getStackInSlot(0)),true,fixed,fixed?387:500);
                    var stored=slot(p,"necklace").getStackInSlot(0);
                    put(p,"necklace",0,ItemStack.EMPTY); p.getInventory().setItem(9,stored);
                } else {
                    measure(p,"removed-in-inventory",ItemStack.EMPTY,false,false,0);
                    check(charge(manaPart(p.getInventory().getItem(9)))==(fixed?274:500),"lost saved charge after removal");
                    log("PASS real world reload, then removed with all three originals intact"); done=true;
                }
            } else switch(step) {
                case 0 -> {
                    p.setGameMode(GameType.SURVIVAL); clear(p);
                    log("release="+version+" phase=first-launch actual PlayerList player "+p.getUUID());
                }
                case 1 -> {
                    measure(p,"empty",ItemStack.EMPTY,false,false,0);
                    put(p,"ring",0,capacitor()); put(p,"ring",1,item("reach_ring"));
                    put(p,"necklace",0,item("super_lava_pendant"));
                }
                case 2 -> {
                    measure(p,"separate-originals",slot(p,"ring").getStackInSlot(0),true,true,500);
                    equipFusion(p,"ring");
                }
                case 3 -> {
                    measure(p,"fusion-ring",manaPart(slot(p,"ring").getStackInSlot(0)),true,fixed,500);
                    equipFusion(p,"necklace");
                }
                case 4 -> {
                    measure(p,"fusion-necklace",manaPart(slot(p,"necklace").getStackInSlot(0)),true,fixed,500);
                    e.getServer().getPlayerList().saveAll(); Files.writeString(restart,"ready");
                    log("PASS phase one, saved equipped player for separate process"); done=true;
                }
            }
            step++;
        } catch(Throwable err) { err.printStackTrace(); log("FAIL step="+step+" "+err); done=true; }
    }
}
