package com.newhaven.inventory;

import com.newhaven.inventory.net.InventoryActionPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(NewHavenInventory.MOD_ID)
public final class NewHavenInventory {
    public static final String MOD_ID = "newhaven_inventory";

    public NewHavenInventory(IEventBus modBus) {
        modBus.addListener(this::registerPayloads);
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .optional()
                .playToServer(InventoryActionPayload.TYPE, InventoryActionPayload.STREAM_CODEC,
                        InventoryActionPayload::handle);
    }
}
