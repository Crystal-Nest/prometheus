package it.crystalnest.prometheus.api.block;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.block.entity.VariantCampfireBlockEntity;
import it.crystalnest.prometheus.api.type.FireTyped;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Custom campfire block.
 */
public class VariantCampfireBlock extends CampfireBlock implements FireTyped {
  /**
   * Fire type.
   */
  private final Identifier fireType;

  /**
   * @param fireType fire type.
   * @param spawnParticles whether to spawn crackling particles.
   * @param properties block properties.
   */
  public VariantCampfireBlock(Identifier fireType, boolean spawnParticles, Properties properties) {
    this(fireType, spawnParticles, true, properties);
  }

  /**
   * @param fireType fire type.
   * @param spawnParticles whether to spawn crackling particles.
   * @param addDefaultProperties whether to add default block properties, including light while lit.
   * @param properties block properties.
   */
  public VariantCampfireBlock(Identifier fireType, boolean spawnParticles, boolean addDefaultProperties, Properties properties) {
    super(spawnParticles, Math.round(FireManager.getProperty(fireType, Fire::getDamage)), addDefaultProperties ? addDefaultProperties(fireType, properties) : properties);
    this.fireType = fireType;
  }

  /**
   * Adds the default properties.
   *
   * @param fireType fire type supplying the default light.
   * @param properties initial properties.
   * @return combination of initial and default properties.
   */
  private static Properties addDefaultProperties(Identifier fireType, Properties properties) {
    return properties.mapColor(MapColor.PODZOL).instrument(NoteBlockInstrument.BASS).strength(2).sound(SoundType.WOOD).noOcclusion().ignitedByLava()
      .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? FireManager.light(fireType) : 0);
  }

  /**
   * Return the {@link BlockEntityType} for the custom campfire block entity.<br>
   * Override to change it with a more specific one if you registered a different {@link BlockEntityType} for a subclass of {@link VariantCampfireBlockEntity}.
   *
   * @return {@link BlockEntityType}.
   */
  protected BlockEntityType<@NotNull VariantCampfireBlockEntity> getBlockEntityType() {
    return FireManager.getVariantCampfireEntityType().get();
  }

  /**
   * Return the {@link CampfireBlockEntity#particleTick(Level, BlockPos, BlockState, CampfireBlockEntity)} override for the custom campfire block entity.<br>
   * Override to change it with a more specific one if you subclass {@link VariantCampfireBlockEntity}.
   *
   * @return {@link CampfireBlockEntity#particleTick(Level, BlockPos, BlockState, CampfireBlockEntity)} custom override.
   */
  protected BlockEntityTicker<@NotNull CampfireBlockEntity> particleTick() {
    return VariantCampfireBlockEntity::particleTick;
  }

  /**
   * Return the {@link CampfireBlockEntity#cookTick(ServerLevel, BlockPos, BlockState, CampfireBlockEntity, RecipeManager.CachedCheck)} override for the custom campfire block entity.<br>
   * Override to change it with a more specific one if you subclass {@link VariantCampfireBlockEntity}.
   * The input {@link Level} for the returned {@link BlockEntityTicker} can be safely cast into a {@link ServerLevel} as this method will only be called with a previous check.
   *
   * @param cachedCheck {@link RecipeManager.CachedCheck} for fast retrieval of recipes.
   * @return {@link CampfireBlockEntity#cookTick(ServerLevel, BlockPos, BlockState, CampfireBlockEntity, RecipeManager.CachedCheck)} custom override.
   */
  protected <T extends Recipe<@NotNull SingleRecipeInput>> BlockEntityTicker<@NotNull CampfireBlockEntity> cookTick(RecipeManager.CachedCheck<@NotNull SingleRecipeInput, @NotNull T> cachedCheck) {
    return (level, pos, state, blockEntity) -> VariantCampfireBlockEntity.cookTickGeneric((ServerLevel) level, pos, state, blockEntity, cachedCheck);
  }

  /**
   * Return the {@link CampfireBlockEntity#cooldownTick(Level, BlockPos, BlockState, CampfireBlockEntity)} override for the custom campfire block entity.<br>
   * Override to change it with a more specific one if you subclass {@link VariantCampfireBlockEntity}.
   *
   * @return {@link CampfireBlockEntity#cooldownTick(Level, BlockPos, BlockState, CampfireBlockEntity)} custom override.
   */
  protected BlockEntityTicker<@NotNull CampfireBlockEntity> cooldownTick() {
    return VariantCampfireBlockEntity::cooldownTick;
  }

  /**
   * Returns the {@link RecipeType#CAMPFIRE_COOKING}.<br>
   * Override to change it with a different recipe type that better suits your needs.
   *
   * @return cooking recipe type.
   */
  protected RecipeType<? extends Recipe<@NotNull SingleRecipeInput>> recipeType() {
    return RecipeType.CAMPFIRE_COOKING;
  }

  /**
   * Return a new block entity for this block.<br>
   * Override this to change the block entity created when this block is placed down.
   *
   * @param pos block position.
   * @param state block state.
   * @return new block entity.
   */
  @Override
  public @NotNull BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
    return new VariantCampfireBlockEntity(pos, state);
  }

  /**
   * Handles custom block entity.<br>
   * To change the block entity used, override the other specific methods in {@link VariantCampfireBlock}.
   *
   * @param level level.
   * @param state block state.
   * @param blockEntityType block entity type.
   * @param <T> block entity.
   * @return {@link BlockEntityTicker}.
   */
  @Nullable
  @Override
  public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> blockEntityType) {
    BlockEntityType<@NotNull VariantCampfireBlockEntity> customBlockEntityType = getBlockEntityType();
    if (level.isClientSide()) {
      return state.getValue(LIT) ? createTickerHelper(blockEntityType, customBlockEntityType, particleTick()) : null;
    } else {
      return state.getValue(LIT) ? createTickerHelper(blockEntityType, customBlockEntityType, cookTick(RecipeManager.createCheck(recipeType()))) : createTickerHelper(blockEntityType, customBlockEntityType, cooldownTick());
    }
  }

  @Override
  public Identifier getFireType() {
    return fireType;
  }
}
