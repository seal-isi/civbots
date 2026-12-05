package civbots.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public final class CivBotsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMapping open = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.civbots.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (open.consumeClick()) {
                if (client.player != null) client.gui.setScreen(new BotMenuScreen());
            }
        });
    }
}
