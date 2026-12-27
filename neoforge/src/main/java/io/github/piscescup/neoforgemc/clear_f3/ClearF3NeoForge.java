package io.github.piscescup.neoforgemc.clear_f3;

import io.github.piscescup.mc.clear_f3.ClearF3References;
import io.github.piscescup.mc.clear_f3.client.ClearF3Config;
import io.github.piscescup.mc.clear_f3.client.ClearF3KeyMappings;
import io.github.piscescup.mc.clear_f3.client.gui.ClearF3ConfigScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
//#if MC>=260300
import io.github.piscescup.mc.clear_f3.client.debug.DebugOverlayRenderer;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
//#endif
//#if DEBUG_TEXT==1
//$$ import io.github.piscescup.mc.clear_f3.client.debug.DebugOverlay;
//$$ import net.neoforged.bus.api.EventPriority;
//$$ import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
//#endif
//#if MC>=12005
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
//#else
//$$ import net.neoforged.fml.loading.FMLEnvironment;
//$$ import net.neoforged.neoforge.client.ConfigScreenHandler;
//$$ import net.neoforged.neoforge.event.TickEvent;
//#endif

/**
 * The NeoForge client entrypoint for {@code Clear F3} mod.
 *
 * @author Github: <a href="https://github.com/Piscescup">Pisces Cup</a><br>
 * Name: <b>Yuantong Ren</b>
 * @version 1.0.0
 * @since 1.0.0
 */
//#if MC>=12005
@Mod(value = ClearF3References.MOD_ID, dist = Dist.CLIENT)
//#else
//$$ @Mod(ClearF3References.MOD_ID)
//#endif
public final class ClearF3NeoForge {
    //#if DEBUG_TEXT==1
    //$$ private final DebugOverlay overlay = new DebugOverlay();
    //#endif

    /**
     * Initialize the shared client code when NeoForge constructs the mod.
     *
     * @param modBus the mod event bus supplied by NeoForge
     * @param container the mod container used to register the settings screen
     */
    public ClearF3NeoForge(IEventBus modBus, ModContainer container) {
        //#if MC<12005
        //$$ if (FMLEnvironment.dist != Dist.CLIENT) return;
        //#endif
        ClearF3References.init();
        ClearF3Config.load(FMLPaths.CONFIGDIR.get());
        //#if MC>=12005
        container.registerExtensionPoint(
            IConfigScreenFactory.class,
            (mod, parent) -> new ClearF3ConfigScreen(parent)
        );
        //#else
        //$$ container.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
        //$$     () -> new ConfigScreenHandler.ConfigScreenFactory((client, parent) -> new ClearF3ConfigScreen(parent)));
        //#endif
        modBus.addListener(this::registerKeyMappings);
        //#if MC>=260300
        modBus.addListener(this::registerRenderPipelines);
        //#endif
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        //#if DEBUG_TEXT==1
        //$$ NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onDebugText);
        //#endif
    }

    //#if MC>=260300
    private void registerRenderPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(DebugOverlayRenderer.ACCENT_PIPELINE);
    }
    //#endif

    //#if DEBUG_TEXT==1
    //$$ private void onDebugText(CustomizeGuiOverlayEvent.DebugText event) {
    //$$     overlay.replaceLegacyColumns(event.getGuiGraphics(), event.getLeft(), event.getRight());
    //$$ }
    //#endif

    /**
     * Register both shortcuts and the category on versions with a category registry.
     *
     * @param event the client key-mapping registration event
     */
    private void registerKeyMappings(RegisterKeyMappingsEvent event) {
        //#if MC>=12109
        event.registerCategory(ClearF3KeyMappings.CATEGORY);
        //#endif
        ClearF3KeyMappings.setBindingHandler((mapping, key) -> mapping.setKeyModifierAndCode(KeyModifier.NONE, key));
        event.register(ClearF3KeyMappings.TOGGLE);
        event.register(ClearF3KeyMappings.OPEN_SETTINGS);
    }

    /**
     * Handle queued toggle clicks after the client updates.
     *
     * @param event the client tick completion event
     */
    //#if MC>=12005
    private void onClientTick(ClientTickEvent.Post event) {
        //#else
        //$$ private void onClientTick(TickEvent.ClientTickEvent event) {
        //$$ if (event.phase != TickEvent.Phase.END) return;
        //#endif
        ClearF3KeyMappings.handleInput(Minecraft.getInstance());
    }
}
