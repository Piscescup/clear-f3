package io.github.piscescup.mc.clear_f3.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;

/** Exercise list input without a window or a font renderer. */
public final class ClearF3SmokeTestControls {
    private ClearF3SmokeTestControls() {}

    public static void verify() {
        var list = new ClearF3ContentList(widget -> {}, () -> {});
        list.begin(null, 0, 0, 160, 45);
        for (int i = 0; i < 100; i++) list.header(Component.empty());
        list.finish();
        list.scrollTo(18.5);
        int left = InputConstants.MOUSE_BUTTON_LEFT;
        if (list.mouseClicked(158, 2, left + 1) || !list.mouseClicked(158, 2, left) || list.scroll() != 18.5) {
            throw new AssertionError("Unexpected scrollbar button or jump on mouse down");
        }
        if (!list.mouseDragged(158, 30, left) || list.scroll() <= 18.5 || !list.mouseReleased(left)
            || list.mouseDragged(158, 2, left)) {
            throw new AssertionError("Scrollbar did not track or release the left button");
        }
        if (!list.scrollWithKey(InputConstants.KEY_HOME) || list.scroll() != 0
            || !list.scrollWithKey(InputConstants.KEY_PAGEDOWN) || list.scroll() <= 0 || list.scroll() > 17
            || !list.scrollWithKey(InputConstants.KEY_PAGEUP) || list.scroll() != 0
            || !list.scrollWithKey(InputConstants.KEY_END) || list.scroll() <= 0) {
            throw new AssertionError("List is not fully keyboard accessible");
        }
    }
}
