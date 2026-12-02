package it.crystalnest.prometheus.handler;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.crystalnest.cobweb.api.platform.PlatformQueries;
import it.crystalnest.prometheus.Constants;
import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.platform.Services;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Resource reload listener for syncing ddfires.
 */
public final class FireResourceReloadListener extends SimpleJsonResourceReloadListener<FireResourceReloadListener.DDFires> {
  public FireResourceReloadListener() {
    super(DDFires.CODEC, FileToIdConverter.json("fires"));
  }

  /**
   * Handles datapack sync event.
   *
   * @param player {@link ServerPlayer} to which the data is being sent.
   */
  public static void handle(@Nullable ServerPlayer player) {
    Services.NETWORK.sendToClient(player, FireManager.getDataDrivenFires());
  }

  @Override
  protected void apply(@NotNull Map<Identifier, DDFires> resources, @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profilerFiller) {
    List<Fire> definitions = new ArrayList<>();
    for (DDFires fires : resources.values()) {
      if (PlatformQueries.isModLoaded(fires.mod)) {
        for (DDFire fire : fires.fires) {
          Identifier fireType = Identifier.fromNamespaceAndPath(fires.mod, fire.fire);
          definitions.add(FireManager.fireBuilder(fireType)
            .setDamage(fire.damage.orElse(Fire.Builder.DEFAULT_DAMAGE))
            .setInvertHealAndHarm(fire.invertHealAndHarm.orElse(Fire.Builder.DEFAULT_INVERT_HEAL_AND_HARM))
            .setComponent(Fire.Component.SOURCE_BLOCK, fire.sources.toArray(Identifier[]::new))
            .setComponent(Fire.Component.CAMPFIRE_BLOCK, fire.campfires.toArray(Identifier[]::new))
            .setComponent(Fire.Component.LANTERN_BLOCK, fire.lanterns.toArray(Identifier[]::new))
            .setComponent(Fire.Component.TORCH_BLOCK, fire.torches.toArray(Identifier[]::new))
            .setComponent(Fire.Component.WALL_TORCH_BLOCK, fire.wallTorches.toArray(Identifier[]::new))
            .build());
        }
      } else {
        Constants.LOGGER.warn("Registering of ddfires for [{}] is canceled: {} is not loaded.", fires.mod, fires.mod);
      }
    }
    FireManager.replaceDataDrivenFires(definitions);
  }

  /**
   * Representation of a Data Driven Fire.
   *
   * @param fire fire id.
   * @param damage {@link Fire#getDamage}.
   * @param invertHealAndHarm {@link Fire#invertHealAndHarm}.
   * @param sources {@link Fire.Component#SOURCE_BLOCK}.
   * @param campfires {@link Fire.Component#CAMPFIRE_BLOCK}.
   * @param lanterns {@link Fire.Component#LANTERN_BLOCK}.
   * @param torches {@link Fire.Component#TORCH_BLOCK}.
   * @param wallTorches {@link Fire.Component#WALL_TORCH_BLOCK}.
   */
  protected record DDFire(String fire, Optional<Float> damage, Optional<Boolean> invertHealAndHarm, List<Identifier> sources, List<Identifier> campfires, List<Identifier> lanterns, List<Identifier> torches, List<Identifier> wallTorches) {
    /**
     * Accepts a single block ID or an ordered list of block IDs.
     */
    private static final Codec<List<Identifier>> BLOCK_IDS_CODEC = Codec.either(Identifier.CODEC.listOf(), Identifier.CODEC).xmap(field -> field.map(Function.identity(), List::of), Either::left);

    /**
     * Codec.
     */
    private static final Codec<DDFire> CODEC = RecordCodecBuilder.create(instance -> instance.group(
      Codec.STRING.fieldOf("fire").forGetter(ddFire -> ddFire.fire),
      Codec.FLOAT.optionalFieldOf("damage").forGetter(ddFire -> ddFire.damage),
      Codec.BOOL.optionalFieldOf("invertHealAndHarm").forGetter(ddFire -> ddFire.invertHealAndHarm),
      BLOCK_IDS_CODEC.optionalFieldOf("source", List.of()).forGetter(DDFire::sources),
      BLOCK_IDS_CODEC.optionalFieldOf("campfire", List.of()).forGetter(DDFire::campfires),
      BLOCK_IDS_CODEC.optionalFieldOf("lantern", List.of()).forGetter(DDFire::lanterns),
      BLOCK_IDS_CODEC.optionalFieldOf("torch", List.of()).forGetter(DDFire::torches),
      BLOCK_IDS_CODEC.optionalFieldOf("wallTorch", List.of()).forGetter(DDFire::wallTorches)
    ).apply(instance, DDFire::new));
  }

  /**
   * Representation of a list of Data Driven Fires.
   *
   * @param mod mod id.
   * @param fires list of {@link DDFire}s.
   */
  protected record DDFires(String mod, List<DDFire> fires) {
    /**
     * Codec.
     */
    private static final Codec<DDFires> CODEC = RecordCodecBuilder.create(instance -> instance.group(
      Codec.STRING.fieldOf("mod").forGetter(ddFires -> ddFires.mod),
      DDFire.CODEC.listOf().fieldOf("fires").forGetter(ddFires -> ddFires.fires)
    ).apply(instance, DDFires::new));
  }
}
