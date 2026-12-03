package dev.infinitecurios.photo;
import com.mojang.blaze3d.platform.NativeImage;
import dev.infinitecurios.fusion.FusionData;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.registries.ForgeRegistries;
@Mod("icc_chain_camera")
public class ChainCamera {
    final Minecraft mc=Minecraft.getInstance();
    final Method move=ObfuscationReflectionHelper.findMethod(MouseHandler.class,"m_91561_",long.class,double.class,double.class);
    final Method scroll=ObfuscationReflectionHelper.findMethod(MouseHandler.class,"m_91526_",long.class,double.class,double.class);
    final long start=System.currentTimeMillis();
    String phase="join",pending=null;
    int ticks,page,total,scrolls;
    boolean done,open;
    List<String> lines=List.of();
    CompletableFuture<?> result;
    public ChainCamera(){MinecraftForge.EVENT_BUS.addListener(this::tick);MinecraftForge.EVENT_BUS.addListener(this::frame);MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,this::tip);}
    void log(String msg){try{Files.writeString(Path.of("captures/256-session.log"),msg+System.lineSeparator(),StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(Exception e){throw new RuntimeException(e);}System.out.println("ARCHIVE_PROBE "+msg);}
    void state(String next){phase=next;ticks=0;log("stage="+next);}
    void fail(Throwable t){if(done)return;done=true;t.printStackTrace();log("FAIL "+t);mc.stop();}
    void frame(TickEvent.RenderTickEvent e){if(done||pending==null||mc.getOverlay()!=null||e.phase!=TickEvent.Phase.END)return;try(NativeImage im=Screenshot.takeScreenshot(mc.getMainRenderTarget())){im.writeToFile(Path.of("captures",pending+".png"));log("capture="+pending+" pixels="+im.getWidth()+"x"+im.getHeight());pending=null;}catch(Throwable t){fail(t);}}
    void tip(RenderTooltipEvent.GatherComponents e){
        var collected=new ArrayList<String>();
        for(var elem:e.getTooltipElements()){var opt=elem.left();if(opt.isEmpty())continue;var line=opt.get();collected.add(line.getString());
            if(line instanceof Component c && c.getContents() instanceof TranslatableContents tr && tr.getKey().equals("tooltip.infinitecurios.page")){
                page=(int)tr.getArgs()[0];total=(int)tr.getArgs()[1];lines=List.copyOf(collected);
            }
        }
    }
    static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    static void checkLeaves(ItemStack stack){
        var leaves=FusionData.components(stack);check(leaves.size()==256,"incorrect count "+leaves.size());
        for(int i=0;i<256;i++){var p=leaves.get(i);var expected=(i%2==0?"ringsofascension:ring_water_breathing":"ringsofascension:ring_fire_resistance");
            check(ForgeRegistries.ITEMS.getKey(p.getItem()).toString().equals(expected)&&p.hasTag()&&p.getTag().getInt("TestSourceIndex")==i,"leaf mismatch "+i);}
    }
    void tick(TickEvent.ClientTickEvent e){if(done||e.phase!=TickEvent.Phase.END)return;try{
        ticks++;if(System.currentTimeMillis()-start>190000L||ticks>600)throw new AssertionError("timeout "+phase+" screen="+mc.screen+" page="+page);
        if(phase.equals("join")){
            if(mc.player==null&&mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen&&!open&&mc.getOverlay()==null){open=true;mc.createWorldOpenFlows().loadLevel(mc.screen,"Archive256");return;}
            if(mc.player==null||mc.level==null||mc.player.tickCount<40||mc.getOverlay()!=null)return;
            mc.setScreen(null);var srv=mc.getSingleplayerServer();var uuid=mc.player.getUUID();
            result=srv.submit(()->{
                try {
                    var tag=NbtIo.readCompressed(Path.of("256-leaves.nbt").toFile());
                    var stack=ItemStack.of(tag);checkLeaves(stack);
                    var p=srv.getPlayerList().getPlayer(uuid);p.getInventory().clearContent();p.getInventory().setItem(9,stack);p.inventoryMenu.broadcastChanges();
                    return true;
                }catch(java.io.IOException ex){throw new RuntimeException(ex);}
            });state("receive");return;
        }
        if(pending!=null||mc.player==null)return;
        switch(phase){
            case "receive" ->{
                if(!result.isDone())return;result.join();var stack=mc.player.getInventory().getItem(9);
                if(FusionData.components(stack).size()!=256)return;checkLeaves(stack);log("original transferred from 256-leaves.nbt without new crafting, server and client all 256 checked by source ID and TestSourceIndex");
                mc.setScreen(new InventoryScreen(mc.player));mc.getToasts().clear();mc.gui.getChat().clearMessages(false);state("point");
            }
            case "point" ->{
                if(ticks<12 || !(mc.screen instanceof InventoryScreen gui))return;
                var slot=gui.getMenu().slots.stream().filter(s->s.container==mc.player.getInventory()&&s.getSlotIndex()==9).findFirst().orElseThrow();
                var w=mc.getWindow();move.invoke(mc.mouseHandler,w.getWindow(),(gui.getGuiLeft()+slot.x+8.5)*w.getScreenWidth()/w.getGuiScaledWidth(),(gui.getGuiTop()+slot.y+8.5)*w.getScreenHeight()/w.getGuiScaledHeight());
                state("first");
            }
            case "first" ->{
                if(ticks<6||page!=1||total!=256)return;log("first page "+lines);pending="13-chain-first";state("wheel");
            }
            case "wheel" ->{
                if(ticks<3)return;scrolls++;scroll.invoke(mc.mouseHandler,mc.getWindow().getWindow(),0d,1d);state("last");
            }
            case "last" ->{
                if(ticks<6||page!=256||total!=256)return;check(scrolls==1,"more than one wheel delta");var last=FusionData.components(mc.player.getInventory().getItem(9)).get(255);
                check(lines.stream().anyMatch(s->s.contains(last.getHoverName().getString())),"wrong tooltip "+lines);log("last page, one upward wheel, source index 255: "+lines);pending="14-chain-last";state("finish");
            }
            case "finish" ->{log("PASS archive identity, original order, client sync and mouse-wheel wrap 1/256 -> 256/256.");done=true;mc.stop();}
        }
    }catch(Throwable ex){fail(ex);}}
}
