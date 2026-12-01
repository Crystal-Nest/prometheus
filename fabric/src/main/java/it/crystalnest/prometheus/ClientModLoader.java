package it.crystalnest.prometheus;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.client.FireClientManager;
import it.crystalnest.prometheus.network.handler.FirePacketHandler;
import it.crystalnest.prometheus.network.packet.DataDrivenFiresPacket;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.blockentity.CampfireRenderer;
import net.minecraft.core.particles.ParticleTypes;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

/**
 * Soul fire'd mod client loader.
 */
@ApiStatus.Internal
public final class ClientModLoader implements ClientModInitializer {
  @Override
  public void onInitializeClient() {
    FireClientManager.registerFires(FireManager.getFires());
    BlockEntityRenderers.register(FireManager.getVariantCampfireEntityType().get(), CampfireRenderer::new);
    FireManager.getComponentListList(Fire.Component.FLAME_PARTICLE)
      .stream()
      .flatMap(List::stream)
      .filter(flame -> flame != null && flame != ParticleTypes.FLAME)
      .distinct()
      .forEach(flame -> ParticleProviderRegistry.getInstance().register(flame, FlameParticle.Provider::new));
    ClientPlayNetworking.registerGlobalReceiver(DataDrivenFiresPacket.TYPE, (packet, context) -> FirePacketHandler.handle(packet, context.player().connection.getConnection().isMemoryConnection()));
    ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> FirePacketHandler.disconnect(listener.getConnection().isMemoryConnection()));
  }
}
