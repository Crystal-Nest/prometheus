package it.crystalnest.prometheus.platform;

import it.crystalnest.prometheus.mixin.FireBlockFabricAccessor;
import it.crystalnest.prometheus.platform.services.FireSpreadHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Uses normal fire's live flammability values on Fabric.
 */
public final class FabricFireSpreadHelper implements FireSpreadHelper {
  @Override
  public int getIgniteOdds(BlockState state) {
    return ((FireBlockFabricAccessor) Blocks.FIRE).invokeGetIgniteOdds(state);
  }

  @Override
  public int getIgniteOdds(BlockGetter level, BlockPos pos, Direction face) {
    return getIgniteOdds(level.getBlockState(pos));
  }

  @Override
  public boolean canBurn(BlockGetter level, BlockPos pos, Direction face) {
    return getIgniteOdds(level, pos, face) > 0;
  }

  @Override
  public int getBurnOdds(Level level, BlockPos pos, Direction face) {
    return ((FireBlockFabricAccessor) Blocks.FIRE).invokeGetBurnOdds(level.getBlockState(pos));
  }

  @Override
  public void consumeFuel(Level level, BlockPos pos, Direction face, Runnable consume) {
    BlockState oldState = level.getBlockState(pos);
    consume.run();
    if (oldState.getBlock() instanceof TntBlock) {
      TntBlock.prime(level, pos);
    }
  }
}
