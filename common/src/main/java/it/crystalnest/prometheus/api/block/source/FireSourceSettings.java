package it.crystalnest.prometheus.api.block.source;

import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Predicate;

/**
 * Placement and propagation settings for a registered fire source block.
 * The fuel filter can be evaluated more than once per consumption attempt.
 *
 * @param mode support and propagation mode.
 * @param base required tag of blocks that can support the source.
 * @param fuelFilter predicate restricting which fuel states may be consumed.
 * @param fuelTargets adjacent positions considered for fuel consumption.
 */
public record FireSourceSettings(Mode mode, TagKey<Block> base, Predicate<BlockState> fuelFilter, FuelTargets fuelTargets) {
  /**
   * @param mode support and propagation mode.
   * @param base required tag of blocks that can support the source.
   * @param consumeFuel whether to allow fuel consumption.
   */
  public FireSourceSettings(Mode mode, TagKey<Block> base, boolean consumeFuel, FuelTargets fuelTargets) {
    this(mode, base, fuel -> consumeFuel, fuelTargets);
  }

  /**
   * @param mode support and propagation mode.
   * @param base required tag of blocks that can support the source.
   * @param consumeFuel whether to allow fuel consumption.
   */
  public FireSourceSettings(Mode mode, TagKey<Block> base, boolean consumeFuel) {
    this(mode, base, consumeFuel, FuelTargets.ALL_ADJACENT);
  }

  /**
   * @param mode support and propagation mode.
   * @param base required tag of blocks that can support the source.
   * @param fuelTag tag restricting which fuel blocks may be consumed.
   */
  public FireSourceSettings(Mode mode, TagKey<Block> base, TagKey<Block> fuelTag, FuelTargets fuelTargets) {
    this(mode, base, fuel -> fuel.is(fuelTag), fuelTargets);
  }

  /**
   * @param mode support and propagation mode.
   * @param base required tag of blocks that can support the source.
   * @param fuelTag tag restricting which fuel blocks may be consumed.
   */
  public FireSourceSettings(Mode mode, TagKey<Block> base, TagKey<Block> fuelTag) {
    this(mode, base, fuelTag, FuelTargets.ALL_ADJACENT);
  }

  /**
   * Creates settings for a floor-supported anchored fire.
   *
   * @param base allowed floor blocks.
   * @return the anchored settings.
   */
  public static FireSourceSettings anchored(TagKey<Block> base) {
    return new FireSourceSettings(Mode.ANCHORED_FLOOR, base, false);
  }

  /**
   * Creates settings that use tagged support and native fuel consumption.
   *
   * @param base allowed support blocks.
   * @return the spreading settings.
   */
  public static FireSourceSettings spreading(TagKey<Block> base) {
    return new FireSourceSettings(Mode.SPREADING, base, true);
  }

  /**
   * Tests the prospective fuel against this source's fuel filter.
   *
   * @param fuel prospective fuel.
   * @return whether the fuel passes the filter.
   */
  public boolean mayConsume(BlockState fuel) {
    return fuelFilter.test(fuel);
  }

  /**
   * Determines how a source block is supported and whether it propagates.
   */
  public enum Mode {
    /**
     * Checks the floor for tagged support.
     */
    ANCHORED_FLOOR,
    /**
     * Checks the floor, walls and ceiling for tagged support.
     */
    ANCHORED_ALL,
    /**
     * Checks all support directions and can create new flames.
     */
    SPREADING
  }

  /**
   * Selects which adjacent faces can receive fuel consumption attempts.
   */
  public enum FuelTargets {
    /**
     * Considers all six adjacent blocks.
     */
    ALL_ADJACENT,
    /**
     * Considers each adjacent block that can support the source.
     */
    SUPPORT_ONLY
  }
}
