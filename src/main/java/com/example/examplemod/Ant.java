package com.example.examplemod;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.level.Level;

public class Ant extends Bee {
    private static final String BEE_ANT_TAG = ExampleMod.MODID + ".bee_ant";

    public Ant(EntityType<? extends Bee> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide() || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        try {
            if (this.getPersistentData().getBoolean(BEE_ANT_TAG)) {
                BeeAntController.tickAnt(serverLevel, this);
            }
        } catch (Exception e) {
            // Log but don't crash; just keep the ant alive
            com.mojang.logging.LogUtils.getLogger().error("Error ticking Bee Ant", e);
        }
    }
}
