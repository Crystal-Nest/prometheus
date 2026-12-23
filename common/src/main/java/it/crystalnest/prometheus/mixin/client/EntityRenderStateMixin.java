package it.crystalnest.prometheus.mixin.client;

import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.type.FireTypeChanger;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Injects into {@link EntityRenderState} to alter Fire behavior for consistency.
 */
@Mixin(EntityRenderState.class)
public abstract class EntityRenderStateMixin implements FireTypeChanger {
  /**
   * Fire type.
   */

  // object so if something searched in render states by types, it wouldn't grab it as a texture identifier
  @Unique
  private Object fireType;

  @Override
  public Identifier getFireType() {
    return (Identifier) fireType;
  }

  @Override
  public void setFireType(Identifier fireType) {
    this.fireType = FireManager.ensure(fireType);
  }
}
