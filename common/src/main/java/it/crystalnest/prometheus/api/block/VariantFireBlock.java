package it.crystalnest.prometheus.api.block;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.block.source.FirePlacement;
import it.crystalnest.prometheus.api.block.source.FireSourceSettings;
import it.crystalnest.prometheus.api.block.source.FireSourceSettings.FuelTargets;
import it.crystalnest.prometheus.api.type.FireTyped;
import it.crystalnest.prometheus.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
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
import java.util.Optional;
import java.util.OptionalInt;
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
   * Applies native age transfer to a spreading flame.
   *
   * @param age origin age before this tick's age roll.
   * @param random random source for the transfer roll.
   * @return the resulting age.
   */
  private static int spreadAge(int age, RandomSource random) {
    return Math.min(MAX_AGE, age + random.nextInt(5) / 4);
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
    return isSupportFace(level, pos, Direction.DOWN) || PROPERTY_BY_DIRECTION.keySet().stream().anyMatch(direction -> isSupportFace(level, pos, direction));
  }

  /**
   * Checks whether the neighbor in a direction is a sturdy tagged support.
   *
   * @param level level containing the support.
   * @param pos flame position.
   * @param direction direction from the flame to the support.
   * @return whether the support belongs to the tag and its face toward the flame is sturdy.
   */
  private boolean isSupportFace(BlockGetter level, BlockPos pos, Direction direction) {
    if (direction == Direction.DOWN || settings.mode() != FireSourceSettings.Mode.ANCHORED_FLOOR) {
      BlockPos support = pos.relative(direction);
      BlockState state = level.getBlockState(support);
      return state.is(settings.base()) && state.isFaceSturdy(level, support, direction.getOpposite());
    }
    return false;
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.@NonNull Builder<Block, BlockState> builder) {
    builder.add(AGE, FireBlock.NORTH, FireBlock.EAST, FireBlock.SOUTH, FireBlock.WEST, FireBlock.UP);
  }

  @Override
  public @NonNull BlockState getStateForPlacement(@NonNull BlockPlaceContext context) {
    return getStateForPlacement(context.getLevel(), context.getClickedPos());
  }

  @Override
  protected @NonNull VoxelShape getShape(@NonNull BlockState state, @NonNull BlockGetter level, @NonNull BlockPos pos, @NonNull CollisionContext context) {
    return shapes.apply(state);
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

  /**
   * Builds this variant's placement state from the supported faces at a position.
   *
   * @param level level containing the target.
   * @param pos prospective flame position.
   * @return this variant's placement state.
   */
  public BlockState getStateForPlacement(BlockGetter level, BlockPos pos) {
    BlockState result = defaultBlockState();
    if (!(settings.mode() == FireSourceSettings.Mode.ANCHORED_FLOOR || isSupportFace(level, pos, Direction.DOWN))) {
      for (var attachment : PROPERTY_BY_DIRECTION.entrySet()) {
        if (isSupportFace(level, pos, attachment.getKey())) {
          result = result.setValue(attachment.getValue(), true);
        }
      }
    }
    return result;
  }

  @Override
  protected @NonNull BlockState updateShape(@NotNull BlockState state, @NotNull LevelReader level, @NotNull ScheduledTickAccess ticks, @NotNull BlockPos pos, @NotNull Direction direction, @NotNull BlockPos neighborPos, @NotNull BlockState neighborState, @NotNull RandomSource random) {
    return state.canSurvive(level, pos) ? getStateForPlacement(level, pos).setValue(AGE, state.getValue(AGE)) : Blocks.AIR.defaultBlockState();
  }

  @Override
  public boolean canSurvive(@NotNull BlockState state, @NotNull LevelReader level, @NotNull BlockPos pos) {
    return matchesBase(level, pos);
  }

  @Override
  public final void tick(@NotNull BlockState state, @NotNull ServerLevel level, @NotNull BlockPos pos, @NotNull RandomSource random) {
    int age = state.getValue(AGE);
    boolean canUpdate = level.canSpreadFireAround(pos);
    Fire.Lifetime lifetime = FireManager.getFire(getFireType()).lifetime();
    if ((canUpdate && !state.canSurvive(level, pos)) || (lifetime == Fire.Lifetime.FINITE_RAIN_SENSITIVE && level.isRaining() && isNearRain(level, pos) && random.nextFloat() < 0.2F + age * 0.03F)) {
      level.removeBlock(pos, false);
    } else {
      scheduleTick(level, pos);
      if (canUpdate) {
        int newAge = Mth.clamp(nextAge(state, level, pos, random), 0, MAX_AGE);
        if (newAge != age) {
          level.setBlock(pos, state.setValue(AGE, newAge), UPDATE_INVISIBLE | UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
        }
        if (lifetime == Fire.Lifetime.INDEFINITE || checkDryBurnout(level, pos, age, random)) {
          burnAdjacentFuel(level, pos, age, random);
          if (settings.mode() == FireSourceSettings.Mode.SPREADING && level.getBlockState(pos).is(this)) {
            spread(level, pos, age, random);
          }
        }
      }
    }
  }

  /**
   * Applies the outgoing hook for the shared spread resolver.
   *
   * @param destination prospective result fire.
   * @param allowedByFire outgoing decision before applying the block hook.
   * @return whether this source allows the outgoing transition.
   */
  public final boolean acceptsOutgoingSpread(Fire destination, boolean allowedByFire) {
    return allowsOutgoingSpreadTo(destination, allowedByFire);
  }

  /**
   * Applies the incoming hook for the shared spread resolver.
   *
   * @param origin fire making the spread attempt.
   * @param allowedByFire incoming decision before applying the block hook.
   * @return whether this source allows the incoming transition.
   */
  public final boolean acceptsIncomingSpread(Fire origin, boolean allowedByFire) {
    return allowsIncomingSpreadFrom(origin, allowedByFire);
  }

  /**
   * Chooses the flame's next age. The tick clamps it to the native range.
   *
   * @param state current flame state.
   * @param level level containing the flame.
   * @param pos flame position.
   * @param random random source for aging.
   * @return the next age.
   */
  protected int nextAge(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
    return state.getValue(AGE) + random.nextInt(3) / 2;
  }

  /**
   * Refines the outgoing cross-type permission for this block.
   *
   * @param destination prospective result fire.
   * @param allowedByFire decision supplied by the origin fire definition.
   * @return whether this source allows the outgoing transition.
   */
  protected boolean allowsOutgoingSpreadTo(Fire destination, boolean allowedByFire) {
    return allowedByFire;
  }

  /**
   * Refines the incoming cross-type permission for this block.
   *
   * @param origin fire making the spread attempt.
   * @param allowedByFire decision supplied by the destination fire definition.
   * @return whether this source allows the incoming transition.
   */
  protected boolean allowsIncomingSpreadFrom(Fire origin, boolean allowedByFire) {
    return allowedByFire;
  }

  /**
   * Overrides the burn odds for a potential fuel block. Called to evaluate both dry burnout and consumption.
   * A positive override qualifies the block as fuel for dry burnout, while a non-positive override excludes it in both checks.
   * The source's consumption filter applies only to consumption.
   *
   * @param fuel prospective fuel state.
   * @param level level containing the fuel.
   * @param pos fuel position.
   * @param face fuel face toward the flame.
   * @param nativeOdds burn odds supplied by the loader.
   * @return custom burn odds, or an empty result to defer to the loader's check for burnout or consumption.
   */
  protected OptionalInt fuelBurnOdds(BlockState fuel, LevelReader level, BlockPos pos, Direction face, int nativeOdds) {
    return OptionalInt.empty();
  }

  /**
   * Selects a non-fire replacement for fuel after a successful consumption roll.
   * <p>
   * Platform callbacks can change the block before this hook, so the current state may differ from the original fuel or be air.
   * Overrides that depend on the fuel remaining in place should compare the two states before choosing a replacement.<br>
   * An empty result uses the default outcome, which preserves a different non-air block left by a callback.<br>
   * <b>Supplied fire states are ignored.</b>
   *
   * @param originalFuel fuel state that passed the consumption roll.
   * @param currentState state at the fuel position when this hook runs.
   * @param level level containing the fuel position.
   * @param pos fuel position.
   * @param face fuel face toward the flame.
   * @return a transformed state, or an empty result to use the default outcome.
   */
  protected Optional<BlockState> fuelReplacement(BlockState originalFuel, BlockState currentState, LevelReader level, BlockPos pos, Direction face) {
    return Optional.empty();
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
   * Applies dry burnout to a finite flame using native and recognized custom fuel.
   *
   * @param level level containing the flame.
   * @param pos flame position.
   * @param age flame age before this tick's age roll.
   * @param random random source for the burnout roll.
   * @return whether the flame can proceed to fuel consumption and propagation.
   */
  private boolean checkDryBurnout(ServerLevel level, BlockPos pos, int age, RandomSource random) {
    BlockPos below = pos.below();
    for (Direction direction : Direction.values()) {
      if (canSustainFire(level, pos.relative(direction), direction.getOpposite())) {
        if (age == MAX_AGE && random.nextInt(4) == 0 && !canSustainFire(level, below, Direction.UP)) {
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
   * Checks whether a neighbor counts as fuel for dry burnout.
   *
   * @param level level containing the fuel.
   * @param pos fuel position.
   * @param face fuel face toward the flame.
   * @return whether the custom odds override or, in its absence, native flammability qualifies the neighbor.
   */
  private boolean canSustainFire(Level level, BlockPos pos, Direction face) {
    BlockState fuel = level.getBlockState(pos);
    if (FirePlacement.canBeFuel(fuel)) {
      OptionalInt odds = fuelBurnOdds(fuel, level, pos, face, Services.FIRE_SPREAD.getBurnOdds(level, pos, face));
      if (odds.isPresent()) {
        return odds.getAsInt() > 0;
      }
    }
    return Services.FIRE_SPREAD.canBurn(level, pos, face);
  }

  /**
   * Attempts to consume fuel on the source's configured adjacent faces.
   *
   * @param level level containing the flame.
   * @param pos origin flame position.
   * @param age origin age before this tick's age roll.
   * @param random random source for consumption.
   */
  private void burnAdjacentFuel(ServerLevel level, BlockPos pos, int age, RandomSource random) {
    int increasedBurnout = level.environmentAttributes().getValue(EnvironmentAttributes.INCREASED_FIRE_BURNOUT, pos) ? 50 : 0;
    for (Direction direction : FUEL_DIRECTIONS) {
      if (settings.fuelTargets() == FuelTargets.ALL_ADJACENT || isSupportFace(level, pos, direction)) {
        tryBurnFuel(level, pos.relative(direction), direction.getOpposite(), (direction.getAxis() == Direction.Axis.Y ? 250 : 300) - increasedBurnout, age, random);
      }
    }
  }

  /**
   * Attempts nearby empty-space spread using the native odds and search range.
   * Overrides can use {@link #trySpreadIntoAir(Level, BlockPos, int, RandomSource)} after choosing a target and rolling their ignition odds.
   *
   * @param level level containing the flame.
   * @param pos origin flame position.
   * @param age origin age before this tick's age roll.
   * @param random random source for propagation.
   */
  protected void spread(ServerLevel level, BlockPos pos, int age, RandomSource random) {
    boolean increasedBurnout = level.environmentAttributes().getValue(EnvironmentAttributes.INCREASED_FIRE_BURNOUT, pos);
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
                trySpreadIntoAir(level, target, age, random);
              }
            }
          }
        }
      }
    }
  }

  /**
   * Attempts to place a flame at an empty target after a successful ignition roll.
   *
   * @param level level containing the target.
   * @param pos prospective flame position.
   * @param age origin age before this tick's age roll.
   * @param random random source for age transfer.
   * @return whether a flame was placed.
   */
  protected final boolean trySpreadIntoAir(Level level, BlockPos pos, int age, RandomSource random) {
    return FirePlacement.findSpreadResult(this, level, pos, spreadAge(age, random), null).map(result -> level.setBlockAndUpdate(pos, result)).orElse(false);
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
      int nativeOdds = Services.FIRE_SPREAD.getBurnOdds(level, pos, face);
      if (random.nextInt(chance) < fuelBurnOdds(fuel, level, pos, face, nativeOdds).orElse(nativeOdds)) {
        Services.FIRE_SPREAD.consumeFuel(level, pos, face, () -> finishFuelBurn(level, pos, face, fuel, age, random));
      }
    }
  }

  /**
   * Applies the custom or default result when a consumption roll succeeds.
   *
   * @param level level containing the fuel.
   * @param pos fuel position.
   * @param face fuel face toward the flame.
   * @param fuel original fuel state.
   * @param age origin age before this tick's age roll.
   * @param random random source for the default flame outcome.
   */
  private void finishFuelBurn(Level level, BlockPos pos, Direction face, BlockState fuel, int age, RandomSource random) {
    BlockState replacement = fuelReplacement(fuel, level.getBlockState(pos), level, pos, face).orElse(null);
    if (replacement == null) {
      BlockState result = settings.mode() == FireSourceSettings.Mode.SPREADING && random.nextInt(age + 10) < 5 ? FirePlacement.findSpreadResult(this, level, pos, spreadAge(age, random), fuel).orElse(null) : null;
      if (result != null) {
        level.setBlockAndUpdate(pos, result);
      } else if (level.getBlockState(pos) == fuel) {
        level.removeBlock(pos, false);
      }
    } else if (!(replacement.getBlock() instanceof BaseFireBlock || replacement.is(BlockTags.FIRE))) {
      level.setBlockAndUpdate(pos, replacement);
    }
  }

  @Override
  public Identifier getFireType() {
    return fireType;
  }
}
