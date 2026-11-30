package it.crystalnest.prometheus.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.block.source.FirePlacement;
import it.crystalnest.prometheus.api.block.VariantFireBlock;
import it.crystalnest.prometheus.api.type.FireTypeChanger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.function.TriFunction;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Injects into {@link BaseFireBlock} to alter Fire behavior for consistency.
 */
@Mixin(BaseFireBlock.class)
public abstract class BaseFireBlockMixin implements FireTypeChanger {
  /**
   * Fire Type.
   */
  @Unique
  private Identifier fireType;

  /**
   * Modifies the return value of {@link BaseFireBlock#getState(BlockGetter, BlockPos)}.<br>
   * Returns the most appropriate fire {@link BlockState}.
   *
   * @param original original block state.
   * @param level level.
   * @param pos position.
   */
  @ModifyReturnValue(method = "getState", at = @At(value = "RETURN"))
  private static BlockState modifyGetState(BlockState original, BlockGetter level, BlockPos pos) {
    BlockState candidate = level instanceof LevelReader reader ? findBaseMatch(reader, pos) : null;
    return candidate == null ? original : candidate;
  }

  /**
   * Wraps the call to {@link Entity#hurt(DamageSource, float)} inside the method {@link BaseFireBlock#entityInside(BlockState, Level, BlockPos, Entity, InsideBlockEffectApplier, boolean)}.<br>
   * Hurts the entity with the correct fire damage and {@link DamageSource}.
   *
   * @param instance {@link Entity} invoking (owning) the redirected method.
   * @param source original {@link DamageSource} (normal fire).
   * @param damage original damage (normal fire).
   */
  @WrapOperation(method = "lambda$entityInside$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
  private void wrapHurt(Entity instance, DamageSource source, float damage, Operation<Void> original) {
    FireManager.affect(instance, getFireType(), Fire::getInFire, (TriFunction<Entity, DamageSource, Float, Void>) original::call);
  }

  @Override
  public Identifier getFireType() {
    return fireType;
  }

  @Override
  public void setFireType(Identifier fireType) {
    this.fireType = fireType;
  }

  /**
   * Finds a valid variant chosen by its base tag during fresh, untyped ignition.
   *
   * @param level target level.
   * @param pos prospective flame position.
   * @return an eligible variant state, or {@code null} to use vanilla ignition.
   */
  @Unique
  @Nullable
  private static BlockState findBaseMatch(LevelReader level, BlockPos pos) {
    if (level.getFluidState(pos).isEmpty()) {
      for (Fire fire : FireManager.getFires()) {
        for (Identifier id : fire.getComponentList(Fire.Component.SOURCE_BLOCK)) {
          if (BuiltInRegistries.BLOCK.getValue(id) instanceof VariantFireBlock variant && variant.matchesBase(level, pos)) {
            BlockState state = FirePlacement.placementState(variant, level, pos, 0);
            if (state != null) {
              return state;
            }
          }
        }
      }
    }
    return null;
  }
}
