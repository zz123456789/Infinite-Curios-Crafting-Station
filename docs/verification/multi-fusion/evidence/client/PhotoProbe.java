package dev.infinitecurios.photo;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.*;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.common.inventory.CurioSlot;
import top.theillusivec4.curios.common.inventory.container.CuriosContainer;
import top.theillusivec4.curios.common.network.NetworkHandler;
import top.theillusivec4.curios.common.network.client.CPacketOpenCurios;

@Mod("icc_photo_probe")
public class PhotoProbe {
    final Minecraft mc=Minecraft.getInstance();
    static final String[] IDs={"artifacts:crystal_heart","all_is_random:random_ring","potentially_useful_accessories:palm_pavilion","spiritual_trinkets:angels_blessing","dream_relics:astral_necklace"};
    static final int[][] PAIRS={{3,4,3},{3,5,3},{6,7,6},{3,6,3}};
    static final int[][] ORDER={{0,1},{0,1,2},{3,4},{0,1,2,3,4}};
    static final String[] SHOTS={"02-two-parts","03-three-parts","04-second-pair","05-five-parts"};
    static final String[] PAGES={"06-first-page","06b-second-page","07-middle-page","07b-fourth-page","08-last-page"};
    final Method move=ObfuscationReflectionHelper.findMethod(MouseHandler.class,"m_91561_",long.class,double.class,double.class);
    final Method scroll=ObfuscationReflectionHelper.findMethod(MouseHandler.class,"m_91526_",long.class,double.class,double.class);
    String phase="join", pendingPhoto, lastPhoto, equipId;
    int round, ticks, hoverPage, targetPage=1, totalPages, equipmentMenuIndex;
    List<String> lastLines=List.of();
    BlockPos spot;
    CompletableFuture<?> job;
    String serverResult;
    boolean finished, reopened, opened;
    long start=System.currentTimeMillis();
    public PhotoProbe(){
        MinecraftForge.EVENT_BUS.addListener(this::tick);
        MinecraftForge.EVENT_BUS.addListener(this::frame);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,this::tip);
    }
    void log(String s){
        try {Files.writeString(Path.of("captures/session.log"),s+System.lineSeparator(),StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(IOException e){throw new RuntimeException(e);}
        System.out.println("PHOTO_PROBE "+s);
    }
    void set(String next){phase=next;ticks=0;log("stage="+next);}
    void fail(Throwable t){if(finished)return;finished=true;t.printStackTrace();log("FAIL "+phase+" "+t);mc.stop();}
    void frame(TickEvent.RenderTickEvent e){
        if(e.phase!=TickEvent.Phase.END || pendingPhoto==null || finished)return;
        try {
            if(mc.getOverlay()!=null)return;
            try(NativeImage image=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
                image.writeToFile(Path.of("captures",pendingPhoto+".png"));
                log("capture="+pendingPhoto+" pixels="+image.getWidth()+"x"+image.getHeight());
            }
            lastPhoto=pendingPhoto;pendingPhoto=null;
        }catch(Throwable t){fail(t);}
    }
    void tip(RenderTooltipEvent.GatherComponents e){
        List<String> text=new ArrayList<>();
        for(var element:e.getTooltipElements()){
            var opt=element.left();
            if(opt.isEmpty())continue;
            var value=opt.get();text.add(value.getString());
            if(value instanceof Component c && c.getContents() instanceof TranslatableContents tr && tr.getKey().equals("tooltip.infinitecurios.page")){
                hoverPage=(int)tr.getArgs()[0];totalPages=(int)tr.getArgs()[1];lastLines=List.copyOf(text);
            }
        }
    }
    void tick(TickEvent.ClientTickEvent e){
        if(finished||e.phase!=TickEvent.Phase.END)return;
        try{
            ticks++;
            if(System.currentTimeMillis()-start>245000L || ticks>1100) throw new AssertionError("timeout; screen="+mc.screen+" phase="+phase+" ticks="+ticks+" round="+round+" page="+hoverPage+" slot2="+(mc.player==null?"":mc.player.containerMenu.slots.size()>2?mc.player.containerMenu.getSlot(2).getItem():"none"));
            if(phase.equals("join")){
                if(mc.player==null && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen && mc.getOverlay()==null && !reopened){
                    reopened=true;mc.createWorldOpenFlows().loadLevel(mc.screen,"FusionArchiveGallery");return;
                }
                if(mc.player==null || mc.level==null || mc.player.tickCount<60 || mc.getOverlay()!=null)return;
                if(mc.screen!=null)mc.setScreen(null);
                var server=mc.getSingleplayerServer();var uuid=mc.player.getUUID();
                job=server.submit(()->{
                    ServerPlayer p=server.getPlayerList().getPlayer(uuid);
                    var world=p.serverLevel();
                    int x=18,z=-10;
                    int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                    if(y<world.getMinBuildHeight()+1)y=world.getMinBuildHeight()+4;
                    var base=new BlockPos(x,y,z);
                    for(int dx=-4;dx<=4;dx++) for(int dz=-3;dz<=3;dz++){
                        for(int h=0;h<4;h++)world.setBlockAndUpdate(base.offset(dx,h,dz),Blocks.AIR.defaultBlockState());
                        world.setBlockAndUpdate(base.offset(dx,-1,dz),(Math.abs(dx)==4||Math.abs(dz)==3?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.OAK_PLANKS).defaultBlockState());
                    }
                    for(int dx=-4;dx<=4;dx++)world.setBlockAndUpdate(base.offset(dx,0,-3),Blocks.SPRUCE_FENCE.defaultBlockState());
                    world.setBlockAndUpdate(base.offset(-3,0,-2),Blocks.BARREL.defaultBlockState());
                    world.setBlockAndUpdate(base.offset(-3,1,-2),Blocks.LANTERN.defaultBlockState());
                    world.setBlockAndUpdate(base.offset(3,0,-2),Blocks.CRAFTING_TABLE.defaultBlockState());
                    server.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL,true);world.setDayTime(1500);world.setWeatherParameters(6000,0,false,false);
                    world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,server);
                    p.setGameMode(GameType.SURVIVAL);p.removeAllEffects();log("server baseline maxHealth="+p.getMaxHealth()+" mayfly="+p.getAbilities().mayfly);
                    p.getInventory().clearContent();p.getInventory().selected=0;
                    p.getInventory().setItem(0,new ItemStack(InfiniteCurios.STATION_ITEM.get()));
                    for(int i=0;i<IDs.length;i++)p.getInventory().setItem(9+i,item(IDs[i]));
                    p.inventoryMenu.broadcastChanges();
                    double px=x+2.12,pz=z+2.48,tx=x+.5,tz=z+.5;
                    float yaw=(float)Math.toDegrees(Math.atan2(-(tx-px),tz-pz));
                    float pitch=(float)Math.toDegrees(Math.atan2(1.62-.60,Math.hypot(tx-px,tz-pz)));
                    p.teleportTo(world,px,y,pz,yaw,pitch);
                    return base;
                });set("prepare");return;
            }
            if(mc.player==null||mc.level==null || pendingPhoto!=null)return;
            switch(phase){
                case "prepare" -> {
                    if(!job.isDone())return;spot=(BlockPos)job.join();
                    if(ticks<18 || !mc.player.getMainHandItem().is(InfiniteCurios.STATION_ITEM.get())||!mc.player.getInventory().getItem(13).is(item(IDs[4]).getItem()))return;
                    mc.options.hideGui=true;
                    if(!mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(spot.below()).add(0,.5,0),Direction.UP,spot.below(),false)).consumesAction())throw new AssertionError("normal block placement did not consume");
                    log("client useItemOn placed station at "+spot);set("place");
                }
                case "place" -> {
                    if(ticks<30 || !mc.level.getBlockState(spot).is(InfiniteCurios.STATION.get())||!mc.player.getMainHandItem().isEmpty())return;
                    pendingPhoto="01-workstation";set("open");
                }
                case "open" ->{
                    if(ticks<3)return;mc.options.hideGui=false;
                    var r=mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(spot).add(0,.5,0),Direction.UP,spot,false));
                    if(!r.consumesAction())throw new AssertionError("block use failed "+r);
                    set("load-pair");
                }
                case "load-pair" ->{
                    if(!(mc.screen instanceof StationScreen)||ticks<8)return;
                    var m=mc.player.containerMenu;
                    if(m.getSlot(PAIRS[round][0]).getItem().isEmpty()||m.getSlot(PAIRS[round][1]).getItem().isEmpty())return;
                    mc.getToasts().clear();mc.gui.getChat().clearMessages(false);pointer(8,8);
                    click(PAIRS[round][0]);click(0);click(PAIRS[round][1]);click(1);
                    set("preview");
                }
                case "preview" ->{
                    var s=mc.player.containerMenu.getSlot(2).getItem();
                    if(ticks<8 || !parts(s).equals(expected(round)))return;
                    log("server preview synced round="+(round+1)+" order="+parts(s));
                    pendingPhoto=SHOTS[round];
                    set("take");
                }
                case "take" ->{
                    if(ticks<4)return;
                    click(2);click(PAIRS[round][2]);
                    set("confirm");
                }
                case "confirm" ->{
                    if(ticks<8 || !parts(mc.player.containerMenu.getSlot(PAIRS[round][2]).getItem()).equals(expected(round)))return;
                    var srv=mc.getSingleplayerServer();var uuid=mc.player.getUUID();int r=round;
                    job=srv.submit(()->{
                        var p=srv.getPlayerList().getPlayer(uuid);
                        var m=p.containerMenu;
                        if(!(m instanceof StationMenu))throw new AssertionError("server menu mismatch");
                        var got=parts(m.getSlot(PAIRS[r][2]).getItem());
                        if(!got.equals(expected(r))||!m.getSlot(0).getItem().isEmpty()||!m.getSlot(1).getItem().isEmpty()||!m.getSlot(2).getItem().isEmpty()||!m.getCarried().isEmpty())
                            throw new AssertionError("server take failed "+got);
                        return "server take round="+(r+1)+" inputs=empty result=empty cursor=empty stored="+got;
                    });set("logged");
                }
                case "logged" ->{
                    if(!job.isDone())return;log((String)job.join());
                    if(++round<4){set("load-pair");return;}
                    var gui=(StationScreen)mc.screen;
                    var slot=mc.player.containerMenu.getSlot(3);
                    pointer(gui.getGuiLeft()+slot.x+8,gui.getGuiTop()+slot.y+8);
                    set("pages");
                }
                case "pages" ->{
                    if(ticks<5||hoverPage!=targetPage||totalPages!=5)return;
                    String wanted=item(IDs[targetPage-1]).getHoverName().getString();
                    if(lastLines.stream().noneMatch(line->line.contains(wanted))) throw new AssertionError("page "+targetPage+" missing "+wanted+" "+lastLines);
                    {
                        log("page="+targetPage+"/"+totalPages+" text="+lastLines);
                        pendingPhoto=PAGES[targetPage-1];
                    }
                    set(targetPage==5?"curios-open":"scroll");
                }
                case "scroll" ->{
                    if(ticks<3)return;
                    scroll.invoke(mc.mouseHandler,mc.getWindow().getWindow(),0d,-1d);
                    targetPage++;
                    set("pages");
                }
                case "curios-open" ->{
                    if(ticks<5)return;
                    mc.player.closeContainer();
                    NetworkHandler.INSTANCE.send(PacketDistributor.SERVER.noArg(),new CPacketOpenCurios(ItemStack.EMPTY));
                    set("equip");
                }
                case "equip" -> {
                    if(ticks<12 || !(mc.player.containerMenu instanceof CuriosContainer menu) || !(mc.screen instanceof AbstractContainerScreen<?>))return;
                    var from=menu.slots.stream().filter(s->s.container==mc.player.getInventory()&&parts(s.getItem()).equals(expected(3))).findFirst().orElseThrow();
                    var possible=menu.slots.stream().filter(s->s instanceof CurioSlot cs && !cs.isCosmetic() && s.isActive() && !s.hasItem() && s.mayPlace(from.getItem())).toList();
                    log("visible eligible Curios slots="+possible.stream().map(s->((CurioSlot)s).getIdentifier()).toList());
                    var dest=possible.stream().filter(s->((CurioSlot)s).getIdentifier().equals("ring")).findFirst().orElseGet(()->possible.stream().findFirst().orElseThrow());
                    equipId=((CurioSlot)dest).getIdentifier();equipmentMenuIndex=dest.index;
                    click(from.index);click(dest.index);set("confirm-equip");
                }
                case "confirm-equip" ->{
                    if(ticks<15)return;
                    var s=mc.player.containerMenu.getSlot(equipmentMenuIndex);
                    if(!parts(s.getItem()).equals(expected(3)))return;
                    var gui=(AbstractContainerScreen<?>)mc.screen;
                    pointer(gui.getGuiLeft()+s.x+8,gui.getGuiTop()+s.y+8);
                    var srv=mc.getSingleplayerServer();var uuid=mc.player.getUUID();
                    job=srv.submit(()->{
                        var p=srv.getPlayerList().getPlayer(uuid);
                        var slots=CuriosApi.getCuriosInventory(p).resolve().orElseThrow().getStacksHandler(equipId).orElseThrow().getStacks();
                        var found=false;
                        for(int i=0;i<slots.getSlots();i++)if(parts(slots.getStackInSlot(i)).equals(expected(3)))found=true;
                        if(!found)throw new AssertionError("server did not equip five originals in "+equipId);
                        return "server equipped all five in "+equipId+" max health="+p.getMaxHealth()+" mayfly="+p.getAbilities().mayfly;
                    });set("equipped");
                }
                case "equipped" ->{
                    if(ticks<8||!job.isDone())return;
                    log((String)job.join());pendingPhoto="09-equipped";set("finish");
                }
                case "finish" ->{
                    log("PASS four normal menu output clicks, four server confirmations, five tooltip pages, Curios equip and eleven screenshots.");
                    finished=true;mc.stop();
                }
                default -> throw new IllegalStateException(phase);
            }
        }catch(Throwable t){fail(t);}
    }
    static ItemStack item(String id){var i=ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));if(i==null||i==Items.AIR)throw new AssertionError(id);return new ItemStack(i);}
    static List<String> parts(ItemStack stack){return FusionData.components(stack).stream().map(s->ForgeRegistries.ITEMS.getKey(s.getItem()).toString()).toList();}
    static List<String> expected(int round){return Arrays.stream(ORDER[round]).mapToObj(i->IDs[i]).toList();}
    void click(int s){var p=mc.player;mc.gameMode.handleInventoryMouseClick(p.containerMenu.containerId,s,0,ClickType.PICKUP,p);}
    void pointer(int x,int y)throws Exception{var w=mc.getWindow();move.invoke(mc.mouseHandler,w.getWindow(),(x+.5)*w.getScreenWidth()/w.getGuiScaledWidth(),(y+.5)*w.getScreenHeight()/w.getGuiScaledHeight());}
}


