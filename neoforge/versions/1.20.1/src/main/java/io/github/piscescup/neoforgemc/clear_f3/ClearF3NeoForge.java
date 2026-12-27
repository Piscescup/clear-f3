package io.github.piscescup.neoforgemc.clear_f3;

import io.github.piscescup.mc.clear_f3.ClearF3References;
import io.github.piscescup.mc.clear_f3.client.ClearF3Config;
import io.github.piscescup.mc.clear_f3.client.ClearF3KeyMappings;
import io.github.piscescup.mc.clear_f3.client.debug.DebugOverlay;
import io.github.piscescup.mc.clear_f3.client.gui.ClearF3ConfigScreen;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

/** NeoForge 47 uses the original Forge package names and draws text in ForgeGui. */
@Mod(ClearF3References.MOD_ID)
public final class ClearF3NeoForge {
    /** Load the client hooks only on the physical client. */
    public ClearF3NeoForge() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            new Client().register();
        }
    }

    private static final class Client {
        private final DebugOverlay overlay = new DebugOverlay();

        private void register() {
            ClearF3References.init();
            ClearF3Config.load(FMLPaths.CONFIGDIR.get());
            ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((client, parent) -> new ClearF3ConfigScreen(parent)));
            FMLJavaModLoadingContext.get().getModEventBus().addListener(this::registerKeyMappings);
            MinecraftForge.EVENT_BUS.addListener(this::onClientTick);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onDebugText);
        }

        private void registerKeyMappings(RegisterKeyMappingsEvent event) {
            ClearF3KeyMappings.setBindingHandler((mapping, key) -> mapping.setKeyModifierAndCode(KeyModifier.NONE, key));
            event.register(ClearF3KeyMappings.TOGGLE);
            event.register(ClearF3KeyMappings.OPEN_SETTINGS);
        }

        private void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                ClearF3KeyMappings.handleInput(Minecraft.getInstance());
            }
        }

        private void onDebugText(CustomizeGuiOverlayEvent.DebugText event) {
            if (!ClearF3Config.isEnabled()) {
                overlay.invalidateLayout();
                return;
            }
            // This event also fires with F3 closed, for example for the demo timer.
            if (Minecraft.getInstance().options.renderDebug) {
                overlay.replaceLegacyColumns(event.getGuiGraphics(), event.getLeft(), event.getRight());
            }
        }
    }
}
