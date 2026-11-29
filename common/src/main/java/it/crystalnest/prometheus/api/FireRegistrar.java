package it.crystalnest.prometheus.api;

import it.crystalnest.cobweb.api.pack.DataPack;
import it.crystalnest.cobweb.api.pack.generation.input.Inputs;
import it.crystalnest.cobweb.api.pack.generation.output.Output;
import it.crystalnest.cobweb.api.pack.generation.output.Outputs;
import it.crystalnest.cobweb.api.pack.query.PackActivation;
import it.crystalnest.cobweb.api.platform.PlatformQueries;
import it.crystalnest.cobweb.api.registry.CobwebEntry;
import it.crystalnest.cobweb.api.registry.CobwebRegister;
import it.crystalnest.cobweb.api.registry.CobwebRegistry;
import it.crystalnest.cobweb.platform.model.Platform;
import it.crystalnest.prometheus.Constants;
import it.crystalnest.prometheus.QuadriFunction;
import it.crystalnest.prometheus.api.block.FireSourceSettings;
import it.crystalnest.prometheus.api.block.VariantCampfireBlock;
import it.crystalnest.prometheus.api.block.VariantFireBlock;
import it.crystalnest.prometheus.api.block.VariantLanternBlock;
import it.crystalnest.prometheus.api.block.VariantTorchBlock;
import it.crystalnest.prometheus.api.block.VariantWallTorchBlock;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import org.apache.commons.lang3.function.TriFunction;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Utility to register game-objects related to Fire Components.
 */
public final class FireRegistrar {
  /**
   * Path of the data pack containing generated fire tags.
   */
  private static final String TAG_PACK_PATH = "fire_tags";

  /**
   * Generated data pack containing the tags for registered fire components.
   */
  private static final DataPack TAGS = DataPack.registrar(Identifier.fromNamespaceAndPath(Constants.MOD_ID, TAG_PACK_PATH))
    .description(Component.translatable("datapack." + Constants.MOD_ID + "." + TAG_PACK_PATH + ".description"))
    .currentFormat()
    .namespaces(Identifier.DEFAULT_NAMESPACE)
    .activation(PackActivation.ALWAYS_ACTIVE)
    .register();

  /**
   * Whether this class has already been loaded.
   */
  private static boolean LOADED = false;

  private FireRegistrar() {}

  /**
   * Loads this class.<br>
   * <strong>Internal usage, do not call elsewhere!</strong>
   *
   * @throws IllegalStateException if called more than once.
   */
  @ApiStatus.Internal
  static synchronized void load() {
    if (LOADED) {
      throw new IllegalStateException("FireManager was already loaded");
    }
    LOADED = true;
  }

  /**
   * Registers the default values for every specified fire component.<p>
   * <b>Note</b>:
   * <ul>
   *   <li>Order is important: first particle, then blocks, then items.</li>
   *   <li>Do not specify the same component more than once.</li>
   *   <li>Specify only one of {@link Fire.Component#TORCH_BLOCK} or {@link Fire.Component#WALL_TORCH_BLOCK}: they share the same default registration method.</li>
   * </ul>
   *
   * @param fireType fire type.
   * @param components ordered list of components.
   */
  public static void registerDefaultFireComponents(Identifier fireType, Fire.Component<?, ?>... components) {
    for (Fire.Component<?, ?> component : components) {
      component.register(fireType);
    }
  }

  /**
   * Registers a fire source with explicit support and propagation settings.
   *
   * @param fireType fire type.
   * @param settings source block settings.
   * @return registered source block.
   */
  public static CobwebEntry<VariantFireBlock> registerFireSource(Identifier fireType, FireSourceSettings settings) {
    return registerFireSource(fireType, FireManager.getComponentPath(fireType, Fire.Component.SOURCE_BLOCK), MapColor.FIRE, settings);
  }

  /**
   * Registers a configured source block under the given path.
   *
   * @param fireType fire type.
   * @param blockId block path within the fire type's namespace.
   * @param color map color.
   * @param settings source block settings.
   * @return registered source block.
   */
  public static CobwebEntry<VariantFireBlock> registerFireSource(Identifier fireType, String blockId, MapColor color, FireSourceSettings settings) {
    return registerFireSource(fireType, blockId, color, (type, properties) -> new VariantFireBlock(type, settings, properties));
  }

  /**
   * Allows a spreading source to ignite another registered fire type if the destination can support it and native spread permits it.
   * Declarations are additive and can refer to sources such as the vanilla block {@code minecraft:fire}.
   * A variant source must enable {@link FireSourceSettings#crossTypeSpread()} for these declarations to apply.
   * Declare during mod initialization.
   *
   * @param sourceBlock registered source block ID.
   * @param resultFireType allowed result fire type.
   */
  public static void allowCrossTypeSpread(Identifier sourceBlock, Identifier resultFireType) {
    FireManager.allowCrossTypeSpread(sourceBlock, resultFireType);
  }

  /**
   * Registers the source block for the specified fire.<p>
   * <p>
   * Use the {@link #registerFireSource(Identifier, String, MapColor, BiFunction)} overload if you need to register more than one fire source block for your fire.
   *
   * @param fireType fire type.
   * @return {@link CobwebEntry} for the source block.
   */
  public static CobwebEntry<VariantFireBlock> registerFireSource(Identifier fireType) {
    return registerFireSource(fireType, MapColor.FIRE, VariantFireBlock::new);
  }

  /**
   * Registers the source block for the specified fire from the given constructor.<p>
   * <p>
   * Use the {@link #registerFireSource(Identifier, String, MapColor, BiFunction)} overload if you need to register more than one fire source block for your fire.
   *
   * @param fireType fire type.
   * @param color light color.
   * @param constructor {@link VariantFireBlock} constructor.
   * @param <T> source block type.
   * @return {@link CobwebEntry} for the source block.
   */
  public static <T extends VariantFireBlock> CobwebEntry<T> registerFireSource(Identifier fireType, MapColor color, TriFunction<Identifier, TagKey<Block>, BlockBehaviour.Properties, T> constructor) {
    return registerFireSource(fireType, TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(fireMod(fireType), fireType.getPath() + "_fire_base_blocks")), color, constructor);
  }

  /**
   * Registers the source block for the specified fire from the given constructor.<p>
   * <p>
   * Use the {@link #registerFireSource(Identifier, String, TagKey, MapColor, TriFunction)} overload if you need to register more than one fire source block for your fire.
   *
   * @param fireType fire type.
   * @param base tag of blocks that can support the source.
   * @param color light color.
   * @param constructor {@link VariantFireBlock} constructor.
   * @param <T> source block type.
   * @return {@link CobwebEntry} for the source block.
   */
  public static <T extends VariantFireBlock> CobwebEntry<T> registerFireSource(Identifier fireType, TagKey<Block> base, MapColor color, TriFunction<Identifier, TagKey<Block>, BlockBehaviour.Properties, T> constructor) {
    return registerFireSource(fireType, color, (type, properties) -> constructor.apply(type, base, properties));
  }

  /**
   * Registers the source block for the specified fire from the given constructor.<p>
   * <p>
   * Use the {@link #registerFireSource(Identifier, String, MapColor, BiFunction)} overload if you need to register more than one fire source block for your fire.
   *
   * @param fireType fire type.
   * @param color light color.
   * @param constructor {@link VariantFireBlock} constructor.
   * @param <T> source block type.
   * @return {@link CobwebEntry} for the source block.
   */
  public static <T extends VariantFireBlock> CobwebEntry<T> registerFireSource(Identifier fireType, MapColor color, BiFunction<Identifier, BlockBehaviour.Properties, T> constructor) {
    return registerFireSource(fireType, FireManager.getComponentPath(fireType, Fire.Component.SOURCE_BLOCK), color, constructor);
  }

  /**
   * Registers the source block for the specified fire from the given constructor.<p>
   * <p>
   * Use one of the other {@code registerFireSource} overloads if you intend to register just one fire source block for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code blockId} parameter of this overload to specify the ID of the fire source.
   *
   * @param fireType fire type.
   * @param blockId block ID.
   * @param base tag of blocks that can support the source.
   * @param color light color.
   * @param constructor {@link VariantFireBlock} constructor.
   * @param <T> source block type.
   * @return {@link CobwebEntry} for the source block.
   */
  public static <T extends VariantFireBlock> CobwebEntry<T> registerFireSource(Identifier fireType, String blockId, TagKey<Block> base, MapColor color, TriFunction<Identifier, TagKey<Block>, BlockBehaviour.Properties, T> constructor) {
    return registerFireSource(fireType, blockId, color, (type, properties) -> constructor.apply(type, base, properties));
  }

  /**
   * Registers the source block for the specified fire from the given constructor.<p>
   * <p>
   * Use one of the other {@code registerFireSource} overloads if you intend to register just one fire source block for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code blockId} parameter of this overload to specify the ID of the fire source.
   *
   * @param fireType fire type.
   * @param blockId block ID.
   * @param color map color.
   * @param constructor {@link VariantFireBlock} constructor.
   * @param <T> source block type.
   * @return {@link CobwebEntry} for the source block.
   */
  public static <T extends VariantFireBlock> CobwebEntry<T> registerFireSource(Identifier fireType, String blockId, MapColor color, BiFunction<Identifier, BlockBehaviour.Properties, T> constructor) {
    CobwebEntry<T> source = CobwebRegistry.ofBlocks(fireMod(fireType)).registerBlock(blockId, properties -> constructor.apply(fireType, properties.mapColor(color)));
    Identifier sourceId = source.key().identifier();
    TAGS.onGenerate(Inputs.NONE, Outputs.of(Output.TAGS), (context, output) -> output.tags(Registries.BLOCK).add(BlockTags.FIRE.location(), TagEntry.element(sourceId))).cache(BlockTags.FIRE.location() + "/" + sourceId);
    return source;
  }

  /**
   * Registers the campfire block for the specified fire.<p>
   * <p>
   * Use the {@link #registerCampfire(Identifier, String, boolean, TriFunction)} overload if you need to register more than one campfire for your fire.
   *
   * @param fireType fire type.
   * @return {@link CobwebEntry} for the campfire block.
   */
  public static CobwebEntry<VariantCampfireBlock> registerCampfire(Identifier fireType) {
    return registerCampfire(fireType, false, VariantCampfireBlock::new);
  }

  /**
   * Registers the campfire block for the specified fire from the given constructor.<p>
   * <p>
   * Use the {@link #registerCampfire(Identifier, String, boolean, TriFunction)} overload if you need to register more than one campfire for your fire.
   *
   * @param fireType fire type.
   * @param spawnParticles whether to spawn crackling particles.
   * @param constructor {@link VariantCampfireBlock} constructor.
   * @param <T> campfire block type.
   * @return {@link CobwebEntry} for the campfire block.
   */
  public static <T extends VariantCampfireBlock> CobwebEntry<T> registerCampfire(Identifier fireType, boolean spawnParticles, TriFunction<Identifier, Boolean, BlockBehaviour.Properties, T> constructor) {
    return registerCampfire(fireType, (type, properties) -> constructor.apply(type, spawnParticles, properties));
  }

  /**
   * Registers the campfire block for the specified fire from the given constructor.<p>
   * <p>
   * Use the {@link #registerCampfire(Identifier, String, BiFunction)} overload if you need to register more than one campfire for your fire.
   *
   * @param fireType fire type.
   * @param constructor {@link VariantCampfireBlock} constructor.
   * @param <T> campfire block type.
   * @return {@link CobwebEntry} for the campfire block.
   */
  public static <T extends VariantCampfireBlock> CobwebEntry<T> registerCampfire(Identifier fireType, BiFunction<Identifier, BlockBehaviour.Properties, T> constructor) {
    return registerCampfire(fireType, FireManager.getComponentPath(fireType, Fire.Component.CAMPFIRE_BLOCK), constructor);
  }

  /**
   * Registers the campfire block for the specified fire from the given constructor.<p>
   * <p>
   * Use one of the other {@code registerCampfire} overloads if you intend to register just one campfire for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code blockId} parameter of this overload to specify the ID of the campfire.
   *
   * @param fireType fire type.
   * @param blockId block ID.
   * @param spawnParticles whether to spawn crackling particles.
   * @param constructor {@link VariantCampfireBlock} constructor.
   * @param <T> campfire block type.
   * @return {@link CobwebEntry} for the campfire block.
   */
  public static <T extends VariantCampfireBlock> CobwebEntry<T> registerCampfire(Identifier fireType, String blockId, boolean spawnParticles, TriFunction<Identifier, Boolean, BlockBehaviour.Properties, T> constructor) {
    return registerCampfire(fireType, blockId, (type, properties) -> constructor.apply(type, spawnParticles, properties));
  }

  /**
   * Registers the campfire block for the specified fire from the given constructor.<p>
   * <p>
   * Use one of the other {@code registerCampfire} overloads if you intend to register just one campfire for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code blockId} parameter of this overload to specify the ID of the campfire.
   *
   * @param fireType fire type.
   * @param blockId block ID.
   * @param constructor {@link VariantCampfireBlock} constructor.
   * @param <T> campfire block type.
   * @return {@link CobwebEntry} for the campfire block.
   */
  public static <T extends VariantCampfireBlock> CobwebEntry<T> registerCampfire(Identifier fireType, String blockId, BiFunction<Identifier, BlockBehaviour.Properties, T> constructor) {
    CobwebEntry<T> campfire = CobwebRegistry.ofBlocks(fireMod(fireType)).registerBlock(blockId, properties -> constructor.apply(fireType, properties));
    Identifier campfireId = campfire.key().identifier();
    TAGS.onGenerate(Inputs.NONE, Outputs.of(Output.TAGS), (context, output) -> output.tags(Registries.BLOCK).add(BlockTags.CAMPFIRES.location(), TagEntry.element(campfireId))).cache(BlockTags.CAMPFIRES.location() + "/" + campfireId);
    return campfire;
  }

  /**
   * Registers the campfire item for the specified fire.<br>
   * Must be called <strong>after</strong> {@code registerCampfire}.<p>
   * <p>
   * Use the {@link #registerCampfireItem(Identifier, String, String, BiFunction, Item.Properties)} overload if you need to register more than one campfire for your fire.
   *
   * @param fireType fire type.
   * @return {@link CobwebEntry} for the campfire item.
   */
  public static CobwebEntry<BlockItem> registerCampfireItem(Identifier fireType) {
    return registerCampfireItem(fireType, BlockItem::new);
  }

  /**
   * Registers the campfire item for the specified fire from the given constructor.<br>
   * Must be called <strong>after</strong> {@code registerCampfire}.<p>
   * <p>
   * Use the {@link #registerCampfireItem(Identifier, String, String, BiFunction, Item.Properties)} overload if you need to register more than one campfire for your fire.
   *
   * @param fireType fire type.
   * @param constructor {@link BlockItem} constructor.
   * @param <T> item type.
   * @return {@link CobwebEntry} for the campfire item.
   */
  public static <T extends BlockItem> CobwebEntry<T> registerCampfireItem(Identifier fireType, BiFunction<Block, Item.Properties, T> constructor) {
    return registerCampfireItem(fireType, constructor, new Item.Properties());
  }

  /**
   * Registers the campfire item for the specified fire from the given constructor.<br>
   * Must be called <strong>after</strong> {@code registerCampfire}.<p>
   * <p>
   * Use the {@link #registerCampfireItem(Identifier, String, String, BiFunction, Item.Properties)} overload if you need to register more than one campfire for your fire.
   *
   * @param fireType fire type.
   * @param constructor {@link BlockItem} constructor.
   * @param properties item properties.
   * @param <T> item type.
   * @return {@link CobwebEntry} for the campfire item.
   */
  public static <T extends BlockItem> CobwebEntry<T> registerCampfireItem(Identifier fireType, BiFunction<Block, Item.Properties, T> constructor, Item.Properties properties) {
    return registerCampfireItem(fireType, FireManager.getComponentPath(fireType, Fire.Component.CAMPFIRE_ITEM), FireManager.getComponentPath(fireType, Fire.Component.CAMPFIRE_BLOCK), constructor, properties);
  }

  /**
   * Registers the campfire item for the specified fire from the given constructor.<br>
   * Must be called <strong>after</strong> {@code registerCampfire}.<p>
   * <p>
   * Use one of the other {@code registerCampfireItem} overloads if you intend to register just one campfire for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code itemId} and {@code blockId} parameters of this overload to specify the ID of the campfire.
   *
   * @param fireType fire type.
   * @param itemId item ID.
   * @param blockId block ID of the corresponding campfire block.
   * @param constructor {@link BlockItem} constructor.
   * @param properties item properties.
   * @param <T> item type.
   * @return {@link CobwebEntry} for the campfire item.
   */
  public static <T extends BlockItem> CobwebEntry<T> registerCampfireItem(Identifier fireType, String itemId, String blockId, BiFunction<Block, Item.Properties, T> constructor, Item.Properties properties) {
    return CobwebRegistry.ofItems(fireMod(fireType)).registerBlockItemLike(
      itemId,
      () -> FireManager.getRequiredComponent(fireType, Fire.Component.CAMPFIRE_BLOCK, blockId),
      properties.component(DataComponents.CONTAINER, ItemContainerContents.EMPTY),
      constructor
    );
  }

  /**
   * Registers the particle type for the specified fire.<p>
   * <p>
   * Use the {@link #registerParticle(Identifier, String, Supplier)} overload if you need to register more than one flame particle for your fire.
   *
   * @param fireType fire type.
   * @return {@link CobwebEntry} for the particle type.
   */
  public static CobwebEntry<SimpleParticleType> registerParticle(Identifier fireType) {
    return registerParticle(fireType, () -> new SimpleParticleType(false));
  }

  /**
   * Registers the particle type for the specified fire from the given supplier.<br>
   * Make sure your particle implements {@link ParticleOptions} if you are going to register a custom torch too.<br>
   * If it's not a subclass of {@link SimpleParticleType}, you also need to register a {@link ParticleProvider} for your particle.<p>
   * <p>
   * Use the {@link #registerParticle(Identifier, String, Supplier)} overload if you need to register more than one flame particle for your fire.
   *
   * @param fireType fire type.
   * @param supplier {@link SimpleParticleType} supplier.
   * @param <T> particle type.
   * @return {@link CobwebEntry} for the particle type.
   */
  public static <T extends SimpleParticleType> CobwebEntry<T> registerParticle(Identifier fireType, Supplier<T> supplier) {
    return registerParticle(fireType, FireManager.getComponentPath(fireType, Fire.Component.FLAME_PARTICLE), supplier);
  }

  /**
   * Registers the particle type for the specified fire from the given supplier.<br>
   * Make sure your particle implements {@link ParticleOptions} if you are going to register a custom torch too.<br>
   * If it's not a subclass of {@link SimpleParticleType}, you also need to register a {@link ParticleProvider} for your particle.<p>
   * <p>
   * Use of the other {@code registerParticle} overloads if you intend to register just one flame particle for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code particleId} parameter of this overload to specify the ID of the flame particle.
   *
   * @param fireType fire type.
   * @param supplier {@link SimpleParticleType} supplier.
   * @param <T> particle type.
   * @return {@link CobwebEntry} for the particle type.
   */
  public static <T extends SimpleParticleType> CobwebEntry<T> registerParticle(Identifier fireType, String particleId, Supplier<T> supplier) {
    return CobwebRegistry.of(Registries.PARTICLE_TYPE, fireMod(fireType)).register(particleId, supplier);
  }

  /**
   * Registers the pair of torch and wall torch blocks for the specified fire.<br>
   * Must be called <strong>after</strong> {@link #registerParticle}.<br>
   * Make sure your registered particle implements {@link ParticleOptions}.<p>
   * <p>
   * Use the {@link #registerTorch(Identifier, String, String, String, TriFunction, QuadriFunction)} overload if you need to register more than one torch for your fire.
   *
   * @param fireType fire type.
   * @return pair of {@link CobwebEntry}s for the torch and wall torch blocks.
   */
  public static Pair<CobwebEntry<VariantTorchBlock>, CobwebEntry<VariantWallTorchBlock>> registerTorch(Identifier fireType) {
    return registerTorch(fireType, VariantTorchBlock::new, VariantWallTorchBlock::new);
  }

  /**
   * Registers the pair of torch and wall torch blocks for the specified fire from the given constructors.<br>
   * Must be called <strong>after</strong> {@link #registerParticle}.<br>
   * Make sure your registered particle implements {@link ParticleOptions}.<p>
   * <p>
   * Use the {@link #registerTorch(Identifier, String, String, String, TriFunction, QuadriFunction)} overload if you need to register more than one torch for your fire.
   *
   * @param fireType fire type.
   * @param torchSupplier {@link VariantTorchBlock} constructor.
   * @param wallTorchSupplier {@link VariantWallTorchBlock} constructor.
   * @param <T> torch block type.
   * @param <W> wall torch block type.
   * @return pair of {@link CobwebEntry}s for torch and wall torch blocks.
   */
  public static <T extends VariantTorchBlock, W extends VariantWallTorchBlock> Pair<CobwebEntry<T>, CobwebEntry<W>> registerTorch(
    Identifier fireType,
    TriFunction<Identifier, Supplier<SimpleParticleType>, BlockBehaviour.Properties, T> torchSupplier,
    TriFunction<Identifier, Supplier<SimpleParticleType>, BlockBehaviour.Properties, W> wallTorchSupplier
  ) {
    return registerTorch(
      fireType,
      FireManager.getComponentPath(fireType, Fire.Component.TORCH_BLOCK),
      FireManager.getComponentPath(fireType, Fire.Component.WALL_TORCH_BLOCK),
      FireManager.getComponentPath(fireType, Fire.Component.FLAME_PARTICLE),
      torchSupplier,
      (res, sup, id, props) -> wallTorchSupplier.apply(res, sup, props)
    );
  }

  /**
   * Registers the pair of torch and wall torch blocks for the specified fire from the given constructors.<br>
   * Must be called <strong>after</strong> {@link #registerParticle}.<br>
   * Make sure your registered particle implements {@link ParticleOptions}.<p>
   * <p>
   * Use of the other {@code registerTorch} overloads if you intend to register just one torch for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code particleId}, {@code particleId}, and {@code particleId} parameters of this overload to specify the IDs of the torch and flame particle.
   *
   * @param fireType fire type.
   * @param torchId torch block ID.
   * @param wallTorchId wall torch block ID.
   * @param particleId particle ID of the corresponding flame particle.
   * @param torchSupplier {@link VariantTorchBlock} constructor.
   * @param wallTorchSupplier {@link VariantWallTorchBlock} constructor.
   * @param <T> torch block type.
   * @param <W> wall torch block type.
   * @return pair of {@link CobwebEntry}s for torch and wall torch blocks.
   */
  public static <T extends VariantTorchBlock, W extends VariantWallTorchBlock> Pair<CobwebEntry<T>, CobwebEntry<W>> registerTorch(
    Identifier fireType,
    String torchId,
    String wallTorchId,
    String particleId,
    TriFunction<Identifier, Supplier<SimpleParticleType>, BlockBehaviour.Properties, T> torchSupplier,
    QuadriFunction<Identifier, Supplier<SimpleParticleType>, String, BlockBehaviour.Properties, W> wallTorchSupplier
  ) {
    CobwebRegister.Blocks blocks = CobwebRegistry.ofBlocks(fireMod(fireType));
    Supplier<SimpleParticleType> particle = () -> FireManager.getRequiredComponent(fireType, Fire.Component.FLAME_PARTICLE, particleId);
    return Pair.of(blocks.registerBlock(torchId, properties -> torchSupplier.apply(fireType, particle, properties)), blocks.registerBlock(wallTorchId, properties -> wallTorchSupplier.apply(fireType, particle, torchId, properties)));
  }

  /**
   * Registers the torch item for the specified fire.<br>
   * Must be called <strong>after</strong> {@link #registerTorch}.<p>
   * <p>
   * Use the {@link #registerTorchItem(Identifier, String, String, String, TriFunction, Item.Properties)} overload if you need to register more than one torch for your fire.
   *
   * @param fireType fire type.
   * @return {@link CobwebEntry} for the torch item.
   */
  public static CobwebEntry<StandingAndWallBlockItem> registerTorchItem(Identifier fireType) {
    return registerTorchItem(fireType, (torch, wallTorch, properties) -> new StandingAndWallBlockItem(torch, wallTorch, Direction.DOWN, properties));
  }

  /**
   * Registers the torch item for the specified fire from the given constructor.<br>
   * Must be called <strong>after</strong> {@link #registerTorch}.<p>
   * <p>
   * Use the {@link #registerTorchItem(Identifier, String, String, String, TriFunction, Item.Properties)} overload if you need to register more than one torch for your fire.
   *
   * @param fireType fire type.
   * @param constructor {@link StandingAndWallBlockItem} constructor.
   * @param <T> torch item type.
   * @return {@link CobwebEntry} for the torch item.
   */
  public static <T extends StandingAndWallBlockItem> CobwebEntry<T> registerTorchItem(Identifier fireType, TriFunction<Block, Block, Item.Properties, T> constructor) {
    return registerTorchItem(fireType, constructor, new Item.Properties());
  }

  /**
   * Registers the torch item for the specified fire from the given constructor and properties.<br>
   * Must be called <strong>after</strong> {@link #registerTorch}.<p>
   * <p>
   * Use the {@link #registerTorchItem(Identifier, String, String, String, TriFunction, Item.Properties)} overload if you need to register more than one torch for your fire.
   *
   * @param fireType fire type.
   * @param constructor {@link StandingAndWallBlockItem} constructor.
   * @param properties item properties.
   * @param <T> torch item type.
   * @return {@link CobwebEntry} for the torch item.
   */
  public static <T extends StandingAndWallBlockItem> CobwebEntry<T> registerTorchItem(Identifier fireType, TriFunction<Block, Block, Item.Properties, T> constructor, Item.Properties properties) {
    return registerTorchItem(
      fireType,
      FireManager.getComponentPath(fireType, Fire.Component.TORCH_ITEM),
      FireManager.getComponentPath(fireType, Fire.Component.TORCH_BLOCK),
      FireManager.getComponentPath(fireType, Fire.Component.WALL_TORCH_BLOCK),
      constructor,
      properties
    );
  }

  /**
   * Registers the torch item for the specified fire from the given constructor and properties.<br>
   * Must be called <strong>after</strong> {@link #registerTorch}.<p>
   * <p>
   * Use of the other {@code registerTorchItem} overloads if you intend to register just one torch for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code itemId}, {@code torchId}, and {@code wallTorchId} parameters of this overload to specify the ID of the torch.
   *
   * @param fireType fire type.
   * @param itemId item ID.
   * @param torchId block ID of the corresponding torch block.
   * @param wallTorchId block ID of the corresponding wall torch block.
   * @param constructor {@link StandingAndWallBlockItem} constructor.
   * @param properties item properties.
   * @param <T> torch item type.
   * @return {@link CobwebEntry} for the torch item.
   */
  public static <T extends StandingAndWallBlockItem> CobwebEntry<T> registerTorchItem(Identifier fireType, String itemId, String torchId, String wallTorchId, TriFunction<Block, Block, Item.Properties, T> constructor, Item.Properties properties) {
    return CobwebRegistry.ofItems(fireMod(fireType)).registerBlockItemLike(
      itemId,
      () -> FireManager.getRequiredComponent(fireType, Fire.Component.TORCH_BLOCK, torchId),
      properties,
      (torch, props) -> constructor.apply(torch, FireManager.getRequiredComponent(fireType, Fire.Component.WALL_TORCH_BLOCK, wallTorchId), props)
    );
  }

  /**
   * Registers the lantern block for the specified fire.<p>
   * <p>
   * Use the {@link #registerLantern(Identifier, String, BiFunction)} overload if you need to register more than one lantern for your fire.
   *
   * @param fireType fire type.
   * @return {@link CobwebEntry} for the lantern block.
   */
  public static CobwebEntry<VariantLanternBlock> registerLantern(Identifier fireType) {
    return registerLantern(fireType, VariantLanternBlock::new);
  }

  /**
   * Registers the lantern block for the specified fire from the given constructor.<p>
   * <p>
   * Use the {@link #registerLantern(Identifier, String, BiFunction)} overload if you need to register more than one lantern for your fire.
   *
   * @param fireType fire type.
   * @param constructor {@link VariantLanternBlock} constructor.
   * @param <T> lantern block type.
   * @return {@link CobwebEntry} for the lantern block.
   */
  public static <T extends VariantLanternBlock> CobwebEntry<T> registerLantern(Identifier fireType, BiFunction<Identifier, BlockBehaviour.Properties, T> constructor) {
    return registerLantern(fireType, FireManager.getComponentPath(fireType, Fire.Component.LANTERN_BLOCK), constructor);
  }

  /**
   * Registers the lantern block for the specified fire from the given constructor.<p>
   * <p>
   * Use of the other {@code registerLantern} overloads if you intend to register just one lantern for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code blockId} parameter of this overload to specify the ID of the lantern.
   *
   * @param fireType fire type.
   * @param blockId block ID.
   * @param constructor {@link VariantLanternBlock} constructor.
   * @param <T> lantern block type.
   * @return {@link CobwebEntry} for the lantern block.
   */
  public static <T extends VariantLanternBlock> CobwebEntry<T> registerLantern(Identifier fireType, String blockId, BiFunction<Identifier, BlockBehaviour.Properties, T> constructor) {
    return CobwebRegistry.ofBlocks(fireMod(fireType)).registerBlock(blockId, properties -> constructor.apply(fireType, properties));
  }

  /**
   * Registers the lantern item for the specified fire.<br>
   * Must be called <strong>after</strong> {@link #registerLantern}.<p>
   * <p>
   * Use the {@link #registerLanternItem(Identifier, String, String, BiFunction, Item.Properties)} overload if you need to register more than one lantern for your fire.
   *
   * @param fireType fire type.
   * @return {@link CobwebEntry} for the lantern item.
   */
  public static CobwebEntry<BlockItem> registerLanternItem(Identifier fireType) {
    return registerLanternItem(fireType, BlockItem::new);
  }

  /**
   * Registers the lantern item for the specified fire from the given constructor.<br>
   * Must be called <strong>after</strong> {@link #registerLantern}.<p>
   * <p>
   * Use the {@link #registerLanternItem(Identifier, String, String, BiFunction, Item.Properties)} overload if you need to register more than one lantern for your fire.
   *
   * @param fireType fire type.
   * @param constructor {@link BlockItem} constructor.
   * @param <T> item type.
   * @return {@link CobwebEntry} for the lantern item.
   */
  public static <T extends BlockItem> CobwebEntry<T> registerLanternItem(Identifier fireType, BiFunction<Block, Item.Properties, T> constructor) {
    return registerLanternItem(fireType, constructor, new Item.Properties());
  }

  /**
   * Registers the lantern item for the specified fire from the given constructor.<br>
   * Must be called <strong>after</strong> {@link #registerLantern}.<p>
   * <p>
   * Use the {@link #registerLanternItem(Identifier, String, String, BiFunction, Item.Properties)} overload if you need to register more than one lantern for your fire.
   *
   * @param fireType fire type.
   * @param constructor {@link BlockItem} constructor.
   * @param properties item properties.
   * @param <T> item type.
   * @return {@link CobwebEntry} for the lantern item.
   */
  public static <T extends BlockItem> CobwebEntry<T> registerLanternItem(Identifier fireType, BiFunction<Block, Item.Properties, T> constructor, Item.Properties properties) {
    return registerLanternItem(fireType, FireManager.getComponentPath(fireType, Fire.Component.LANTERN_ITEM), FireManager.getComponentPath(fireType, Fire.Component.LANTERN_BLOCK), constructor, properties);
  }

  /**
   * Registers the lantern item for the specified fire from the given constructor.<br>
   * Must be called <strong>after</strong> {@link #registerLantern}.<p>
   * <p>
   * Use of the other {@code registerLanternItem} overloads if you intend to register just one lantern for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code itemId} and {@code blockId} parameters of this overload to specify the ID of the lantern.
   *
   * @param fireType fire type.
   * @param itemId item ID.
   * @param blockId block ID of the corresponding lantern block.
   * @param constructor {@link BlockItem} constructor.
   * @param properties item properties.
   * @param <T> item type.
   * @return {@link CobwebEntry} for the lantern item.
   */
  public static <T extends BlockItem> CobwebEntry<T> registerLanternItem(Identifier fireType, String itemId, String blockId, BiFunction<Block, Item.Properties, T> constructor, Item.Properties properties) {
    return CobwebRegistry.ofItems(fireMod(fireType)).registerBlockItemLike(itemId, () -> FireManager.getRequiredComponent(fireType, Fire.Component.LANTERN_BLOCK, blockId), properties, constructor);
  }

  /**
   * Registers the fire charge item for the specified fire.<p>
   * <p>
   * Use the {@link #registerFireCharge(Identifier, String, Function)} overload if you need to register more than one fire charge for your fire.
   *
   * @param fireType fire type.
   * @return {@link CobwebEntry} for the fire charge item.
   */
  public static CobwebEntry<FireChargeItem> registerFireCharge(Identifier fireType) {
    return registerFireCharge(fireType, FireChargeItem::new);
  }

  /**
   * Registers the fire charge item for the specified fire from the given constructor.<p>
   * <p>
   * Use the {@link #registerFireCharge(Identifier, String, Function)} overload if you need to register more than one fire charge for your fire.
   *
   * @param fireType fire type.
   * @param constructor {@link FireChargeItem} constructor.
   * @param <T> item type.
   * @return {@link CobwebEntry} for the fire charge item.
   */
  public static <T extends FireChargeItem> CobwebEntry<T> registerFireCharge(Identifier fireType, Function<Item.Properties, T> constructor) {
    return registerFireCharge(fireType, FireManager.getComponentPath(fireType, Fire.Component.FIRE_CHARGE_ITEM), constructor);
  }

  /**
   * Registers the fire charge item for the specified fire from the given constructor.<p>
   * <p>
   * Use of the other {@code registerLanternItem} overloads if you intend to register just one fire charge for your fire.<br>
   * Instead, if you intend to register more than one, use the {@code itemId} parameter of this overload to specify the ID of the fire charge.
   *
   * @param fireType fire type.
   * @param itemId item ID.
   * @param constructor {@link FireChargeItem} constructor.
   * @param <T> item type.
   * @return {@link CobwebEntry} for the fire charge item.
   */
  public static <T extends FireChargeItem> CobwebEntry<T> registerFireCharge(Identifier fireType, String itemId, Function<Item.Properties, T> constructor) {
    CobwebEntry<T> charge = CobwebRegistry.ofItems(fireMod(fireType)).registerItem(itemId, constructor);
    Identifier chargeId = charge.key().identifier();
    TAGS.onGenerate(Inputs.NONE, Outputs.of(Output.TAGS), (context, output) -> output.tags(Registries.ITEM).add(ItemTags.CREEPER_IGNITERS.location(), TagEntry.element(chargeId))).cache(ItemTags.CREEPER_IGNITERS.location() + "/" + chargeId);
    if (PlatformQueries.loader() == Platform.FABRIC) {
      DispenserBlock.registerProjectileBehavior(charge.get());
    }
    return charge;
  }

  /**
   * Returns the namespace (mod ID) of the given fire type.
   *
   * @param fireType fire type.
   * @return fire mod ID.
   */
  private static String fireMod(Identifier fireType) {
    return fireType.getNamespace();
  }
}
