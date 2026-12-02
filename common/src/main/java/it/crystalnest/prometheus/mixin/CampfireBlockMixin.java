package it.crystalnest.prometheus.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.type.FireTyped;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.function.TriFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Injects into {@link CampfireBlock} to resolve its fire type and apply fire-specific damage.
 */
@Mixin(CampfireBlock.class)
public abstract class CampfireBlockMixin implements FireTyped {
  @Override
  public Identifier getFireType() {
    return FireManager.getFireType(Fire.Component.CAMPFIRE_BLOCK, (CampfireBlock) (Object) this);
  }

  /**
   * Wraps the call to {@link Entity#hurt(DamageSource, float)} inside the method {@link CampfireBlock#entityInside(BlockState, Level, BlockPos, Entity, InsideBlockEffectApplier, boolean)}.<br>
   * Hurts the entity with the correct fire damage and {@link DamageSource}.
   *
   * @param instance owner of the redirected method.
   * @param source original {@link DamageSource} (normal fire).
   * @param damage original damage (normal fire).
   * @param original original {@link Operation} being wrapped.
   */
  @WrapOperation(method = "entityInside", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
  private void wrapHurt(Entity instance, DamageSource source, float damage, Operation<Void> original) {
    FireManager.affect(instance, getFireType(), Fire::getOnCampfire, (TriFunction<Entity, DamageSource, Float, Void>) original::call);
  }
}
