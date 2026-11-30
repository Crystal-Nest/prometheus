package it.crystalnest.prometheus.platform;

import it.crystalnest.prometheus.Constants;
import it.crystalnest.prometheus.platform.services.AttachmentHelper;
import it.crystalnest.prometheus.platform.services.FireSpreadHelper;
import it.crystalnest.prometheus.platform.services.NetworkHelper;

import java.util.ServiceLoader;

/**
 * Service loaders are a built-in Java feature that allow us to locate implementations of an interface that vary from one environment to another.
 * In the context of MultiLoader we use this feature to access a mock API in the common code that is swapped out for the platform specific implementation at runtime.
 */
public final class Services {
  /**
   * Provides networking handling.
   */
  public static final NetworkHelper NETWORK = load(NetworkHelper.class);

  /**
   * Provides access to entity data attachments.
   */
  public static final AttachmentHelper ATTACHMENT = load(AttachmentHelper.class);

  /**
   * Provides loader-specific flammability and fuel consumption behavior.
   */
  public static final FireSpreadHelper FIRE_SPREAD = load(FireSpreadHelper.class);

  private Services() {}

  /**
   * Load a service for the current environment.
   * Service implementation must be defined manually by including a text file in META-INF/services named with the fully qualified class name of the service.
   * Inside the file you should write the fully qualified class name of the implementation to load for the platform.
   *
   * @param clazz Class to load.
   * @return The loaded service.
   * @param <T> class type.
   */
  private static <T> T load(Class<T> clazz) {
    final T loadedService = ServiceLoader.load(clazz).findFirst().orElseThrow(() -> new NullPointerException("Failed to load service for " + clazz.getName()));
    Constants.LOGGER.debug("Loaded {} for service {}", loadedService, clazz);
    return loadedService;
  }
}
