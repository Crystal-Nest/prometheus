package it.crystalnest.prometheus.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.crystalnest.prometheus.api.block.VariantFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Injects into {@link FireBlock} to give variants access to live vanilla and Fabric flammability values.
 */
@Mixin(FireBlock.class)
public abstract class FireBlockFabricMixin {
  /**
   * Wraps the call to {@code FireBlock#getIgniteOdds(BlockState)} in the native ignition and support checks.<br>
   * Queries normal fire's populated table for a variant.
   *
   * @param instance origin fire.
   * @param state prospective fuel state.
   * @param original native flammability lookup.
   * @return likelihood of ignition for the state.
   */
  @WrapOperation(method = {"canBurn", "getIgniteOdds(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)I"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FireBlock;getIgniteOdds(Lnet/minecraft/world/level/block/state/BlockState;)I"))
  private int wrapGetIgniteOdds(FireBlock instance, BlockState state, Operation<Integer> original) {
    return original.call(instance instanceof VariantFireBlock ? (FireBlock) Blocks.FIRE : instance, state);
  }

  /**
   * Wraps the call to {@code FireBlock#getBurnOdds(BlockState)} inside the method {@code FireBlock#checkBurnOut}.<br>
   * Queries normal fire's populated table for a variant.
   *
   * @param instance origin fire.
   * @param state prospective fuel state.
   * @param original native flammability lookup.
   * @return likelihood of consuming the state.
   */
  @WrapOperation(method = "checkBurnOut", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FireBlock;getBurnOdds(Lnet/minecraft/world/level/block/state/BlockState;)I"))
  private int wrapGetBurnOdds(FireBlock instance, BlockState state, Operation<Integer> original) {
    return original.call(instance instanceof VariantFireBlock ? (FireBlock) Blocks.FIRE : instance, state);
  }
}
