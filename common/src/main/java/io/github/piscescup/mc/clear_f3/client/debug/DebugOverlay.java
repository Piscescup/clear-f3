package io.github.piscescup.mc.clear_f3.client.debug;

import io.github.piscescup.mc.clear_f3.client.ClearF3Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;

import java.lang.ref.WeakReference;
import java.util.List;

/**
 * Shared collection and rendering lifecycle for legacy and modern F3 hooks.
 * The version-specific events and mixins supply data through their available APIs.
 *
 * @author Github: <a href="https://github.com/Piscescup">Pisces Cup</a><br>
 * Name: <b>Yuantong Ren</b>
 * @since 1.0.0
 */
public final class DebugOverlay {
    private final DebugAdapter adapter = new DebugAdapter();
    private final DebugOverlayRenderer renderer = new DebugOverlayRenderer();
    // Event listeners live for the entire client session, even while F3 is closed.
    private WeakReference<ClientLevel> level = new WeakReference<>(null);

    /** @return the collector used by both vanilla integration paths */
    public DebugAdapter adapter() { return adapter; }

    /** Begin collection, discarding previous placement when the world changes. */
    public void beginFrame() {
        ClientLevel currentLevel = Minecraft.getInstance().level;
        if (level.get() != currentLevel) {
            invalidateLayout();
            DebugRowCatalog.clearTransientLabels();
            level = new WeakReference<>(currentLevel);
        }
        adapter.beginFrame();
    }

    /** Discard remembered dimensions and positions after entry settings change. */
    public void invalidateLayout() { renderer.clearLayoutCache(); }

    /**
     * Draw a complete pair of mutable debug columns supplied by a loader event.
     * Leave both lists intact for vanilla when Clear F3 is disabled.
     */
    public void replaceLegacyColumns(GuiGraphicsExtractor graphics, List<String> left, List<String> right) {
        if (!ClearF3Config.isEnabled()) {
            invalidateLayout();
            return;
        }
        beginFrame();
        adapter.addLegacyLines(left, true);
        adapter.addLegacyLines(right, false);
        extractRenderState(graphics);
        left.clear();
        right.clear();
    }

    /**
     * Render the collected data at the common fixed scale.
     *
     * @param graphics the current GUI output
     */
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        renderer.extractAtFixedScale(graphics, minecraft.font, minecraft.getWindow(), adapter.groups());
    }
}
