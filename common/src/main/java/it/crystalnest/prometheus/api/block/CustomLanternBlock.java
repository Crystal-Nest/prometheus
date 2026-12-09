package it.crystalnest.prometheus.api.block;

import it.crystalnest.prometheus.api.FireManager;
import it.crystalnest.prometheus.api.type.FireTyped;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Custom lantern block.
 */
public class CustomLanternBlock extends LanternBlock implements FireTyped {
  /**
   * Fire type.
   */
  private final Identifier fireType;

  /**
   * @param fireType fire type.
   * @param properties block properties.
   */
  public CustomLanternBlock(Identifier fireType, Properties properties) {
    this(fireType, true, properties);
  }

  /**
   * @param fireType fire type.
   * @param addDefaultProperties whether to add default block properties.
   * @param properties block properties.
   */
  public CustomLanternBlock(Identifier fireType, boolean addDefaultProperties, Properties properties) {
    super((addDefaultProperties ? addDefaultProperties(properties) : properties).lightLevel(FireManager.lightLevel(fireType)));
    this.fireType = fireType;
  }

  /**
   * Adds the default properties.
   *
   * @param properties initial properties.
   * @return combination of initial and default properties.
   */
  private static Properties addDefaultProperties(Properties properties) {
    return properties.mapColor(MapColor.METAL).forceSolidOn().requiresCorrectToolForDrops().strength(3.5F).sound(BlockSoundSets.LANTERN).noOcclusion().pushReaction(PushReaction.POPPED);
  }

  @Override
  public Identifier getFireType() {
    return fireType;
  }
}
