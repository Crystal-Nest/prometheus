package it.crystalnest.prometheus.api;

import it.crystalnest.cobweb.api.block.entity.DynamicBlockEntityType;
import it.crystalnest.cobweb.api.registry.CobwebEntry;
import it.crystalnest.cobweb.api.registry.CobwebRegistry;
import it.crystalnest.prometheus.Constants;
import it.crystalnest.prometheus.QuadriFunction;
import it.crystalnest.prometheus.api.block.FireSourceSettings;
import it.crystalnest.prometheus.api.block.VariantCampfireBlock;
import it.crystalnest.prometheus.api.block.VariantFireBlock;
import it.crystalnest.prometheus.api.block.entity.VariantCampfireBlockEntity;
import it.crystalnest.prometheus.api.type.FireTypeChanger;
import it.crystalnest.prometheus.api.type.FireTyped;
import it.crystalnest.prometheus.mixin.FireBlockAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.function.TriFunction;
import org.apache.logging.log4j.util.Strings;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Static manager for registered Fires.
 */
public final class FireManager {
  /**
   * Fire type of Vanilla Fire.
   */
  public static final Identifier DEFAULT_FIRE_TYPE = Identifier.withDefaultNamespace("fire");

  /**
   * Fire type of Soul Fire.
   */
  public static final Identifier SOUL_FIRE_TYPE = Identifier.withDefaultNamespace("soul");

  /**
   * Fire type of Copper Fire.
   */
  public static final Identifier COPPER_FIRE_TYPE = Identifier.withDefaultNamespace("copper");

  /**
   * Default {@link Fire} used as fallback to retrieve default properties.
   */
  @SuppressWarnings("DataFlowIssue")
  public static final Fire DEFAULT_FIRE = new Fire(
    DEFAULT_FIRE_TYPE,
    Fire.Builder.DEFAULT_LIGHT,
    Fire.Builder.DEFAULT_DAMAGE,
    Fire.Builder.DEFAULT_INVERT_HEAL_AND_HARM,
    Fire.Lifetime.FINITE_RAIN_SENSITIVE,
    Fire.Builder.DEFAULT_ON_CAMPFIRE_GETTER,
    Fire.Builder.DEFAULT_IN_FIRE_GETTER,
    Fire.Builder.DEFAULT_ON_FIRE_GETTER,
    Fire.Builder.DEFAULT_BEHAVIOR,
    Map.ofEntries(
      Map.entry(Fire.Component.SOURCE_BLOCK, List.of(BuiltInRegistries.BLOCK.getKey(Blocks.FIRE))),
      Map.entry(Fire.Component.CAMPFIRE_BLOCK, List.of(BuiltInRegistries.BLOCK.getKey(Blocks.CAMPFIRE))),
      Map.entry(Fire.Component.CAMPFIRE_ITEM, List.of(BuiltInRegistries.ITEM.getKey(Items.CAMPFIRE))),
      Map.entry(Fire.Component.LANTERN_BLOCK, List.of(BuiltInRegistries.BLOCK.getKey(Blocks.LANTERN))),
      Map.entry(Fire.Component.LANTERN_ITEM, List.of(BuiltInRegistries.ITEM.getKey(Items.LANTERN))),
      Map.entry(Fire.Component.TORCH_BLOCK, List.of(BuiltInRegistries.BLOCK.getKey(Blocks.TORCH))),
      Map.entry(Fire.Component.WALL_TORCH_BLOCK, List.of(BuiltInRegistries.BLOCK.getKey(Blocks.WALL_TORCH))),
      Map.entry(Fire.Component.TORCH_ITEM, List.of(BuiltInRegistries.ITEM.getKey(Items.TORCH))),
      Map.entry(Fire.Component.FLAME_PARTICLE, List.of(BuiltInRegistries.PARTICLE_TYPE.getKey(ParticleTypes.FLAME))),
      Map.entry(Fire.Component.FIRE_CHARGE_ITEM, List.of(BuiltInRegistries.ITEM.getKey(Items.FIRE_CHARGE)))
    )
  );

  /**
   * {@link ConcurrentHashMap} of all registered {@link Fire Fires}.
   */
  private static final ConcurrentHashMap<Identifier, Fire> FIRES = new ConcurrentHashMap<>();

  /**
   * Additional result types allowed for each registered source block ID.
   */
  private static final Map<Identifier, Set<Identifier>> crossTypeResults = new ConcurrentHashMap<>();

  /**
   * Default {@link DynamicBlockEntityType} for custom campfires.
   */
  @ApiStatus.Internal
  private static CobwebEntry<DynamicBlockEntityType<@NotNull VariantCampfireBlockEntity>> variantCampfireEntityType;

  /**
   * Whether this class has already been loaded.
   */
  private static boolean LOADED = false;

  private FireManager() {}

  /**
   * Default {@link DynamicBlockEntityType} for custom campfires.<br>
   * Access only <b>during or after</b> mod initialization.
   *
   * @return default {@link DynamicBlockEntityType} for custom campfires.
   */
  public static CobwebEntry<DynamicBlockEntityType<@NotNull VariantCampfireBlockEntity>> getVariantCampfireEntityType() {
    return variantCampfireEntityType;
  }

  /**
   * Loads this class.<br>
   * <strong>Internal usage, do not call elsewhere!</strong>
   *
   * @throws IllegalStateException if called more than once.
   */
  @ApiStatus.Internal
  public static synchronized void load() {
    if (LOADED) {
      throw new IllegalStateException("FireManager was already loaded");
    }
    LOADED = true;
    registerFire(DEFAULT_FIRE);
    variantCampfireEntityType = CobwebRegistry.of(Registries.BLOCK_ENTITY_TYPE, Constants.MOD_ID).register(
      "custom_campfire",
      () -> DynamicBlockEntityType.of(VariantCampfireBlockEntity::new, state -> FireManager.getComponentList(Fire.Component.CAMPFIRE_BLOCK).stream().filter(VariantCampfireBlock.class::isInstance).toList().contains(state.getBlock()))
    );
    FireRegistrar.load();
  }

  /**
   * Returns a new {@link Fire.Builder}.
   *
   * @param modId {@code modId} of the new {@link Fire} to build.
   * @param fireId {@code fireId} of the new {@link Fire} to build.
   * @return a new {@link Fire.Builder}.
   */
  public static Fire.Builder fireBuilder(String modId, String fireId) {
    return new Fire.Builder(modId, fireId);
  }

  /**
   * Returns a new {@link Fire.Builder}.
   *
   * @param fireType {@link Identifier} of the new {@link Fire} to build.
   * @return a new {@link Fire.Builder}.
   */
  public static Fire.Builder fireBuilder(Identifier fireType) {
    return new Fire.Builder(fireType);
  }

  /**
   * Attempts to register the given {@link Fire}.<br>
   * If the {@link Fire#fireType} is already registered, logs an error.
   *
   * @param fire {@link Fire} to register.
   * @return whether the registration is successful.
   */
  @Nullable
  public static synchronized Fire registerFire(Fire fire) {
    Fire previous = FIRES.computeIfAbsent(fire.getFireType(), key -> {
      // Need to manually set the fire type for blocks registered via data packs.
      Fire.Component.SOURCE_BLOCK.getOptionalValues(fire).forEach(setTypeOrWarn(key));
      Fire.Component.CAMPFIRE_BLOCK.getOptionalValues(fire).forEach(setTypeOrWarn(key));
      Fire.Component.LANTERN_BLOCK.getOptionalValues(fire).forEach(setTypeOrWarn(key));
      Fire.Component.TORCH_BLOCK.getOptionalValues(fire).forEach(setTypeOrWarn(key));
      Fire.Component.WALL_TORCH_BLOCK.getOptionalValues(fire).forEach(setTypeOrWarn(key));
      return fire;
    });
    if (previous != fire) {
      Identifier fireType = fire.getFireType();
      Constants.LOGGER.error("Fire [{}] was already registered with the following value: {}", fireType, getFire(fireType));
      return null;
    }
    Constants.LOGGER.debug("Successfully registered Fire [{}]", fire);
    return fire;
  }

  /**
   * Attempts to set the given fire type to the given block.<br>
   * Logs a warning if unsuccessful.
   *
   * @param fireType fire type.
   * @return lambda to set the block's fire type if possible.
   */
  private static @NotNull Consumer<Optional<Block>> setTypeOrWarn(Identifier fireType) {
    return value -> value.ifPresent(block -> {
      if (block instanceof FireTypeChanger fireTypeChanger && (block != Blocks.FIRE || DEFAULT_FIRE_TYPE.equals(fireType))) {
        fireTypeChanger.setFireType(fireType);
      } else {
        Constants.LOGGER.warn("Could not set Fire Type [{}] for block [{}]\nThings might not work as expected!\nYou can ignore this warning if this was intended", fireType, block);
      }
    });
  }

  /**
   * Attempts to register all the given {@link Fire}s.
   *
   * @param fires {@link Fire}s to register.
   * @return an {@link Map} with the outcome of each registration attempt.
   */
  public static synchronized Map<Identifier, @Nullable Fire> registerFires(Fire... fires) {
    return registerFires(List.of(fires));
  }

  /**
   * Attempts to register all the given {@link Fire}s.
   *
   * @param fires {@link Fire}s to register.
   * @return an {@link Map} with the outcome of each registration attempt.
   */
  public static synchronized Map<Identifier, @Nullable Fire> registerFires(List<Fire> fires) {
    HashMap<Identifier, @Nullable Fire> outcomes = new HashMap<>();
    for (Fire fire : fires) {
      outcomes.put(fire.getFireType(), registerFire(fire));
    }
    return outcomes;
  }

  /**
   * Unregisters the specified fire.<br>
   * Internally use only, do not use elsewhere!
   *
   * @param fireType fire type.
   * @return whether the fire was previously registered.
   */
  @Nullable
  @ApiStatus.Internal
  public static synchronized Fire unregisterFire(Identifier fireType) {
    if (!DEFAULT_FIRE_TYPE.equals(fireType)) {
      return FIRES.remove(fireType);
    }
    return null;
  }

  /**
   * Returns the {@link Fire} registered with the given {@code id}.<br>
   * Returns {@link #DEFAULT_FIRE} if no {@link Fire} is registered with the given {@code modId} and {@code fireId}.
   *
   * @param modId mod ID.
   * @param fireId fire ID.
   * @return registered {@link Fire} or {@link #DEFAULT_FIRE}.
   */
  public static Fire getFire(@Nullable String modId, @Nullable String fireId) {
    return isValidModId(modId) && isValidFireId(fireId) ? getFire(fireType(modId, fireId)) : DEFAULT_FIRE;
  }

  /**
   * Returns the {@link Fire} registered with the given {@code id}.<br>
   * Returns {@link #DEFAULT_FIRE} if no {@link Fire} is registered with the given {@code fireType}.
   *
   * @param fireType fire type.
   * @return registered {@link Fire} or {@link #DEFAULT_FIRE}.
   */
  public static Fire getFire(@Nullable Identifier fireType) {
    return FIRES.getOrDefault(ensure(fireType), DEFAULT_FIRE);
  }

  /**
   * Finds a fresh placement state for a registered fire type.
   *
   * @param fireType requested type.
   * @param level level containing the target.
   * @param pos prospective flame position.
   * @return an eligible source state, or an empty result if the type or a viable source is unavailable.
   */
  public static Optional<BlockState> findFirePlacement(Identifier fireType, LevelReader level, BlockPos pos) {
    if (isRegisteredType(fireType) && level.isEmptyBlock(pos) && level.getFluidState(pos).isEmpty()) {
      return Optional.ofNullable(findResult(getFire(fireType), level, pos, 0, false));
    }
    return Optional.empty();
  }

  /**
   * Adds an allowed spread result for a source block.
   *
   * @param source registered source block ID.
   * @param result allowed result fire type.
   */
  static void allowCrossTypeSpread(Identifier source, Identifier result) {
    crossTypeResults.computeIfAbsent(source, key -> ConcurrentHashMap.newKeySet()).add(result);
  }

  /**
   * Finds a valid variant chosen by its base tag during fresh, untyped ignition.
   *
   * @param level target level.
   * @param pos prospective flame position.
   * @return an eligible variant state, or {@code null} to use vanilla ignition.
   */
  @Nullable
  @ApiStatus.Internal
  public static BlockState findBaseMatch(LevelReader level, BlockPos pos) {
    if (level.getFluidState(pos).isEmpty()) {
      for (Fire fire : getFires()) {
        for (Identifier id : sourceIds(fire)) {
          if (BuiltInRegistries.BLOCK.getValue(id) instanceof VariantFireBlock variant && variant.matchesBase(level, pos)) {
            BlockState state = placementState(variant, level, pos, 0);
            if (state != null) {
              return state;
            }
          }
        }
      }
    }
    return null;
  }

  /**
   * Chooses one eligible fire for a native propagation attempt.
   *
   * @param source block initiating the attempt.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age age computed by the native spread tick.
   * @param nearRain whether the native path checks rain at neighboring positions.
   * @return the eligible result, or {@code null} when no flame should appear.
   */
  @Nullable
  @ApiStatus.Internal
  public static BlockState findSpread(FireBlock source, Level level, BlockPos pos, int age, boolean nearRain) {
    if (level.getFluidState(pos).isEmpty()) {
      VariantFireBlock variant = source instanceof VariantFireBlock block ? block : null;
      Identifier sourceType = variant == null ? DEFAULT_FIRE_TYPE : variant.getFireType();
      FireSourceSettings settings = variant == null ? null : variant.settings();
      boolean raining = level.isRainingAt(pos) || nearRain && (level.isRainingAt(pos.north()) || level.isRainingAt(pos.south()) || level.isRainingAt(pos.east()) || level.isRainingAt(pos.west()));
      Set<Identifier> additional = crossTypeResults.getOrDefault(BuiltInRegistries.BLOCK.getKey(source), Set.of());
      if (settings == null ? !additional.isEmpty() : settings.crossTypeSpread()) {
        for (Fire fire : getFires()) {
          Identifier result = fire.getFireType();
          if (!sourceType.equals(result) && (additional.contains(result) || settings != null && (settings.allowedResultTypes().isEmpty() || settings.allowedResultTypes().contains(result)))) {
            BlockState state = findResult(fire, level, pos, age, raining);
            if (state != null) {
              return state;
            }
          }
        }
      }
      Fire fire = getFire(sourceType);
      BlockState ownSource = eligibleState(source, fire, level, pos, age, raining);
      return ownSource == null && isRegisteredType(sourceType) ? findResult(fire, level, pos, age, raining) : ownSource;
    }
    return null;
  }

  /**
   * Finds an eligible source block associated with the given fire.
   *
   * @param fire candidate fire.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age age assigned to the prospective state.
   * @param raining whether the prospective state must tolerate rain.
   * @return the eligible state, or {@code null}.
   */
  @Nullable
  private static BlockState findResult(Fire fire, LevelReader level, BlockPos pos, int age, boolean raining) {
    for (Identifier id : sourceIds(fire)) {
      BlockState state = eligibleState(BuiltInRegistries.BLOCK.getValue(id), fire, level, pos, age, raining);
      if (state != null) {
        return state;
      }
    }
    return null;
  }

  /**
   * Checks whether the candidate can survive at the destination and tolerate its weather.
   *
   * @param block candidate source block.
   * @param fire candidate fire definition.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age age assigned to the prospective state.
   * @param raining whether the prospective state must tolerate rain.
   * @return the eligible state, or {@code null}.
   */
  @Nullable
  private static BlockState eligibleState(Block block, Fire fire, LevelReader level, BlockPos pos, int age, boolean raining) {
    Identifier type = fire.getFireType();
    VariantFireBlock variant = block instanceof VariantFireBlock source ? source : null;
    if ((block != Blocks.FIRE || DEFAULT_FIRE_TYPE.equals(type))
      && (variant == null || variant.getFireType().equals(type))
      && (!raining || fire.lifetime() != Fire.Lifetime.FINITE_RAIN_SENSITIVE)) {
      return placementState(block, level, pos, age);
    }
    return null;
  }

  /**
   * Creates the state of a particular source without generic fire selection.
   *
   * @param block candidate source block.
   * @param level target level.
   * @param pos prospective flame position.
   * @param age age assigned to the prospective state.
   * @return its state, or {@code null} if the block is not a viable fire source.
   */
  @Nullable
  private static BlockState placementState(Block block, LevelReader level, BlockPos pos, int age) {
    if (block instanceof BaseFireBlock) {
      BlockState state = block instanceof FireBlock ? ((FireBlockAccessor) block).invokeGetStateForPlacement(level, pos) : block.defaultBlockState();
      if (state.canSurvive(level, pos)) {
        return state.hasProperty(FireBlock.AGE) ? state.setValue(FireBlock.AGE, age) : state;
      }
    }
    return null;
  }

  /**
   * Returns the source IDs of a fire in component order.
   *
   * @param fire fire definition.
   * @return immutable source IDs, possibly empty.
   */
  private static List<Identifier> sourceIds(Fire fire) {
    var ids = fire.getComponentList(Fire.Component.SOURCE_BLOCK);
    return ids == null ? List.of() : ids;
  }

  /**
   * Returns the list of all registered {@link Fire}s.
   *
   * @return the list of all registered {@link Fire}s.
   */
  public static List<Fire> getFires() {
    return FIRES.values().stream().toList();
  }

  /**
   * Returns the specified property of the specified fire.<br>
   * Defaults to the property of the {@link #DEFAULT_FIRE} if the specified fire is not registered.
   *
   * @param fireType fire type.
   * @param getter property getter (use a method from the {@link Fire} class).
   * @param <T> property type.
   * @return property value.
   */
  public static <T> T getProperty(Identifier fireType, Function<Fire, T> getter) {
    return getter.apply(getFire(fireType));
  }

  /**
   * Returns the list of the specified property from all the registered fires.<br>
   * This list will have as many elements as there are registered fires.
   *
   * @param getter property getter.
   * @param <T> property type.
   * @return property list.
   */
  public static <T> List<T> getPropertyList(Function<Fire, T> getter) {
    return FIRES.values().stream().map(getter).toList();
  }

  /**
   * Returns the specified damage source retrieved from the {@link Fire} damage source getter.
   *
   * @param entity entity.
   * @param fireType fire type.
   * @param getter damage source getter (use a method from the {@link Fire} class).
   * @return the correct damage source for the specified fire.
   */
  public static DamageSource getDamageSource(Entity entity, Identifier fireType, BiFunction<Fire, Entity, DamageSource> getter) {
    return getter.apply(getFire(fireType), entity);
  }

  /**
   * Returns the specified component of the specified fire.<br>
   * Defaults to the component of the {@link #DEFAULT_FIRE} if the specified fire is not registered.<br>
   * There might be multiple values for the same component; to retrieve them all use {@link #getComponentIds(Identifier, Fire.Component)} instead.
   *
   * @param fireType fire type.
   * @param component component.
   * @return component {@link Identifier}.
   */
  @Nullable
  public static Identifier getComponentId(Identifier fireType, Fire.Component<?, ?> component) {
    return getFire(fireType).getComponent(component);
  }

  /**
   * Returns the specified component of the specified fire.<br>
   * Defaults to the component of the {@link #DEFAULT_FIRE} if the specified fire is not registered.
   *
   * @param fireType fire type.
   * @param component component.
   * @return component {@link Identifier}.
   */
  @Nullable
  public static List<Identifier> getComponentIds(Identifier fireType, Fire.Component<?, ?> component) {
    return getFire(fireType).getComponentList(component);
  }

  /**
   * Returns the specified component value of the specified fire.<br>
   * Defaults to the component value of the {@link #DEFAULT_FIRE} if the specified fire is not registered.<br>
   * There might be multiple values for the same component; to retrieve them all use {@link #getComponentList(Identifier, Fire.Component)} instead.
   *
   * @param fireType fire type.
   * @param component component.
   * @param <R> component registry.
   * @param <T> component value type.
   * @return component value.
   */
  @Nullable
  public static <R, T extends R> T getComponent(Identifier fireType, Fire.Component<R, T> component) {
    return component.getValue(getComponentId(fireType, component));
  }

  /**
   * Returns the specified component value of the specified fire.<br>
   * Defaults to the component value of the {@link #DEFAULT_FIRE} if the specified fire is not registered.
   *
   * @param fireType fire type.
   * @param component component.
   * @param <R> component registry.
   * @param <T> component value type.
   * @return component value.
   */
  @Nullable
  public static <R, T extends R> List<T> getComponentList(Identifier fireType, Fire.Component<R, T> component) {
    List<Identifier> list = getComponentIds(fireType, component);
    return list == null ? null : list.stream().map(component::getValue).toList();
  }

  /**
   * Returns the path of the component {@link Identifier}.<br>
   * There might be multiple values for the same component; to retrieve them all use {@link #getComponentPaths(Identifier, Fire.Component)} instead.
   *
   * @param fireType fire type.
   * @param component component.
   * @return component {@link Identifier} path.
   */
  @NotNull
  static String getComponentPath(Identifier fireType, Fire.Component<?, ?> component) {
    return Objects.requireNonNull(getComponentId(fireType, component)).getPath();
  }

  /**
   * Returns the path of the component {@link Identifier}.
   *
   * @param fireType fire type.
   * @param component component.
   * @return component {@link Identifier} path.
   */
  @NotNull
  private static List<String> getComponentPaths(Identifier fireType, Fire.Component<?, ?> component) {
    return Objects.requireNonNull(getComponentIds(fireType, component)).stream().map(Identifier::getPath).toList();
  }

  /**
   * Returns the specified component value of the specified fire.<br>
   * Defaults to the component value of the {@link #DEFAULT_FIRE} if the specified fire is not registered.<br>
   * There might be multiple values for the same component; to retrieve them all use {@link #getRequiredComponentList(Identifier, Fire.Component)} instead.
   *
   * @param fireType fire type.
   * @param component component.
   * @param <R> component registry.
   * @param <T> component value type.
   * @return component value.
   * @throws NullPointerException if the specified fire is registered but doesn't have the specified component.
   */
  @NotNull
  public static <R, T extends R> T getRequiredComponent(Identifier fireType, Fire.Component<R, T> component) throws NullPointerException {
    return Objects.requireNonNull(component.getValue(getComponentId(fireType, component)));
  }

  /**
   * Returns the specified component value of the specified fire.
   * Unlike {@link #getRequiredComponent(Identifier, Fire.Component)}, the parameter {@code id} of this overload allows to specify which of the (possibly) many values for this component to select.<br>
   * Defaults to the component value of the {@link #DEFAULT_FIRE} if the specified fire is not registered.<br>
   * There might be multiple values for the same component; to retrieve them all use {@link #getRequiredComponentList(Identifier, Fire.Component)} instead.
   *
   * @param fireType fire type.
   * @param component component.
   * @param id ID to specify which component value to select.
   * @param <R> component registry.
   * @param <T> component value type.
   * @return component value.
   * @throws NullPointerException if the specified fire is registered but doesn't have the specified component.
   */
  @NotNull
  public static <R, T extends R> T getRequiredComponent(Identifier fireType, Fire.Component<R, T> component, String id) throws NullPointerException {
    return Objects.requireNonNull(component.getValue(Objects.requireNonNull(getComponentIds(fireType, component)).stream().filter(path -> path.getPath().equals(id)).findFirst().orElseThrow()));
  }

  /**
   * Returns the specified component value of the specified fire.<br>
   * Defaults to the component value of the {@link #DEFAULT_FIRE} if the specified fire is not registered.
   *
   * @param fireType fire type.
   * @param component component.
   * @param <R> component registry.
   * @param <T> component value type.
   * @return component value.
   * @throws NullPointerException if the specified fire is registered but doesn't have the specified component.
   */
  @NotNull
  public static <R, T extends R> List<T> getRequiredComponentList(Identifier fireType, Fire.Component<R, T> component) throws NullPointerException {
    return Objects.requireNonNull(getComponentIds(fireType, component)).stream().map(component::getValue).toList();
  }

  /**
   * Returns the list of the specified component IDs from all the registered fires.<br>
   * This list won't necessarily have as many elements as there are registered fires because fires without the specified component are filtered out.<br>
   * There might be multiple values for each component; to retrieve them all use {@link #getComponentIdsList(Fire.Component)} instead.
   *
   * @param component component.
   * @return component ID list.
   */
  public static List<Identifier> getComponentIdList(Fire.Component<?, ?> component) {
    return FIRES.values().stream().map(fire -> fire.getComponent(component)).filter(Objects::nonNull).toList();
  }

  /**
   * Returns the list of the specified component IDs from all the registered fires.<br>
   * This list won't necessarily have as many elements as there are registered fires because fires without the specified component are filtered out.
   *
   * @param component component.
   * @return component ID list.
   */
  public static List<List<Identifier>> getComponentIdsList(Fire.Component<?, ?> component) {
    return FIRES.values().stream().map(fire -> fire.getComponentList(component)).filter(l -> !(l == null || l.isEmpty())).toList();
  }

  /**
   * Returns the list of the specified component values from all the registered fires.<br>
   * This list won't necessarily have as many elements as there are registered fires because fires without the specified component are filtered out.<br>
   * There might be multiple values for each component; to retrieve them all use {@link #getComponentListList(Fire.Component)} instead.
   *
   * @param component component.
   * @param <R> component registry.
   * @param <T> component value type.
   * @return component value list.
   */
  public static <R, T extends R> List<T> getComponentList(Fire.Component<R, T> component) {
    return FIRES.values().stream().map(component::getValue).filter(Objects::nonNull).toList();
  }

  /**
   * Returns the list of the specified component values from all the registered fires.<br>
   * This list won't necessarily have as many elements as there are registered fires because fires without the specified component are filtered out.
   *
   * @param component component.
   * @param <R> component registry.
   * @param <T> component value type.
   * @return component value list.
   */
  public static <R, T extends R> List<List<T>> getComponentListList(Fire.Component<R, T> component) {
    return FIRES.values().stream().map(component::getValues).filter(l -> !(l == null || l.isEmpty())).toList();
  }

  /**
   * Returns whether the given {@code modId} and {@code fireId} represent a valid fire type.
   *
   * @param modId mod ID.
   * @param fireId fire ID.
   * @return whether the given values represent a valid fire type.
   */
  public static boolean isValidType(@Nullable String modId, @Nullable String fireId) {
    return isValidModId(modId) && isValidFireId(fireId);
  }

  /**
   * Returns whether the given {@code modId} and {@code fireId} represent a valid fire type.
   *
   * @param fireType fire type.
   * @return whether the given values represent a valid fire type.
   */
  public static boolean isValidType(@Nullable Identifier fireType) {
    return fireType != null && Strings.isNotBlank(fireType.getNamespace()) && Strings.isNotBlank(fireType.getPath());
  }

  /**
   * Returns whether a fire is registered with the given {@code modId} and {@code fireId}.
   *
   * @param modId mod ID.
   * @param fireId fire ID.
   * @return whether a fire is registered with the given values.
   */
  public static boolean isRegisteredType(@Nullable String modId, @Nullable String fireId) {
    return isValidModId(modId) && isValidFireId(fireId) && isRegisteredType(fireType(modId, fireId));
  }

  /**
   * Returns whether a fire is registered with the given {@code fireType}.
   *
   * @param fireType fire type.
   * @return whether a fire is registered with the given {@code fireType}.
   */
  public static boolean isRegisteredType(@Nullable Identifier fireType) {
    return fireType != null && FIRES.containsKey(fireType);
  }

  /**
   * Returns whether the given fire ID is a valid fire ID.
   *
   * @param fireId fire ID.
   * @return whether the given fire ID is a valid fire ID.
   */
  public static boolean isValidFireId(@Nullable String fireId) {
    return Strings.isNotBlank(fireId) && Identifier.isValidPath(fireId);
  }

  /**
   * Returns whether the given fire ID is a valid and registered fire ID.
   *
   * @param fireId fire ID.
   * @return whether the given fire ID is a valid and registered fire ID.
   */
  public static boolean isRegisteredFireId(@Nullable String fireId) {
    return isValidFireId(fireId) && FIRES.keySet().stream().anyMatch(fireType -> fireType.getPath().equals(fireId));
  }

  /**
   * Returns whether the given mod ID is a valid mod ID.
   *
   * @param modId mod ID
   * @return whether the given mod ID is a valid mod ID.
   */
  public static boolean isValidModId(@Nullable String modId) {
    return Strings.isNotBlank(modId) && Identifier.isValidNamespace(modId);
  }

  /**
   * Returns whether the given mod ID is a valid, loaded and registered mod ID.
   *
   * @param modId mod ID.
   * @return whether the given mod ID is a valid, loaded and registered mod ID.
   */
  public static boolean isRegisteredModId(@Nullable String modId) {
    return isValidModId(modId) && FIRES.keySet().stream().anyMatch(fireType -> fireType.getNamespace().equals(modId));
  }

  /**
   * Returns the closest well-formed fire type from the given {@code modId} and {@code fireId}.
   *
   * @param modId mod ID.
   * @param fireId fire ID.
   * @return the closest well-formed fire type.
   */
  public static Identifier sanitize(@Nullable String modId, @Nullable String fireId) {
    return isValidModId(modId) && isValidModId(fireId) ? sanitize(fireType(modId, fireId)) : DEFAULT_FIRE_TYPE;
  }

  /**
   * Returns the closest well-formed fire type from the given {@code fireType}.
   *
   * @param fireType fire type.
   * @return the closest well-formed fire type.
   */
  public static Identifier sanitize(@Nullable Identifier fireType) {
    return isValidType(fireType) ? fireType : DEFAULT_FIRE_TYPE;
  }

  /**
   * Returns the closest well-formed and registered fire type from the given {@code modId} and {@code fireId}.
   *
   * @param modId mod ID.
   * @param fireId fire ID.
   * @return the closest well-formed and registered fire type.
   */
  public static Identifier ensure(@Nullable String modId, @Nullable String fireId) {
    String trimmedModId = modId == null ? "" : modId.trim();
    String trimmedFireId = fireId == null ? "" : fireId.trim();
    return isValidModId(trimmedModId) && isValidFireId(trimmedFireId) ? ensure(Identifier.fromNamespaceAndPath(trimmedModId, trimmedFireId)) : DEFAULT_FIRE_TYPE;
  }

  /**
   * Returns the closest well-formed and registered fire type from the given {@code fireType}.
   *
   * @param fireType fire type.
   * @return the closest well-formed and registered fire type.
   */
  public static Identifier ensure(@Nullable Identifier fireType) {
    return isRegisteredType(fireType) ? fireType : DEFAULT_FIRE_TYPE;
  }

  /**
   * Returns the list of all fire types.
   *
   * @return the list of all fire types.
   */
  public static List<Identifier> getFireTypes() {
    return FIRES.keySet().stream().toList();
  }

  /**
   * Returns the list of all registered fire IDs.
   *
   * @return the list of all registered fire IDs.
   */
  public static List<String> getFireIds() {
    return FIRES.keySet().stream().map(Identifier::getPath).toList();
  }

  /**
   * Returns the list of all registered mod IDs.
   *
   * @return the list of all registered mod IDs.
   */
  public static List<String> getModIds() {
    return FIRES.keySet().stream().map(Identifier::getNamespace).toList();
  }

  /**
   * Returns the fire type associated to the specified component.
   *
   * @param component component.
   * @param object fire-related game object.
   * @param <R> object registry.
   * @param <T> object type.
   * @return the object's fire type.
   */
  public static <R, T extends R> Identifier getFireType(Fire.Component<R, T> component, T object) {
    return FireManager.getFireTypes().stream().filter(type -> {
      List<T> list = FireManager.getComponentList(type, component);
      return list != null && list.contains(object);
    }).findFirst().orElse(DEFAULT_FIRE_TYPE);
  }

  /**
   * Set on fire the given entity for the given seconds with the given fire type.
   *
   * @param entity {@link Entity} to set on fire.
   * @param seconds amount of seconds the fire should last for.
   * @param fireType fire type.
   */
  public static void setOnFire(Entity entity, float seconds, Identifier fireType) {
    setOnFire(entity, seconds, fireType, Entity::igniteForSeconds);
  }

  /**
   * Set on fire the given entity for the given seconds with the given fire type.<br>
   * This is for internal use only (or for mixin usage). Use {@link #setOnFire(Entity, float, Identifier)} instead.
   *
   * @param entity {@link Entity} to set on fire.
   * @param duration amount of time the fire should last for.
   * @param fireType fire type.
   * @param setOnFireFunction how to set the entity on fire.
   */
  @ApiStatus.Internal
  public static void setOnFire(Entity entity, float duration, Identifier fireType, BiConsumer<Entity, Float> setOnFireFunction) {
    setOnFireFunction.accept(entity, duration);
    ((FireTypeChanger) entity).setFireType(ensure(fireType));
  }

  /**
   * Hurts or heals the given {@code entity}.<br>
   * Also applies the custom fire behavior.
   *
   * @param entity entity to hurt/heal.
   * @param fireType fire type.
   * @param damageSourceGetter getter for the damage source. See .
   * @return whether the {@code entity} was hurt.
   */
  public static boolean affect(Entity entity, Identifier fireType, BiFunction<Fire, Entity, DamageSource> damageSourceGetter) {
    return affect(entity, fireType, damageSourceGetter, Entity::hurtServer);
  }

  /**
   * Hurts or heals the given {@code entity}.<br>
   * Also applies the custom fire behavior.<br>
   * This is for internal use only (or for mixin usage). Use {@link #affect(Entity, Identifier, BiFunction)} instead.
   *
   * @param entity entity to hurt/heal.
   * @param fireType fire type.
   * @param damageSourceGetter getter for the damage source. See {@link #getDamageSource(Entity, Identifier, BiFunction)}.
   * @return whether the {@code entity} was hurt.
   */
  @ApiStatus.Internal
  public static boolean affect(Entity entity, Identifier fireType, BiFunction<Fire, Entity, DamageSource> damageSourceGetter, TriFunction<Entity, DamageSource, Float, Void> hurtFunction) {
    return affect(entity, fireType, damageSourceGetter, (e, l, ds, d) -> {
      hurtFunction.apply(e, ds, d);
      return true;
    });
  }

  /**
   * Hurts or heals the given {@code entity}.<br>
   * Also applies the custom fire behavior.<br>
   * This is for internal use only (or for mixin usage). Use {@link #affect(Entity, Identifier, BiFunction)} instead.
   *
   * @param entity entity to hurt/heal.
   * @param fireType fire type.
   * @param damageSourceGetter getter for the damage source. See {@link #getDamageSource(Entity, Identifier, BiFunction)}.
   * @return whether the {@code entity} was hurt.
   */
  @ApiStatus.Internal
  public static boolean affect(Entity entity, Identifier fireType, BiFunction<Fire, Entity, DamageSource> damageSourceGetter, QuadriFunction<Entity, ServerLevel, DamageSource, Float, Boolean> hurtFunction) {
    ((FireTypeChanger) entity).setFireType(ensure(fireType));
    return affect(entity, getDamageSource(entity, fireType, damageSourceGetter), FireManager.getProperty(fireType, Fire::getDamage), FireManager.getProperty(fireType, Fire::invertHealAndHarm), hurtFunction);
  }

  /**
   * Hurts or heals the given {@code entity}.<br>
   * Also applies the custom fire behavior.<br>
   * This is for internal use only (or for mixin usage). Use {@link #affect(Entity, Identifier, BiFunction)} instead.
   *
   * @param entity entity to hurt/heal.
   * @param damageSource damage source.
   * @param damage damage/heal amount.
   * @param invertHealAndHarm whether to invert heal and harm.
   * @param hurtFunction how to harm the {@code entity}.
   * @return whether the {@code entity} was hurt.
   */
  private static boolean affect(Entity entity, DamageSource damageSource, float damage, boolean invertHealAndHarm, QuadriFunction<Entity, ServerLevel, DamageSource, Float, Boolean> hurtFunction) {
    Predicate<Entity> behavior = FireManager.getProperty(((FireTyped) entity).getFireType(), Fire::getBehavior);
    if (entity.level() instanceof ServerLevel level && behavior.test(entity) && Float.compare(damage, 0) != 0) {
      if (damage > 0) {
        if (entity instanceof LivingEntity livingEntity) {
          if (livingEntity.isInvertedHealAndHarm() && invertHealAndHarm) {
            livingEntity.heal(damage);
            return false;
          }
          return hurtFunction.apply(livingEntity, level, damageSource, damage);
        }
        return hurtFunction.apply(entity, level, damageSource, damage);
      }
      if (entity instanceof LivingEntity livingEntity) {
        if (livingEntity.isInvertedHealAndHarm() && invertHealAndHarm) {
          return hurtFunction.apply(livingEntity, level, damageSource, -damage);
        }
        livingEntity.heal(-damage);
        return false;
      }
    }
    return false;
  }

  /**
   * Safety methods to avoid data flow warnings for strings that are nullable but really aren't.
   *
   * @param modId mod ID.
   * @param fireId fire ID.
   * @return {@link Identifier}.
   */
  private static Identifier fireType(@Nullable String modId, @Nullable String fireId) {
    return Identifier.fromNamespaceAndPath(Objects.requireNonNull(modId), Objects.requireNonNull(fireId));
  }

  /**
   * Shorthand for getting the {@link Fire#light} property of the specified fire.
   *
   * @param fireType fire type.
   * @return fire light property.
   */
  public static int light(Identifier fireType) {
    return FireManager.getProperty(fireType, Fire::getLight);
  }

  /**
   * Shorthand for getting the {@link Fire#light} property of the specified fire, ready for {@link BlockBehaviour.Properties#lightLevel(ToIntFunction)}.
   *
   * @param fireType fire type.
   * @return fire light property.
   */
  public static ToIntFunction<BlockState> lightLevel(Identifier fireType) {
    return state -> FireManager.light(fireType);
  }
}
