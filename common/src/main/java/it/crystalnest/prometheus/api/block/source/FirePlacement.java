package it.crystalnest.prometheus.api.block.source;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.block.VariantFireBlock;
import it.crystalnest.prometheus.api.type.FireTyped;
import it.crystalnest.prometheus.mixin.FireBlockAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.Set;

/**
 * Selects flame states for placement without changing the world.
 */
public final class FirePlacement {
  private FirePlacement() {}

  /**
   * Selects a fire source block state suitable for the given spread destination.
   * Considers eligible cross-type results before same-type results.
   *
   * @param source registered source making the attempt.
   * @param level level containing the destination.
   * @param pos prospective flame position.
   * @param age result age, clamped to the native fire range when supported.
   * @param originalFuel fuel state before any callback, or {@code null} for ordinary empty-space ignition.
   * @return the selected source block state, or empty if no source qualifies.
   */
  public static Optional<BlockState> findSpreadResult(BaseFireBlock source, Level level, BlockPos pos, int age, @Nullable BlockState originalFuel) {
    if (source instanceof FireTyped typed && acceptsTarget(source, level.getBlockState(pos), originalFuel)) {
      Identifier type = typed.getFireType();
      Fire origin = FireManager.getFire(type);
      if (origin.getFireType().equals(type) && origin.getComponentList(Fire.Component.SOURCE_BLOCK).stream().anyMatch(id -> BuiltInRegistries.BLOCK.getValue(id) == source)) {
        Set<Identifier> outgoingTypes = origin.spread().toTypes().orElse(null);
        boolean vanilla = FireManager.DEFAULT_FIRE_TYPE.equals(type);
        boolean raining = level.isRainingAt(pos) || originalFuel == null && (level.isRainingAt(pos.north()) || level.isRainingAt(pos.south()) || level.isRainingAt(pos.east()) || level.isRainingAt(pos.west()));
        for (Fire candidate : FireManager.getFires()) {
          Identifier candidateType = candidate.getFireType();
          if (!type.equals(candidateType)) {
            boolean outgoing = vanilla || outgoingTypes == null || outgoingTypes.contains(candidateType);
            if (source instanceof VariantFireBlock variant ? variant.acceptsOutgoingSpread(candidate, outgoing) : outgoing) {
              BlockState state = findResult(origin, candidate, level, pos, age, raining);
              if (state != null) {
                return Optional.of(state);
              }
            }
          }
        }
        BlockState ownSource = eligibleState(source, origin, level, pos, age, raining);
        return Optional.ofNullable(ownSource == null ? findResult(origin, origin, level, pos, age, raining) : ownSource);
      }
    }
    return Optional.empty();
  }

  /**
   * Checks target occupancy and the originating variant's spread and fuel settings.
   *
   * @param source origin block.
   * @param current current destination state.
   * @param originalFuel fuel state before any callback, or {@code null} for ordinary empty-space ignition.
   * @return whether the target can be considered for spread.
   */
  private static boolean acceptsTarget(BaseFireBlock source, BlockState current, @Nullable BlockState originalFuel) {
    FireSourceSettings settings = source instanceof VariantFireBlock variant ? variant.settings() : null;
    if (current.getFluidState().isEmpty() && (settings == null || settings.mode() == FireSourceSettings.Mode.SPREADING)) {
      if (originalFuel == null) {
        return current.isAir();
      }
      return canBeFuel(originalFuel) && (current == originalFuel || current.isAir()) && (settings == null || settings.mayConsume(originalFuel));
    }
    return false;
  }

  /**
   * Checks whether a block state can be considered for fuel consumption.
   * Air, states containing fluid, and existing fire are excluded.
   * Flammability and the originating source's fuel filter are separate checks.
   *
   * @param state prospective fuel.
   * @return whether the state is a fuel candidate.
   */
  public static boolean canBeFuel(BlockState state) {
    return !(state.isAir() || !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE) || state.getBlock() instanceof BaseFireBlock);
  }

  /**
   * Builds the shape and age state, where supported, of a selected fire source that can survive at the position.
   *
   * @param block selected source.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age assigned result age, clamped to the native fire range when supported.
   * @return the surviving state, or {@code null} if the block is not a fire source or cannot survive at the position.
   */
  @Nullable
  public static BlockState placementState(Block block, LevelReader level, BlockPos pos, int age) {
    if (block instanceof BaseFireBlock) {
      BlockState state = switch (block) {
        case VariantFireBlock variant -> variant.getStateForPlacement(level, pos);
        case FireBlock fire -> ((FireBlockAccessor) fire).invokeGetStateForPlacement(level, pos);
        default -> block.defaultBlockState();
      };
      if (state.canSurvive(level, pos)) {
        return state.hasProperty(FireBlock.AGE) ? state.setValue(FireBlock.AGE, Mth.clamp(age, 0, 15)) : state;
      }
    }
    return null;
  }

  /**
   * Finds an eligible source associated with the result fire and checks its incoming permission for cross-type spread.
   *
   * @param origin fire making the spread attempt.
   * @param fire result fire.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age assigned result age.
   * @param raining whether the result must tolerate rain.
   * @return an eligible state, or {@code null}.
   */
  @Nullable
  private static BlockState findResult(Fire origin, Fire fire, LevelReader level, BlockPos pos, int age, boolean raining) {
    boolean sameType = origin == fire;
    boolean incoming = FireManager.DEFAULT_FIRE_TYPE.equals(origin.getFireType()) ? fire.spread().fromVanilla() : fire.spread().fromCustom();
    for (Identifier id : fire.getComponentList(Fire.Component.SOURCE_BLOCK)) {
      Block block = BuiltInRegistries.BLOCK.getValue(id);
      if (sameType || (block instanceof VariantFireBlock variant ? variant.acceptsIncomingSpread(origin, incoming) : incoming)) {
        BlockState state = eligibleState(block, fire, level, pos, age, raining);
        if (state != null) {
          return state;
        }
      }
    }
    return null;
  }

  /**
   * Checks the result source's effective fire type, weather and support.
   *
   * @param block candidate source.
   * @param fire result fire.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age assigned result age.
   * @param raining whether the result must tolerate rain.
   * @return an eligible state, or {@code null}.
   */
  @Nullable
  private static BlockState eligibleState(Block block, Fire fire, LevelReader level, BlockPos pos, int age, boolean raining) {
    if ((!raining || fire.lifetime() != Fire.Lifetime.FINITE_RAIN_SENSITIVE) && block instanceof FireTyped typed && fire.getFireType().equals(typed.getFireType())) {
      return placementState(block, level, pos, age);
    }
    return null;
  }
}
