package it.crystalnest.prometheus.api.block;

import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.type.FireTyped;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Custom lantern block.
 */
public class VariantLanternBlock extends LanternBlock implements FireTyped {
  /**
   * Fire type.
   */
  private final Identifier fireType;

  /**
   * @param fireType fire type.
   * @param properties block properties.
   */
  public VariantLanternBlock(Identifier fireType, Properties properties) {
    this(fireType, true, properties);
  }

  /**
   * @param fireType fire type.
   * @param addDefaultProperties whether to add default block properties, including the fire type's light.
   * @param properties block properties.
   */
  public VariantLanternBlock(Identifier fireType, boolean addDefaultProperties, Properties properties) {
    super(addDefaultProperties ? addDefaultProperties(fireType, properties) : properties);
    this.fireType = fireType;
  }

  /**
   * Adds the default properties.
   *
   * @param fireType fire type supplying the default light.
   * @param properties initial properties.
   * @return combination of initial and default properties.
   */
  private static Properties addDefaultProperties(Identifier fireType, Properties properties) {
    return properties.mapColor(MapColor.METAL).forceSolidOn().requiresCorrectToolForDrops().strength(3.5F).sound(SoundType.LANTERN).noOcclusion().pushReaction(PushReaction.POPPED)
      .lightLevel(FireManager.lightLevel(fireType));
  }

  @Override
  public Identifier getFireType() {
    return fireType;
  }
}
