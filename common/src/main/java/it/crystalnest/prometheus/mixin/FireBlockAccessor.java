package it.crystalnest.prometheus.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Invokes the state factory for a specific {@link FireBlock}.
 */
@Mixin(FireBlock.class)
public interface FireBlockAccessor {
  /**
   * Invokes {@link FireBlock#getStateForPlacement(BlockGetter, BlockPos)} on the selected source block.
   *
   * @param level target level.
   * @param pos prospective flame position.
   * @return the block's placement state.
   */
  @Invoker("getStateForPlacement")
  BlockState invokeGetStateForPlacement(BlockGetter level, BlockPos pos);
}
