package it.crystalnest.prometheus.platform.services;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Queries native flammability and applies loader-specific fuel callbacks.
 */
public interface FireSpreadHelper {
  /**
   * Returns ignition odds for the context-free smoke check.
   *
   * @param state possible fuel.
   * @return ignition odds visible to the smoke check.
   */
  int getIgniteOdds(BlockState state);

  /**
   * Returns the ignition contribution of a neighboring block.
   *
   * @param level level containing the fuel.
   * @param pos fuel position.
   * @param face face toward the prospective flame.
   * @return ignition odds for that fuel face.
   */
  int getIgniteOdds(BlockGetter level, BlockPos pos, Direction face);

  /**
   * Checks whether a neighboring block can sustain a flame.
   *
   * @param level level containing the fuel.
   * @param pos fuel position.
   * @param face face toward the flame.
   * @return whether the fuel face can catch fire.
   */
  boolean canBurn(BlockGetter level, BlockPos pos, Direction face);

  /**
   * Returns the odds of consuming a neighboring block.
   *
   * @param level level containing the fuel.
   * @param pos fuel position.
   * @param face face toward the flame.
   * @return consumption odds for that fuel face.
   */
  int getBurnOdds(Level level, BlockPos pos, Direction face);

  /**
   * Runs a fuel replacement or removal with the native callback ordering.
   *
   * @param level level containing the fuel.
   * @param pos fuel position.
   * @param face face toward the origin flame.
   * @param consume operation that consumes the fuel.
   */
  void consumeFuel(Level level, BlockPos pos, Direction face, Runnable consume);
}
