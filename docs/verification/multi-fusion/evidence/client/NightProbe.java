package dev.infinitecurios.photo;

import com.mojang.blaze3d.platform.NativeImage;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationScreen;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.resources.ResourceLocation;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.common.inventory.CurioSlot;
import top.theillusivec4.curios.common.inventory.container.CuriosContainer;
import top.theillusivec4.curios.common.network.NetworkHandler;
import top.theillusivec4.curios.common.network.client.CPacketOpenCurios;

@Mod("icc_night_probe")
public class NightProbe {
    static final String RAW="enigmaticlegacy:mining_charm", RING="enigmaticlegacy:golden_ring";
    static final BlockPos P=new BlockPos(80,20,80), STATION=P.offset(2,0,2);
    static final double PX=80.5,PY=20,PZ=82.65;
    static final float YAW=180, PITCH=2;
    final Minecraft mc=Minecraft.getInstance();
    final Method mouse=ObfuscationReflectionHelper.findMethod(MouseHandler.class,"m_91561_",long.class,double.class,double.class);
    final long start=System.currentTimeMillis();
    record Reading(boolean nv,int duration,int sky,int light,boolean skyVisible,boolean water,double x,double y,double z,long time,String item,String contents,double reach,int fortune) {}
    record PhaseImage(String label,String name) {}
    String phase="join",pending;
    int ticks, mode;
    int stationSourceMenu=3;
    int charmIndex=-1;
    int baselineLight=-1;
    boolean done, triedOpen;
    CompletableFuture<?> result;
    Reading active;
    public NightProbe(){MinecraftForge.EVENT_BUS.addListener(this::tick);MinecraftForge.EVENT_BUS.addListener(this::frame);}
    void log(String msg){try{Files.writeString(Path.of("captures/night-vision-session.log"),msg+System.lineSeparator(),StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(Exception ex){throw new RuntimeException(ex);}System.out.println("NIGHT_PROBE "+msg);}
    void state(String s){phase=s;ticks=0;log("stage="+s);}
    void fail(Throwable ex){if(done)return;done=true;ex.printStackTrace();log("FAIL "+phase+" "+ex);mc.stop();}
    void frame(TickEvent.RenderTickEvent e){if(done||pending==null||mc.getOverlay()!=null||e.phase!=TickEvent.Phase.END)return;
        try(NativeImage im=Screenshot.takeScreenshot(mc.getMainRenderTarget())){im.writeToFile(Path.of("captures",pending+".png"));log("capture="+pending+" size="+im.getWidth()+"x"+im.getHeight());pending=null;}
        catch(Throwable ex){fail(ex);}
    }
    static ItemStack item(String id){return new ItemStack(Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id))));}
    static String id(ItemStack s){return s.isEmpty()?"empty":ForgeRegistries.ITEMS.getKey(s.getItem()).toString();}
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static List<String> parts(ItemStack s){return FusionData.components(s).stream().map(NightProbe::id).toList();}
    void click(int s){mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,s,0,ClickType.PICKUP,mc.player);}
    void openCurios(){mc.options.hideGui=false;NetworkHandler.INSTANCE.send(PacketDistributor.SERVER.noArg(), new CPacketOpenCurios(ItemStack.EMPTY));}
    void photo(String name){pending=name;}
    void point(int x,int y)throws Exception{var w=mc.getWindow();mouse.invoke(mc.mouseHandler,w.getWindow(),(x+.5)*w.getScreenWidth()/w.getGuiScaledWidth(),(y+.5)*w.getScreenHeight()/w.getGuiScaledHeight());}
    void camera(){mc.player.setYRot(YAW);mc.player.yRotO=YAW;mc.player.setXRot(PITCH);mc.player.xRotO=PITCH;mc.getToasts().clear();mc.gui.getChat().clearMessages(false);}
    Reading read(ServerPlayer p){
        var world=p.serverLevel();var pos=p.blockPosition();var inv=CuriosApi.getCuriosInventory(p).resolve().orElseThrow();
        var actual=inv.getStacksHandler("charm").orElseThrow().getStacks().getStackInSlot(Math.max(charmIndex,0));
        var night=p.getEffect(MobEffects.NIGHT_VISION);
        return new Reading(night!=null,night==null?0:night.getDuration(),world.getBrightness(LightLayer.SKY,pos),world.getBrightness(LightLayer.BLOCK,pos),world.canSeeSky(pos),p.isInWater(),
                p.getX(),p.getY(),p.getZ(),world.getDayTime(),id(actual),parts(actual).toString(),
                p.getAttributeValue(net.minecraftforge.common.ForgeMod.BLOCK_REACH.get()),inv.getFortuneLevel(null));
    }
    void observe(){var srv=mc.getSingleplayerServer();var uuid=mc.player.getUUID();result=srv.submit(()->read(srv.getPlayerList().getPlayer(uuid)));}
    void envCheck(Reading a){
        check(a.sky()==0 && !a.skyVisible() && !a.water() && Math.abs(a.x()-PX)<0.001&&Math.abs(a.y()-PY)<0.001&&Math.abs(a.z()-PZ)<0.001&&a.time()==6000,"environment changed "+a);
        if(baselineLight<0)baselineLight=a.light();check(baselineLight==a.light(),"block light changed "+a);
    }
    void tick(TickEvent.ClientTickEvent e){
        if(done||e.phase!=TickEvent.Phase.END)return;
        try{
            ticks++;if(ticks>1600||System.currentTimeMillis()-start>280000L)throw new AssertionError("timeout; mode="+mode+" ticks="+ticks+" screen="+mc.screen+" clientNight="+(mc.player!=null&&mc.player.hasEffect(MobEffects.NIGHT_VISION)));
            if(phase.equals("join")){
                if(mc.player==null && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen && !triedOpen&&mc.getOverlay()==null){triedOpen=true;mc.createWorldOpenFlows().loadLevel(mc.screen,"CharmStudy");return;}
                if(mc.level==null||mc.player==null||mc.player.tickCount<80||mc.getOverlay()!=null)return;
                mc.setScreen(null);
                var srv=mc.getSingleplayerServer();var uuid=mc.player.getUUID();
                result=srv.submit(()->{
                    var p=srv.getPlayerList().getPlayer(uuid);var world=p.serverLevel();
                    srv.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL,true);
                    world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,srv);world.setDayTime(6000);
                    world.setWeatherParameters(6000,0,false,false);
                    for(int x=-4;x<=4;x++)for(int z=-6;z<=5;z++)for(int y=-1;y<=4;y++){
                        boolean wall=Math.abs(x)==4||z==-6||z==5||y==-1||y==4;
                        Block b=wall?Blocks.STONE:Blocks.AIR;
                        if(y==-1 && (x*x+z*z)%5<2)b=Blocks.ANDESITE;
                        world.setBlockAndUpdate(P.offset(x,y,z),b.defaultBlockState());
                    }
                    for(int z:new int[]{-3,1}) {
                        for(int h=0;h<3;h++)for(int dx:new int[]{-3,3})world.setBlockAndUpdate(P.offset(dx,h,z),Blocks.OAK_LOG.defaultBlockState());
                        for(int x=-3;x<=3;x++)world.setBlockAndUpdate(P.offset(x,3,z),Blocks.OAK_PLANKS.defaultBlockState());
                    }
                    for(int[] xyz:new int[][]{{-2,1,-6},{-2,2,-6},{-1,2,-6}})world.setBlockAndUpdate(P.offset(xyz[0],xyz[1],xyz[2]),Blocks.DIAMOND_ORE.defaultBlockState());
                    for(int[] xyz:new int[][]{{1,1,-6},{2,1,-6},{2,2,-6}})world.setBlockAndUpdate(P.offset(xyz[0],xyz[1],xyz[2]),Blocks.GOLD_ORE.defaultBlockState());
                    world.setBlockAndUpdate(P.offset(0,0,-5),Blocks.CHEST.defaultBlockState());
                    world.setBlockAndUpdate(P.offset(-3,0,0),Blocks.BARREL.defaultBlockState());
                    world.setBlockAndUpdate(P.offset(-3,1,0),Blocks.REDSTONE_TORCH.defaultBlockState());
                    world.setBlockAndUpdate(STATION,InfiniteCurios.STATION.get().defaultBlockState());
                    p.setGameMode(GameType.SURVIVAL);p.getInventory().clearContent();p.removeAllEffects();
                    p.getInventory().selected=0;p.getInventory().setItem(9,item(RAW));p.getInventory().setItem(10,item(RING));p.inventoryMenu.broadcastChanges();
                    p.teleportTo(world,PX,PY,PZ,YAW,PITCH);
                    return true;
                });
                state("prepare");return;
            }
            if(mc.player==null||mc.level==null||pending!=null)return;
            switch(phase){
                case "prepare" ->{
                    if(!result.isDone())return;result.join();
                    if(ticks<45 || !mc.player.getInventory().getItem(9).is(item(RAW).getItem()) || !mc.level.getBlockState(STATION).is(InfiniteCurios.STATION.get())||mc.player.hasEffect(MobEffects.NIGHT_VISION))return;
                    mc.options.hideGui=true;camera();observe();state("baseline");
                }
                case "baseline" ->{
                    if(!result.isDone()||ticks<15)return;var a=(Reading)result.join();envCheck(a);check(!a.nv(),"old vision at first baseline");log("empty baseline "+a);
                    photo("10-cave-empty");state("start-equip");
                }
                case "start-equip" ->{
                    if(ticks<5)return;openCurios();state("equip");
                }
                case "equip" ->{
                    if(ticks<10 || !(mc.player.containerMenu instanceof CuriosContainer m))return;
                    var src=m.slots.stream().filter(s->s.container==mc.player.getInventory() && (mode==0?id(s.getItem()).equals(RAW):parts(s.getItem()).equals(List.of(RAW,RING)))).findFirst().orElseThrow();
                    var slot=m.slots.stream().filter(s->s instanceof CurioSlot cs&&cs.getIdentifier().equals("charm")&&!cs.isCosmetic()&&s.isActive()&&!s.hasItem()&&s.mayPlace(src.getItem())&&(charmIndex<0||cs.getSlotIndex()==charmIndex)).findFirst().orElseThrow();
                    charmIndex=((CurioSlot)slot).getSlotIndex();click(src.index);click(slot.index);
                    var gui=(AbstractContainerScreen<?>)mc.screen;point(gui.getGuiLeft()+slot.x+8,gui.getGuiTop()+slot.y+8);
                    state("settle-equipped");
                }
                case "settle-equipped" ->{
                    if(ticks<55)return;observe();state("read-equip");
                }
                case "read-equip" ->{
                    if(!result.isDone())return;active=(Reading)result.join();envCheck(active);
                    check(mode==0?active.item().equals(RAW):active.contents().equals(List.of(RAW,RING).toString()),"wrong equipped stack "+active);
                    if(mc.player.hasEffect(MobEffects.NIGHT_VISION)!=active.nv())return;
                    if(mode==0)check(active.nv(),"raw charm did not grant night vision");
                    log((mode==0?"raw":"fusion")+" same physical charm["+charmIndex+"] "+active+" clientNight="+mc.player.hasEffect(MobEffects.NIGHT_VISION));
                    photo(mode==0?"11a-raw-charm-equipped":"12a-fused-charm-equipped");state("close-for-photo");
                }
                case "close-for-photo" ->{
                    mc.player.closeContainer();mc.options.hideGui=true;camera();state("cave-shot");
                }
                case "cave-shot" ->{
                    camera();if(ticks<25)return;check(mc.player.hasEffect(MobEffects.NIGHT_VISION)==active.nv(),"night changed during scene");
                    photo(mode==0?"11-raw-charm-cave":"12-fused-charm-cave");state("remove");
                }
                case "remove" ->{
                    if(ticks<5)return;openCurios();state("unequip");
                }
                case "unequip" ->{
                    if(ticks<10||!(mc.player.containerMenu instanceof CuriosContainer m))return;
                    var slot=m.slots.stream().filter(s->s instanceof CurioSlot cs && cs.getIdentifier().equals("charm")&&cs.getSlotIndex()==charmIndex&&!cs.isCosmetic()&&s.hasItem()).findFirst().orElseThrow();
                    var dest=m.slots.stream().filter(s->s.container==mc.player.getInventory()&&s.getSlotIndex()==9).findFirst().orElseThrow();
                    check(!dest.hasItem(),"inventory destination occupied");click(slot.index);click(dest.index);state("clear-baseline");
                }
                case "clear-baseline" ->{
                    if(ticks<30||mc.player.hasEffect(MobEffects.NIGHT_VISION))return;
                    observe();state("read-empty");
                }
                case "read-empty" ->{
                    if(!result.isDone())return;var a=(Reading)result.join();envCheck(a);
                    if(a.nv()){state("clear-baseline");return;}
                    check(a.item().equals("empty"),"charm slot not cleared");log("unequipped baseline after "+(mode==0?"raw":"fusion")+" "+a+" clientNight=false");
                    mc.player.closeContainer();
                    if(mode==1){log("PASS matched world comparison; actual original and actual station fusion; expired native effect before case two.");done=true;mc.stop();return;}
                    state("open-station");
                }
                case "open-station" ->{
                    if(ticks<5)return;
                    check(mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(STATION).add(0,.5,0),Direction.UP,STATION,false)).consumesAction(),"could not open");
                    state("craft");
                }
                case "craft" ->{
                    if(ticks<10||!(mc.screen instanceof StationScreen))return;
                    click(3);click(0);click(4);click(1);state("result");
                }
                case "result" ->{
                    if(ticks<5||!parts(mc.player.containerMenu.getSlot(2).getItem()).equals(List.of(RAW,RING)))return;
                    click(2);click(3);state("verify-craft");
                }
                case "verify-craft" ->{
                    if(ticks<10 || !parts(mc.player.containerMenu.getSlot(3).getItem()).equals(List.of(RAW,RING)))return;
                    var srv=mc.getSingleplayerServer();var uuid=mc.player.getUUID();
                    result=srv.submit(()->{var m=srv.getPlayerList().getPlayer(uuid).containerMenu;check(!m.getSlot(0).hasItem()&&!m.getSlot(1).hasItem()&&!m.getSlot(2).hasItem(),"ingredients not consumed");return parts(m.getSlot(3).getItem());});state("store-fusion");
                }
                case "store-fusion" ->{
                    if(!result.isDone())return;check(result.join().equals(List.of(RAW,RING)),"server did not store two parts");
                    log("station ordinary menu take consumed raw charm and golden ring, stored originals "+result.join());
                    mc.player.closeContainer();mode=1;state("start-equip");
                }
                default -> throw new AssertionError(phase);
            }
        }catch(Throwable ex){fail(ex);}
    }
}
