package it.crystalnest.prometheus.client;

import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Shares flame particle registration logic between the loader-specific client hooks.
 */
@ApiStatus.Internal
public abstract class ClientRegistration {
  protected ClientRegistration() {}

  /**
   * Registers flame particle providers for fire components that have no provider in the client registry.
   * Call when the common particle types are bound and the client particle provider registry is writable.
   *
   * @param register callback that registers a provider for the given particle identifier and type.
   */
  protected static void registerFlameParticleProviders(BiConsumer<Identifier, SimpleParticleType> register) {
    FireManager.getComponentListList(Fire.Component.FLAME_PARTICLE)
      .stream()
      .flatMap(List::stream)
      .filter(Objects::nonNull)
      .distinct()
      .forEach(type -> {
        Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(type);
        if (id != null && !BuiltInClientRegistries.PARTICLE_PROVIDER.containsKey(id)) {
          register.accept(id, type);
        }
      });
  }
}
