package com.example.examplemod;

import com.google.common.collect.Lists;
import com.mojang.logging.LogUtils;


import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.TimeUtil;
import net.minecraft.util.VisibleForDebug;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.ResetUniversalAngerTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.AirAndWaterRandomPos;
import net.minecraft.world.entity.ai.util.AirRandomPos;
import net.minecraft.world.entity.ai.util.HoverRandomPos;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;


public class Ant extends Animal implements NeutralMob, FlyingAnimal {
    
    
    // Directly reference a slf4j logger
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final float FLAP_DEGREES_PER_TICK = 120.32113F;
    public static final int TICKS_PER_FLAP = Mth.ceil(1.4959966F);
    private static final EntityDataAccessor<Byte> DATA_FLAGS_ID = SynchedEntityData.defineId(Ant.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_REMAINING_ANGER_TIME = SynchedEntityData.defineId(Ant.class, EntityDataSerializers.INT);
    private static final int FLAG_ROLL = 2;
    private static final int FLAG_HAS_STUNG = 4;
    private static final int FLAG_HAS_FOOD = 8;
    private static final int STING_DEATH_COUNTDOWN = 1200;
    private static final int TICKS_BEFORE_GOING_TO_KNOWN_FLOWER = 2400;
    private static final int TICKS_WITHOUT_NECTAR_BEFORE_GOING_HOME = 3600;
    private static final int MIN_ATTACK_DIST = 4;
    private static final int MAX_CROPS_GROWABLE = 10;
    private static final int POISON_SECONDS_NORMAL = 10;
    private static final int POISON_SECONDS_HARD = 18;
    private static final int TOO_FAR_DISTANCE = 32;
    private static final int HIVE_CLOSE_ENOUGH_DISTANCE = 2;
    private static final int PATHFIND_TO_HIVE_WHEN_CLOSER_THAN = 16;
    private static final int HIVE_SEARCH_DISTANCE = 20;
    public static final String TAG_CROPS_GROWN_SINCE_POLLINATION = "CropsGrownSincePollination";
    public static final String TAG_CANNOT_ENTER_HIVE_TICKS = "CannotEnterHiveTicks";
    public static final String TAG_TICKS_SINCE_POLLINATION = "TicksSincePollination";
    public static final String TAG_HAS_STUNG = "HasStung";
    public static final String TAG_HAS_FOOD = "HasFood";
    private static final String TAG_HAS_NECTAR_LEGACY = "HasNectar";
    public static final String TAG_FLOWER_POS = "flower_pos";
    public static final String TAG_TUNNEL_POS = "tunnel_pos";
    public static final String TAG_HIVE_POS = "hive_pos";
    private static final UniformInt PERSISTENT_ANGER_TIME = TimeUtil.rangeOfSeconds(20, 39);
    @Nullable
    private UUID persistentAngerTarget;
    private float rollAmount;
    private float rollAmountO;
    private int timeSinceSting;
    int ticksWithoutNectarSinceExitingHive;
    private int stayOutOfHiveCountdown = 0;
    private int numCropsGrownSincePollination;
    private static final int COOLDOWN_BEFORE_LOCATING_NEW_HIVE = 200;
    int remainingCooldownBeforeLocatingNewHive = 10;
    private static final int COOLDOWN_BEFORE_LOCATING_NEW_FLOWER = 200;
    int remainingCooldownBeforeLocatingNewFlower = Mth.nextInt(this.random, 20, 60);
    @Nullable
    BlockPos savedFlowerPos;
    @Nullable
    BlockPos savedTunnelPos;
    @Nullable
    BlockPos hivePos;
    //AntPollinateGoal antPollinateGoal;
    DigTunnelGoal digTunnelGoal;
    AntGoToHiveGoal goToHiveGoal;
    private AntGoToKnownDigGoal goToKnownDigGoal;
    private int underWaterTicks;
    private int footstepPheromoneCooldown;
    private int trailPheromoneCooldown;
    private int alertPheromoneCooldown;

    private enum PheromoneType {
        FOOTSTEP(ParticleTypes.WAX_ON, 4, 7),
        TRAIL(ParticleTypes.COMPOSTER, 3, 10),
        ALERT(ParticleTypes.ANGRY_VILLAGER, 6, 6);

        final ParticleOptions particle;
        final int count;
        final int cooldown;

        PheromoneType(ParticleOptions pParticle, int pCount, int pCooldown) {
            this.particle = pParticle;
            this.count = pCount;
            this.cooldown = pCooldown;
        }
    }

    public Ant(EntityType<? extends Ant> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        this.lookControl = new AntLookControl(this);
        this.setPathfindingMalus(PathType.DANGER_FIRE, -1.0F);
        this.setPathfindingMalus(PathType.WATER, -1.0F);
        this.setPathfindingMalus(PathType.WATER_BORDER, 16.0F);
        this.setPathfindingMalus(PathType.COCOA, -1.0F);
        this.setPathfindingMalus(PathType.FENCE, -1.0F);
    }

    public static Ant spawnAntAt(ServerLevel pLevel, ServerPlayer pPlayer, BlockPos pPos, Direction pFacing) {
        Ant ant = ModEntityTypes.ANT.get().create(pLevel);
        if (ant != null) {
            ant.moveTo((double)pPos.getX() + 0.5, (double)pPos.getY(), (double)pPos.getZ() + 0.5,
             pFacing.toYRot(), 0.0F);
            pLevel.addFreshEntity(ant);
        }
        LOGGER.info("Ant spawned at {}", pPos);
        return ant;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder pBuilder) {
        super.defineSynchedData(pBuilder);
        pBuilder.define(DATA_FLAGS_ID, (byte)0);
        pBuilder.define(DATA_REMAINING_ANGER_TIME, 0);
    }

    @Override
    public float getWalkTargetValue(BlockPos pPos, LevelReader pLevel) {
        return pLevel.getBlockState(pPos).isAir() ? 10.0F : 0.0F;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new AntAttackGoal(this, 1.4F, true));
        this.goalSelector.addGoal(1, new AntEnterHiveGoal());
        this.goalSelector.addGoal(3, new TemptGoal(this, 1.25, p_328635_ -> p_328635_.is(ItemTags.BEE_FOOD), false));
        
        this.goalSelector.addGoal(4, new AntLocateHiveGoal());
        this.digTunnelGoal = new DigTunnelGoal();
        this.goalSelector.addGoal(5, this.digTunnelGoal);
        this.goToHiveGoal = new AntGoToHiveGoal();
        this.goalSelector.addGoal(6, this.goToHiveGoal);
        this.goToKnownDigGoal = new AntGoToKnownDigGoal();
        this.goalSelector.addGoal(7, this.goToKnownDigGoal);
        this.goalSelector.addGoal(8, new AntWanderGoal());
        this.goalSelector.addGoal(9, new FloatGoal(this));
        this.targetSelector.addGoal(1, new AntHurtByOtherGoal(this).setAlertOthers(new Class[0]));
        this.targetSelector.addGoal(2, new AntBecomeAngryTargetGoal(this));
        this.targetSelector.addGoal(3, new AntFoodTargetGoal(this));
        this.targetSelector.addGoal(4, new ResetUniversalAngerTargetGoal<>(this, true));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag pCompound) {
        super.addAdditionalSaveData(pCompound);
        if (this.hasHive()) {
            pCompound.put("hive_pos", NbtUtils.writeBlockPos(this.getHivePos()));
        }

        if (this.hasSavedFlowerPos()) {
            pCompound.put("flower_pos", NbtUtils.writeBlockPos(this.getSavedFlowerPos()));
        }

        if (this.hasSavedTunnelPos()) {
            pCompound.put(TAG_TUNNEL_POS, NbtUtils.writeBlockPos(this.getSavedTunnelPos()));
        }

        pCompound.putBoolean(TAG_HAS_FOOD, this.hasFood());
        pCompound.putBoolean("HasStung", this.hasStung());
        pCompound.putInt("TicksSincePollination", this.ticksWithoutNectarSinceExitingHive);
        pCompound.putInt("CannotEnterHiveTicks", this.stayOutOfHiveCountdown);
        pCompound.putInt("CropsGrownSincePollination", this.numCropsGrownSincePollination);
        this.addPersistentAngerSaveData(pCompound);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag pCompound) {
        this.hivePos = NbtUtils.readBlockPos(pCompound, "hive_pos").orElse(null);
        this.savedFlowerPos = NbtUtils.readBlockPos(pCompound, "flower_pos").orElse(null);
        this.savedTunnelPos = NbtUtils.readBlockPos(pCompound, TAG_TUNNEL_POS).orElse(null);
        super.readAdditionalSaveData(pCompound);
        this.setHasFood(pCompound.contains(TAG_HAS_FOOD) ? pCompound.getBoolean(TAG_HAS_FOOD) : pCompound.getBoolean(TAG_HAS_NECTAR_LEGACY));
        this.setHasStung(pCompound.getBoolean("HasStung"));
        this.ticksWithoutNectarSinceExitingHive = pCompound.getInt("TicksSincePollination");
        this.stayOutOfHiveCountdown = pCompound.getInt("CannotEnterHiveTicks");
        this.numCropsGrownSincePollination = pCompound.getInt("CropsGrownSincePollination");
        this.readPersistentAngerSaveData(this.level(), pCompound);
    }

    @Override
    public boolean doHurtTarget(Entity pEntity) {
        boolean preyTarget = this.isFoodSourceEntity(pEntity);
        DamageSource damagesource = preyTarget ? this.damageSources().mobAttack(this) : this.damageSources().sting(this);
        boolean flag = pEntity.hurt(damagesource, (float)((int)this.getAttributeValue(Attributes.ATTACK_DAMAGE)));
        if (flag) {
            if (this.level() instanceof ServerLevel serverlevel) {
                EnchantmentHelper.doPostAttackEffects(serverlevel, pEntity, damagesource);
            }

            if (preyTarget) {
                if (pEntity instanceof LivingEntity prey && !prey.isAlive()) {
                    this.setHasFood(true);
                    this.setTarget(null);
                    this.navigation.stop();
                    this.layPheromone(PheromoneType.TRAIL);
                }

                return true;
            }

            if (pEntity instanceof LivingEntity livingentity) {
                livingentity.setStingerCount(livingentity.getStingerCount() + 1);
                int i = 0;
                if (this.level().getDifficulty() == Difficulty.NORMAL) {
                    i = 10;
                } else if (this.level().getDifficulty() == Difficulty.HARD) {
                    i = 18;
                }

                if (i > 0) {
                    livingentity.addEffect(new MobEffectInstance(MobEffects.POISON, i * 20, 0), this);
                }
            }

            this.setHasStung(true);
            this.stopBeingAngry();
            this.layPheromone(PheromoneType.ALERT);
            this.playSound(SoundEvents.BEE_STING, 1.0F, 1.0F);
        }

        return flag;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.hasFood() && this.random.nextFloat() < 0.07F) {
            LOGGER.debug("Laying food trail at position {}", this.blockPosition());
            for (int i = 0; i < this.random.nextInt(2) + 1; i++) {
                this.spawnFluidParticle(
                    this.level(),
                    this.getX() - 0.3F,
                    this.getX() + 0.3F,
                    this.getZ() - 0.3F,
                    this.getZ() + 0.3F,
                    this.getY(0.5),
                    ParticleTypes.COMPOSTER
                );
            }
        }

        this.updateRollAmount();
    }

    private void spawnFluidParticle(Level pLevel, double pStartX, double pEndX, double pStartZ, double pEndZ, double pPosY, ParticleOptions pParticleOption) {
        pLevel.addParticle(
            pParticleOption,
            Mth.lerp(pLevel.random.nextDouble(), pStartX, pEndX),
            pPosY,
            Mth.lerp(pLevel.random.nextDouble(), pStartZ, pEndZ),
            0.0,
            0.0,
            0.0
        );
    }

    void pathfindRandomlyTowards(BlockPos pPos) {
        Vec3 vec3 = Vec3.atBottomCenterOf(pPos);
        int i = 0;
        BlockPos blockpos = this.blockPosition();
        int j = (int)vec3.y - blockpos.getY();
        if (j > 2) {
            i = 4;
        } else if (j < -2) {
            i = -4;
        }

        int k = 6;
        int l = 8;
        int i1 = blockpos.distManhattan(pPos);
        if (i1 < 15) {
            k = i1 / 2;
            l = i1 / 2;
        }

        Vec3 vec31 = AirRandomPos.getPosTowards(this, k, l, i, vec3, (float) (Math.PI / 10));
        if (vec31 != null) {
            this.navigation.setMaxVisitedNodesMultiplier(0.5F);
            this.navigation.moveTo(vec31.x, vec31.y, vec31.z, 1.0);
        }
    }

    @Nullable
    public BlockPos getSavedFlowerPos() {
        return this.savedFlowerPos;
    }

    public boolean hasSavedFlowerPos() {
        return this.savedFlowerPos != null;
    }

    public void setSavedFlowerPos(BlockPos pSavedFlowerPos) {
        LOGGER.debug("Updating 'saved flower position' to {}", pSavedFlowerPos);
        this.savedFlowerPos = pSavedFlowerPos;
    }

    @Nullable
    public BlockPos getSavedTunnelPos() {
        return this.savedTunnelPos;
    }

    public boolean hasSavedTunnelPos() {
        return this.savedTunnelPos != null;
    }

    public void setSavedTunnelPos(BlockPos pSavedTunnelPos) {
        LOGGER.debug("Updating 'saved tunnel position' to {}", pSavedTunnelPos);
        this.savedTunnelPos = pSavedTunnelPos;
    }

    @VisibleForDebug
    public int getTravellingTicks() {
        return Math.max(this.goToHiveGoal.travellingTicks, this.goToKnownDigGoal.travellingTicks);
    }

    @VisibleForDebug
    public List<BlockPos> getBlacklistedHives() {
        return this.goToHiveGoal.blacklistedTargets;
    }

    private boolean isTiredOfLookingForNectar() {
        // if the ant has been looking for nectar for more than 3 minutes, it should give up and go back to the hive
        return this.ticksWithoutNectarSinceExitingHive > 3600;
    }

    boolean wantsToEnterHive() {
        if (this.stayOutOfHiveCountdown <= 0 && !this.digTunnelGoal.isTunneling() && !this.hasStung() && this.getTarget() == null) {
            boolean flag = this.isTiredOfLookingForNectar() || this.level().isRaining() || this.level().isNight() || this.hasFood();
            LOGGER.debug("wantsToEnterHive = {}", flag && !this.isHiveNearFire());
            return flag && !this.isHiveNearFire();
        } else {
            LOGGER.debug("wantsToEnterHive = {}", false);
            return false;
        }
    }

    public void setStayOutOfHiveCountdown(int pStayOutOfHiveCountdown) {
        LOGGER.debug("Updating 'stay out of hive countdown' to {}", pStayOutOfHiveCountdown);
        this.stayOutOfHiveCountdown = pStayOutOfHiveCountdown;
    }

    public float getRollAmount(float pPartialTick) {
        return Mth.lerp(pPartialTick, this.rollAmountO, this.rollAmount);
    }

    private void updateRollAmount() {
        this.rollAmountO = this.rollAmount;
        if (this.isRolling()) {
            this.rollAmount = Math.min(1.0F, this.rollAmount + 0.2F);
        } else {
            this.rollAmount = Math.max(0.0F, this.rollAmount - 0.24F);
        }
    }

    @Override
    protected void customServerAiStep() {
        boolean flag = this.hasStung();
        if (this.isInWaterOrBubble()) {
            this.underWaterTicks++;
        } else {
            this.underWaterTicks = 0;
        }

        if (this.underWaterTicks > 20) {
            this.hurt(this.damageSources().drown(), 1.0F);
        }

        if (flag) {
            this.timeSinceSting++;
            if (this.timeSinceSting % 5 == 0 && this.random.nextInt(Mth.clamp(1200 - this.timeSinceSting, 1, 1200)) == 0) {
                this.hurt(this.damageSources().generic(), this.getHealth());
            }
        }

        if (!this.hasFood()) {
            this.ticksWithoutNectarSinceExitingHive++;
        }

        if (!this.level().isClientSide) {
            this.updatePersistentAnger((ServerLevel)this.level(), false);
        }
    }

    public void resetTicksWithoutNectarSinceExitingHive() {
        this.ticksWithoutNectarSinceExitingHive = 0;
    }

    private boolean isHiveNearFire() {
        if (this.hivePos == null) {
            return false;
        } else {
            BlockEntity blockentity = this.level().getBlockEntity(this.hivePos);
            return blockentity instanceof BeehiveBlockEntity && ((BeehiveBlockEntity)blockentity).isFireNearby();
        }
    }

    @Override
    public int getRemainingPersistentAngerTime() {
        return this.entityData.get(DATA_REMAINING_ANGER_TIME);
    }

    @Override
    public void setRemainingPersistentAngerTime(int pTime) {
        this.entityData.set(DATA_REMAINING_ANGER_TIME, pTime);
    }

    @Nullable
    @Override
    public UUID getPersistentAngerTarget() {
        return this.persistentAngerTarget;
    }

    @Override
    public void setPersistentAngerTarget(@Nullable UUID pTarget) {
        this.persistentAngerTarget = pTarget;
    }

    @Override
    public void startPersistentAngerTimer() {
        this.setRemainingPersistentAngerTime(PERSISTENT_ANGER_TIME.sample(this.random));
    }

    private boolean doesHiveHaveSpace(BlockPos pHivePos) {
        // BlockEntity blockentity = this.level().getBlockEntity(pHivePos);
        // return blockentity instanceof BeehiveBlockEntity ? !((BeehiveBlockEntity)blockentity).isFull() : false;
        return true;
    }

    @VisibleForDebug
    public boolean hasHive() {
        return this.hivePos != null;
    }

    @Nullable
    @VisibleForDebug
    public BlockPos getHivePos() {
        return this.hivePos;
    }

    @VisibleForDebug
    public GoalSelector getGoalSelector() {
        return this.goalSelector;
    }

    @Override
    protected void sendDebugPackets() {
        super.sendDebugPackets();
        // DebugPackets.sendBeeInfo(this);
    }

    int getCropsGrownSincePollination() {
        return this.numCropsGrownSincePollination;
    }

    private void resetNumCropsGrownSincePollination() {
        this.numCropsGrownSincePollination = 0;
    }

    void incrementNumCropsGrownSincePollination() {
        this.numCropsGrownSincePollination++;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide) {
            if (this.stayOutOfHiveCountdown > 0) {
                LOGGER.debug("stayOutOfHiveCountdown {}", this.stayOutOfHiveCountdown);
                this.stayOutOfHiveCountdown--;
            }

            if (this.remainingCooldownBeforeLocatingNewHive > 0) {
                //LOGGER.debug("remainingCooldownBeforeLocatingNewHive {}", this.remainingCooldownBeforeLocatingNewHive);
                this.remainingCooldownBeforeLocatingNewHive--;
            }

            if (this.remainingCooldownBeforeLocatingNewFlower > 0) {
                LOGGER.debug("remainingCooldownBeforeLocatingNewFlower {}", this.remainingCooldownBeforeLocatingNewFlower);
                this.remainingCooldownBeforeLocatingNewFlower--;
            }

            boolean flag = this.isAngry() && !this.hasStung() && this.getTarget() != null && this.getTarget().distanceToSqr(this) < 4.0;
            this.setRolling(flag);
            if (this.tickCount % 20 == 0 && !this.isHiveValid()) {
                this.hivePos = null;
            }

            this.tickPheromoneCooldowns();
            if (this.onGround() && this.getDeltaMovement().horizontalDistanceSqr() > 2.5E-4 && this.tickCount % 6 == 0) {
                this.layPheromone(PheromoneType.FOOTSTEP);
            }

            if (this.hasFood() && this.hasHive() && this.tickCount % 10 == 0) {
                this.layPheromone(PheromoneType.TRAIL);
            }

            if (this.isAngry() && this.tickCount % 8 == 0) {
                this.layPheromone(PheromoneType.ALERT);
            }
        }
    }

    boolean isHiveValid() {
        if (!this.hasHive()) {
            return false;
        } else if (this.isTooFarAway(this.hivePos)) {
            return false;
        } else {
            BlockEntity blockentity = this.level().getBlockEntity(this.hivePos);
            return blockentity instanceof BeehiveBlockEntity;
        }
    }

    public boolean hasFood() {
        return this.getFlag(FLAG_HAS_FOOD);
    }

    void setHasFood(boolean pHasFood) {
        // LOGGER.debug("Setting has food to {}", pHasFood);
        if (pHasFood) {
            this.resetTicksWithoutNectarSinceExitingHive();
        }

        this.setFlag(FLAG_HAS_FOOD, pHasFood);
    }

    public boolean hasStung() {
        return this.getFlag(4);
    }

    private void setHasStung(boolean pHasStung) {
        this.setFlag(4, pHasStung);
    }

    private boolean isRolling() {
        return this.getFlag(2);
    }

    private void setRolling(boolean pIsRolling) {
        this.setFlag(2, pIsRolling);
    }

    boolean isTooFarAway(BlockPos pPos) {
        return !this.closerThan(pPos, 32);
    }

    private void setFlag(int pFlagId, boolean pValue) {
        if (pValue) {
            this.entityData.set(DATA_FLAGS_ID, (byte)(this.entityData.get(DATA_FLAGS_ID) | pFlagId));
        } else {
            this.entityData.set(DATA_FLAGS_ID, (byte)(this.entityData.get(DATA_FLAGS_ID) & ~pFlagId));
        }
    }

    private boolean getFlag(int pFlagId) {
        return (this.entityData.get(DATA_FLAGS_ID) & pFlagId) != 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 10.0)
            .add(Attributes.FLYING_SPEED, 0.6F)
            .add(Attributes.MOVEMENT_SPEED, 0.3F)
            .add(Attributes.ATTACK_DAMAGE, 2.0)
            .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected PathNavigation createNavigation(Level pLevel) {
        FlyingPathNavigation flyingpathnavigation = new FlyingPathNavigation(this, pLevel) {
            @Override
            public boolean isStableDestination(BlockPos p_27947_) {
                return !this.level.getBlockState(p_27947_.below()).isAir();
            }

            @Override
            public void tick() {
                if (!Ant.this.digTunnelGoal.isTunneling()) {
                    super.tick();
                }
            }
        };
        flyingpathnavigation.setCanOpenDoors(false);
        flyingpathnavigation.setCanFloat(false);
        flyingpathnavigation.setCanPassDoors(true);
        return flyingpathnavigation;
    }

    @Override
    public boolean isFood(ItemStack pStack) {
        return pStack.is(ItemTags.BEE_FOOD);
    }

    boolean isFlowerValid(BlockPos pPos) {
        return this.level().isLoaded(pPos) && this.level().getBlockState(pPos).is(BlockTags.FLOWERS);
    }

    boolean isTunnelValid(BlockPos pPos) {
        return this.level().isLoaded(pPos) && this.level().getBlockState(pPos).is(BlockTags.DIRT);
    }

    @Override
    protected void playStepSound(BlockPos pPos, BlockState pBlock) {
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource pDamageSource) {
        return SoundEvents.BEE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEE_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    @Nullable
    public AgeableMob getBreedOffspring(ServerLevel pLevel, AgeableMob pOtherParent) {
        return ModEntityTypes.ANT.get().create(pLevel);
    }

    @Override
    protected void checkFallDamage(double pY, boolean pOnGround, BlockState pState, BlockPos pPos) {
    }

    @Override
    public boolean isFlapping() {
        return this.isFlying() && this.tickCount % TICKS_PER_FLAP == 0;
    }

    @Override
    public boolean isFlying() {
        return !this.onGround();
    }

    public void dropOffFood() {
        this.setHasFood(false);
        this.resetNumCropsGrownSincePollination();
    }

    @Override
    public boolean hurt(DamageSource pSource, float pAmount) {
        if (this.isInvulnerableTo(pSource)) {
            return false;
        } else {
            if (!this.level().isClientSide) {
                
                LOGGER.debug("Hurt {}", pAmount);
                this.digTunnelGoal.stopTunneling();
                this.layPheromone(PheromoneType.ALERT);
                if (pSource.getEntity() instanceof LivingEntity livingentity) {
                    this.alertNearbyAnts(livingentity);
                }
            }

            return super.hurt(pSource, pAmount);
        }
    }

    @Override
    public Vec3 getLeashOffset() {
        return new Vec3(0.0, (double)(0.5F * this.getEyeHeight()), (double)(this.getBbWidth() * 0.2F));
    }

    @Deprecated // FORGE: use jumpInFluid instead
    protected void jumpInLiquid(TagKey<Fluid> pFluidTag) {
        this.jumpInLiquidInternal();
    }

    private void jumpInLiquidInternal() {
        this.setDeltaMovement(this.getDeltaMovement().add(0.0D, 0.01D, 0.0D));
    }

    @Override
    public void jumpInFluid(net.minecraftforge.fluids.FluidType type) {
        this.jumpInLiquidInternal();
    }

    boolean closerThan(BlockPos pPos, int pDistance) {
        return pPos.closerThan(this.blockPosition(), (double)pDistance);
    }

    public void setHivePos(BlockPos pHivePos) {
        LOGGER.debug("Set hive at position {}", pHivePos);
        this.hivePos = pHivePos;
    }

    private boolean isFoodSourceEntity(@Nullable Entity pEntity) {
        if (!(pEntity instanceof Animal animal) || pEntity instanceof Ant || pEntity instanceof Bee) {
            return false;
        }
        return animal instanceof Cow || animal instanceof Chicken || animal instanceof Pig || animal instanceof Sheep || animal instanceof Rabbit;
    }

    private void tickPheromoneCooldowns() {
        if (this.footstepPheromoneCooldown > 0) {
            this.footstepPheromoneCooldown--;
        }

        if (this.trailPheromoneCooldown > 0) {
            this.trailPheromoneCooldown--;
        }

        if (this.alertPheromoneCooldown > 0) {
            this.alertPheromoneCooldown--;
        }
    }

    private boolean canEmitPheromone(PheromoneType pType) {
        return switch (pType) {
            case FOOTSTEP -> this.footstepPheromoneCooldown <= 0;
            case TRAIL -> this.trailPheromoneCooldown <= 0;
            case ALERT -> this.alertPheromoneCooldown <= 0;
        };
    }

    private void markPheromoneEmitted(PheromoneType pType) {
        switch (pType) {
            case FOOTSTEP -> this.footstepPheromoneCooldown = pType.cooldown;
            case TRAIL -> this.trailPheromoneCooldown = pType.cooldown;
            case ALERT -> this.alertPheromoneCooldown = pType.cooldown;
        }
    }

    private void layPheromone(PheromoneType pType) {
        if (!(this.level() instanceof ServerLevel serverlevel) || !this.canEmitPheromone(pType)) {
            return;
        }

        this.markPheromoneEmitted(pType);
        serverlevel.sendParticles(
            pType.particle,
            this.getX(),
            this.getY(0.1),
            this.getZ(),
            pType.count,
            0.15,
            0.05,
            0.15,
            0.01
        );
    }

    private void alertNearbyAnts(@Nullable LivingEntity pThreat) {
        if (!(this.level() instanceof ServerLevel serverlevel) || pThreat == null) {
            return;
        }

        List<Ant> ants = serverlevel.getEntitiesOfClass(Ant.class, this.getBoundingBox().inflate(10.0));
        for (Ant ant : ants) {
            if (ant != this && ant.getTarget() == null && ant.hasLineOfSight(pThreat)) {
                ant.setTarget(pThreat);
                ant.layPheromone(PheromoneType.ALERT);
            }
        }
    }

    private void createEggFromDeliveredFood() {
        if (!(this.level() instanceof ServerLevel serverlevel) || this.hivePos == null) {
            return;
        }

        Ant hatchling = ModEntityTypes.ANT.get().create(serverlevel);
        if (hatchling == null) {
            return;
        }

        BlockPos spawnPos = this.hivePos.above();
        hatchling.moveTo(
            (double)spawnPos.getX() + 0.5,
            (double)spawnPos.getY(),
            (double)spawnPos.getZ() + 0.5,
            this.getYRot(),
            0.0F
        );
        hatchling.setAge(-24000);
        hatchling.setHivePos(this.hivePos);
        serverlevel.addFreshEntity(hatchling);
        this.playSound(SoundEvents.TURTLE_LAY_EGG, 0.8F, 1.2F);
        serverlevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY(0.3), this.getZ(), 6, 0.2, 0.15, 0.2, 0.01);
    }

    abstract class BaseAntGoal extends Goal {
        public abstract boolean canAntUse();

        public abstract boolean canAntContinueToUse();

        @Override
        public boolean canUse() {
            return this.canAntUse() && !Ant.this.isAngry();
        }

        @Override
        public boolean canContinueToUse() {
            return this.canAntContinueToUse() && !Ant.this.isAngry();
        }
    }

    class AntAttackGoal extends MeleeAttackGoal {
        AntAttackGoal(final PathfinderMob pMob, final double pSpeedModifier, final boolean pFollowingTargetEvenIfNotSeen) {
            super(pMob, pSpeedModifier, pFollowingTargetEvenIfNotSeen);
        }

        @Override
        public boolean canUse() {
            LivingEntity livingentity = Ant.this.getTarget();
            return super.canUse() && !Ant.this.hasStung() && livingentity != null && (Ant.this.isAngry() || Ant.this.isFoodSourceEntity(livingentity));
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity livingentity = Ant.this.getTarget();
            return super.canContinueToUse() && !Ant.this.hasStung() && livingentity != null && (Ant.this.isAngry() || Ant.this.isFoodSourceEntity(livingentity));
        }
    }

    class AntFoodTargetGoal extends NearestAttackableTargetGoal<Animal> {
        AntFoodTargetGoal(Ant pMob) {
            super(pMob, Animal.class, 10, true, false, pMob::isFoodSourceEntity);
        }

        @Override
        public boolean canUse() {
            return !Ant.this.hasFood() && !Ant.this.hasStung() && !Ant.this.isAngry() && super.canUse();
        }
    }

    static class AntBecomeAngryTargetGoal extends NearestAttackableTargetGoal<Player> {
        AntBecomeAngryTargetGoal(Ant pMob) {
            super(pMob, Player.class, 10, true, false, pMob::isAngryAt);
        }

        @Override
        public boolean canUse() {
            return this.antCanTarget() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            boolean flag = this.antCanTarget();
            if (flag && this.mob.getTarget() != null) {
                return super.canContinueToUse();
            } else {
                this.targetMob = null;
                return false;
            }
        }

        private boolean antCanTarget() {
            Ant ant = (Ant)this.mob;
            return ant.isAngry() && !ant.hasStung();
        }
    }

    class AntEnterHiveGoal extends BaseAntGoal {
        @Override
        public boolean canAntUse() {
            if (Ant.this.hasHive()
                && Ant.this.wantsToEnterHive()
                && Ant.this.hivePos.closerToCenterThan(Ant.this.position(), 2.0)
                && Ant.this.level().getBlockEntity(Ant.this.hivePos) instanceof BeehiveBlockEntity beehiveblockentity) {
                if (!beehiveblockentity.isFull()) {
                    return true;
                }

                Ant.this.hivePos = null;
            }

            return false;
        }

        @Override
        public boolean canAntContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            if (Ant.this.level().getBlockEntity(Ant.this.hivePos) instanceof BeehiveBlockEntity beehiveblockentity) {
                if (Ant.this.hasFood()) {
                    Ant.this.setHasFood(false);
                    Ant.this.createEggFromDeliveredFood();
                }

                beehiveblockentity.addOccupant(Ant.this);
            }
        }
    }

    @VisibleForDebug
    public class AntGoToHiveGoal extends BaseAntGoal {
        public static final int MAX_TRAVELLING_TICKS = 600;
        int travellingTicks = Ant.this.level().random.nextInt(10);
        private static final int MAX_BLACKLISTED_TARGETS = 3;
        final List<BlockPos> blacklistedTargets = Lists.newArrayList();
        @Nullable
        private Path lastPath;
        private static final int TICKS_BEFORE_HIVE_DROP = 60;
        private int ticksStuck;

        AntGoToHiveGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canAntUse() {
            return Ant.this.hivePos != null
                && !Ant.this.hasRestriction()
                && Ant.this.wantsToEnterHive()
                && !this.hasReachedTarget(Ant.this.hivePos)
                && Ant.this.level().getBlockState(Ant.this.hivePos).is(BlockTags.BEEHIVES);
        }

        @Override
        public boolean canAntContinueToUse() {
            return this.canAntUse();
        }

        @Override
        public void start() {
            this.travellingTicks = 0;
            this.ticksStuck = 0;
            super.start();
        }

        @Override
        public void stop() {
            this.travellingTicks = 0;
            this.ticksStuck = 0;
            Ant.this.navigation.stop();
            Ant.this.navigation.resetMaxVisitedNodesMultiplier();
        }

        @Override
        public void tick() {
            if (Ant.this.hivePos != null) {
                this.travellingTicks++;
                if (this.travellingTicks > this.adjustedTickDelay(600)) {
                    this.dropAndBlacklistHive();
                } else if (!Ant.this.navigation.isInProgress()) {
                    if (!Ant.this.closerThan(Ant.this.hivePos, 16)) {
                        if (Ant.this.isTooFarAway(Ant.this.hivePos)) {
                            
                            LOGGER.debug("Dropping hive {}", Ant.this.hivePos);
                            this.dropHive();
                        } else {
                            LOGGER.debug("Fly randomly to {}", Ant.this.hivePos);
                            Ant.this.pathfindRandomlyTowards(Ant.this.hivePos);
                        }
                    } else {
                        
                        LOGGER.debug("Farther than 16 to {}. Flying directly towards hive.", Ant.this.hivePos);
                        boolean flag = this.pathfindDirectlyTowards(Ant.this.hivePos);
                        if (!flag) {
                            this.dropAndBlacklistHive();
                        } else if (this.lastPath != null && Ant.this.navigation.getPath().sameAs(this.lastPath)) {
                            this.ticksStuck++;
                            if (this.ticksStuck > 60) {
                                this.dropHive();
                                this.ticksStuck = 0;
                            }
                        } else {
                            this.lastPath = Ant.this.navigation.getPath();
                        }
                    }
                }
            }
        }

        private boolean pathfindDirectlyTowards(BlockPos pPos) {
            Ant.this.navigation.setMaxVisitedNodesMultiplier(10.0F);
            Ant.this.navigation.moveTo((double)pPos.getX(), (double)pPos.getY(), (double)pPos.getZ(), 2, 1.0);
            return Ant.this.navigation.getPath() != null && Ant.this.navigation.getPath().canReach();
        }

        boolean isTargetBlacklisted(BlockPos pPos) {
            return this.blacklistedTargets.contains(pPos);
        }

        private void blacklistTarget(BlockPos pPos) {
            this.blacklistedTargets.add(pPos);

            while (this.blacklistedTargets.size() > 3) {
                this.blacklistedTargets.remove(0);
            }
        }

        void clearBlacklist() {
            this.blacklistedTargets.clear();
        }

        private void dropAndBlacklistHive() {
            if (Ant.this.hivePos != null) {
                this.blacklistTarget(Ant.this.hivePos);
            }

            this.dropHive();
        }

        private void dropHive() {
            Ant.this.hivePos = null;
            Ant.this.remainingCooldownBeforeLocatingNewHive = 200;
        }

        private boolean hasReachedTarget(BlockPos pPos) {
            if (Ant.this.closerThan(pPos, 2)) {
                return true;
            } else {
                Path path = Ant.this.navigation.getPath();
                return path != null && path.getTarget().equals(pPos) && path.canReach() && path.isDone();
            }
        }
    }

    public class AntGoToKnownDigGoal extends BaseAntGoal {
        private static final int MAX_TRAVELLING_TICKS = 600;
        int travellingTicks = Ant.this.level().random.nextInt(10);

        AntGoToKnownDigGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canAntUse() {
            
            return Ant.this.savedTunnelPos != null
                && !Ant.this.hasRestriction()
                && this.wantsToGoToKnownTunnel()
                && Ant.this.isTunnelValid(Ant.this.savedTunnelPos)
                && !Ant.this.closerThan(Ant.this.savedTunnelPos, 2);
        }

        @Override
        public boolean canAntContinueToUse() {
            return this.canAntUse();
        }

        @Override
        public void start() {
            this.travellingTicks = 0;
            super.start();
        }

        @Override
        public void stop() {
            this.travellingTicks = 0;
            Ant.this.navigation.stop();
            Ant.this.navigation.resetMaxVisitedNodesMultiplier();
        }

        @Override
        public void tick() {
            if (Ant.this.savedTunnelPos != null) {
                this.travellingTicks++;
                if (this.travellingTicks > this.adjustedTickDelay(600)) {
                    Ant.this.savedTunnelPos = null;
                } else if (!Ant.this.navigation.isInProgress()) {
                    if (Ant.this.isTooFarAway(Ant.this.savedTunnelPos)) {
                        Ant.this.savedTunnelPos = null;
                    } else {
                        Ant.this.pathfindRandomlyTowards(Ant.this.savedTunnelPos);
                    }
                }
            }
        }

        private boolean wantsToGoToKnownTunnel() {
            //
            return Ant.this.ticksWithoutNectarSinceExitingHive > 2400;
        }
    }

    class AntGrowCropGoal extends BaseAntGoal {
        static final int GROW_CHANCE = 30;

        @Override
        public boolean canAntUse() {
            if (Ant.this.getCropsGrownSincePollination() >= 10) {
                return false;
            } else {
                return Ant.this.random.nextFloat() < 0.3F ? false : Ant.this.hasFood() && Ant.this.isHiveValid();
            }
        }

        @Override
        public boolean canAntContinueToUse() {
            return this.canAntUse();
        }

        @Override
        public void tick() {
            if (Ant.this.random.nextInt(this.adjustedTickDelay(30)) == 0) {
                for (int i = 1; i <= 2; i++) {
                    BlockPos blockpos = Ant.this.blockPosition().below(i);
                    BlockState blockstate = Ant.this.level().getBlockState(blockpos);
                    Block block = blockstate.getBlock();
                    BlockState blockstate1 = null;
                    if (blockstate.is(BlockTags.BEE_GROWABLES)) {
                        if (block instanceof CropBlock) {
                            CropBlock cropblock = (CropBlock)block;
                            if (!cropblock.isMaxAge(blockstate)) {
                                blockstate1 = cropblock.getStateForAge(cropblock.getAge(blockstate) + 1);
                            }
                        } else if (block instanceof StemBlock) {
                            int k = blockstate.getValue(StemBlock.AGE);
                            if (k < 7) {
                                blockstate1 = blockstate.setValue(StemBlock.AGE, Integer.valueOf(k + 1));
                            }
                        } else if (blockstate.is(Blocks.SWEET_BERRY_BUSH)) {
                            int j = blockstate.getValue(SweetBerryBushBlock.AGE);
                            if (j < 3) {
                                blockstate1 = blockstate.setValue(SweetBerryBushBlock.AGE, Integer.valueOf(j + 1));
                            }
                        } else if (blockstate.is(Blocks.CAVE_VINES) || blockstate.is(Blocks.CAVE_VINES_PLANT)) {
                            ((BonemealableBlock)blockstate.getBlock()).performBonemeal((ServerLevel)Ant.this.level(), Ant.this.random, blockpos, blockstate);
                        }

                        if (blockstate1 != null) {
                            Ant.this.level().levelEvent(2011, blockpos, 15);
                            Ant.this.level().setBlockAndUpdate(blockpos, blockstate1);
                            Ant.this.incrementNumCropsGrownSincePollination();
                        }
                    }
                }
            }
        }
    }

    class AntHurtByOtherGoal extends HurtByTargetGoal {
        AntHurtByOtherGoal(final Ant pMob) {
            super(pMob);
        }

        @Override
        public boolean canContinueToUse() {
            return Ant.this.isAngry() && super.canContinueToUse();
        }

        @Override
        protected void alertOther(Mob pMob, LivingEntity pTarget) {
            if (pMob instanceof Ant && this.mob.hasLineOfSight(pTarget)) {
                pMob.setTarget(pTarget);
            }
        }
    }

    class AntLocateHiveGoal extends BaseAntGoal {
        @Override
        public boolean canAntUse() {
            return Ant.this.remainingCooldownBeforeLocatingNewHive == 0 && !Ant.this.hasHive() && Ant.this.wantsToEnterHive();
        }

        @Override
        public boolean canAntContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            Ant.this.remainingCooldownBeforeLocatingNewHive = 200;
            List<BlockPos> list = this.findNearbyHivesWithSpace();
            LOGGER.debug("Found {} nearby hives with space", list.size());
            if (!list.isEmpty()) {
                for (BlockPos blockpos : list) {
                    if (!Ant.this.goToHiveGoal.isTargetBlacklisted(blockpos)) {
                        
                        LOGGER.debug("Set hive location at {}", blockpos);
                        Ant.this.hivePos = blockpos;
                        return;
                    }
                }

                Ant.this.goToHiveGoal.clearBlacklist();
                Ant.this.hivePos = list.get(0);
            }
        }

        private List<BlockPos> findNearbyHivesWithSpace() {
            BlockPos blockpos = Ant.this.blockPosition();
            PoiManager poimanager = ((ServerLevel)Ant.this.level()).getPoiManager();
            Stream<PoiRecord> stream = poimanager.getInRange(p_218130_ -> p_218130_.is(PoiTypeTags.BEE_HOME), blockpos, 20, PoiManager.Occupancy.ANY);
            List<BlockPos> hives = stream.map(PoiRecord::getPos)
                .filter(Ant.this::doesHiveHaveSpace)
                .sorted(Comparator.comparingDouble(p_148811_ -> p_148811_.distSqr(blockpos)))
                .collect(Collectors.toList());
            LOGGER.debug("Nearby hives with space: {}", hives);
            return hives;

        }
    }

    class AntLookControl extends LookControl {
        AntLookControl(final Mob pMob) {
            super(pMob);
        }

        @Override
        public void tick() {
            if (!Ant.this.isAngry()) {
                super.tick();
            }
        }

        @Override
        protected boolean resetXRotOnTick() {
            return !Ant.this.digTunnelGoal.isTunneling();
        }
    }

    class AntPollinateGoal extends BaseAntGoal {
        private static final int MIN_POLLINATION_TICKS = 400;
        private static final int MIN_FIND_FLOWER_RETRY_COOLDOWN = 20;
        private static final int MAX_FIND_FLOWER_RETRY_COOLDOWN = 60;
        private final Predicate<BlockState> VALID_POLLINATION_BLOCKS = p_28074_ -> {
            if (p_28074_.hasProperty(BlockStateProperties.WATERLOGGED) && p_28074_.getValue(BlockStateProperties.WATERLOGGED)) {
                return false;
            } else if (p_28074_.is(BlockTags.FLOWERS)) {
                return p_28074_.is(Blocks.SUNFLOWER) ? p_28074_.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER : true;
            } else {
                return false;
            }
        };
        private static final double ARRIVAL_THRESHOLD = 0.1;
        private static final int POSITION_CHANGE_CHANCE = 25;
        private static final float SPEED_MODIFIER = 0.35F;
        private static final float HOVER_HEIGHT_WITHIN_FLOWER = 0.6F;
        private static final float HOVER_POS_OFFSET = 0.33333334F;
        private int successfulPollinatingTicks;
        private int lastSoundPlayedTick;
        private boolean pollinating;
        @Nullable
        private Vec3 hoverPos;
        private int pollinatingTicks;
        private static final int MAX_POLLINATING_TICKS = 600;

        AntPollinateGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canAntUse() {
            if (Ant.this.remainingCooldownBeforeLocatingNewFlower > 0) {
                return false;
            } else if (Ant.this.hasFood()) {
                return false;
            } else if (Ant.this.level().isRaining()) {
                return false;
            } else {
                Optional<BlockPos> optional = this.findNearbyFlower();
                if (optional.isPresent()) {
                    Ant.this.savedFlowerPos = optional.get();
                    Ant.this.navigation
                        .moveTo(
                            (double)Ant.this.savedFlowerPos.getX() + 0.5,
                            (double)Ant.this.savedFlowerPos.getY() + 0.5,
                            (double)Ant.this.savedFlowerPos.getZ() + 0.5,
                            1.2F
                        );
                    return true;
                } else {
                    Ant.this.remainingCooldownBeforeLocatingNewFlower = Mth.nextInt(Ant.this.random, 20, 60);
                    return false;
                }
            }
        }

        @Override
        public boolean canAntContinueToUse() {
            if (!this.pollinating) {
                return false;
            } else if (!Ant.this.hasSavedFlowerPos()) {
                return false;
            } else if (Ant.this.level().isRaining()) {
                return false;
            } else if (this.hasPollinatedLongEnough()) {
                return Ant.this.random.nextFloat() < 0.2F;
            } else if (Ant.this.tickCount % 20 == 0 && !Ant.this.isFlowerValid(Ant.this.savedFlowerPos)) {
                Ant.this.savedFlowerPos = null;
                return false;
            } else {
                return true;
            }
        }

        private boolean hasPollinatedLongEnough() {
            return this.successfulPollinatingTicks > 400;
        }

        boolean isPollinating() {
            return this.pollinating;
        }

        void stopPollinating() {
            this.pollinating = false;
        }

        @Override
        public void start() {
            this.successfulPollinatingTicks = 0;
            this.pollinatingTicks = 0;
            this.lastSoundPlayedTick = 0;
            this.pollinating = true;
            Ant.this.resetTicksWithoutNectarSinceExitingHive();
        }

        @Override
        public void stop() {
            if (this.hasPollinatedLongEnough()) {
                Ant.this.setHasFood(true);
            }

            this.pollinating = false;
            Ant.this.navigation.stop();
            Ant.this.remainingCooldownBeforeLocatingNewFlower = 200;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            this.pollinatingTicks++;
            if (this.pollinatingTicks > 600) {
                Ant.this.savedFlowerPos = null;
            } else {
                Vec3 vec3 = Vec3.atBottomCenterOf(Ant.this.savedFlowerPos).add(0.0, 0.6F, 0.0);
                if (vec3.distanceTo(Ant.this.position()) > 1.0) {
                    this.hoverPos = vec3;
                    this.setWantedPos();
                } else {
                    if (this.hoverPos == null) {
                        this.hoverPos = vec3;
                    }

                    boolean flag = Ant.this.position().distanceTo(this.hoverPos) <= 0.1;
                    boolean flag1 = true;
                    if (!flag && this.pollinatingTicks > 600) {
                        Ant.this.savedFlowerPos = null;
                    } else {
                        if (flag) {
                            boolean flag2 = Ant.this.random.nextInt(25) == 0;
                            if (flag2) {
                                this.hoverPos = new Vec3(vec3.x() + (double)this.getOffset(), vec3.y(), vec3.z() + (double)this.getOffset());
                                Ant.this.navigation.stop();
                            } else {
                                flag1 = false;
                            }

                            Ant.this.getLookControl().setLookAt(vec3.x(), vec3.y(), vec3.z());
                        }

                        if (flag1) {
                            this.setWantedPos();
                        }

                        this.successfulPollinatingTicks++;
                        if (Ant.this.random.nextFloat() < 0.05F && this.successfulPollinatingTicks > this.lastSoundPlayedTick + 60) {
                            this.lastSoundPlayedTick = this.successfulPollinatingTicks;
                            Ant.this.playSound(SoundEvents.BEE_POLLINATE, 1.0F, 1.0F);
                        }
                    }
                }
            }
        }

        private void setWantedPos() {
            Ant.this.getMoveControl().setWantedPosition(this.hoverPos.x(), this.hoverPos.y(), this.hoverPos.z(), 0.35F);
        }

        private float getOffset() {
            return (Ant.this.random.nextFloat() * 2.0F - 1.0F) * 0.33333334F;
        }

        private Optional<BlockPos> findNearbyFlower() {
            return this.findNearestBlock(this.VALID_POLLINATION_BLOCKS, 5.0);
        }

        private Optional<BlockPos> findNearestBlock(Predicate<BlockState> pPredicate, double pDistance) {
            BlockPos blockpos = Ant.this.blockPosition();
            BlockPos.MutableBlockPos blockpos$mutableblockpos = new BlockPos.MutableBlockPos();

            for (int i = 0; (double)i <= pDistance; i = i > 0 ? -i : 1 - i) {
                for (int j = 0; (double)j < pDistance; j++) {
                    for (int k = 0; k <= j; k = k > 0 ? -k : 1 - k) {
                        for (int l = k < j && k > -j ? j : 0; l <= j; l = l > 0 ? -l : 1 - l) {
                            blockpos$mutableblockpos.setWithOffset(blockpos, k, i - 1, l);
                            if (blockpos.closerThan(blockpos$mutableblockpos, pDistance) && pPredicate.test(Ant.this.level().getBlockState(blockpos$mutableblockpos))) {
                                return Optional.of(blockpos$mutableblockpos);
                            }
                        }
                    }
                }
            }

            return Optional.empty();
        }
    }

    class AntWanderGoal extends Goal {
        private static final int WANDER_THRESHOLD = 10;

        AntWanderGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return !Ant.this.hasFood() && Ant.this.navigation.isDone() && Ant.this.random.nextInt(10) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return Ant.this.navigation.isInProgress();
        }

        @Override
        public void start() {
            Vec3 vec3 = this.findPos();
            LOGGER.debug("Start wandering {}", vec3);
            if (vec3 != null) {
                Ant.this.navigation.moveTo(Ant.this.navigation.createPath(BlockPos.containing(vec3), 1), 1.0);
            }
        }

        @Nullable
        private Vec3 findPos() {
            Vec3 vec3;
            if (Ant.this.isHiveValid() && !Ant.this.closerThan(Ant.this.hivePos, WANDER_THRESHOLD)) {
                Vec3 vec31 = Vec3.atCenterOf(Ant.this.hivePos);
                vec3 = vec31.subtract(Ant.this.position()).normalize();
            } else {
                vec3 = Ant.this.getViewVector(0.0F);
            }

            Vec3 vec32 = HoverRandomPos.getPos(Ant.this, 4, 3, vec3.x, vec3.z, (float) (Math.PI / 2), 3, 1);
            return vec32 != null ? vec32 : AirAndWaterRandomPos.getPos(Ant.this, 4, 3, -2, vec3.x, vec3.z, (float) (Math.PI / 2));
        }
    }

    class DigTunnelGoal extends BaseAntGoal {
        private static final int SECTION_SEARCH_RADIUS = 8;
        private static final int DIG_INTERVAL_TICKS = 16;
        private static final int MAX_TUNNELING_TICKS = 1200;
        private final Predicate<BlockState> VALID_TUNNEL_BLOCKS = p_28074_ -> {
            if (p_28074_.hasProperty(BlockStateProperties.WATERLOGGED) && p_28074_.getValue(BlockStateProperties.WATERLOGGED)) {
                return false;
            } else if (p_28074_.is(BlockTags.DIRT) || p_28074_.is(BlockTags.SAND)
                || p_28074_.is(Blocks.COBBLESTONE)) {
                return true;
            } else {
                return false;
            }
        };
        private final List<BlockPos> tunnelSection = Lists.newArrayList();
        private boolean tunneling;
        private int tunnelingTicks;
        private int digCooldown;
        private int targetIndex;

        DigTunnelGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canAntUse() {
            if (Ant.this.remainingCooldownBeforeLocatingNewFlower > 0) {
                if (Ant.this.remainingCooldownBeforeLocatingNewFlower % 5 == 0) {
                    LOGGER.debug("Still looking for food {}", Ant.this.remainingCooldownBeforeLocatingNewFlower);
                }
                return false;
            } else if (Ant.this.hasFood()) {
                return false;
            } else if (!Ant.this.hasHive()) {
                //LOGGER.debug("Ant doesn't have hive, exiting tunneling");
                return false;
            } else if (Ant.this.level().isRaining()) {
                return false;
            } else {
                Optional<BlockPos> optional = this.findTunnelSectionAroundHive();
                if (optional.isPresent()) {
                    LOGGER.debug("Found tunnel section around hive {}", Ant.this.hivePos);
                    this.setTunnelSection(optional.get());
                    return true;
                } else {
                    LOGGER.debug("No tunnel section found around hive {}", Ant.this.hivePos);
                    Ant.this.remainingCooldownBeforeLocatingNewFlower = Mth.nextInt(Ant.this.random, 20, 60);
                    return false;
                }
            }
        }

        @Override
        public boolean canAntContinueToUse() {
            return this.tunneling && !Ant.this.hasFood() && Ant.this.hasHive() && !Ant.this.level().isRaining();
        }

        boolean isTunneling() {
            return this.tunneling;
        }

        void stopTunneling() {
            this.tunneling = false;
            this.tunnelSection.clear();
            Ant.this.savedTunnelPos = null;
            LOGGER.debug("Stop tunneling");
        }

        @Override
        public void start() {
            this.tunnelingTicks = 0;
            this.digCooldown = 0;
            this.targetIndex = 0;
            this.tunneling = true;
            Ant.this.resetTicksWithoutNectarSinceExitingHive();
            
            LOGGER.debug("Start tunneling at hive position {}", Ant.this.hivePos);
        }

        @Override
        public void stop() {
            this.stopTunneling();
            Ant.this.navigation.stop();
            Ant.this.remainingCooldownBeforeLocatingNewFlower = 40;
            LOGGER.debug("Stopped tunneling at hive position {}", Ant.this.hivePos);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            this.tunnelingTicks++;
            if (this.tunnelingTicks > this.adjustedTickDelay(MAX_TUNNELING_TICKS)) {
                LOGGER.debug("Tunneling time exceeded");
                this.stopTunneling();
                return;
            }

            if (this.tunnelSection.isEmpty()) {
                Optional<BlockPos> optional = this.findTunnelSectionAroundHive();
                if (optional.isEmpty()) {
                    LOGGER.debug("No tunnel section found around hive {}", Ant.this.hivePos);
                    this.stopTunneling();
                    return;
                }
                this.setTunnelSection(optional.get());
            }

            // Skip blocks that are already air (mined previously)
            while (this.targetIndex < this.tunnelSection.size()) {
                BlockPos pos = this.tunnelSection.get(this.targetIndex);
                BlockState state = Ant.this.level().getBlockState(pos);
                if (this.canMine(state, pos)) {
                    break;
                }
                this.targetIndex++;
            }

            // All blocks in this path are mined, look for a new section
            if (this.targetIndex >= this.tunnelSection.size()) {
                Optional<BlockPos> optional = this.findTunnelSectionAroundHive();
                if (optional.isPresent()) {
                    LOGGER.debug("Found next tunnel section around hive {}", Ant.this.hivePos);
                    this.setTunnelSection(optional.get());
                } else {
                    LOGGER.debug("No more tunnel sections around hive {}", Ant.this.hivePos);
                    this.stopTunneling();
                }
                return;
            }

            BlockPos blockpos = this.tunnelSection.get(this.targetIndex);
            Ant.this.savedTunnelPos = blockpos;
            Vec3 vec3 = Vec3.atCenterOf(blockpos);
            double dist = Ant.this.position().distanceTo(vec3);

            if (dist > 2.0) {
                // Use move control directly since navigation is suppressed during tunneling
                Ant.this.getMoveControl().setWantedPosition(vec3.x, vec3.y, vec3.z, 1.0);
                return;
            }

            Ant.this.getLookControl().setLookAt(vec3.x, vec3.y, vec3.z);
            if (this.digCooldown > 0) {
                this.digCooldown--;
                return;
            }

            this.digCooldown = this.adjustedTickDelay(DIG_INTERVAL_TICKS);
            BlockState blockstate = Ant.this.level().getBlockState(blockpos);
            if (this.canMine(blockstate, blockpos)) {
                LOGGER.debug("Mining {}", blockpos);
                Ant.this.level().levelEvent(2001, blockpos, Block.getId(blockstate));
                Ant.this.level().destroyBlock(blockpos, false);
                Ant.this.layPheromone(PheromoneType.TRAIL);
                this.targetIndex++;
            }
        }

        private void setTunnelSection(BlockPos pSectionStart) {
            this.tunnelSection.clear();
            this.targetIndex = 0;

            // Build a corridor from the hive base to the section so the ant can dig its way there
            if (Ant.this.hasHive()) {
                BlockPos hiveBase = Ant.this.hivePos.below();
                int stepX = Integer.signum(pSectionStart.getX() - hiveBase.getX());
                int stepZ = Integer.signum(pSectionStart.getZ() - hiveBase.getZ());

                // Start with the block directly below the hive
                this.tunnelSection.add(hiveBase);

                // Dig along X axis toward the section
                BlockPos current = hiveBase;
                while (current.getX() != pSectionStart.getX()) {
                    current = current.offset(stepX, 0, 0);
                    this.tunnelSection.add(current);
                }

                // Dig along Z axis toward the section
                while (current.getZ() != pSectionStart.getZ()) {
                    current = current.offset(0, 0, stepZ);
                    this.tunnelSection.add(current);
                }
            }

            // Add the 2x2 section at the end
            this.tunnelSection.add(pSectionStart);
            this.tunnelSection.add(pSectionStart.east());
            this.tunnelSection.add(pSectionStart.south());
            this.tunnelSection.add(pSectionStart.south().east());

            Ant.this.savedTunnelPos = pSectionStart;
        }

        private Optional<BlockPos> findTunnelSectionAroundHive() {
            if (!Ant.this.hasHive()) {
                return Optional.empty();
            }

            BlockPos blockpos = Ant.this.hivePos.below();
            BlockPos blockpos1 = null;
            double d0 = Double.MAX_VALUE;

            for (int i = -SECTION_SEARCH_RADIUS; i <= SECTION_SEARCH_RADIUS - 1; i++) {
                for (int j = -SECTION_SEARCH_RADIUS; j <= SECTION_SEARCH_RADIUS - 1; j++) {
                    BlockPos blockpos2 = blockpos.offset(i, 0, j);
                    if (Math.abs(blockpos2.getX() - Ant.this.hivePos.getX()) <= 1 && Math.abs(blockpos2.getZ() - Ant.this.hivePos.getZ()) <= 1) {
                        continue;
                    }

                    if (!this.isValidTunnelSection(blockpos2)) {
                        continue;
                    }

                    double d1 = blockpos2.distSqr(Ant.this.blockPosition());
                    if (d1 < d0) {
                        d0 = d1;
                        blockpos1 = blockpos2;
                    }
                }
            }

            return Optional.ofNullable(blockpos1);
        }

        private boolean isValidTunnelSection(BlockPos pStartPos) {
            boolean test = this.canMine(Ant.this.level().getBlockState(pStartPos), pStartPos)
                && this.canMine(Ant.this.level().getBlockState(pStartPos.east()), pStartPos.east())
                && this.canMine(Ant.this.level().getBlockState(pStartPos.south()), pStartPos.south())
                && this.canMine(Ant.this.level().getBlockState(pStartPos.south().east()), pStartPos.south().east());
                LOGGER.debug("Valid tunnel section at {}", pStartPos);
            return test;

        }

        private boolean canMine(BlockState pState, BlockPos pPos) {
            
            boolean test = Ant.this.level().isLoaded(pPos) && !pState.isAir() && this.VALID_TUNNEL_BLOCKS.test(pState);
            LOGGER.debug("Can mine at {} : {}", pPos, test);
            return test;
        }
    }

}
