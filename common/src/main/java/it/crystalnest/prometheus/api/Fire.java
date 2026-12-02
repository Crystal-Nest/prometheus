package it.crystalnest.prometheus.api;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import io.netty.buffer.ByteBuf;
import it.crystalnest.cobweb.api.registry.CobwebEntry;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Fire.
 */
public final class Fire {
  /**
   * Codec for ordered component IDs and outgoing spread targets.
   */
  private static final StreamCodec<ByteBuf, List<Identifier>> ID_LIST_CODEC = Identifier.STREAM_CODEC.apply(ByteBufCodecs.list());

  /**
   * Codec for the fire settings and ordered block component IDs synchronized to clients.
   */
  public static final StreamCodec<FriendlyByteBuf, Fire> STREAM_CODEC = new StreamCodec<>() {
    @Override
    public void encode(FriendlyByteBuf buffer, Fire fire) {
      buffer.writeIdentifier(fire.getFireType());
      buffer.writeFloat(fire.getDamage());
      buffer.writeBoolean(fire.invertHealAndHarm());
      buffer.writeEnum(fire.lifetime());
      Spread spread = fire.spread();
      buffer.writeBoolean(spread.toTypes().isPresent());
      spread.toTypes().ifPresent(types -> ID_LIST_CODEC.encode(buffer, List.copyOf(types)));
      buffer.writeBoolean(spread.fromVanilla());
      buffer.writeBoolean(spread.fromCustom());
      ID_LIST_CODEC.encode(buffer, fire.getComponentList(Component.SOURCE_BLOCK));
      ID_LIST_CODEC.encode(buffer, fire.getComponentList(Component.CAMPFIRE_BLOCK));
      ID_LIST_CODEC.encode(buffer, fire.getComponentList(Component.LANTERN_BLOCK));
      ID_LIST_CODEC.encode(buffer, fire.getComponentList(Component.TORCH_BLOCK));
      ID_LIST_CODEC.encode(buffer, fire.getComponentList(Component.WALL_TORCH_BLOCK));
    }

    @NotNull
    @Override
    public Fire decode(FriendlyByteBuf buffer) {
      Builder builder = FireManager.fireBuilder(buffer.readIdentifier())
        .setDamage(buffer.readFloat())
        .setInvertHealAndHarm(buffer.readBoolean())
        .setLifetime(buffer.readEnum(Lifetime.class));
      Optional<Set<Identifier>> toTypes = buffer.readBoolean() ? Optional.of(Set.copyOf(ID_LIST_CODEC.decode(buffer))) : Optional.empty();
      builder.setSpread(new Spread(toTypes, buffer.readBoolean(), buffer.readBoolean()));
      builder.setComponent(Component.SOURCE_BLOCK, ID_LIST_CODEC.decode(buffer).toArray(Identifier[]::new));
      builder.setComponent(Component.CAMPFIRE_BLOCK, ID_LIST_CODEC.decode(buffer).toArray(Identifier[]::new));
      builder.setComponent(Component.LANTERN_BLOCK, ID_LIST_CODEC.decode(buffer).toArray(Identifier[]::new));
      builder.setComponent(Component.TORCH_BLOCK, ID_LIST_CODEC.decode(buffer).toArray(Identifier[]::new));
      builder.setComponent(Component.WALL_TORCH_BLOCK, ID_LIST_CODEC.decode(buffer).toArray(Identifier[]::new));
      return builder.build();
    }
  };

  /**
   * {@link Identifier} to uniquely identify this Fire.
   */
  private final Identifier fireType;

  /**
   * Emitted light level by fire related blocks such as fire source, campfire, torch, and lantern.
   */
  private final int light;

  /**
   * Fire damage per second.<br>
   * Positive will hurt, negative will heal, {@code 0} will do nothing.
   */
  private final float damage;

  /**
   * Whether to invert harm and heal for mobs that have potion effects inverted (e.g. undead).
   */
  private final boolean invertHealAndHarm;

  /**
   * Rain and dry burnout behavior shared by this fire type's variant sources.
   */
  private final Lifetime lifetime;

  /**
   * Cross-type spread rules shared by this fire type's sources.
   */
  private final Spread spread;

  /**
   * {@link DamageSource} getter for when the entity takes damage from a campfire.
   */
  private final Function<Entity, DamageSource> onCampfireGetter;

  /**
   * {@link DamageSource} getter for when the entity is in or on a block providing fire.
   */
  private final Function<Entity, DamageSource> inFireGetter;

  /**
   * {@link DamageSource} getter for when the entity is burning.
   */
  private final Function<Entity, DamageSource> onFireGetter;

  /**
   * Custom behavior to apply before the entity takes damage or heals.<br>
   * The returned value determines whether the default hurt/heal behavior should still apply.
   */
  private final Predicate<Entity> behavior;

  /**
   * {@link ImmutableMap} of {@link Component}s associated with their IDs for this fire.
   */
  private final ImmutableMap<Component<?, ?>, ImmutableList<Identifier>> components;

  /**
   * @param fireType {@link #fireType}.
   * @param light {@link #light}.
   * @param damage {@link #damage}.
   * @param invertHealAndHarm {@link #invertHealAndHarm}.
   * @param lifetime {@link #lifetime}.
   * @param spread {@link #spread}.
   * @param onCampfireGetter {@link #onCampfireGetter}.
   * @param inFireGetter {@link #inFireGetter}.
   * @param onFireGetter {@link #onFireGetter}.
   * @param behavior {@link #behavior}.
   * @param components {@link #components}.
   */
  Fire(
    Identifier fireType,
    int light,
    float damage,
    boolean invertHealAndHarm,
    Lifetime lifetime,
    Spread spread,
    Function<Entity, DamageSource> onCampfireGetter,
    Function<Entity, DamageSource> inFireGetter,
    Function<Entity, DamageSource> onFireGetter,
    Predicate<Entity> behavior,
    Map<Component<?, ?>, List<Identifier>> components
  ) {
    this.fireType = fireType;
    this.light = light;
    this.damage = damage;
    this.invertHealAndHarm = invertHealAndHarm;
    this.lifetime = lifetime;
    this.spread = spread;
    this.onCampfireGetter = onCampfireGetter;
    this.inFireGetter = inFireGetter;
    this.onFireGetter = onFireGetter;
    this.behavior = behavior;
    this.components = components.entrySet().stream().collect(ImmutableMap.toImmutableMap(Map.Entry::getKey, entry -> ImmutableList.copyOf(entry.getValue())));
  }

  /**
   * Returns this {@link #fireType}.
   *
   * @return this {@link #fireType}.
   */
  public Identifier getFireType() {
    return fireType;
  }

  /**
   * Returns this {@link #light}.
   *
   * @return this {@link #light}.
   */
  public int getLight() {
    return light;
  }

  /**
   * Returns this {@link #damage}.
   *
   * @return this {@link #damage}.
   */
  public float getDamage() {
    return damage;
  }

  /**
   * Returns this {@link #invertHealAndHarm}.
   *
   * @return this {@link #invertHealAndHarm}.
   */
  public boolean invertHealAndHarm() {
    return invertHealAndHarm;
  }

  /**
   * Returns the fire type's rain and dry burnout behavior.
   *
   * @return this {@link #lifetime}.
   */
  public Lifetime lifetime() {
    return lifetime;
  }

  /**
   * Returns this fire type's cross-type spread rules.
   *
   * @return the shared spread rules.
   */
  public Spread spread() {
    return spread;
  }

  /**
   * Returns the Campfire {@link DamageSource} from the given {@link Entity}.
   *
   * @param entity entity.
   * @return the Campfire {@link DamageSource} from the given {@link Entity}.
   */
  public DamageSource getOnCampfire(Entity entity) {
    return onCampfireGetter.apply(entity);
  }

  /**
   * Returns the In Fire {@link DamageSource} from the given {@link Entity}.
   *
   * @param entity entity.
   * @return the In Fire {@link DamageSource} from the given {@link Entity}.
   */
  public DamageSource getInFire(Entity entity) {
    return inFireGetter.apply(entity);
  }

  /**
   * Returns the On Fire {@link DamageSource} from the given {@link Entity}.
   *
   * @param entity entity.
   * @return the On Fire {@link DamageSource} from the given {@link Entity}.
   */
  public DamageSource getOnFire(Entity entity) {
    return onFireGetter.apply(entity);
  }

  /**
   * Returns this {@link #behavior}.
   *
   * @return this {@link #behavior}.
   */
  public Predicate<Entity> getBehavior() {
    return behavior;
  }

  /**
   * Returns {@link Identifier} associated with specified {@link Component}.<p>
   * Might be {@code null} if this fire doesn't have the specified component.<br>
   * There might be multiple values for the same component; to retrieve them all use {@link #getComponentList(Component)} instead.
   *
   * @param component {@link Component}.
   * @return the {@link Identifier} associated with specified {@link Component}.
   */
  @Nullable
  public Identifier getComponent(Component<?, ?> component) {
    List<Identifier> values = getComponentList(component);
    return values.isEmpty() ? null : values.getFirst();
  }

  /**
   * Returns the IDs associated with the specified component in definition order.
   *
   * @param component {@link Component}.
   * @return an immutable list of IDs, empty if the component has no IDs.
   */
  @NotNull
  public List<Identifier> getComponentList(Component<?, ?> component) {
    return components.getOrDefault(component, ImmutableList.of());
  }

  @Override
  public String toString() {
    return "Fire{" + "fireType=" + fireType + ", light=" + light + ", damage=" + damage + ", invertHealAndHarm=" + invertHealAndHarm + ", lifetime=" + lifetime + ", components=" + components + "}";
  }

  /**
   * Defines permissions for spread between different fire types.
   *
   * @param toTypes allowed outgoing cross-type results, or {@link Optional#empty()} to allow any eligible type.
   * @param fromVanilla whether this fire accepts spread from normal fire.
   * @param fromCustom whether this fire accepts spread from another custom fire.
   */
  public record Spread(Optional<Set<Identifier>> toTypes, boolean fromVanilla, boolean fromCustom) {
    /**
     * Same-type outgoing spread, vanilla opt-in and custom incoming spread allowed.
     */
    public static final Spread DEFAULT = new Spread(Optional.of(Set.of()), false, true);

    /**
     * @param toTypes allowed outgoing cross-type results, or {@link Optional#empty()} to allow any eligible type.
     * @param fromVanilla whether this fire accepts spread from normal fire.
     * @param fromCustom whether this fire accepts spread from another custom fire.
     */
    public Spread {
      toTypes = toTypes.map(Set::copyOf);
    }
  }

  /**
   * Controls a fire type's resistance to rain and dry burnout.
   */
  public enum Lifetime {
    /**
     * Allows rain dousing and dry burnout.
     */
    FINITE_RAIN_SENSITIVE,
    /**
     * Resists rain and allows dry burnout.
     */
    FINITE_WATERPROOF,
    /**
     * Resists rain and skips dry burnout while the flame has support.
     */
    INDEFINITE
  }

  /**
   * Fire component to associate a component to a {@link Identifier} and easy retrieve the value registered with it.
   *
   * @param <R> {@link Registry} type.
   * @param <T> value type.
   */
  public static final class Component<R, T extends R> {
    /**
     * Source block component.
     */
    public static final Component<Block, Block> SOURCE_BLOCK = new Component<>(Registries.BLOCK, "_fire", FireRegistrar::registerFireSource);

    /**
     * Campfire block component.
     */
    public static final Component<Block, Block> CAMPFIRE_BLOCK = new Component<>(Registries.BLOCK, "_campfire", FireRegistrar::registerCampfire);

    /**
     * Campfire item component.
     */
    public static final Component<Item, BlockItem> CAMPFIRE_ITEM = new Component<>(Registries.ITEM, "_campfire", FireRegistrar::registerCampfireItem);

    /**
     * Lantern block component.
     */
    public static final Component<Block, Block> LANTERN_BLOCK = new Component<>(Registries.BLOCK, "_lantern", FireRegistrar::registerLantern);

    /**
     * Lantern item component.
     */
    public static final Component<Item, BlockItem> LANTERN_ITEM = new Component<>(Registries.ITEM, "_lantern", FireRegistrar::registerLanternItem);

    /**
     * Torch block component.
     */
    public static final Component<Block, Block> TORCH_BLOCK = new Component<>(Registries.BLOCK, "_torch", type -> FireRegistrar.registerTorch(type).getLeft());

    /**
     * Torch item component.
     */
    public static final Component<Item, StandingAndWallBlockItem> TORCH_ITEM = new Component<>(Registries.ITEM, "_torch", FireRegistrar::registerTorchItem);

    /**
     * Wall torch block component.
     */
    public static final Component<Block, Block> WALL_TORCH_BLOCK = new Component<>(Registries.BLOCK, "_wall_torch", type -> FireRegistrar.registerTorch(type).getRight());

    /**
     * Flame particle component.
     */
    public static final Component<ParticleType<?>, SimpleParticleType> FLAME_PARTICLE = new Component<>(Registries.PARTICLE_TYPE, "_flame", FireRegistrar::registerParticle);

    /**
     * Fire charge item component.
     */
    public static final Component<Item, FireChargeItem> FIRE_CHARGE_ITEM = new Component<>(Registries.ITEM, "_fire_charge", FireRegistrar::registerFireCharge);

    /**
     * Registry key where the value associated to this component is stored.
     */
    private final ResourceKey<? extends Registry<R>> key;

    /**
     * Component default suffix for the associated {@link Identifier}.
     */
    private final String suffix;

    /**
     * Component default registration method.
     */
    private final Function<Identifier, CobwebEntry<? extends T>> register;

    /**
     * @param key {@link #key}.
     * @param suffix {@link #suffix}.
     */
    private Component(ResourceKey<? extends Registry<R>> key, String suffix, Function<Identifier, CobwebEntry<? extends T>> register) {
      this.key = key;
      this.suffix = suffix;
      this.register = register;
    }

    /**
     * Component default registration method.
     *
     * @param fireType fire type.
     * @return {@link CobwebEntry} for the component game-object.
     */
    public CobwebEntry<? extends T> register(Identifier fireType) {
      return register.apply(fireType);
    }

    /**
     * Returns the {@link Registry} where the value associated to this component is stored.
     *
     * @return the {@link Registry} where the value associated to this component is stored.
     */
    @NotNull
    @SuppressWarnings("unchecked")
    Registry<R> getRegistry() {
      return (Registry<R>) BuiltInRegistries.REGISTRY.get(key.identifier()).orElseThrow().value();
    }

    /**
     * Returns the value associated to this component.<br>
     * Might be {@code null} if no value was registered with the given ID.
     *
     * @param id value ID.
     * @return the value associated to this component.
     */
    @Nullable
    @SuppressWarnings("unchecked")
    T getValue(Identifier id) {
      return (T) getRegistry().getOptional(id).orElse(null);
    }

    /**
     * Returns the value associated to this component by retrieving the ID from the given {@link Fire}.<br>
     * Might be {@code null} if no value was registered with the given ID.
     *
     * @param fire {@link Fire}.
     * @return the value associated to this component.
     */
    @Nullable
    T getValue(Fire fire) {
      return getValue(fire.getComponent(this));
    }

    /**
     * Resolves each ID associated with this component in the given fire.
     *
     * @param fire {@link Fire}.
     * @return an unmodifiable list of values, empty if the component has no IDs, with {@code null} entries for unresolved IDs.
     */
    List<T> getValues(Fire fire) {
      return fire.getComponentList(this).stream().map(this::getValue).toList();
    }

    /**
     * Returns the value associated to this component.
     *
     * @param id value ID.
     * @return the value associated to this component.
     */
    @SuppressWarnings("unchecked")
    Optional<T> getOptionalValue(Identifier id) {
      return (Optional<T>) getRegistry().getOptional(id);
    }

    /**
     * Returns the value associated to this component by retrieving the ID from the given {@link Fire}.
     *
     * @param fire {@link Fire}.
     * @return the value associated to this component.
     */
    Optional<T> getOptionalValue(Fire fire) {
      return getOptionalValue(fire.getComponent(this));
    }

    /**
     * Returns the default {@link Map#entry(Object, Object) Map.entry} for this component from the given {@code modId} and {@code fireId}.
     *
     * @param modId mod ID.
     * @param fireId fire ID.
     * @return the default {@link Map#entry(Object, Object) Map.entry} for this component.
     */
    Map.Entry<Component<R, T>, List<Identifier>> getEntry(String modId, String fireId) {
      return Map.entry(this, List.of(Identifier.fromNamespaceAndPath(modId, fireId + suffix)));
    }
  }

  /**
   * Builder for {@link Fire} instances.
   */
  public static final class Builder {
    /**
     * Default value for {@link #light}.
     */
    public static final int DEFAULT_LIGHT = 15;

    /**
     * Default value for {@link #damage}.
     */
    public static final float DEFAULT_DAMAGE = 1;

    /**
     * Default value for {@link #invertHealAndHarm}.
     */
    public static final boolean DEFAULT_INVERT_HEAL_AND_HARM = false;

    /**
     * Default value for {@link #lifetime}.
     */
    public static final Lifetime DEFAULT_LIFETIME = Lifetime.INDEFINITE;

    /**
     * Default value for {@link #onCampfireGetter}.
     */
    public static final Function<Entity, DamageSource> DEFAULT_ON_CAMPFIRE_GETTER = entity -> entity.damageSources().campfire();

    /**
     * Default value for {@link #inFireGetter}.
     */
    public static final Function<Entity, DamageSource> DEFAULT_IN_FIRE_GETTER = entity -> entity.damageSources().inFire();

    /**
     * Default value for {@link #onFireGetter}.
     */
    public static final Function<Entity, DamageSource> DEFAULT_ON_FIRE_GETTER = entity -> entity.damageSources().onFire();

    /**
     * Default value for {@link #behavior}.
     */
    public static final Predicate<Entity> DEFAULT_BEHAVIOR = entity -> true;

    /**
     * {@link Fire} instance modId.<br>
     * Required.
     */
    private String modId;

    /**
     * {@link Fire} instance fireId.<br>
     * Required.
     */
    private String fireId;

    /**
     * {@link Fire} instance {@link Fire#light light}.<br>
     * Optional, defaults to {@link #DEFAULT_LIGHT}.
     */
    private int light;

    /**
     * {@link Fire} instance {@link Fire#damage damage}.<br>
     * Optional, defaults to {@link #DEFAULT_DAMAGE}.
     */
    private float damage;

    /**
     * {@link Fire} instance {@link Fire#invertHealAndHarm invertedHealAndHarm}.<br>
     * Optional, defaults to {@link #DEFAULT_INVERT_HEAL_AND_HARM}.
     */
    private boolean invertHealAndHarm;

    /**
     * {@link Fire} instance {@link Fire#lifetime lifetime}.<br>
     * Optional, defaults to {@link #DEFAULT_LIFETIME}.
     */
    private Lifetime lifetime;

    /**
     * Shared cross-type spread rules. Defaults to {@link Spread#DEFAULT}.
     */
    private Spread spread;

    /**
     * {@link Fire} instance {@link Fire#onCampfireGetter campfireGetter}.<br>
     * Optional, defaults to {@link #DEFAULT_ON_CAMPFIRE_GETTER}.<br>
     * If changed from the default, remember to add translations for the new death messages!
     */
    private Function<Entity, DamageSource> onCampfireGetter;

    /**
     * {@link Fire} instance {@link Fire#inFireGetter inFireGetter}.<br>
     * Optional, defaults to {@link #DEFAULT_IN_FIRE_GETTER}.<br>
     * If changed from the default, remember to add translations for the new death messages!
     */
    private Function<Entity, DamageSource> inFireGetter;

    /**
     * {@link Fire} instance {@link Fire#onFireGetter onFireGetter}.<br>
     * Optional, defaults to {@link #DEFAULT_ON_FIRE_GETTER}.<br>
     * If changed from the default, remember to add translations for the new death messages!
     */
    private Function<Entity, DamageSource> onFireGetter;

    /**
     * {@link Fire} instance {@link Fire#behavior behavior}.<br>
     * Optional, defaults to {@link #DEFAULT_BEHAVIOR}.
     */
    private Predicate<Entity> behavior;

    /**
     * {@link Fire} instance {@link Fire#components components}.<br>
     * Optional, defaults to a map with every component, each associated to the default {@link Identifier} made by {@link #modId} and {@link #fireId} with the component default {@link Component#suffix suffix}.
     */
    private Map<Component<?, ?>, List<Identifier>> components;

    /**
     * @param modId {@link #modId}.
     * @param fireId {@link #fireId}.
     */
    Builder(String modId, String fireId) {
      reset(modId, fireId);
    }

    /**
     * @param fireType {@link Identifier} to set both {@link #modId} and {@link #fireId}.
     */
    Builder(Identifier fireType) {
      reset(fireType);
    }

    /**
     * Returns the value of the given {@link Optional}.<br>
     * Returns {@code null} if the {@code optional} is either {@code null} or empty.
     *
     * @param <T> value type.
     * @param optional {@link Optional}.
     * @return the value of the given {@link Optional}.
     */
    @Nullable
    private static <T> T get(@Nullable Optional<T> optional) {
      return optional != null && optional.isPresent() ? optional.get() : null;
    }

    /**
     * Sets the {@link #light}.<br>
     * Accepted values are only between {@code 0} and {@code 15} inclusive.
     *
     * @param light {@link #light}.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setLight(int light) {
      if (light >= 0 && light <= 15) {
        this.light = light;
      }
      return this;
    }

    /**
     * Sets the {@link #damage}.<br>
     * If the {@code damage} passed is {@code >= 0} the fire will harm entities, otherwise it will heal them.<br>
     * Whether the fire heals or harms depends also on {@link #invertHealAndHarm}.
     *
     * @param damage {@link #damage}.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setDamage(float damage) {
      this.damage = damage;
      return this;
    }

    /**
     * Sets the {@link #invertHealAndHarm} flag.<br>
     * If set to true, entities that have heal and harm inverted (e.g. undeads) will have heal and harm inverted for this fire too.
     *
     * @param invertHealAndHarm {@link #invertHealAndHarm}.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setInvertHealAndHarm(boolean invertHealAndHarm) {
      this.invertHealAndHarm = invertHealAndHarm;
      return this;
    }

    /**
     * Sets the {@link #lifetime} shared by the fire type's sources.
     *
     * @param lifetime rain and dry burnout behavior.
     * @return this Builder to either set other properties or {@link #build()}.
     * @throws NullPointerException if {@code lifetime} is {@code null}.
     */
    public Builder setLifetime(Lifetime lifetime) {
      this.lifetime = lifetime;
      return this;
    }

    /**
     * Sets the cross-type spread rules shared by this fire type's sources.
     *
     * @param spread incoming and outgoing permissions.
     * @return this builder.
     */
    public Builder setSpread(Spread spread) {
      this.spread = spread;
      return this;
    }

    /**
     * Sets the {@link DamageSource} {@link #onCampfireGetter}.
     *
     * @param getter damage source getter.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setOnCampfire(Function<Entity, DamageSource> getter) {
      this.onCampfireGetter = getter;
      return this;
    }

    /**
     * Sets the {@link DamageSource} {@link #inFireGetter}.
     *
     * @param getter damage source getter.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setInFire(Function<Entity, DamageSource> getter) {
      this.inFireGetter = getter;
      return this;
    }

    /**
     * Sets the {@link DamageSource} {@link #onFireGetter}.
     *
     * @param getter damage source getter.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setOnFire(Function<Entity, DamageSource> getter) {
      this.onFireGetter = getter;
      return this;
    }

    /**
     * Sets the {@link #behavior}.
     *
     * @param behavior {@link #behavior}.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setBehavior(@NotNull Predicate<Entity> behavior) {
      this.behavior = behavior;
      return this;
    }

    /**
     * Sets the {@link #behavior}.<br>
     * Shorthand for custom behaviors that don't prevent the default heal/harm behavior, thus returning {@code true}.
     *
     * @param behavior {@link #behavior}.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setBehavior(@NotNull Consumer<Entity> behavior) {
      this.behavior = entity -> {
        behavior.accept(entity);
        return true;
      };
      return this;
    }

    /**
     * Sets the specified {@link Component}.<br>
     * It's strongly recommended that you use all the default values for each component. Use this only when you don't have control over the values.
     *
     * @param component component.
     * @param id {@link Identifier}.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setComponent(Component<?, ?> component, Identifier id) {
      this.components.put(component, new ArrayList<>(List.of(id)));
      return this;
    }

    /**
     * Sets the specified {@link Component}.<br>
     * It's strongly recommended that you use all the default values for each component. Use this only when you have multiple values for a single component.
     *
     * @param component component.
     * @param ids {@link Identifier}s.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setComponent(Component<?, ?> component, Identifier... ids) {
      this.components.put(component, new ArrayList<>(List.of(ids)));
      return this;
    }

    /**
     * Adds the given ids to the specified {@link Component}.<br>
     * It's strongly recommended that you use all the default values for each component. Use this only when you have multiple values for a single component.
     *
     * @param component component.
     * @param ids {@link Identifier}s.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder addToComponent(Component<?, ?> component, Identifier... ids) {
      this.components.computeIfAbsent(component, k -> new ArrayList<>()).addAll(List.of(ids));
      return this;
    }

    /**
     * Sets the default value for all {@link Component}s.<br>
     * It's strongly recommended that you use all the default values for each component.
     *
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder setDefaultComponents() {
      components = new HashMap<>(Map.ofEntries(
        Component.SOURCE_BLOCK.getEntry(modId, fireId),
        Component.CAMPFIRE_BLOCK.getEntry(modId, fireId),
        Component.CAMPFIRE_ITEM.getEntry(modId, fireId),
        Component.LANTERN_BLOCK.getEntry(modId, fireId),
        Component.LANTERN_ITEM.getEntry(modId, fireId),
        Component.TORCH_BLOCK.getEntry(modId, fireId),
        Component.TORCH_ITEM.getEntry(modId, fireId),
        Component.WALL_TORCH_BLOCK.getEntry(modId, fireId),
        Component.FLAME_PARTICLE.getEntry(modId, fireId),
        Component.FIRE_CHARGE_ITEM.getEntry(modId, fireId)
      ));
      return this;
    }

    /**
     * Removes the specified {@link Component}.
     *
     * @param component component.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder removeComponent(Component<?, ?> component) {
      this.components.remove(component);
      return this;
    }

    /**
     * Removes the specified {@link Component}s.
     *
     * @param components components.
     * @return this Builder to either set other properties or {@link #build()}.
     */
    public Builder removeComponents(Component<?, ?>... components) {
      for (Component<?, ?> component : components) {
        this.components.remove(component);
      }
      return this;
    }

    /**
     * Resets the state of the Builder.<br>
     * Used to avoid getting new Builders from the {@link FireManager manager} and instead use the same instance to build different {@link Fire Fires}.
     *
     * @param fireType {@link Identifier} of the new {@link Fire} to build.
     * @return this Builder, reset.
     */
    @SuppressWarnings("UnusedReturnValue")
    public Builder reset(Identifier fireType) {
      return reset(fireType.getNamespace(), fireType.getPath());
    }

    /**
     * Resets the state of the Builder.<br>
     * Used to avoid getting new Builders from the {@link FireManager manager} and instead use the same instance to build different {@link Fire Fires}.
     *
     * @param modId {@code modId} of the new {@link Fire} to build.
     * @param fireId {@code fireId} of the new {@link Fire} to build.
     * @return this Builder, reset.
     */
    public Builder reset(String modId, String fireId) {
      this.modId = modId;
      return reset(fireId);
    }

    /**
     * Resets the state of the Builder.<br>
     * Used to avoid getting new Builders from the {@link FireManager manager} and instead use the same instance to build different {@link Fire Fires}.<br>
     * Note that, for ease of use, the {@link #modId} is not reset.
     *
     * @param fireId {@code fireId} of the new {@link Fire} to build.
     * @return this Builder, reset.
     */
    public Builder reset(String fireId) {
      this.fireId = fireId;
      light = DEFAULT_LIGHT;
      damage = DEFAULT_DAMAGE;
      invertHealAndHarm = DEFAULT_INVERT_HEAL_AND_HARM;
      lifetime = DEFAULT_LIFETIME;
      spread = Spread.DEFAULT;
      onCampfireGetter = DEFAULT_ON_CAMPFIRE_GETTER;
      inFireGetter = DEFAULT_IN_FIRE_GETTER;
      onFireGetter = DEFAULT_ON_FIRE_GETTER;
      behavior = DEFAULT_BEHAVIOR;
      components = new HashMap<>();
      return this;
    }

    /**
     * Builds a {@link Fire} instance.
     *
     * @return {@link Fire} instance.
     * @throws IllegalStateException if the either {@link #fireId} or {@link #modId} is not valid.
     */
    public Fire build() throws IllegalStateException {
      if (FireManager.isValidFireId(fireId) && FireManager.isValidModId(modId)) {
        return new Fire(FireManager.sanitize(modId, fireId), light, damage, invertHealAndHarm, lifetime, spread, onCampfireGetter, inFireGetter, onFireGetter, behavior, components);
      }
      throw new IllegalStateException("Attempted to build a Fire with a non-valid fireId [" + fireId + "] or modId [" + modId + "].");
    }
  }
}
