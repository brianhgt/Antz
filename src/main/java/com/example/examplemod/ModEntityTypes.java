package com.example.examplemod;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntityTypes {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ExampleMod.MODID);

    public static final RegistryObject<EntityType<Ant>> ANT =
        ENTITY_TYPES.register("ant", () ->
            EntityType.Builder.<Ant>of(Ant::new, MobCategory.CREATURE)
                .sized(0.4f, 0.3f)
                .clientTrackingRange(10)
                .build(ResourceLocation.tryBuild(ExampleMod.MODID, "ant").toString())
        );

    public static void register(IEventBus bus) {
        ENTITY_TYPES.register(bus);
    }
}