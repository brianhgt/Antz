package com.example.examplemod;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ExampleMod.MODID);

    public static final RegistryObject<Item> TUNNEL_ANT_SPAWN_EGG = ITEMS.register("tunnel_ant_spawn_egg",
            () -> new TunnelAntSpawnEgg(new Item.Properties()));

        public static final RegistryObject<Item> BEE_ANT_SPAWN_EGG = ITEMS.register("bee_ant_spawn_egg",
            () -> new BeeAntSpawnEgg(new Item.Properties()));

    private ModItems() {}

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener(ModItems::addCreativeTabItems);
    }

    private static void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.SPAWN_EGGS)) {
            event.accept(TUNNEL_ANT_SPAWN_EGG);
            event.accept(BEE_ANT_SPAWN_EGG);
        }
    }
}
