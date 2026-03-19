package com.example.examplemod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class BeeAntSpawnEgg extends Item {
    public BeeAntSpawnEgg(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        Player player = context.getPlayer();
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        BlockPos spawnPos = context.getClickedPos().relative(context.getClickedFace());
        Direction direction = player.getDirection();
        if (direction.getAxis().isVertical()) {
            direction = Direction.NORTH;
        }

        ServerLevel serverLevel = (ServerLevel) level;
        if (BeeAntController.spawnAntAt(serverLevel, serverPlayer, spawnPos, direction) != null) {
            ItemStack stack = context.getItemInHand();
            if (!serverPlayer.isCreative()) {
                stack.shrink(1);
            }
            serverPlayer.sendSystemMessage(Component.literal("You placed a Bee Ant."));
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
    }
}
