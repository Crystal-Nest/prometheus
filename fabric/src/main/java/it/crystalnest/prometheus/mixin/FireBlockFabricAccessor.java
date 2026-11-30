package it.crystalnest.prometheus.mixin;

import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Invokes native flammability lookups for the actual fuel state.
 */
@Mixin(FireBlock.class)
public interface FireBlockFabricAccessor {
  /**
   * Queries the ignition odds from a fire block's live flammability table.
   *
   * @param state potential fuel.
   * @return ignition odds.
   */
  @Invoker("getIgniteOdds")
  int invokeGetIgniteOdds(BlockState state);

  /**
   * Queries the consumption odds from a fire block's live flammability table.
   *
   * @param state potential fuel.
   * @return consumption odds.
   */
  @Invoker("getBurnOdds")
  int invokeGetBurnOdds(BlockState state);
}
