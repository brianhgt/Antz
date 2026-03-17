package com.example.examplemod;

import java.util.UUID;

import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;

public final class TunnelAntController {

    // Directly reference a slf4j logger
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String ANT_TAG = ExampleMod.MODID + ".tunnel_ant";
    private static final String PLAYER_DATA = ExampleMod.MODID + "_player";
    private static final String ANT_UUID = "ant_uuid";
    private static final String ANCHOR_X = "anchor_x";
    private static final String ANCHOR_Y = "anchor_y";
    private static final String ANCHOR_Z = "anchor_z";
    private static final String DIRECTION = "direction";
    private static final String PROGRESS = "progress";
    private static final String DIG_COOLDOWN = "dig_cooldown";
    private static final String PILE_INDEX = "pile_index";
    private static final int SPAWN_CHECK_INTERVAL = 20;
    private static final int DIG_INTERVAL = 5;
    private static final int PILE_SEARCH_HEIGHT = 8;
    private static final int[][] PILE_RING = {
            {-1, -1}, {0, -1}, {1, -1}, {2, -1},
            {-1, 0}, {2, 0},
            {-1, 1}, {2, 1},
            {-1, 2}, {0, 2}, {1, 2}, {2, 2}
    };

    private TunnelAntController() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (!(event.player instanceof ServerPlayer player) || event.phase != TickEvent.Phase.END) {
            return;
        }

        Silverfish ant = resolveAnt(player);
        if (ant == null) {
            if (player.tickCount % SPAWN_CHECK_INTERVAL == 0) {
                spawnAnt(player);
            }
            return;
        }

        tickAnt(player.serverLevel(), ant);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Silverfish ant = resolveAnt(player);
            if (ant != null) {
                ant.discard();
            }
            player.getPersistentData().remove(PLAYER_DATA);
        }
    }

    private static Silverfish resolveAnt(ServerPlayer player) {
        CompoundTag playerData = player.getPersistentData().getCompound(PLAYER_DATA);
        if (!playerData.hasUUID(ANT_UUID)) {
            return null;
        }

        Entity entity = player.serverLevel().getEntity(playerData.getUUID(ANT_UUID));
        if (entity instanceof Silverfish silverfish && isTunnelAnt(silverfish)) {
            return silverfish;
        }

        player.getPersistentData().remove(PLAYER_DATA);
        return null;
    }

    private static void spawnAnt(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Silverfish ant = EntityType.SILVERFISH.create(level);
        if (ant == null) {
            return;
        }

        Direction direction = player.getDirection();
        if (direction.getAxis().isVertical()) {
            direction = Direction.NORTH;
        }

        BlockPos anchor = createAnchor(player, direction);
        CompoundTag antData = ant.getPersistentData();
        antData.putBoolean(ANT_TAG, true);
        antData.putUUID("owner", player.getUUID());
        antData.putInt(ANCHOR_X, anchor.getX());
        antData.putInt(ANCHOR_Y, anchor.getY());
        antData.putInt(ANCHOR_Z, anchor.getZ());
        antData.putString(DIRECTION, direction.getName());
        antData.putInt(PROGRESS, 0);
        antData.putInt(DIG_COOLDOWN, DIG_INTERVAL);
        antData.putInt(PILE_INDEX, 0);

        ant.setCustomName(Component.literal("Tunnel Ant"));
        ant.setPersistenceRequired();
        ant.setInvulnerable(true);
        ant.setNoAi(true);
        ant.setNoGravity(true);

        positionAnt(ant, anchor, direction, 0);
        level.addFreshEntity(ant);

        CompoundTag playerData = new CompoundTag();
        playerData.putUUID(ANT_UUID, ant.getUUID());
        player.getPersistentData().put(PLAYER_DATA, playerData);
        player.sendSystemMessage(Component.literal("A tunnel ant has appeared and started digging."));
    }

    private static BlockPos createAnchor(ServerPlayer player, Direction direction) {
        BlockPos ahead = player.blockPosition().relative(direction, 2);
        int floorY = player.blockPosition().getY() - 1;

        return switch (direction) {
            case NORTH, SOUTH -> new BlockPos(player.blockPosition().getX(), floorY, ahead.getZ());
            case EAST, WEST -> new BlockPos(ahead.getX(), floorY, player.blockPosition().getZ());
            default -> new BlockPos(ahead.getX(), floorY, ahead.getZ());
        };
    }

    private static void tickAnt(ServerLevel level, Silverfish ant) {
        CompoundTag antData = ant.getPersistentData();
        BlockPos anchor = new BlockPos(antData.getInt(ANCHOR_X), antData.getInt(ANCHOR_Y), antData.getInt(ANCHOR_Z));
        Direction direction = Direction.byName(antData.getString(DIRECTION));
        if (direction == null || direction.getAxis().isVertical()) {
            direction = Direction.NORTH;
        }

        int progress = antData.getInt(PROGRESS);
        int cooldown = antData.getInt(DIG_COOLDOWN) - 1;
        if (cooldown <= 0) {
            int removedBlocks = digSlice(level, anchor, direction, progress);
            if (removedBlocks > 0) {
                buildDirtPile(level, anchor, removedBlocks, antData);
            }

            progress += 1;
            antData.putInt(PROGRESS, progress);
            cooldown = DIG_INTERVAL;
        }

        antData.putInt(DIG_COOLDOWN, cooldown);
        positionAnt(ant, anchor, direction, Math.max(progress - 1, 0));
    }

    private static int digSlice(ServerLevel level, BlockPos anchor, Direction direction, int progress) {
        int removedBlocks = 0;
        for (BlockPos digPos : slicePositions(anchor, direction, progress)) {
            if (!level.isLoaded(digPos)) {
                continue;
            }

            BlockState state = level.getBlockState(digPos);
            if (state.isAir()) {
                continue;
            }

            if (level.destroyBlock(digPos, false)) {
                removedBlocks += 1;
            }
        }

        return removedBlocks;
    }

    private static BlockPos[] slicePositions(BlockPos anchor, Direction direction, int progress) {
        BlockPos first;
        BlockPos second;
        BlockPos third;
        BlockPos fourth;

        switch (direction) {
            case NORTH -> {
                first = anchor.offset(0, 0, -progress);
                second = first.east();
            }
            case SOUTH -> {
                first = anchor.offset(0, 0, progress);
                second = first.east();
            }
            case EAST -> {
                first = anchor.offset(progress, 0, 0);
                second = first.south();
            }
            case WEST -> {
                first = anchor.offset(-progress, 0, 0);
                second = first.south();
            }
            default -> {
                first = anchor;
                second = anchor.east();
            }
        }

        third = first.above();
        fourth = second.above();
        return new BlockPos[] {first, second, third, fourth};
    }

    private static void buildDirtPile(ServerLevel level, BlockPos anchor, int removedBlocks, CompoundTag antData) {
        int pileIndex = antData.getInt(PILE_INDEX);
        for (int count = 0; count < removedBlocks; count++) {
            for (int attempt = 0; attempt < PILE_RING.length; attempt++) {
                int[] ringOffset = PILE_RING[pileIndex % PILE_RING.length];
                pileIndex += 1;
                BlockPos basePos = anchor.offset(ringOffset[0], 0, ringOffset[1]);
                BlockPos pileSpot = findPileSpot(level, basePos);
                if (pileSpot == null) {
                    continue;
                }

                level.setBlock(pileSpot, Blocks.DIRT.defaultBlockState(), 3);
                break;
            }
        }

        antData.putInt(PILE_INDEX, pileIndex);
    }

    private static BlockPos findPileSpot(ServerLevel level, BlockPos basePos) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(basePos.getX(), basePos.getY() + 1, basePos.getZ());
        for (int step = 0; step < PILE_SEARCH_HEIGHT; step++) {
            BlockState state = level.getBlockState(cursor);
            BlockState below = level.getBlockState(cursor.below());
            if (state.canBeReplaced() && below.isFaceSturdy(level, cursor.below(), Direction.UP)) {
                return cursor.immutable();
            }
            cursor.move(Direction.UP);
        }
        return null;
    }

    private static void positionAnt(Silverfish ant, BlockPos anchor, Direction direction, int progress) {
        BlockPos[] slice = slicePositions(anchor, direction, progress);
        double centerX = (slice[0].getX() + slice[1].getX()) / 2.0D + 0.5D - direction.getStepX() * 0.35D;
        double centerY = slice[0].getY() + 0.2D;
        double centerZ = (slice[0].getZ() + slice[1].getZ()) / 2.0D + 0.5D - direction.getStepZ() * 0.35D;

        ant.moveTo(centerX, centerY, centerZ, direction.toYRot(), 0.0F);
        ant.setYHeadRot(direction.toYRot());
        ant.setYBodyRot(direction.toYRot());
    }

    private static boolean isTunnelAnt(Entity entity) {
        return entity.getPersistentData().getBoolean(ANT_TAG);
    }
}