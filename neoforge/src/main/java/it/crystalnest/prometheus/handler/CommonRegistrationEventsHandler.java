package it.crystalnest.prometheus.handler;

import it.crystalnest.prometheus.Constants;
import it.crystalnest.prometheus.api.Fire;
import it.crystalnest.prometheus.api.FireManager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DispenserBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.List;

/**
 * Handles common registration events.
 */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class CommonRegistrationEventsHandler {
  private CommonRegistrationEventsHandler() {}

  /**
   * Registers fire charge dispenser behaviors on the main thread during common setup.
   *
   * @param event common setup event.
   */
  @SubscribeEvent
  public static void registerFireChargeBehaviors(FMLCommonSetupEvent event) {
    event.enqueueWork(() -> FireManager.getComponentListList(Fire.Component.FIRE_CHARGE_ITEM)
      .stream()
      .flatMap(List::stream)
      .filter(charge -> charge != null && charge != Items.FIRE_CHARGE)
      .distinct()
      .forEach(DispenserBlock::registerProjectileBehavior));
  }
}
