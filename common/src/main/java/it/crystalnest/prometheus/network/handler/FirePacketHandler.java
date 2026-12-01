package it.crystalnest.prometheus.network.handler;

import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.client.FireClientManager;
import it.crystalnest.prometheus.network.packet.DataDrivenFiresPacket;

import java.util.List;

/**
 * Handler for fire packets.
 */
public final class FirePacketHandler {
  private FirePacketHandler() {}

  /**
   * Applies a data-driven fire snapshot. The integrated client reads the server's shared definitions.
   *
   * @param packet data-driven definitions.
   * @param local whether this connection belongs to the integrated server.
   */
  public static void handle(DataDrivenFiresPacket packet, boolean local) {
    FireClientManager.replaceDataDrivenFires(local ? FireManager.getDataDrivenFires() : FireManager.replaceDataDrivenFires(packet.fires()));
  }

  /**
   * Clears the data-driven fire state owned by the departing client.
   *
   * @param local whether this connection belongs to the integrated server.
   */
  public static void disconnect(boolean local) {
    if (!local) {
      FireManager.replaceDataDrivenFires(List.of());
    }
    FireClientManager.replaceDataDrivenFires(List.of());
  }
}
