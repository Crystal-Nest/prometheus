package it.crystalnest.prometheus;

import it.crystalnest.cobweb.api.registry.client.CobwebClientRegistry;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.client.FireClientManager;
import it.crystalnest.prometheus.client.ClientRegistration;
import it.crystalnest.prometheus.network.handler.FirePacketHandler;
import it.crystalnest.prometheus.network.packet.RegisterFirePacket;
import it.crystalnest.prometheus.network.packet.UnregisterFirePacket;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.renderer.blockentity.CampfireRenderer;
import org.jetbrains.annotations.ApiStatus;

/**
 * Prometheus client entry point.
 */
@ApiStatus.Internal
public final class ClientModLoader extends ClientRegistration implements ClientModInitializer {
  @Override
  public void onInitializeClient() {
    FireClientManager.registerFires(FireManager.getFires());
    CobwebClientRegistry.ofBlockEntityRenderers(Constants.MOD_ID).registerRenderer(FireManager.getCustomCampfireEntityType(), CampfireRenderer::new);
    registerFlameParticleProviders((_, type) -> ParticleProviderRegistry.getInstance().register(type, FlameParticle.Provider::new));
    ClientPlayNetworking.registerGlobalReceiver(RegisterFirePacket.TYPE, (packet, context) -> FirePacketHandler.handle(packet));
    ClientPlayNetworking.registerGlobalReceiver(UnregisterFirePacket.TYPE, (packet, context) -> FirePacketHandler.handle(packet));
  }
}
