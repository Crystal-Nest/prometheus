package it.crystalnest.prometheus.api.block;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.block.source.FirePlacement;
import it.crystalnest.prometheus.api.block.source.FirePlacement.SpreadTarget;
import it.crystalnest.prometheus.api.block.source.FireSourceSettings;
import it.crystalnest.prometheus.api.type.FireTyped;
import it.crystalnest.prometheus.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.function.Function;

import static net.minecraft.world.level.block.FireBlock.AGE;
import static net.minecraft.world.level.block.FireBlock.MAX_AGE;
import static net.minecraft.world.level.block.FireBlock.PROPERTY_BY_DIRECTION;

/**
 * Fire source with configurable support and propagation rules.
 */
public class VariantFireBlock extends BaseFireBlock implements FireTyped {
  /**
   * Order of the native attempts to consume adjacent fuel.
   */
  private static final List<Direction> FUEL_DIRECTIONS = List.of(Direction.EAST, Direction.WEST, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH);

  /**
   * Fire type carried by the block.
   */
  private final Identifier fireType;

  /**
   * Rules fixed for this block's registration.
   */
  private final FireSourceSettings settings;

  /**
   * Vanilla outlines cached by attachment state.
   */
  private final Function<BlockState, VoxelShape> shapes;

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
    super(addDefaultProperties ? addDefaultProperties(fireType, properties) : properties, FireManager.getProperty(fireType, Fire::getDamage));
    this.fireType = fireType;
    this.settings = settings;
    BlockState initial = stateDefinition.any().setValue(AGE, 0);
    for (var property : PROPERTY_BY_DIRECTION.values()) {
      initial = initial.setValue(property, false);
    }
    registerDefaultState(initial);
    shapes = getShapeForEachState(VariantFireBlock::shapeForState, AGE);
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
  protected void createBlockStateDefinition(StateDefinition.@NonNull Builder<Block, BlockState> builder) {
    builder.add(AGE, FireBlock.NORTH, FireBlock.EAST, FireBlock.SOUTH, FireBlock.WEST, FireBlock.UP);
  }

  @Override
  protected @NonNull VoxelShape getShape(@NonNull BlockState state, @NonNull BlockGetter level, @NonNull BlockPos pos, @NonNull CollisionContext context) {
    return shapes.apply(state);
  }

  /**
   * Obtains the native outline for the variant's attachment properties.
   *
   * @param state variant fire state.
   * @return native fire outline.
   */
  private static VoxelShape shapeForState(BlockState state) {
    BlockState normal = Blocks.FIRE.defaultBlockState();
    for (var property : PROPERTY_BY_DIRECTION.values()) {
      normal = normal.setValue(property, state.getValue(property));
    }
    return normal.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
  }

  @Override
  public @NonNull BlockState getStateForPlacement(@NonNull BlockPlaceContext context) {
    return getStateForPlacement(context.getLevel(), context.getClickedPos());
  }

  /**
   * Builds this variant's placement state from the supported faces at a position.
   *
   * @param level level containing the target.
   * @param pos prospective flame position.
   * @return this variant's placement state.
   */
  public BlockState getStateForPlacement(BlockGetter level, BlockPos pos) {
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
  protected boolean canBurn(@NonNull BlockState state) {
    return Services.FIRE_SPREAD.getIgniteOdds(state) > 0;
  }

  @Override
  protected void onPlace(@NonNull BlockState state, @NonNull Level level, @NonNull BlockPos pos, @NonNull BlockState oldState, boolean movedByPiston) {
    super.onPlace(state, level, pos, oldState, movedByPiston);
    scheduleTick(level, pos);
  }

  @Override
  public void tick(@NotNull BlockState state, @NotNull ServerLevel level, @NotNull BlockPos pos, @NotNull RandomSource random) {
    int age = state.getValue(AGE);
    boolean canUpdate = level.canSpreadFireAround(pos);
    Fire.Lifetime lifetime = FireManager.getFire(fireType).lifetime();
    if ((canUpdate && !state.canSurvive(level, pos)) || (lifetime == Fire.Lifetime.FINITE_RAIN_SENSITIVE && level.isRaining() && isNearRain(level, pos) && random.nextFloat() < 0.2F + age * 0.03F)) {
      level.removeBlock(pos, false);
    } else {
      scheduleTick(level, pos);
      if (canUpdate) {
        int newAge = Math.min(MAX_AGE, age + random.nextInt(3) / 2);
        if (newAge != age) {
          level.setBlock(pos, state.setValue(AGE, newAge), UPDATE_INVISIBLE | UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
        }
        if ((lifetime == Fire.Lifetime.INDEFINITE || checkDryBurnout(level, pos, age, random)) && settings.mode() == FireSourceSettings.Mode.SPREADING) {
          spread(level, pos, age, random);
        }
      }
    }
  }

  /**
   * Schedules the next tick at the native fire interval.
   *
   * @param level level containing the flame.
   * @param pos flame position.
   */
  private void scheduleTick(Level level, BlockPos pos) {
    level.scheduleTick(pos, this, 30 + level.getRandom().nextInt(10));
  }

  /**
   * Checks for rain at the flame or one of its horizontal neighbors.
   *
   * @param level level containing the flame.
   * @param pos flame position.
   * @return whether rain reaches the area.
   */
  private static boolean isNearRain(Level level, BlockPos pos) {
    return level.isRainingAt(pos) || level.isRainingAt(pos.west()) || level.isRainingAt(pos.east()) || level.isRainingAt(pos.north()) || level.isRainingAt(pos.south());
  }

  /**
   * Applies native dry burnout to a finite flame.
   *
   * @param level level containing the flame.
   * @param pos flame position.
   * @param age flame age before this tick's age roll.
   * @param random random source for the burnout roll.
   * @return whether the flame can proceed to propagation.
   */
  private static boolean checkDryBurnout(ServerLevel level, BlockPos pos, int age, RandomSource random) {
    BlockPos below = pos.below();
    for (Direction direction : Direction.values()) {
      if (Services.FIRE_SPREAD.canBurn(level, pos.relative(direction), direction.getOpposite())) {
        if (age == MAX_AGE && random.nextInt(4) == 0 && !Services.FIRE_SPREAD.canBurn(level, below, Direction.UP)) {
          level.removeBlock(pos, false);
          return false;
        }
        return true;
      }
    }
    if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP) || age > 3) {
      level.removeBlock(pos, false);
    }
    return false;
  }

  /**
   * Runs the adjacent-fuel and nearby empty-space spread attempts using Minecraft 26.3's odds and search range.
   *
   * @param level level containing the flame.
   * @param pos origin flame position.
   * @param age origin age before this tick's age roll.
   * @param random random source for propagation.
   */
  private void spread(ServerLevel level, BlockPos pos, int age, RandomSource random) {
    boolean increasedBurnout = level.environmentAttributes().getValue(EnvironmentAttributes.INCREASED_FIRE_BURNOUT, pos);
    for (Direction direction : FUEL_DIRECTIONS) {
      int chance = (direction.getAxis() == Direction.Axis.Y ? 250 : 300) - (increasedBurnout ? 50 : 0);
      tryBurnFuel(level, pos.relative(direction), direction.getOpposite(), chance, age, random);
    }
    BlockPos.MutableBlockPos target = new BlockPos.MutableBlockPos();
    for (int x = -1; x <= 1; x++) {
      for (int z = -1; z <= 1; z++) {
        for (int y = -1; y <= 4; y++) {
          if (x != 0 || y != 0 || z != 0) {
            target.setWithOffset(pos, x, y, z);
            int igniteOdds = getIgniteOdds(level, target);
            if (igniteOdds > 0) {
              int chance = (igniteOdds + 40 + level.getDifficulty().getId() * 7) / (age + 30);
              if (increasedBurnout) {
                chance /= 2;
              }
              if (chance > 0 && random.nextInt(100 * Math.max(1, y)) <= chance) {
                BlockState result = FirePlacement.findSpreadResult(this, level, target, spreadAge(age, random), SpreadTarget.EMPTY_SPACE).orElse(null);
                if (result != null) {
                  level.setBlockAndUpdate(target, result);
                }
              }
            }
          }
        }
      }
    }
  }

  /**
   * Returns the highest ignition odds from neighboring fuel for an empty target.
   *
   * @param level level containing the target.
   * @param pos target position.
   * @return the highest contributing odds, or zero for an occupied target.
   */
  private static int getIgniteOdds(LevelReader level, BlockPos pos) {
    int odds = 0;
    if (level.isEmptyBlock(pos)) {
      for (Direction direction : Direction.values()) {
        odds = Math.max(odds, Services.FIRE_SPREAD.getIgniteOdds(level, pos.relative(direction), direction.getOpposite()));
      }
    }
    return odds;
  }

  /**
   * Attempts to consume adjacent fuel and optionally replace it with a flame.
   *
   * @param level level containing the fuel.
   * @param pos fuel position.
   * @param face fuel face toward the flame.
   * @param chance bound for the fuel consumption roll.
   * @param age origin age before this tick's age roll.
   * @param random random source for the attempt.
   */
  private void tryBurnFuel(Level level, BlockPos pos, Direction face, int chance, int age, RandomSource random) {
    BlockState fuel = level.getBlockState(pos);
    if (FirePlacement.canBeFuel(fuel) && settings.mayConsume(fuel)) {
      int odds = Services.FIRE_SPREAD.getBurnOdds(level, pos, face);
      if (random.nextInt(chance) < odds) {
        Services.FIRE_SPREAD.consumeFuel(level, pos, face, () -> {
          BlockState result = random.nextInt(age + 10) < 5
            ? FirePlacement.findSpreadResult(this, level, pos, spreadAge(age, random), SpreadTarget.fuelReplacement(fuel)).orElse(null)
            : null;
          if (result != null) {
            level.setBlockAndUpdate(pos, result);
          } else if (level.getBlockState(pos) == fuel) {
            level.removeBlock(pos, false);
          }
        });
      }
    }
  }

  /**
   * Applies native age transfer to a spreading flame.
   *
   * @param age origin age before this tick's age roll.
   * @param random random source for the transfer roll.
   * @return the resulting age.
   */
  private static int spreadAge(int age, RandomSource random) {
    return Math.min(MAX_AGE, age + random.nextInt(5) / 4);
  }

  @Override
  public Identifier getFireType() {
    return fireType;
  }
}
