package it.crystalnest.prometheus.platform;

import it.crystalnest.prometheus.platform.services.FireSpreadHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Uses NeoForge's face-aware block-state fire hooks.
 */
public final class NeoForgeFireSpreadHelper implements FireSpreadHelper {
  /**
   * Keeps the context-free smoke check equivalent to a variant's empty native flammability table.
   */
  @Override
  public int getIgniteOdds(BlockState state) {
    return 0;
  }

  @Override
  public int getIgniteOdds(BlockGetter level, BlockPos pos, Direction face) {
    return level.getBlockState(pos).getFireSpreadSpeed(level, pos, face);
  }

  @Override
  public boolean canBurn(BlockGetter level, BlockPos pos, Direction face) {
    return level.getBlockState(pos).isFlammable(level, pos, face);
  }

  @Override
  public int getBurnOdds(Level level, BlockPos pos, Direction face) {
    return level.getBlockState(pos).getFlammability(level, pos, face);
  }

  @Override
  public void consumeFuel(Level level, BlockPos pos, Direction face, Runnable consume) {
    level.getBlockState(pos).onCaughtFire(level, pos, face, null, ItemStack.EMPTY);
    consume.run();
  }
}
