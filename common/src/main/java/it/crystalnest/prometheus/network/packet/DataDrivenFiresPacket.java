package it.crystalnest.prometheus.network.packet;

import it.crystalnest.prometheus.Constants;
import it.crystalnest.prometheus.api.Fire;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Synchronizes the currently applied data-driven fire definitions.
 *
 * @param fires data-driven definitions in application order.
 */
public record DataDrivenFiresPacket(List<Fire> fires) implements CustomPacketPayload {
  /**
   * Packet type.
   */
  public static final Type<@NotNull DataDrivenFiresPacket> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "data_driven_fires"));

  /**
   * Packet codec.
   */
  public static final StreamCodec<FriendlyByteBuf, DataDrivenFiresPacket> CODEC = StreamCodec.composite(Fire.STREAM_CODEC.apply(ByteBufCodecs.list()), DataDrivenFiresPacket::fires, DataDrivenFiresPacket::new);

  /**
   * @param fires data-driven definitions in application order.
   */
  public DataDrivenFiresPacket {
    fires = List.copyOf(fires);
  }

  @NotNull
  @Override
  public Type<? extends CustomPacketPayload> type() {
    return TYPE;
  }
}
