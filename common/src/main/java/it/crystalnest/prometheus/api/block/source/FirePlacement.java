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

import java.util.Objects;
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
   * @param target empty-space ignition or the original fuel state before any callback.
   * @return the selected source block state, or empty if no source qualifies.
   */
  public static Optional<BlockState> findSpreadResult(BaseFireBlock source, Level level, BlockPos pos, int age, SpreadTarget target) {
    if (source instanceof FireTyped typed && acceptsTarget(source, level.getBlockState(pos), target)) {
      Identifier type = typed.getFireType();
      Fire origin = FireManager.getFire(type);
      if (origin.getFireType().equals(type) && origin.getComponentList(Fire.Component.SOURCE_BLOCK).contains(BuiltInRegistries.BLOCK.getKey(source))) {
        Optional<Set<Identifier>> outgoingTypes = origin.spread().toTypes();
        boolean vanilla = FireManager.DEFAULT_FIRE_TYPE.equals(type);
        boolean raining = level.isRainingAt(pos) || target.fuel() == null && (level.isRainingAt(pos.north()) || level.isRainingAt(pos.south()) || level.isRainingAt(pos.east()) || level.isRainingAt(pos.west()));
        if (vanilla || outgoingTypes.map(types -> !types.isEmpty()).orElse(true)) {
          for (Fire candidate : FireManager.getFires()) {
            Identifier candidateType = candidate.getFireType();
            boolean allowed = vanilla ? candidate.spread().fromVanilla() : candidate.spread().fromCustom() && outgoingTypes.map(types -> types.contains(candidateType)).orElse(true);
            if (allowed && !type.equals(candidateType)) {
              BlockState state = findResult(candidate, level, pos, age, raining);
              if (state != null) {
                return Optional.of(state);
              }
            }
          }
        }
        BlockState ownSource = eligibleState(source, origin, level, pos, age, raining);
        return Optional.ofNullable(ownSource == null ? findResult(origin, level, pos, age, raining) : ownSource);
      }
    }
    return Optional.empty();
  }

  /**
   * Checks target occupancy and the originating variant's spread and fuel settings.
   *
   * @param source origin block.
   * @param current current destination state.
   * @param target kind of spread and its original fuel, if any.
   * @return whether the target can be considered for spread.
   */
  private static boolean acceptsTarget(BaseFireBlock source, BlockState current, SpreadTarget target) {
    FireSourceSettings settings = source instanceof VariantFireBlock variant ? variant.settings() : null;
    if (current.getFluidState().isEmpty() && (settings == null || settings.mode() == FireSourceSettings.Mode.SPREADING)) {
      BlockState fuel = target.fuel();
      if (fuel == null) {
        return current.isAir();
      }
      return canBeFuel(fuel) && (current == fuel || current.isAir()) && (settings == null || settings.mayConsume(fuel));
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
   * Finds an eligible source associated with the result fire.
   *
   * @param fire result fire.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age assigned result age.
   * @param raining whether the result must tolerate rain.
   * @return an eligible state, or {@code null}.
   */
  @Nullable
  private static BlockState findResult(Fire fire, LevelReader level, BlockPos pos, int age, boolean raining) {
    for (Identifier id : fire.getComponentList(Fire.Component.SOURCE_BLOCK)) {
      BlockState state = eligibleState(BuiltInRegistries.BLOCK.getValue(id), fire, level, pos, age, raining);
      if (state != null) {
        return state;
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

  /**
   * Describes the target of a spread attempt.
   *
   * @param fuel original fuel state for replacement, or {@code null} for empty-space ignition.
   */
  public record SpreadTarget(@Nullable BlockState fuel) {
    /**
     * Empty-space ignition.
     */
    public static final SpreadTarget EMPTY_SPACE = new SpreadTarget(null);

    /**
     * Creates a target for replacing fuel.
     *
     * @param fuel original fuel state taken before any callback.
     * @return fuel replacement target.
     */
    public static SpreadTarget fuelReplacement(BlockState fuel) {
      return new SpreadTarget(Objects.requireNonNull(fuel));
    }
  }
}
