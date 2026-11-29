package it.crystalnest.prometheus.api.block;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Placement and propagation settings for a registered fire source block.
 *
 * @param mode support and propagation mode.
 * @param base required tag of blocks that can support the source.
 * @param consumableFuel optional tag restricting which flammable blocks may be consumed.
 * @param consumeFuel whether spreading may consume flammable blocks.
 * @param crossTypeSpread whether spreading may choose other fire types.
 * @param allowedResultTypes permitted alternative fire types, or an empty set for all eligible types.
 */
public record FireSourceSettings(Mode mode, TagKey<Block> base, @Nullable TagKey<Block> consumableFuel, boolean consumeFuel, boolean crossTypeSpread, Set<Identifier> allowedResultTypes) {
  /**
   * @param mode support and propagation mode.
   * @param base required tag of blocks that can support the source.
   * @param consumableFuel optional restriction on consumable fuel.
   * @param consumeFuel whether to consume flammable blocks.
   * @param crossTypeSpread whether to consider other fire types.
   * @param allowedResultTypes permitted alternative fire types.
   */
  public FireSourceSettings {
    allowedResultTypes = Set.copyOf(allowedResultTypes);
  }

  /**
   * Creates settings for a floor-supported anchored fire.
   *
   * @param base allowed floor blocks.
   * @return the anchored settings.
   */
  public static FireSourceSettings anchored(TagKey<Block> base) {
    return new FireSourceSettings(Mode.ANCHORED_FLOOR, base, null, false, false, Set.of());
  }

  /**
   * Creates settings that use tagged support, native fuel consumption and same-type propagation.
   *
   * @param base allowed support blocks.
   * @return the spreading settings.
   */
  public static FireSourceSettings spreading(TagKey<Block> base) {
    return new FireSourceSettings(Mode.SPREADING, base, null, true, false, Set.of());
  }

  /**
   * Checks whether these settings allow native consumption of a potential fuel block.
   *
   * @param fuel prospective fuel.
   * @return whether consumption is enabled and the fuel satisfies any tag restriction.
   */
  public boolean mayConsume(BlockState fuel) {
    return consumeFuel && (consumableFuel == null || fuel.is(consumableFuel));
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
     * Checks all support directions and runs native propagation.
     */
    SPREADING
  }
}
