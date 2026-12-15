package pl.basefinder;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class BaseFinderMod implements ClientModInitializer {
    private static KeyBinding openGui, toggleBot;

    @Override
    public void onInitializeClient() {
        openGui = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.basefinder.gui", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, "category.basefinder"));
        toggleBot = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.basefinder.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_CONTROL, "category.basefinder"));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openGui.wasPressed()) mc.setScreen(new BaseFinderScreen());
            while (toggleBot.wasPressed()) Bot.toggle();
            Bot.tick();
        });
        WorldRenderEvents.LAST.register(Esp::renderWorld);
        HudRenderCallback.EVENT.register(Esp::renderHud);
    }
}
