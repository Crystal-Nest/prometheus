package it.crystalnest.prometheus.platform;

import it.crystalnest.prometheus.ModLoader;
import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.network.handler.FirePacketHandler;
import it.crystalnest.prometheus.network.packet.DataDrivenFiresPacket;
import it.crystalnest.prometheus.platform.services.NetworkHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * NeoForge networking helper.
 */
public final class NeoForgeNetworkHelper implements NetworkHelper {
  /**
   * Registers the custom packets and their handlers.
   *
   * @param event {@link RegisterPayloadHandlersEvent}.
   */
  private static void registerPackets(RegisterPayloadHandlersEvent event) {
    PayloadRegistrar registrar = event.registrar("1");
    registrar.playToClient(DataDrivenFiresPacket.TYPE, DataDrivenFiresPacket.CODEC, (packet, context) -> FirePacketHandler.handle(packet, context.connection().isMemoryConnection()));
  }

  @Override
  public void sendToClient(@Nullable ServerPlayer player, List<Fire> fires) {
    DataDrivenFiresPacket packet = new DataDrivenFiresPacket(fires);
    if (player == null) {
      PacketDistributor.sendToAllPlayers(packet);
    } else {
      PacketDistributor.sendToPlayer(player, packet);
    }
  }

  @Override
  public void register() {
    ModLoader.getBus().addListener(NeoForgeNetworkHelper::registerPackets);
  }
}
