package com.example.examplemod;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

public final class BeeAntController {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String ANT_TAG = ExampleMod.MODID + ".bee_ant";
    private static final String OWNER = "owner";
    private static final String HIVE_X = "hive_x";
    private static final String HIVE_Y = "hive_y";
    private static final String HIVE_Z = "hive_z";
    private static final String ANCHOR_X = "anchor_x";
    private static final String ANCHOR_Y = "anchor_y";
    private static final String ANCHOR_Z = "anchor_z";
    private static final String HEAD_X = "head_x";
    private static final String HEAD_Y = "head_y";
    private static final String HEAD_Z = "head_z";
    private static final String DIRECTION = "direction";
    private static final String SLICE_SUB = "slice_sub";
    private static final String SLICE_COUNT = "slice_count";
    private static final String DIRECTION_STEPS = "direction_steps";
    private static final String DIG_COOLDOWN = "dig_cooldown";
    private static final String PILE_INDEX = "pile_index";
    private static final String CARRYING = "carrying";
    private static final String CARRY_FROM_X = "carry_from_x";
    private static final String CARRY_FROM_Y = "carry_from_y";
    private static final String CARRY_FROM_Z = "carry_from_z";
    private static final String CARRY_TO_X = "carry_to_x";
    private static final String CARRY_TO_Y = "carry_to_y";
    private static final String CARRY_TO_Z = "carry_to_z";
    private static final String CARRY_STAND_X = "carry_stand_x";
    private static final String CARRY_STAND_Y = "carry_stand_y";
    private static final String CARRY_STAND_Z = "carry_stand_z";
    private static final String CARRY_BLOCK = "carry_block";
    private static final String CARRY_NAV_STARTED = "carry_nav_started";

    private static final int DIG_INTERVAL = 80;
    private static final int DESCEND_EVERY_SLICES = 5;
    private static final int MIN_DIRECTION_STEPS = 3;
    private static final int MAX_DIRECTION_STEPS = 7;

    private static final Direction[] HORIZONTAL_DIRECTIONS = {
            Direction.NORTH,
            Direction.SOUTH,
            Direction.EAST,
            Direction.WEST
    };

    private static final int[][] PILE_RING = {
            {-1, -1}, {0, -1}, {1, -1}, {2, -1},
            {-1, 0}, {2, 0},
            {-1, 1}, {2, 1},
            {-1, 2}, {0, 2}, {1, 2}, {2, 2}
    };

    private BeeAntController() {
    }

    public static Ant spawnAntAt(ServerLevel level, ServerPlayer player, BlockPos placementPos, Direction preferredDirection) {
        Direction initialDirection = normalizeDirection(preferredDirection);
        BlockPos hiveOrigin = placementPos.below(2);
        ensureHiveChamber(level, hiveOrigin, initialDirection);

        Ant ant = ModEntities.BEE_ANT.get().create(level);
        if (ant == null) {
            return null;
        }

        BlockPos digHead = hiveOrigin.relative(initialDirection, 2);
        CompoundTag antData = ant.getPersistentData();
        antData.putBoolean(ANT_TAG, true);
        antData.putUUID(OWNER, player.getUUID());
        antData.putInt(HIVE_X, hiveOrigin.getX());
        antData.putInt(HIVE_Y, hiveOrigin.getY());
        antData.putInt(HIVE_Z, hiveOrigin.getZ());
        antData.putInt(ANCHOR_X, placementPos.getX());
        antData.putInt(ANCHOR_Y, placementPos.getY());
        antData.putInt(ANCHOR_Z, placementPos.getZ());
        antData.putInt(HEAD_X, digHead.getX());
        antData.putInt(HEAD_Y, digHead.getY());
        antData.putInt(HEAD_Z, digHead.getZ());
        antData.putString(DIRECTION, initialDirection.getName());
        antData.putInt(SLICE_SUB, 0);
        antData.putInt(SLICE_COUNT, 0);
        antData.putInt(DIRECTION_STEPS, randomDirectionSteps(level));
        antData.putInt(DIG_COOLDOWN, DIG_INTERVAL);
        antData.putInt(PILE_INDEX, 0);
        antData.putBoolean(CARRY_NAV_STARTED, false);

        ant.setCustomNameVisible(true);
        ant.setPersistenceRequired();
        ant.setNoAi(true);
        ant.setNoGravity(false);
        
        // Set health explicitly to ensure the ant doesn't die from improper initialization
        ant.setHealth(ant.getMaxHealth());
        
        // Spawn in the entrance corridor (safer than dig head which might be deep)
        BlockPos spawnPos = hiveOrigin.relative(initialDirection, 1);
        ant.moveTo(spawnPos.getX() + 0.5D, spawnPos.getY() + 0.2D, spawnPos.getZ() + 0.5D, initialDirection.toYRot(), 0.0F);

        level.addFreshEntity(ant);
        LOGGER.info("Spawned Bee Ant at {} with hive {}", placementPos, hiveOrigin);
        return ant;
    }

    public static void tickAnt(ServerLevel level, Bee ant) {
        CompoundTag antData = ant.getPersistentData();
        if (!antData.getBoolean(ANT_TAG)) {
            return;
        }

        // Ensure ant doesn't die from suffocation/damage during controlled digging
        if (ant.getHealth() <= 0) {
            ant.setHealth(ant.getMaxHealth());
            LOGGER.warn("Bee ant health restored from death");
        }

        BlockPos anchor = getAnchor(antData);
        if (antData.getBoolean(CARRYING)) {
            handleCarrying(level, ant, antData, anchor);
            return;
        }

        int cooldown = antData.getInt(DIG_COOLDOWN) - 1;
        if (cooldown <= 0) {
            Direction direction = directionFromData(antData);
            BlockPos head = getHead(antData);

            BlockPos removed = digAtIndex(level, head, direction, antData.getInt(SLICE_SUB), antData);
            if (removed != null) {
                LOGGER.info("Bee ant picked up {} at {}", antData.getString(CARRY_BLOCK), removed);
                antData.putBoolean(CARRYING, true);
                antData.putInt(CARRY_FROM_X, removed.getX());
                antData.putInt(CARRY_FROM_Y, removed.getY());
                antData.putInt(CARRY_FROM_Z, removed.getZ());
                cleanupCarryTargets(antData);
                antData.putBoolean(CARRY_NAV_STARTED, false);
                ant.moveTo(removed.getX() + 0.5D, removed.getY() + 0.2D, removed.getZ() + 0.5D, direction.toYRot(), 0.0F);
            }

            advanceDigState(level, antData);
            cooldown = DIG_INTERVAL;
        }

        antData.putInt(DIG_COOLDOWN, cooldown);
        if (!antData.getBoolean(CARRYING)) {
            positionAnt(ant, getHead(antData), directionFromData(antData));
            ant.setNoAi(true);
        }
    }

    private static void handleCarrying(ServerLevel level, Bee ant, CompoundTag antData, BlockPos anchor) {
        boolean navStarted = antData.getBoolean(CARRY_NAV_STARTED);

        if (!navStarted) {
            ant.setNoAi(false);
            BlockPos standSpot = findOrAssignCarryStandSpot(level, anchor, antData, ant);
            BlockPos pileSpot = getCarryPileSpot(antData);
            if (standSpot == null || pileSpot == null) {
                LOGGER.info("Bee ant found no reachable pile spot from {} - placing block at anchor", ant.blockPosition());
                placeCarriedBlockAt(level, antData, anchor.above());
                antData.putBoolean(CARRYING, false);
                antData.putBoolean(CARRY_NAV_STARTED, false);
                ant.setNoAi(true);
                return;
            }

            Path path = ant.getNavigation().createPath(standSpot, 0);
            if (path != null) {
                ant.getNavigation().moveTo(path, 0.55D);
                antData.putBoolean(CARRY_NAV_STARTED, true);
                LOGGER.info("Bee ant created path to pile {} via {}", pileSpot, standSpot);
            } else {
                LOGGER.info("Bee ant failed path to pile {} via {} - placing at anchor", pileSpot, standSpot);
                placeCarriedBlockAt(level, antData, anchor.above());
                antData.putBoolean(CARRYING, false);
                antData.putBoolean(CARRY_NAV_STARTED, false);
                ant.setNoAi(true);
            }
            return;
        }

        BlockPos standSpot = getCarryStandSpot(antData);
        BlockPos pileSpot = getCarryPileSpot(antData);
        if (standSpot == null || pileSpot == null) {
            placeCarriedBlockAt(level, antData, anchor.above());
            antData.putBoolean(CARRYING, false);
            antData.putBoolean(CARRY_NAV_STARTED, false);
            ant.setNoAi(true);
            return;
        }

        if (ant.distanceToSqr(standSpot.getX() + 0.5D, standSpot.getY(), standSpot.getZ() + 0.5D) < 1.5D || ant.getNavigation().isDone()) {
            placeCarriedBlockAt(level, antData, pileSpot);
            antData.putBoolean(CARRYING, false);
            antData.putBoolean(CARRY_NAV_STARTED, false);
            ant.setNoAi(true);
        }
    }

    private static void advanceDigState(ServerLevel level, CompoundTag antData) {
        int sub = antData.getInt(SLICE_SUB) + 1;
        if (sub < 4) {
            antData.putInt(SLICE_SUB, sub);
            return;
        }

        antData.putInt(SLICE_SUB, 0);
        int sliceCount = antData.getInt(SLICE_COUNT) + 1;
        antData.putInt(SLICE_COUNT, sliceCount);

        Direction direction = directionFromData(antData);
        int stepsLeft = antData.getInt(DIRECTION_STEPS) - 1;
        if (stepsLeft <= 0) {
            direction = randomHorizontalDirection(level, direction);
            stepsLeft = randomDirectionSteps(level);
        }

        BlockPos head = getHead(antData).relative(direction);
        if (sliceCount % DESCEND_EVERY_SLICES == 0) {
            head = head.below();
        }

        antData.putString(DIRECTION, direction.getName());
        antData.putInt(DIRECTION_STEPS, stepsLeft);
        setHead(antData, head);
    }

    private static BlockPos digAtIndex(ServerLevel level, BlockPos head, Direction direction, int index, CompoundTag antData) {
        BlockPos[] positions = slicePositions(head, direction);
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

        Block block = state.getBlock();
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(block);
        if (blockId != null) {
            antData.putString(CARRY_BLOCK, blockId.toString());
        } else {
            antData.remove(CARRY_BLOCK);
        }

        if (level.destroyBlock(digPos, false)) {
            return digPos;
        }

        return null;
    }

    private static BlockPos[] slicePositions(BlockPos head, Direction direction) {
        BlockPos first;
        BlockPos second;

        switch (direction) {
            case NORTH, SOUTH -> {
                first = head;
                second = first.east();
            }
            case EAST, WEST -> {
                first = head;
                second = first.south();
            }
            default -> {
                first = head;
                second = head.east();
            }
        }

        BlockPos third = first.above();
        BlockPos fourth = second.above();
        return new BlockPos[] {first, second, third, fourth};
    }

    private static BlockPos findPileSpot(ServerLevel level, BlockPos basePos) {
        // Keep pile targets close to the hive entrance elevation.
        for (int yOffset = -1; yOffset <= 2; yOffset++) {
            BlockPos candidate = basePos.offset(0, yOffset, 0);
            BlockState state = level.getBlockState(candidate);
            BlockState below = level.getBlockState(candidate.below());
            if (!state.canBeReplaced() || !below.isFaceSturdy(level, candidate.below(), Direction.UP)) {
                continue;
            }

            BlockState above = level.getBlockState(candidate.above());
            if (!above.canBeReplaced()) {
                continue;
            }

            return candidate;
        }

        return null;
    }

    private static BlockPos findAndReservePileSpot(ServerLevel level, BlockPos anchor, CompoundTag antData, Bee ant) {
        int pileIndex = antData.getInt(PILE_INDEX);
        for (int attempt = 0; attempt < PILE_RING.length; attempt++) {
            int[] ringOffset = PILE_RING[pileIndex % PILE_RING.length];
            pileIndex += 1;

            BlockPos basePos = anchor.offset(ringOffset[0], 0, ringOffset[1]);
            BlockPos pileSpot = findPileSpot(level, basePos);
            if (pileSpot == null) {
                continue;
            }

            BlockPos standSpot = findStandSpot(level, pileSpot, ant);
            if (standSpot == null) {
                continue;
            }

            antData.putInt(PILE_INDEX, pileIndex);
            antData.putInt(CARRY_TO_X, pileSpot.getX());
            antData.putInt(CARRY_TO_Y, pileSpot.getY());
            antData.putInt(CARRY_TO_Z, pileSpot.getZ());
            antData.putInt(CARRY_STAND_X, standSpot.getX());
            antData.putInt(CARRY_STAND_Y, standSpot.getY());
            antData.putInt(CARRY_STAND_Z, standSpot.getZ());
            return standSpot;
        }

        antData.putInt(PILE_INDEX, pileIndex);
        return null;
    }

    private static BlockPos findOrAssignCarryStandSpot(ServerLevel level, BlockPos anchor, CompoundTag antData, Bee ant) {
        BlockPos existing = getCarryStandSpot(antData);
        if (existing != null) {
            return existing;
        }

        return findAndReservePileSpot(level, anchor, antData, ant);
    }

    private static BlockPos findStandSpot(ServerLevel level, BlockPos pileSpot, Bee ant) {
        for (Direction direction : HORIZONTAL_DIRECTIONS) {
            BlockPos standSpot = pileSpot.relative(direction);
            if (!canStandAt(level, standSpot)) {
                continue;
            }

            Path path = ant.getNavigation().createPath(standSpot, 0);
            if (path != null) {
                return standSpot;
            }
        }

        return null;
    }

    private static boolean canStandAt(ServerLevel level, BlockPos standSpot) {
        BlockState feet = level.getBlockState(standSpot);
        BlockState head = level.getBlockState(standSpot.above());
        BlockState below = level.getBlockState(standSpot.below());
        return feet.canBeReplaced()
                && head.canBeReplaced()
                && below.isFaceSturdy(level, standSpot.below(), Direction.UP);
    }

    private static BlockPos getCarryPileSpot(CompoundTag antData) {
        if (!antData.contains(CARRY_TO_X) || !antData.contains(CARRY_TO_Y) || !antData.contains(CARRY_TO_Z)) {
            return null;
        }

        return new BlockPos(antData.getInt(CARRY_TO_X), antData.getInt(CARRY_TO_Y), antData.getInt(CARRY_TO_Z));
    }

    private static BlockPos getCarryStandSpot(CompoundTag antData) {
        if (!antData.contains(CARRY_STAND_X) || !antData.contains(CARRY_STAND_Y) || !antData.contains(CARRY_STAND_Z)) {
            return null;
        }

        return new BlockPos(antData.getInt(CARRY_STAND_X), antData.getInt(CARRY_STAND_Y), antData.getInt(CARRY_STAND_Z));
    }

    private static void placeCarriedBlockAt(ServerLevel level, CompoundTag antData, BlockPos targetPos) {
        String carryBlockName = antData.getString(CARRY_BLOCK);
        Block carryBlock = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse(carryBlockName));
        BlockState placeState = carryBlock != null ? carryBlock.defaultBlockState() : Blocks.DIRT.defaultBlockState();
        level.setBlock(targetPos, placeState, 3);

        antData.remove(CARRY_BLOCK);
        cleanupCarryTargets(antData);
    }

    private static void cleanupCarryTargets(CompoundTag antData) {
        antData.remove(CARRY_TO_X);
        antData.remove(CARRY_TO_Y);
        antData.remove(CARRY_TO_Z);
        antData.remove(CARRY_STAND_X);
        antData.remove(CARRY_STAND_Y);
        antData.remove(CARRY_STAND_Z);
    }

    private static Direction normalizeDirection(Direction direction) {
        if (direction == null || direction.getAxis().isVertical()) {
            return Direction.NORTH;
        }
        return direction;
    }

    private static Direction directionFromData(CompoundTag antData) {
        return normalizeDirection(Direction.byName(antData.getString(DIRECTION)));
    }

    private static int randomDirectionSteps(ServerLevel level) {
        return MIN_DIRECTION_STEPS + level.getRandom().nextInt(MAX_DIRECTION_STEPS - MIN_DIRECTION_STEPS + 1);
    }

    private static Direction randomHorizontalDirection(ServerLevel level, Direction currentDirection) {
        Direction chosen = currentDirection;
        for (int attempt = 0; attempt < 8; attempt++) {
            chosen = HORIZONTAL_DIRECTIONS[level.getRandom().nextInt(HORIZONTAL_DIRECTIONS.length)];
            if (chosen != currentDirection.getOpposite()) {
                break;
            }
        }
        return chosen;
    }

    private static BlockPos getHead(CompoundTag antData) {
        return new BlockPos(antData.getInt(HEAD_X), antData.getInt(HEAD_Y), antData.getInt(HEAD_Z));
    }

    private static void setHead(CompoundTag antData, BlockPos head) {
        antData.putInt(HEAD_X, head.getX());
        antData.putInt(HEAD_Y, head.getY());
        antData.putInt(HEAD_Z, head.getZ());
    }

    private static BlockPos getAnchor(CompoundTag antData) {
        return new BlockPos(antData.getInt(ANCHOR_X), antData.getInt(ANCHOR_Y), antData.getInt(ANCHOR_Z));
    }

    private static void positionAnt(Bee ant, BlockPos head, Direction direction) {
        BlockPos[] slice = slicePositions(head, direction);
        double centerX = (slice[0].getX() + slice[1].getX()) / 2.0D + 0.5D - direction.getStepX() * 0.35D;
        double centerY = slice[0].getY() + 0.2D;
        double centerZ = (slice[0].getZ() + slice[1].getZ()) / 2.0D + 0.5D - direction.getStepZ() * 0.35D;

        ant.moveTo(centerX, centerY, centerZ, direction.toYRot(), 0.0F);
        ant.setYHeadRot(direction.toYRot());
        ant.setYBodyRot(direction.toYRot());
    }

    private static void ensureHiveChamber(ServerLevel level, BlockPos hiveOrigin, Direction direction) {
        if (!isHiveChamber(level, hiveOrigin)) {
            for (int x = 0; x < 2; x++) {
                for (int y = 0; y < 2; y++) {
                    for (int z = 0; z < 2; z++) {
                        level.setBlock(hiveOrigin.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }

        // Carve a short entrance corridor in the initial direction.
        for (int step = 1; step <= 2; step++) {
            BlockPos corridor = hiveOrigin.relative(direction, step);
            level.setBlock(corridor, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(corridor.above(), Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static boolean isHiveChamber(ServerLevel level, BlockPos hiveOrigin) {
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                for (int z = 0; z < 2; z++) {
                    if (!level.getBlockState(hiveOrigin.offset(x, y, z)).isAir()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
