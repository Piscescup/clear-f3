package io.github.piscescup.mc.clear_f3.client.gui;

import io.github.piscescup.mc.clear_f3.client.ClearF3Config;
import io.github.piscescup.mc.clear_f3.client.debug.DebugColorRole;
import io.github.piscescup.mc.clear_f3.client.debug.DebugGroup;
import io.github.piscescup.mc.clear_f3.client.debug.DebugGroups;
import io.github.piscescup.mc.clear_f3.client.debug.DebugRowCatalog;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A modal color editor with presets, validated hexadecimal input and a local preview.
 * Only Apply changes saved colors; Escape and Cancel discard the draft.
 *
 * @author Github: <a href="https://github.com/Piscescup">Pisces Cup</a><br>
 * Name: <b>Yuantong Ren</b>
 * @version 1.0.0
 * @since 1.0.0
 */
final class ClearF3ColorScreen extends ClearF3Screen {
    private static final int[] PALETTE = {
        0xFF000000, 0xFF0000AA, 0xFF00AA00, 0xFF00AAAA,
        0xFFAA0000, 0xFFAA00AA, 0xFFFFAA00, 0xFFAAAAAA,
        0xFF555555, 0xFF5555FF, 0xFF55FF55, 0xFF55FFFF,
        0xFFFF5555, 0xFFFF55FF, 0xFFFFFF55, 0xFFFFFFFF
    };
    private final DebugGroup group;
    private final DebugRowCatalog.Entry row;
    private final DebugColorRole role;
    private EditBox input;
    private ClearF3Button apply;
    private int selected;
    private String draft;
    private boolean edited;
    private boolean resetRequested;
    private int left, top, panelWidth, panelHeight;
    private int inset;
    private boolean compact, tiny;

    ClearF3ColorScreen(Screen parent, DebugGroup group, DebugRowCatalog.Entry row, DebugColorRole role) {
        super(parent, Component.translatable("clear_f3.gui.edit_color", Component.translatable(role.translationKey())));
        this.group = group;
        this.row = row;
        this.role = role;
        this.selected = ClearF3Config.color(group, row, role);
        this.draft = DebugColorRole.format(this.selected);
    }

    @Override
    protected void init() {
        if (this.parent.width != this.width || this.parent.height != this.height) {
            //#if MC>=12111
            this.parent.resize(this.width, this.height);
            //#else
            //$$ this.parent.resize(this.minecraft, this.width, this.height);
            //#endif
        }
        this.panelWidth = Math.max(1, Math.min(360, this.width - (this.width < 260 ? 8 : 24)));
        this.panelHeight = Math.max(1, Math.min(224, this.height - (this.height < 172 ? 6 : 16)));
        this.inset = this.width < 260 ? 8 : 16;
        this.compact = this.panelHeight < 214;
        this.tiny = this.panelHeight < 156;
        this.left = (this.width - this.panelWidth) / 2;
        this.top = (this.height - this.panelHeight) / 2;
        int innerWidth = Math.max(1, this.panelWidth - 2 * this.inset);
        int startX = this.left + this.inset;
        int actionY = this.top + this.panelHeight - (this.compact ? 24 : 28);
        int inputY = this.top + (this.tiny ? 17 : this.compact ? 30 : 46);
        this.input = addRenderableWidget(new EditBox(this.font, startX, inputY,
            innerWidth, 20, Component.translatable("clear_f3.gui.hex_color")));
        this.input.setMaxLength(9);
        this.input.setTextColor(ClearF3GuiTheme.CONTROL_TEXT);
        this.input.setValue(this.draft);
        int actionWidth = Math.max(1, (innerWidth - 8) / 3);
        this.apply = addRenderableWidget(new ClearF3Button(startX, actionY,
            actionWidth, 20, Component.translatable("clear_f3.gui.apply"), ignored -> {
            if (this.resetRequested) ClearF3Config.resetColor(this.group, this.row, this.role);
            else if (this.edited) ClearF3Config.setColor(this.group, this.row, this.role, this.selected);
            onClose();
        }));
        addRenderableWidget(new ClearF3Button(startX + 4 + actionWidth, actionY,
            actionWidth, 20, Component.translatable("controls.reset"), ignored -> {
            this.input.setValue(DebugColorRole.format(ClearF3Config.resetPreview(this.group, this.row, this.role)));
            this.resetRequested = true;
        }));
        addRenderableWidget(new ClearF3Button(startX + 8 + actionWidth * 2, actionY,
            actionWidth, 20, Component.translatable("gui.cancel"), ignored -> onClose()));
        this.input.setResponder(this::updateDraft);
        updateDraft(this.draft);
        int cellWidth = Math.max(1, innerWidth / 8);
        int cellHeight = this.tiny ? 16 : 20;
        int paletteY = this.top + (this.tiny ? 40 : this.compact ? 68 : 88);
        for (int i = 0; i < PALETTE.length; i++) {
            int color = PALETTE[i];
            addRenderableWidget(new ClearF3Button(startX + (i % 8) * cellWidth,
                paletteY + (i / 8) * (cellHeight + (this.compact ? 2 : 4)), Math.max(1, cellWidth - 3), cellHeight,
                Component.literal(DebugColorRole.format(color)), ignored -> {
                    this.input.setValue(DebugColorRole.format(color));
                    // Picking the inherited color explicitly should pin it to this row.
                    this.edited = true;
                    this.resetRequested = false;
                })
                .swatchOnly(() -> color));
        }
        //#if MC<12005
        //$$ setInitialFocus(this.input);
        //#endif
    }

    private void updateDraft(String value) {
        // Some EditBox versions call the responder on cursor movement alone.
        if (!value.equals(this.draft)) {
            this.draft = value;
            this.edited = true;
            this.resetRequested = false;
        }
        var parsed = DebugColorRole.parse(value);
        this.apply.active = parsed.isPresent();
        this.input.setTextColor(parsed.isPresent() ? ClearF3GuiTheme.CONTROL_TEXT : 0xFFFF6666);
        parsed.ifPresent(color -> this.selected = color);
    }

    //#if MC>=12005
    @Override
    protected void setInitialFocus() {
        setInitialFocus(this.input);
    }
    //#endif

    //#if MC<12002
    //$$ @Override
    //$$ public void tick() {
    //$$     super.tick();
    //$$     this.input.tick();
    //$$ }
    //#endif

    private int color(DebugColorRole role) {
        return DebugColorRole.textColor(role == this.role ? this.selected : ClearF3Config.color(this.group, this.row, role));
    }

    /**
     * Draw the draft without changing the running overlay until it is applied.
     */
    private void preview(GuiGraphicsExtractor graphics) {
        int x = this.left + this.inset;
        int y = this.top + (this.tiny ? 76 : this.compact ? 113 : 144);
        int right = this.left + this.panelWidth - this.inset;
        int height = this.tiny ? 13 : this.compact ? 16 : 42;
        int textY = this.compact ? y + (height - this.font.lineHeight) / 2 : y + 23;
        graphics.fill(x, y, right, y + height, 0xFF383838);
        if (!this.compact) {
            graphics.fill(x, y, right, y + 15, 0x90303030);
            var title = this.font.split(DebugGroups.settingsTitle(this.group), Math.max(1, right - x - 12));
            if (!title.isEmpty()) graphics.text(this.font, title.get(0), x + 6, y + 3, 0xFFFFFFFF, false);
        }
        graphics.fill(x, this.compact ? y : y + 15, right, y + height, 0x90505050);
        if (this.group.accentColor().isPresent()) graphics.fill(x, y, x + 2, y + height,
            0xFF000000 | this.group.accentColor().getAsInt());
        Component label = this.row.hasKey() ? Component.literal(this.row.label().getString() + ":") : Component.empty();
        var labels = this.font.split(label, Math.max(1, (right - x) * 2 / 3));
        int keyWidth = 0;
        if (this.row.hasKey() && !labels.isEmpty()) {
            keyWidth = this.font.width(labels.get(0));
            if ((color(DebugColorRole.KEY) >>> 24) != 0) graphics.text(this.font, labels.get(0), x + 6, textY,
                color(DebugColorRole.KEY), false);
        }
        if ((color(DebugColorRole.VALUE) >>> 24) != 0) graphics.text(this.font, "123",
            x + 6 + (this.row.hasKey() ? keyWidth + 6 : 0), textY, color(DebugColorRole.VALUE), false);
    }

    private void caption(GuiGraphicsExtractor graphics, Component text, int y, int color) {
        var lines = this.font.split(text, Math.max(1, this.panelWidth - 2 * this.inset));
        if (!lines.isEmpty()) graphics.text(this.font, lines.get(0), this.left + this.inset, this.top + y, color, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // A click can refocus the old widget after the modal opens, enabling a keyboard tooltip.
        if (this.parent.getFocused() != null) this.parent.setFocused(null);
        this.parent.extractRenderState(graphics, -1, -1, partialTick);
        //#if MC>=12106
        graphics.nextStratum();
        //#else
        //$$ graphics.pose().pushPose();
        //$$ graphics.pose().translate(0, 0, 300);
        //#endif
        try {
            graphics.fill(0, 0, this.width, this.height, ClearF3GuiTheme.MODAL_OVERLAY);
            ClearF3GuiTheme.frame(graphics, this.left, this.top,
                this.left + this.panelWidth, this.top + this.panelHeight);
            caption(graphics, this.title, this.compact ? 5 : 12, ClearF3GuiTheme.ACCENT);
            if (!this.tiny) caption(graphics, this.row.title(), this.compact ? 17 : 28, ClearF3GuiTheme.PANEL_MUTED);
            if (!this.tiny || !this.apply.active) {
                caption(graphics, Component.translatable(this.apply.active ? "clear_f3.gui.hex_hint" : "clear_f3.gui.hex_invalid"),
                    this.tiny ? 78 : this.compact ? 54 : 72,
                    this.apply.active ? ClearF3GuiTheme.PANEL_MUTED : ClearF3GuiTheme.PANEL_NOTICE);
            }
            if (!this.tiny || this.apply.active) preview(graphics);
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        } finally {
            //#if MC<12106
            //$$ graphics.pose().popPose();
            //#endif
        }
    }
}
