package it.crystalnest.prometheus.handler;

import it.crystalnest.prometheus.Constants;
import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.client.FireClientManager;
import it.crystalnest.prometheus.network.handler.FirePacketHandler;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.renderer.blockentity.CampfireRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

import java.util.List;

/**
 * Handles the client registry events.
 */
@EventBusSubscriber(value = Dist.CLIENT, modid = Constants.MOD_ID)
public final class ClientRegistrationEventsHandler {
  private ClientRegistrationEventsHandler() {}

  /**
   * Handles the {@link FMLClientSetupEvent} event.
   *
   * @param event {@link FMLClientSetupEvent}.
   */
  @SubscribeEvent
  public static void registerFires(FMLClientSetupEvent event) {
    FireClientManager.registerFires(FireManager.getFires());
  }

  /**
   * Handles the {@link RegisterParticleProvidersEvent} event.
   *
   * @param event {@link RegisterParticleProvidersEvent}.
   */
  @SubscribeEvent
  public static void registerParticleProviders(RegisterParticleProvidersEvent event) {
    FireManager.getComponentListList(Fire.Component.FLAME_PARTICLE)
      .stream()
      .flatMap(List::stream)
      .filter(flame -> flame != null && flame != ParticleTypes.FLAME)
      .distinct()
      .forEach(flame -> event.registerSpriteSet(flame, FlameParticle.Provider::new));
  }

  /**
   * Handles the {@link EntityRenderersEvent.RegisterRenderers} event.
   *
   * @param event {@link EntityRenderersEvent.RegisterRenderers}.
   */
  @SubscribeEvent
  public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
    event.registerBlockEntityRenderer(FireManager.getVariantCampfireEntityType().get(), CampfireRenderer::new);
  }

  /**
   * Clears data-driven fire state when the client disconnects.
   *
   * @param event client logout event.
   */
  @SubscribeEvent
  public static void clearDataDrivenFires(ClientPlayerNetworkEvent.LoggingOut event) {
    if (event.getConnection() != null) {
      FirePacketHandler.disconnect(event.getConnection().isMemoryConnection());
    }
  }
}
