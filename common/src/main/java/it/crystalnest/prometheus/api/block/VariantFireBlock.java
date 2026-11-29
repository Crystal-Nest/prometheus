package it.crystalnest.prometheus.api.block;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.type.FireTyped;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Fire source with configurable support and propagation rules.
 */
public class VariantFireBlock extends FireBlock implements FireTyped {
  /**
   * Fire type carried by the block.
   */
  private final Identifier fireType;

  /**
   * Rules fixed for this block's registration.
   */
  private final FireSourceSettings settings;

  /**
   * @param fireType fire type.
   * @param base allowed floor blocks.
   * @param properties block properties.
   */
  public VariantFireBlock(Identifier fireType, TagKey<Block> base, Properties properties) {
    this(fireType, FireSourceSettings.anchored(base), properties);
  }

  /**
   * @param fireType fire type.
   * @param base allowed floor blocks.
   * @param addDefaultProperties whether to apply the usual variant fire block properties, including the fire type's light.
   * @param properties block properties.
   */
  public VariantFireBlock(Identifier fireType, TagKey<Block> base, boolean addDefaultProperties, Properties properties) {
    this(fireType, FireSourceSettings.anchored(base), addDefaultProperties, properties);
  }

  /**
   * @param fireType fire type.
   * @param settings support and propagation settings.
   * @param properties block properties.
   */
  public VariantFireBlock(Identifier fireType, FireSourceSettings settings, Properties properties) {
    this(fireType, settings, true, properties);
  }

  /**
   * @param fireType fire type.
   * @param settings support and propagation settings.
   * @param addDefaultProperties whether to apply the usual variant fire block properties, including the fire type's light.
   * @param properties block properties.
   */
  public VariantFireBlock(Identifier fireType, FireSourceSettings settings, boolean addDefaultProperties, Properties properties) {
    super(addDefaultProperties ? addDefaultProperties(fireType, properties) : properties);
    this.fireType = fireType;
    this.settings = settings;
  }

  /**
   * Applies the usual variant fire block properties.
   *
   * @param fireType fire type supplying the default light.
   * @param properties initial properties.
   * @return properties with the variant fire defaults.
   */
  private static Properties addDefaultProperties(Identifier fireType, Properties properties) {
    return properties.replaceable().noCollision().instabreak().sound(SoundType.WOOL).pushReaction(PushReaction.POPPED).lightLevel(FireManager.lightLevel(fireType));
  }

  /**
   * Returns the source block's registration settings.
   *
   * @return immutable source settings.
   */
  public FireSourceSettings settings() {
    return settings;
  }

  /**
   * Checks whether a tagged support qualifies this block for generic ignition.
   *
   * @param level level containing the target.
   * @param pos prospective flame position.
   * @return whether a permitted support face matches the base tag.
   */
  public boolean matchesBase(BlockGetter level, BlockPos pos) {
    TagKey<Block> base = settings.base();
    return isTaggedSupport(level, pos, Direction.DOWN, base) || settings.mode() != FireSourceSettings.Mode.ANCHORED_FLOOR && PROPERTY_BY_DIRECTION.keySet().stream().anyMatch(direction -> isTaggedSupport(level, pos, direction, base));
  }

  /**
   * Checks whether the neighbor in a direction is a sturdy tagged support.
   *
   * @param level level containing the support.
   * @param pos flame position.
   * @param direction direction from the flame to the support.
   * @param tag allowed support blocks.
   * @return whether the support belongs to the tag and its face toward the flame is sturdy.
   */
  private static boolean isTaggedSupport(BlockGetter level, BlockPos pos, Direction direction, TagKey<Block> tag) {
    BlockPos support = pos.relative(direction);
    BlockState state = level.getBlockState(support);
    return state.is(tag) && state.isFaceSturdy(level, support, direction.getOpposite());
  }

  @Override
  protected @NonNull BlockState getStateForPlacement(@NonNull BlockGetter level, @NonNull BlockPos pos) {
    TagKey<Block> base = settings.base();
    BlockState result = defaultBlockState();
    if (!(settings.mode() == FireSourceSettings.Mode.ANCHORED_FLOOR || isTaggedSupport(level, pos, Direction.DOWN, base))) {
      for (var attachment : PROPERTY_BY_DIRECTION.entrySet()) {
        if (isTaggedSupport(level, pos, attachment.getKey(), base)) {
          result = result.setValue(attachment.getValue(), true);
        }
      }
    }
    return result;
  }

  @Override
  public boolean canSurvive(@NotNull BlockState state, @NotNull LevelReader level, @NotNull BlockPos pos) {
    return matchesBase(level, pos);
  }

  @Override
  protected @NonNull BlockState updateShape(
    @NotNull BlockState state,
    @NotNull LevelReader level,
    @NotNull ScheduledTickAccess ticks,
    @NotNull BlockPos pos,
    @NotNull Direction direction,
    @NotNull BlockPos neighborPos,
    @NotNull BlockState neighborState,
    @NotNull RandomSource random
  ) {
    return state.canSurvive(level, pos) ? getStateForPlacement(level, pos).setValue(AGE, state.getValue(AGE)) : Blocks.AIR.defaultBlockState();
  }

  @Override
  public void tick(@NotNull BlockState state, @NotNull ServerLevel level, @NotNull BlockPos pos, @NotNull RandomSource random) {
    int age = state.getValue(AGE);
    boolean canUpdate = level.canSpreadFireAround(pos);
    if ((canUpdate && !state.canSurvive(level, pos)) || (level.isRaining() && FireManager.getFire(fireType).lifetime() == Fire.Lifetime.FINITE_RAIN_SENSITIVE && isNearRain(level, pos) && random.nextFloat() < 0.2F + age * 0.03F)) {
      level.removeBlock(pos, false);
    } else {
      super.tick(state, level, pos, random);
    }
  }

  @Override
  public Identifier getFireType() {
    return fireType;
  }
}
