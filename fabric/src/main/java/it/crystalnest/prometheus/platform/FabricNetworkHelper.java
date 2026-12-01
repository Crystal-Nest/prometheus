package it.crystalnest.prometheus.platform;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.network.packet.DataDrivenFiresPacket;
import it.crystalnest.prometheus.platform.services.NetworkHelper;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Fabric networking helper.
 */
public final class FabricNetworkHelper implements NetworkHelper {
  @Override
  public void register() {
    PayloadTypeRegistry.clientboundPlay().register(DataDrivenFiresPacket.TYPE, DataDrivenFiresPacket.CODEC);
  }

  @Override
  public void sendToClient(ServerPlayer player, List<Fire> fires) {
    ServerPlayNetworking.send(player, new DataDrivenFiresPacket(fires));
  }
}
