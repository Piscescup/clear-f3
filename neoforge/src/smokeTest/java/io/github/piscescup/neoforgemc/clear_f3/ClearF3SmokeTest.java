package io.github.piscescup.neoforgemc.clear_f3;

import io.github.piscescup.mc.clear_f3.ClearF3References;
import io.github.piscescup.mc.clear_f3.client.ClearF3KeyMappings;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.DebugScreenOverlay;
//#if MC>=12002
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.data.event.GatherDataEvent;
//#else
//$$ import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
//$$ import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
//$$ import net.minecraftforge.data.event.GatherDataEvent;
//$$ import net.minecraftforge.eventbus.api.SubscribeEvent;
//$$ import net.minecraftforge.fml.ModList;
//$$ import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
//$$ import net.minecraftforge.fml.javafmlmod.FMLModContainer;
//#endif
//#if MC>=12005
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
//#elseif MC>=12002
//$$ import net.neoforged.fml.common.Mod.EventBusSubscriber;
//$$ import net.neoforged.neoforge.client.ConfigScreenHandler.ConfigScreenFactory;
//#endif
//#if DEBUG_TEXT==1
//$$ import io.github.piscescup.mc.clear_f3.client.ClearF3Config;
//$$ import io.github.piscescup.mc.clear_f3.client.debug.DebugOverlay;
//#endif
//#if MC>=260300
import io.github.piscescup.mc.clear_f3.client.debug.DebugOverlayRenderer;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
//#endif

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Exercise the real mod bus and transformed game classes in a headless data run. */
//#if MC>=12101
@EventBusSubscriber(modid = ClearF3References.MOD_ID)
//#else
//$$ @EventBusSubscriber(modid = ClearF3References.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
//#endif
public final class ClearF3SmokeTest {
    private ClearF3SmokeTest() {}

    /** Verify client registration after FML has constructed the mod. */
    @SubscribeEvent
    //#if MC>=12104
    public static void verify(GatherDataEvent.Client event) throws IOException {
        //#else
        //$$ public static void verify(GatherDataEvent event) throws IOException {
        //#endif
        var container = ModList.get().getModContainerById(ClearF3References.MOD_ID).orElseThrow();
        //#if MC>=12005
        container.getCustomExtension(IConfigScreenFactory.class).orElseThrow();
        //#else
        //$$ container.getCustomExtension(ConfigScreenFactory.class).orElseThrow();
        //#endif
        //#if MC>=12002
        var bus = container.getEventBus();
        //#else
        //$$ var bus = ((FMLModContainer) container).getEventBus();
        //#endif

        // Capture both registrations without constructing a window or game options.
        var keys = new ArrayList<KeyMapping>();
        bus.post(new RegisterKeyMappingsEvent(null) {
            @Override public void register(KeyMapping key) { keys.add(key); }
        });
        if (!keys.equals(List.of(ClearF3KeyMappings.TOGGLE, ClearF3KeyMappings.OPEN_SETTINGS))) {
            throw new AssertionError("Missing or duplicate Clear F3 key mappings");
        }
        //#if MC>=260300
        var required = new ArrayList<com.mojang.renderpearl.api.pipeline.RenderPipeline>();
        bus.post(new RegisterRenderPipelinesEvent((pipeline, optional) -> {
            if (!optional) required.add(pipeline);
        }));
        if (!required.equals(List.of(DebugOverlayRenderer.ACCENT_PIPELINE))) {
            throw new AssertionError("Missing or duplicate accent pipeline");
        }
        //#endif

        // Loading this class forces Mixin to resolve and apply the actual injection points.
        boolean mixed = Arrays.stream(DebugScreenOverlay.class.getDeclaredFields())
            .anyMatch(field -> field.getName().contains("clearF3$overlay"));
        //#if DEBUG_TEXT==1
        //$$ if (mixed) throw new AssertionError("Duplicate F3 hook on DebugText target");
        //$$ boolean enabled = ClearF3Config.isEnabled();
        //$$ try {
        //$$     ClearF3Config.setEnabled(false);
        //$$     new DebugOverlay().replaceLegacyColumns(null, List.of("left"), List.of("right"));
        //$$ } finally {
        //$$     ClearF3Config.setEnabled(enabled);
        //$$ }
        //#else
        if (!mixed) throw new AssertionError("F3 overlay Mixin did not apply");
        //#endif
        Files.writeString(Path.of("clear_f3.passed"), "OK");
    }
}
