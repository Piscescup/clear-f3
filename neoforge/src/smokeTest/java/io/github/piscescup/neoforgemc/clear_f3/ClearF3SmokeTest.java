package io.github.piscescup.neoforgemc.clear_f3;

import io.github.piscescup.mc.clear_f3.ClearF3References;
import io.github.piscescup.mc.clear_f3.client.ClearF3KeyMappings;
import io.github.piscescup.mc.clear_f3.client.debug.ClearF3SmokeTestRows;
import io.github.piscescup.mc.clear_f3.client.gui.ClearF3SmokeTestControls;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.DebugScreenOverlay;
//#if MC>=12002
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.data.event.GatherDataEvent;
//#else
//$$ import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
//$$ import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
//$$ import net.minecraftforge.client.settings.KeyModifier;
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
//#if MC>=12100
//$$ import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
//$$ import net.neoforged.neoforge.common.NeoForge;
//#else
//$$ import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
//$$ import net.minecraftforge.common.MinecraftForge;
//#endif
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
        // Exercise the single-key operation installed by the actual Forge/NeoForge registration event.
        var toggle = ClearF3KeyMappings.TOGGLE;
        var originalKey = toggle.getKey();
        var originalModifier = toggle.getKeyModifier();
        var replacement = ClearF3KeyMappings.OPEN_SETTINGS.getDefaultKey();
        try {
            toggle.setKeyModifierAndCode(KeyModifier.CONTROL, toggle.getDefaultKey());
            if (toggle.getKeyModifier() != KeyModifier.CONTROL) throw new AssertionError("Could not set up Ctrl binding");
            ClearF3KeyMappings.bind(toggle, replacement);
            if (toggle.getKeyModifier() != KeyModifier.NONE || !toggle.getKey().equals(replacement)) {
                throw new AssertionError("A single-key binding kept the old modifier or key");
            }
        } finally {
            toggle.setKeyModifierAndCode(originalModifier, originalKey);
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
        //$$ verifyDebugText();
        //#else
        if (!mixed) throw new AssertionError("F3 overlay Mixin did not apply");
        //#endif
        ClearF3SmokeTestRows.verify();
        ClearF3SmokeTestControls.verify();
        Files.writeString(Path.of("clear_f3.passed"), "OK");
    }

    //#if DEBUG_TEXT==1
    //$$ /** A disabled overlay must receive the real event once and leave both vanilla columns intact. */
    //$$ private static void verifyDebugText() {
    //$$     var leftColumn = new ArrayList<>(List.of("left"));
    //$$     var rightColumn = new ArrayList<>(List.of("right"));
    //$$     int[] reads = new int[2];
    //#if MC>=12100
    //$$     var gameBus = NeoForge.EVENT_BUS;
    //$$     var event = new CustomizeGuiOverlayEvent.DebugText(null, null, null, leftColumn, rightColumn) {
    //#else
    //$$     var gameBus = MinecraftForge.EVENT_BUS;
    //$$     var event = new CustomizeGuiOverlayEvent.DebugText(null, null, 0F, leftColumn, rightColumn) {
    //#endif
    //$$         @Override public ArrayList<String> getLeft() { reads[0]++; return leftColumn; }
    //$$         @Override public ArrayList<String> getRight() { reads[1]++; return rightColumn; }
    //$$     };
    //$$     boolean enabled = ClearF3Config.isEnabled();
    //$$     try {
    //$$         ClearF3Config.setEnabled(false);
    //$$         // Data generation skips the normal client startup that activates this bus.
    //$$         gameBus.start();
    //#if MC>=12100
    //$$         gameBus.post(event);
    //$$         if (reads[0] != 1 || reads[1] != 1) throw new AssertionError("Missing or duplicate DebugText listener");
    //#else
    //$$         // Forge 47 also dispatches DebugText with F3 closed. The disabled hook must skip client access.
    //$$         int[] calls = new int[1];
    //$$         gameBus.post(event, (listener, posted) -> {
    //$$             if (!(listener instanceof net.minecraftforge.eventbus.api.EventPriority)) calls[0]++;
    //$$             listener.invoke(posted);
    //$$         });
    //$$         if (calls[0] != 1 || reads[0] != 0 || reads[1] != 0) {
    //$$             throw new AssertionError("Expected one inactive Forge 47 DebugText listener");
    //$$         }
    //#endif
    //$$         if (!leftColumn.equals(List.of("left")) || !rightColumn.equals(List.of("right"))) {
    //$$             throw new AssertionError("Disabled overlay changed the vanilla debug text");
    //$$         }
    //$$     } finally {
    //$$         ClearF3Config.setEnabled(enabled);
    //$$     }
    //$$ }
    //#endif
}
