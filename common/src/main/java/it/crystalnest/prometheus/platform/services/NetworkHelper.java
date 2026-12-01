package it.crystalnest.prometheus.platform.services;

import it.crystalnest.prometheus.api.Fire;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Networking helper.
 */
public interface NetworkHelper {
  /**
   * Registers the networking handlers.
   */
  void register();

  /**
   * Sends the applied data-driven fire snapshot.
   *
   * @param player receiving player, or {@code null} to broadcast on loaders that sync in bulk.
   * @param fires applied data-driven fire definitions.
   */
  void sendToClient(@Nullable ServerPlayer player, List<Fire> fires);
}
