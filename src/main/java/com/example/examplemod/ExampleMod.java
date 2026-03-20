package com.example.examplemod;

import com.mojang.logging.LogUtils;

import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraft.world.entity.animal.Animal;

import org.slf4j.Logger;

@Mod(ExampleMod.MODID)
public class ExampleMod {
    public static final String MODID = "antz";

    // Directly reference a slf4j logger
    private static final Logger LOGGER = LogUtils.getLogger();

    public ExampleMod(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();

        MinecraftForge.EVENT_BUS.register(TunnelAntController.class);
        MinecraftForge.EVENT_BUS.register(Ant.class);

        ModItems.register(modBus);
        ModEntityTypes.register(modBus);

        modBus.addListener(this::registerAttributes);
        modBus.addListener(this::onCommonSetup);
        modBus.addListener(this::onRegisterSpawnPlacement);
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntityTypes.ANT.get(), Ant.createAttributes().build());
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            // Spawn placement is registered via SpawnPlacementRegisterEvent listener
            // to avoid static init ordering issues. See onRegisterSpawnPlacement().
        });
    }

    private void onRegisterSpawnPlacement(SpawnPlacementRegisterEvent event) {
        event.register(
            ModEntityTypes.ANT.get(),
            SpawnPlacementTypes.ON_GROUND,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Animal::checkAnimalSpawnRules,
            SpawnPlacementRegisterEvent.Operation.REPLACE
        );
    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event)
    {
        // Do something when the server starts
        LOGGER.info("HELLO from server starting");
    }
}
