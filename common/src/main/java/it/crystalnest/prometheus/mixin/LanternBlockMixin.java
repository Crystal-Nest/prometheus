package it.crystalnest.prometheus.mixin;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.type.FireTyped;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.LanternBlock;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Injects into {@link LanternBlock} to resolve its fire type from the registered component associations.
 */
@Mixin(LanternBlock.class)
public abstract class LanternBlockMixin implements FireTyped {
  @Override
  public Identifier getFireType() {
    return FireManager.getFireType(Fire.Component.LANTERN_BLOCK, (LanternBlock) (Object) this);
  }
}
