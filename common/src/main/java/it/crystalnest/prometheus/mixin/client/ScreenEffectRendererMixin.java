package it.crystalnest.prometheus.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.client.FireClientManager;
import it.crystalnest.prometheus.api.type.FireTyped;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Objects;

/**
 * Injects into {@link ScreenEffectRenderer} to alter Fire behavior for consistency.
 */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
  /**
   * Wraps the call to {@link SpriteGetter#get(SpriteId)} in the method {@link ScreenEffectRenderer#submit(float, SubmitNodeCollector, PlayerRenderState, CameraRenderState, boolean)}.<br>
   * Assigns the correct sprite for the Fire Type the player is burning from.
   *
   * @param instance {@link SpriteGetter} instance owning the wrapped method.
   * @param material original material.
   * @param original the {@link Operation} for the wrapped method.
   * @return {@link TextureAtlasSprite} to assign.
   */
  @WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/model/sprite/SpriteGetter;get(Lnet/minecraft/client/resources/model/sprite/SpriteId;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"))
  private TextureAtlasSprite wrapSprite(SpriteGetter instance, SpriteId material, Operation<TextureAtlasSprite> original) {
    Minecraft minecraft = Minecraft.getInstance();
    Identifier fireType = ((FireTyped) Objects.requireNonNull(minecraft.player)).getFireType();
    return FireManager.isRegisteredType(fireType) ? minecraft.getAtlasManager().get(FireClientManager.getFire(fireType).getSpriteId1()) : original.call(instance, material);
  }
}
