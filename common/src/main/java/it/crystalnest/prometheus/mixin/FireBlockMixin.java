package it.crystalnest.prometheus.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.block.FireSourceSettings;
import it.crystalnest.prometheus.api.block.VariantFireBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Injects into {@link FireBlock} to resolve typed propagation and preserve placed fire states.
 */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
  /**
   * Modifies the infinite-burn local inside the method {@link FireBlock#tick}.<br>
   * Variants use their configured dry burnout setting on every support block. Their origin dousing runs separately before the native tick.
   *
   * @param infiniBurn native infinite-burn support check.
   * @return whether to skip dry burnout.
   */
  @ModifyVariable(method = "tick", at = @At("STORE"), name = "infiniBurn")
  private boolean modifyInfiniBurn(boolean infiniBurn) {
    return (Object) this instanceof VariantFireBlock variant ? FireManager.getFire(variant.getFireType()).lifetime() == Fire.Lifetime.INDEFINITE : infiniBurn;
  }

  /**
   * Injects before the read of {@link EnvironmentAttributes#INCREASED_FIRE_BURNOUT} inside the method {@link FireBlock#tick}.<br>
   * Anchored variants complete scheduling, aging and any dry burnout checks, then skip both spread paths.
   *
   * @param ci callback information.
   */
  @Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/attribute/EnvironmentAttributes;INCREASED_FIRE_BURNOUT:Lnet/minecraft/world/attribute/EnvironmentAttribute;"), cancellable = true)
  private void onIncreasedFireBurnoutInTick(CallbackInfo ci) {
    if ((Object) this instanceof VariantFireBlock variant && variant.settings().mode() != FireSourceSettings.Mode.SPREADING) {
      ci.cancel();
    }
  }

  /**
   * Wraps the first call to {@link FireBlock#isNearRain(Level, BlockPos)} inside the method {@link FireBlock#tick}.<br>
   * Variants run their own origin dousing check before calling the native spread tick.
   *
   * @param instance origin fire block.
   * @param level level containing the fire.
   * @param testPos position being tested.
   * @param original native rain check.
   * @return whether native origin dousing should consider the position exposed.
   */
  @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FireBlock;isNearRain(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z", ordinal = 0))
  private boolean wrapIsNearRainInTickAtOrigin(FireBlock instance, Level level, BlockPos testPos, Operation<Boolean> original) {
    return !(instance instanceof VariantFireBlock) && original.call(instance, level, testPos);
  }

  /**
   * Wraps the second call to {@link FireBlock#isNearRain(Level, BlockPos)} inside the method {@link FireBlock#tick}.<br>
   * Prometheus resolves rain eligibility against the resulting flame.
   *
   * @param instance origin fire block.
   * @param level target level.
   * @param testPos prospective flame position.
   * @param original native rain check.
   * @return whether the native rain gate should reject this attempt.
   */
  @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FireBlock;isNearRain(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z", ordinal = 1))
  private boolean wrapIsNearRainInTickAtDestination(FireBlock instance, Level level, BlockPos testPos, Operation<Boolean> original) {
    return !managesSpread(instance) && original.call(instance, level, testPos);
  }

  /**
   * Wraps the call to {@link Level#isRainingAt(BlockPos)} inside the method {@code FireBlock#checkBurnOut}.<br>
   * Prometheus resolves rain eligibility after selecting the resulting flame.
   *
   * @param instance target level.
   * @param pos prospective flame position.
   * @param original native rain check.
   * @return whether the native rain gate should reject ignition.
   */
  @WrapOperation(method = "checkBurnOut", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isRainingAt(Lnet/minecraft/core/BlockPos;)Z"))
  private boolean wrapIsRainingAt(Level instance, BlockPos pos, Operation<Boolean> original) {
    return !managesSpread((FireBlock) (Object) this) && original.call(instance, pos);
  }

  /**
   * Injects at the start of the method {@code FireBlock#checkBurnOut}.<br>
   * Skips the destructive path when the origin cannot consume this fuel.
   *
   * @param ci callback information.
   * @param level target level.
   * @param pos position of the fuel.
   */
  @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true)
  private void onCheckBurnOut(CallbackInfo ci, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
    FireBlock source = (FireBlock) (Object) this;
    BlockState fuel = level.getBlockState(pos);
    if (managesSpread(source) && (!fuel.getFluidState().isEmpty() || fuel.is(BlockTags.FIRE) || source instanceof VariantFireBlock variant && !variant.settings().mayConsume(fuel))) {
      ci.cancel();
    }
  }

  /**
   * Wraps the call to {@code FireBlock#getStateWithAge} inside the method {@link FireBlock#tick}.<br>
   * Selects an eligible typed flame for the native empty-space spread attempt.
   *
   * @param instance origin fire block.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age age computed by vanilla.
   * @param original native state selection.
   * @return the result state, with air indicating an unsuccessful attempt.
   */
  @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FireBlock;getStateWithAge(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/block/state/BlockState;"))
  private BlockState wrapGetStateWithAgeInTick(FireBlock instance, LevelReader level, BlockPos pos, int age, Operation<BlockState> original) {
    if (managesSpread(instance) && level instanceof Level world) {
      BlockState result = FireManager.findSpread(instance, world, pos, age, true);
      return result == null ? Blocks.AIR.defaultBlockState() : result;
    }
    return original.call(instance, level, pos, age);
  }

  /**
   * Wraps the call to {@code FireBlock#getStateWithAge} inside the method {@code FireBlock#checkBurnOut}.<br>
   * Selects a typed flame to replace consumed fuel.
   *
   * @param instance origin fire block.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age age computed by vanilla.
   * @param original native state selection.
   * @return the result state, with air indicating consumption without a flame.
   */
  @WrapOperation(method = "checkBurnOut", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FireBlock;getStateWithAge(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/block/state/BlockState;"))
  private BlockState wrapGetStateWithAgeInCheckBurnOut(FireBlock instance, LevelReader level, BlockPos pos, int age, Operation<BlockState> original) {
    if (managesSpread(instance) && level instanceof Level world) {
      BlockState result = FireManager.findSpread(instance, world, pos, age, false);
      return result == null ? Blocks.AIR.defaultBlockState() : result;
    }
    return original.call(instance, level, pos, age);
  }

  /**
   * Wraps the call to {@link ServerLevel#setBlockAndUpdate(BlockPos, BlockState)} inside the method {@link FireBlock#tick}.<br>
   * Skips placement when no eligible flame was selected.
   *
   * @param instance target level.
   * @param pos prospective flame position.
   * @param state selected state.
   * @param original native placement.
   * @return whether a block was placed.
   */
  @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
  private boolean wrapSetBlockAndUpdateInTick(ServerLevel instance, BlockPos pos, BlockState state, Operation<Boolean> original) {
    return (!managesSpread((FireBlock) (Object) this) || !state.isAir()) && original.call(instance, pos, state);
  }

  /**
   * Wraps the call to {@link Level#setBlockAndUpdate(BlockPos, BlockState)} inside the method {@code FireBlock#checkBurnOut}.<br>
   * Uses native fuel removal when no eligible flame remains after consumption.
   *
   * @param instance target level.
   * @param pos target position.
   * @param state selected state.
   * @param original native placement.
   * @return whether the target block changed.
   */
  @WrapOperation(method = "checkBurnOut", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
  private boolean wrapSetBlockAndUpdateInCheckBurnOut(Level instance, BlockPos pos, BlockState state, Operation<Boolean> original) {
    return managesSpread((FireBlock) (Object) this) && state.isAir() ? instance.removeBlock(pos, false) : original.call(instance, pos, state);
  }

  /**
   * Wraps the call to {@code FireBlock#getStateWithAge} inside the method {@link FireBlock#updateShape}.<br>
   * Recomputes normal fire's attachments while keeping its identity and age.
   *
   * @param instance origin fire block.
   * @param level target level.
   * @param pos fire position.
   * @param age existing age.
   * @param original native state selection.
   * @return updated block state.
   */
  @WrapOperation(method = "updateShape", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FireBlock;getStateWithAge(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/block/state/BlockState;"))
  private BlockState wrapGetStateWithAgeInUpdateShape(FireBlock instance, LevelReader level, BlockPos pos, int age, Operation<BlockState> original) {
    return instance == Blocks.FIRE ? ((FireBlockAccessor) instance).invokeGetStateForPlacement(level, pos).setValue(FireBlock.AGE, age) : original.call(instance, level, pos, age);
  }

  /**
   * Checks whether the native spread paths should use Prometheus placement rules.
   *
   * @param block origin block.
   * @return whether the block is normal fire or a variant configured for spreading.
   */
  @Unique
  private static boolean managesSpread(FireBlock block) {
    return block == Blocks.FIRE || (block instanceof VariantFireBlock variant && variant.settings().mode() == FireSourceSettings.Mode.SPREADING);
  }
}
