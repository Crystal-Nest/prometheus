package it.crystalnest.prometheus.api.client;

import it.crystalnest.prometheus.Constants;
import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Static manager for registered Fires, client side only.
 */
public final class FireClientManager {
  /**
   * {@link ConcurrentHashMap} of all registered {@link FireClient Fires}.
   */
  private static final ConcurrentHashMap<Identifier, FireClient> FIRES = new ConcurrentHashMap<>();

  /**
   * Render entries to replace when the data-driven fire snapshot changes.
   */
  private static final Set<Identifier> dataDrivenFireTypes = new HashSet<>();

  /**
   * Vanilla visuals used when no client entry matches the requested fire type.
   */
  private static final FireClient DEFAULT_FIRE = new FireClient(FireManager.DEFAULT_FIRE_TYPE);

  private FireClientManager() {}

  /**
   * Attempts to register the given {@link FireClient}.<br>
   * If the {@link FireClient#fireType} is already registered, logs an error.
   *
   * @param fire {@link FireClient} to register.
   * @return the registered fire or {@code null} if the registration was unsuccessful.
   */
  @Nullable
  private static synchronized FireClient registerFire(FireClient fire) {
    if (FIRES.putIfAbsent(fire.getFireType(), fire) != null) {
      Identifier fireType = fire.getFireType();
      Constants.LOGGER.error("FireClient [{}] was already registered with the following value: {}", fireType, FIRES.get(fireType));
      return null;
    }
    return fire;
  }

  /**
   * Attempts to a new {@link FireClient} from the given {@link Fire}.
   *
   * @param fire {@link Fire} to derive a new {@link FireClient}.
   * @return the registered fire or {@code null} if the registration was unsuccessful.
   */
  @Nullable
  public static synchronized FireClient registerFire(Fire fire) {
    return registerFire(new FireClient(fire.getFireType()));
  }

  /**
   * Attempts to register all the given {@link Fire fires}.
   *
   * @param fires {@link Fire fires} to register.
   * @return an {@link Map} with the outcome of each registration attempt.
   */
  public static synchronized Map<Identifier, @Nullable FireClient> registerFires(List<Fire> fires) {
    HashMap<Identifier, @Nullable FireClient> outcomes = new HashMap<>();
    for (Fire fire : fires) {
      outcomes.put(fire.getFireType(), registerFire(fire));
    }
    return outcomes;
  }

  /**
   * Attempts to register new {@link FireClient} for all the given {@link Fire fires}.
   *
   * @param fires {@link Fire fires} to derive {@link FireClient} to register.
   * @return an {@link Map} with the outcome of each registration attempt.
   */
  public static synchronized Map<Identifier, @Nullable FireClient> registerFires(Fire... fires) {
    return registerFires(List.of(fires));
  }

  /**
   * Replaces the render entries supplied by the applied data-driven definitions.
   *
   * @param fires accepted data-driven definitions.
   */
  @ApiStatus.Internal
  public static synchronized void replaceDataDrivenFires(List<Fire> fires) {
    dataDrivenFireTypes.forEach(FIRES::remove);
    dataDrivenFireTypes.clear();
    for (Fire fire : fires) {
      if (registerFire(fire) != null) {
        dataDrivenFireTypes.add(fire.getFireType());
      }
    }
  }

  /**
   * Resolves the sprite pair from the client registry.
   *
   * @param fireType fire type, or {@code null} to use the vanilla pair.
   * @return the matching client fire, or the vanilla fire if no client entry matches.
   */
  public static FireClient getFire(@Nullable Identifier fireType) {
    return fireType == null ? DEFAULT_FIRE : FIRES.getOrDefault(fireType, DEFAULT_FIRE);
  }

  /**
   * Returns the first sprite ID for the requested client fire.
   *
   * @param fireType fire type, or {@code null} to use the vanilla sprite ID.
   * @return the first sprite ID, or {@link ModelBakery#FIRE_0} if no client entry matches.
   */
  public static SpriteId getSpriteId0(Identifier fireType) {
    return getFire(fireType).getSpriteId0();
  }

  /**
   * Returns the second sprite ID for the requested client fire.
   *
   * @param fireType fire type, or {@code null} to use the vanilla sprite ID.
   * @return the second sprite ID, or {@link ModelBakery#FIRE_1} if no client entry matches.
   */
  public static SpriteId getSpriteId1(Identifier fireType) {
    return getFire(fireType).getSpriteId1();
  }

  /**
   * Resolves the first fire sprite from the active atlas.
   *
   * @param fireType fire type, or {@code null} to use the vanilla sprite.
   * @return the first sprite for the client fire, or the sprite for {@link ModelBakery#FIRE_0} if no client entry matches.
   */
  public static TextureAtlasSprite getSprite0(Identifier fireType) {
    return Minecraft.getInstance().getAtlasManager().get(getSpriteId0(fireType));
  }

  /**
   * Resolves the second fire sprite from the active atlas.
   *
   * @param fireType fire type, or {@code null} to use the vanilla sprite.
   * @return the second sprite for the client fire, or the sprite for {@link ModelBakery#FIRE_1} if no client entry matches.
   */
  public static TextureAtlasSprite getSprite1(Identifier fireType) {
    return Minecraft.getInstance().getAtlasManager().get(getSpriteId1(fireType));
  }
}
