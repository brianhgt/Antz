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
import net.minecraft.world.level.block.Block;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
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
    private static final String CARRYING = "carrying";
    private static final String CARRY_FROM_X = "carry_from_x";
    private static final String CARRY_FROM_Y = "carry_from_y";
    private static final String CARRY_FROM_Z = "carry_from_z";
    private static final String CARRY_TO_X = "carry_to_x";
    private static final String CARRY_TO_Y = "carry_to_y";
    private static final String CARRY_TO_Z = "carry_to_z";
    private static final String CARRY_BLOCK = "carry_block";
    private static final String CARRY_NAV_STARTED = "carry_nav_started";
    private static final String SLICE_SUB = "slice_sub";
    private static final String HEIGHT_OFFSET = "height_offset";
    private static final int SPAWN_CHECK_INTERVAL = 20;
    // The number of ticks between each block digging action (20 ticks = 1 second)
    private static final int DIG_INTERVAL = 50;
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
        Direction direction = player.getDirection();
        if (direction.getAxis().isVertical()) {
            direction = Direction.NORTH;
        }

        BlockPos anchor = createAnchor(player, direction);
        spawnAntAt(player.serverLevel(), player, anchor, direction);
    }

    public static Silverfish spawnAntAt(ServerLevel level, ServerPlayer player, BlockPos anchor, Direction direction) {
        Silverfish ant = EntityType.SILVERFISH.create(level);
        if (ant == null) {
            return null;
        }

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
        antData.putInt(SLICE_SUB, 0);
        antData.putInt(HEIGHT_OFFSET, 0);
        antData.putBoolean(CARRY_NAV_STARTED, false);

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

        return ant;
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
        // If currently carrying a block, navigate back to the pile spot and place it on arrival
        if (antData.getBoolean(CARRYING)) {
            BlockPos to = new BlockPos(antData.getInt(CARRY_TO_X), antData.getInt(CARRY_TO_Y), antData.getInt(CARRY_TO_Z));
            boolean navStarted = antData.getBoolean(CARRY_NAV_STARTED);
            if (!navStarted) {
                ant.setNoAi(false);
                ant.getNavigation().moveTo(to.getX() + 0.5D, to.getY(), to.getZ() + 0.5D, 0.6D);
                antData.putBoolean(CARRY_NAV_STARTED, true);
            } else {
                if (ant.distanceToSqr(to.getX() + 0.5D, to.getY(), to.getZ() + 0.5D) < 1.0D || ant.getNavigation().isDone()) {
                    String carryBlockName = antData.getString(CARRY_BLOCK);
                    Block carryBlock = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse(carryBlockName));
                    BlockState placeState = carryBlock != null ? carryBlock.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                    level.setBlock(to, placeState, 3);
                    antData.remove(CARRY_BLOCK);
                    antData.putBoolean(CARRYING, false);
                    antData.putBoolean(CARRY_NAV_STARTED, false);
                    ant.setNoAi(true);
                }
            }
            return;
        }

        int progress = antData.getInt(PROGRESS);
        int sub = antData.getInt(SLICE_SUB);
        int heightOffset = antData.getInt(HEIGHT_OFFSET);
        BlockPos adjustedAnchor = anchor.offset(0, heightOffset, 0);

        int cooldown = antData.getInt(DIG_COOLDOWN) - 1;
            if (cooldown <= 0) {
            BlockPos removed = digAtIndex(level, adjustedAnchor, direction, progress, sub, antData);
            if (removed != null) {
                BlockPos pileSpot = findAndReservePileSpot(level, anchor, antData);
                if (pileSpot != null) {
                    antData.putBoolean(CARRYING, true);
                    antData.putInt(CARRY_FROM_X, removed.getX());
                    antData.putInt(CARRY_FROM_Y, removed.getY());
                    antData.putInt(CARRY_FROM_Z, removed.getZ());
                    antData.putInt(CARRY_TO_X, pileSpot.getX());
                    antData.putInt(CARRY_TO_Y, pileSpot.getY());
                    antData.putInt(CARRY_TO_Z, pileSpot.getZ());
                    antData.putBoolean(CARRY_NAV_STARTED, false);
                    ant.moveTo(removed.getX() + 0.5D, removed.getY() + 0.2D, removed.getZ() + 0.5D, direction.toYRot(), 0.0F);
                } else {
                    // No pile spot found, place the original block at anchor as fallback
                    String carryBlockName = antData.getString(CARRY_BLOCK);
                    Block carryBlock = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse(carryBlockName));
                    BlockState placeState = carryBlock != null ? carryBlock.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                    level.setBlock(anchor.above(), placeState, 3);
                    antData.remove(CARRY_BLOCK);
                }
            }

            // advance to next sub-position; when all 4 sub-positions are done, advance progress and randomly vary height
            sub += 1;
            if (sub >= 4) {
                sub = 0;
                progress += 1;
                int delta = level.getRandom().nextInt(3) - 1; // -1, 0, or +1
                int newHeight = Math.max(-1, Math.min(1, heightOffset + delta));
                antData.putInt(HEIGHT_OFFSET, newHeight);
            }

            antData.putInt(SLICE_SUB, sub);
            antData.putInt(PROGRESS, progress);
            cooldown = DIG_INTERVAL;
        }

        antData.putInt(DIG_COOLDOWN, cooldown);
        if (!antData.getBoolean(CARRYING)) {
            positionAnt(ant, adjustedAnchor, direction, Math.max(progress - 1, 0));
        }
    }

    private static BlockPos digAtIndex(ServerLevel level, BlockPos anchor, Direction direction, int progress, int index, CompoundTag antData) {
        BlockPos[] positions = slicePositions(anchor, direction, progress);
        if (index < 0 || index >= positions.length) {
            return null;
        }

        BlockPos digPos = positions[index];
        if (!level.isLoaded(digPos)) {
            return null;
        }

        BlockState state = level.getBlockState(digPos);
        if (state.isAir()) {
            return null;
        }

        // record the block's registry name so the ant can place the same block later
        Block block = state.getBlock();
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
        if (id != null) {
            antData.putString(CARRY_BLOCK, id.toString());
        } else {
            antData.remove(CARRY_BLOCK);
        }

        if (level.destroyBlock(digPos, false)) {
            return digPos;
        }

        return null;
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

    private static BlockPos findAndReservePileSpot(ServerLevel level, BlockPos anchor, CompoundTag antData) {
        int pileIndex = antData.getInt(PILE_INDEX);
        for (int attempt = 0; attempt < PILE_RING.length; attempt++) {
            int[] ringOffset = PILE_RING[pileIndex % PILE_RING.length];
            pileIndex += 1;
            BlockPos basePos = anchor.offset(ringOffset[0], 0, ringOffset[1]);
            BlockPos pileSpot = findPileSpot(level, basePos);
            if (pileSpot == null) {
                continue;
            }
            antData.putInt(PILE_INDEX, pileIndex);
            return pileSpot;
        }
        antData.putInt(PILE_INDEX, pileIndex);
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