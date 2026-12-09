package it.crystalnest.prometheus.handler;

import it.crystalnest.cobweb.api.registry.client.CobwebClientRegistry;
import it.crystalnest.prometheus.Constants;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.client.FireClientManager;
import it.crystalnest.prometheus.client.ClientRegistration;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.client.renderer.blockentity.CampfireRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.registries.NewClientRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Handles the client registry events.
 */
@EventBusSubscriber(value = Dist.CLIENT, modid = Constants.MOD_ID)
public final class ClientRegistrationEventsHandler extends ClientRegistration {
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
   * Declares the campfire renderer before NeoForge registers entries in the client registries.
   *
   * @param event NeoForge event for creating client registries on the mod event bus.
   */
  @SubscribeEvent
  public static void registerCampfireRenderer(NewClientRegistryEvent event) {
    CobwebClientRegistry.ofBlockEntityRenderers(Constants.MOD_ID).registerRenderer(FireManager.getCustomCampfireEntityType(), CampfireRenderer::new);
  }

  /**
   * Registers sprite-backed flame providers during the particle provider registry event.
   *
   * @param event event fired for each registry on the mod event bus.
   */
  @SubscribeEvent
  public static void registerParticleProviders(RegisterEvent event) {
    event.register(
      ClientRegistries.PARTICLE_PROVIDER,
      registry -> registerFlameParticleProviders((id, type) -> registry.register(id, ParticleResources.instantiateSpriteParticleRegistration(type, FlameParticle.Provider::new)))
    );
  }
}
