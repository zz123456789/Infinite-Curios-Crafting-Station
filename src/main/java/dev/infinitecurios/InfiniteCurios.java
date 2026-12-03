package dev.infinitecurios;

import dev.infinitecurios.fusion.FusedCurioItem;
import dev.infinitecurios.station.StationBlock;
import dev.infinitecurios.station.StationMenu;
import dev.infinitecurios.station.StationScreen;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(InfiniteCurios.MOD_ID)
public final class InfiniteCurios {
    public static final String MOD_ID = "infinitecurios";
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, MOD_ID);

    public static final RegistryObject<Block> STATION = BLOCKS.register("crafting_station", StationBlock::new);
    public static final RegistryObject<Item> STATION_ITEM = ITEMS.register("crafting_station",
            () -> new BlockItem(STATION.get(), new Item.Properties()));
    public static final RegistryObject<Item> FUSED_CURIO = ITEMS.register("fused_curio",
            () -> new FusedCurioItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<MenuType<StationMenu>> STATION_MENU = MENUS.register("crafting_station",
            () -> IForgeMenuType.create(StationMenu::new));

    public InfiniteCurios(FMLJavaModLoadingContext context) {
        IEventBus bus = context.getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        bus.addListener(this::addCreativeContents);
    }

    private void addCreativeContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(STATION_ITEM.get());
        }
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientSetup {
        @SubscribeEvent
        public static void setup(FMLClientSetupEvent event) {
            dev.infinitecurios.client.FusionWornRenderer.register();
            event.enqueueWork(() -> MenuScreens.register(STATION_MENU.get(), StationScreen::new));
        }
    }
}
