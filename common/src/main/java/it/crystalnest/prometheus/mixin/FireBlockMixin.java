package it.crystalnest.prometheus.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.crystalnest.prometheus.api.block.source.FirePlacement;
import it.crystalnest.prometheus.api.block.source.FirePlacement.SpreadTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Injects into {@link FireBlock} to resolve typed propagation and preserve placed fire states.
 */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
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
    return instance != Blocks.FIRE && original.call(instance, level, testPos);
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
    return (Object) this != Blocks.FIRE && original.call(instance, pos);
  }

  /**
   * Injects at the start of the method {@code FireBlock#checkBurnOut}.<br>
   * Skips fluid-filled targets and existing flames during normal fire spread.
   *
   * @param ci callback information.
   * @param level target level.
   * @param pos position of the fuel.
   */
  @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true)
  private void onCheckBurnOut(CallbackInfo ci, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
    BlockState fuel = level.getBlockState(pos);
    if ((Object) this == Blocks.FIRE && !FirePlacement.canBeFuel(fuel)) {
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
    if (instance == Blocks.FIRE && level instanceof Level world) {
      return FirePlacement.findSpreadResult(instance, world, pos, age, SpreadTarget.EMPTY_SPACE).orElse(Blocks.AIR.defaultBlockState());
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
   * @param oldState original fuel state.
   * @return the result state, with air indicating consumption without a flame.
   */
  @WrapOperation(method = "checkBurnOut", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FireBlock;getStateWithAge(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/block/state/BlockState;"))
  private BlockState wrapGetStateWithAgeInCheckBurnOut(FireBlock instance, LevelReader level, BlockPos pos, int age, Operation<BlockState> original, @Local(name = "oldState") BlockState oldState) {
    if (instance == Blocks.FIRE && level instanceof Level world) {
      return FirePlacement.findSpreadResult(instance, world, pos, age, SpreadTarget.fuelReplacement(oldState)).orElse(Blocks.AIR.defaultBlockState());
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
    return ((Object) this != Blocks.FIRE || !state.isAir()) && original.call(instance, pos, state);
  }

  /**
   * Wraps the call to {@link Level#setBlockAndUpdate(BlockPos, BlockState)} inside the method {@code FireBlock#checkBurnOut}.<br>
   * Uses native fuel removal when no eligible flame remains after consumption.
   *
   * @param instance target level.
   * @param pos target position.
   * @param state selected state.
   * @param original native placement.
   * @param oldState original fuel state.
   * @return whether the target block changed.
   */
  @WrapOperation(method = "checkBurnOut", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
  private boolean wrapSetBlockAndUpdateInCheckBurnOut(Level instance, BlockPos pos, BlockState state, Operation<Boolean> original, @Local(name = "oldState") BlockState oldState) {
    if ((Object) this == Blocks.FIRE && state.isAir()) {
      return instance.getBlockState(pos) == oldState && instance.removeBlock(pos, false);
    }
    return original.call(instance, pos, state);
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
}
