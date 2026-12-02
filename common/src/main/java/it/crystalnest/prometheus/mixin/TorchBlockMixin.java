package it.crystalnest.prometheus.mixin;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.type.FireTyped;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Injects into {@link TorchBlock} to resolve fire types for standing and wall torches.
 */
@Mixin(TorchBlock.class)
public abstract class TorchBlockMixin implements FireTyped {
  @Override
  public Identifier getFireType() {
    TorchBlock block = (TorchBlock) (Object) this;
    return FireManager.getFireType(block instanceof WallTorchBlock ? Fire.Component.WALL_TORCH_BLOCK : Fire.Component.TORCH_BLOCK, block);
  }
}
