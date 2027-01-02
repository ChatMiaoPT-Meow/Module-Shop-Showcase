package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop.client.ui.ItemNames;
import cn.autoforged.module_shop.client.ui.render.*;
import cn.autoforged.module_shop.client.ui.v2.V2;
import cn.autoforged.module_shop.client.ui.widget.Motion;
import cn.autoforged.module_shop.client.ui.widget.SkiaTextField;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.*;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.humbleui.skija.Canvas;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import java.util.*;

import static cn.autoforged.module_shop_showcase.client.Ui.*;

abstract class ShowcaseDialog extends Screen {
    static final float BTN_H = V2.CTRL;
    final ActionContext ctx;
    final List<String> batch;
    final long session = ShowcaseClientState.session;
    final cn.autoforged.module_shop.api.identity.BlueprintKey sharedKey;
    final boolean isVariant;
    final boolean hasBlueprint;
    boolean blueprint, busy;
    int x, y, w, h;
    private String count = "…";
    String error = "";
    private double renderMx = -10000, renderMy = -10000;
    private final List<Hit> hits = new ArrayList<>();
    private final List<SkiaTextField> textFields = new ArrayList<>();
    private final List<net.minecraft.client.gui.components.Renderable> dialogRenderables = new ArrayList<>();
    private final Motion.Clock clock = new Motion.Clock();
    private record Hit(float x, float y, float w, float h, Runnable action) {}

    ShowcaseDialog(String key, ActionContext ctx, List<ActionContext> items) {
        super(label(key));
        this.ctx = ctx;
        batch = items.stream().map(i -> i.key().encode()).distinct().toList();
        isVariant = ctx.blueprintKey() != null && ctx.blueprintKey().isValid();
        sharedKey = ShowcaseSavedData.sharedKey(ctx.stack(), ctx.blueprintKey());
        hasBlueprint = batch.isEmpty() && sharedKey != null && sharedKey.isValid();
    }

    int dialogHeight() { return 196; }

    @Override protected void init() {
        textFields.clear();
        dialogRenderables.clear();
        w = Math.min(340, width - 36);
        h = dialogHeight();
        x = (width - w) / 2;
        y = (height - h) / 2;
        if (hasBlueprint) ShowcaseClientState.query(sharedKey, n -> count = Integer.toString(n));
        fields();
    }

    ResolvedShowcase current() {
        return ShowcaseClientState.lookup(blueprint ? null : ctx.key(), sharedKey);
    }

    SkiaTextField skiaInput(int top, int limit, String value, String hint) {
        var field = new SkiaTextField(this, font, limit)
                .placeholder(hint)
                .clearable(true)
                .capsule(true)
                .fontSize(9.0F);
        field.bounds(x, y + top, w, V2.CTRL).visible(true);
        field.setValue(Objects.requireNonNullElse(value, ""));
        addWidget(field.editBox());
        textFields.add(field);
        return field;
    }

    @Override
    protected <T extends net.minecraft.client.gui.components.events.GuiEventListener
            & net.minecraft.client.gui.components.Renderable
            & net.minecraft.client.gui.narration.NarratableEntry> T addRenderableWidget(T widget) {
        dialogRenderables.add(widget);
        return super.addRenderableWidget(widget);
    }

    @Override
    protected <T extends net.minecraft.client.gui.components.Renderable> T addRenderableOnly(T widget) {
        dialogRenderables.add(widget);
        return super.addRenderableOnly(widget);
    }

    @Override
    protected void clearWidgets() {
        dialogRenderables.clear();
        super.clearWidgets();
    }

    void fields() {}
    void changeScope() {}
    abstract void body(Canvas c);
    abstract void apply();
    String submitLabel() { return tr("save"); }

    private boolean isHovered(float left, float top, float width, float height) {
        return !busy && renderMx >= left && renderMx < left + width && renderMy >= top && renderMy < top + height;
    }

    void button(Canvas c, float left, float top, float width, String title, boolean active, Runnable action) {
        float r = BTN_H * 0.5F;
        boolean hovered = action != null && isHovered(left, top, width, BTN_H);
        if (active) {
            int tint = Draw.alpha(ShopTheme.accent(), ShopTheme.dark() ? (hovered ? 0.30F : 0.24F) : (hovered ? 0.20F : 0.14F));
            Draw.fill(c, left, top, width, BTN_H, r, tint);
            Draw.stroke(c, left, top, width, BTN_H, r, 0.75F, Draw.alpha(ShopTheme.accent(), 0.55F));
            V2.semibold(c, title, 9.0F, ShopTheme.adaptiveAccent(ShopTheme.accent()), left, top + r, width, Text.Align.CENTER);
        } else if (action == null) {
            Draw.fill(c, left, top, width, BTN_H, r, Draw.alpha(ShopTheme.grayButton(), 0.45F));
            Draw.stroke(c, left, top, width, BTN_H, r, 0.6F, Draw.alpha(ShopTheme.borderDim(), 0.55F));
            V2.text(c, title, 9.0F, ShopTheme.text3(), left, top + r, width, Text.Align.CENTER);
        } else {
            Draw.fill(c, left, top, width, BTN_H, r, hovered ? ShopTheme.grayButtonHover() : ShopTheme.grayButton());
            Draw.stroke(c, left, top, width, BTN_H, r, 0.6F, ShopTheme.border());
            V2.medium(c, title, 9.0F, ShopTheme.text(), left, top + r, width, Text.Align.CENTER);
        }
        if (action != null) hits.add(new Hit(left, top, width, BTN_H, action));
    }

    void primaryButton(Canvas c, float left, float top, float width, String title, Runnable action) {
        float r = BTN_H * 0.5F;
        boolean hovered = action != null && isHovered(left, top, width, BTN_H);
        ShopTheme.accentFill(c, left, top, width, BTN_H, r);
        if (hovered) {
            Draw.fill(c, left, top, width, BTN_H, r, 0x1EFFFFFF);
        } else if (busy) {
            Draw.fill(c, left, top, width, BTN_H, r, 0x38080C16);
        }
        V2.semibold(c, title, 9.0F, 0xFFFFFFFF, left, top + r, width, Text.Align.CENTER);
        if (action != null) hits.add(new Hit(left, top, width, BTN_H, action));
    }

    private void scope(boolean bp) {
        if (bp == blueprint) return;
        blueprint = bp;
        changeScope();
        error = "";
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mx, int my, float tick) {
        if (ctx.parentScreen() != null) {
            ctx.parentScreen().extractRenderState(graphics, -10000, -10000, tick);
        } else {
            extractTransparentBackground(graphics);
        }
        float dt = clock.tick();
        renderMx = mx;
        renderMy = my;
        hits.clear();
        SkiaFrame.draw(graphics, c -> {
            Draw.fill(c, 0, 0, width, height, 0, 0x7A080C16);
            float px = x - 12.0F, py = y - 10.0F, pw = w + 24.0F, ph = h + 20.0F;
            Draw.outerShadow(c, px, py, pw, ph, ShopTheme.CARD_R, 18.0F, 4.0F, ShopTheme.shadow());
            ShopTheme.dialogPanel(c, px, py, pw, ph);
            int dlgSaved = c.save();
            try {
                c.clipRRect(io.github.humbleui.types.RRect.makeXYWH(px, py, pw, ph, ShopTheme.CARD_R),
                        io.github.humbleui.skija.ClipMode.INTERSECT, true);
                V2.bold(c, title.getString(), 12.5F, ShopTheme.text(), x, y + 8.0F, w * 0.50F, Text.Align.LEFT);
                String target = ItemNames.vanillaDisplay(ctx.stack());
                if (!target.isBlank()) {
                    V2.text(c, target, 9.0F, ShopTheme.text3(), x + w * 0.50F, y + 8.5F, w * 0.50F, Text.Align.RIGHT);
                }
                if (batch.isEmpty()) {
                    float entryW = Math.round(w * 0.34F);
                    float sharedX = x + entryW + ShopTheme.CTRL_GAP;
                    float sharedW = w - entryW - ShopTheme.CTRL_GAP;
                    String sharedLabel = tr(isVariant ? "blueprint" : "same_item", count);
                    button(c, x, y + 24.0F, entryW, (blueprint ? "○ " : "● ") + tr("entry"), !blueprint, () -> scope(false));
                    button(c, sharedX, y + 24.0F, sharedW, hasBlueprint ?
                            (blueprint ? "● " : "○ ") + sharedLabel : tr("no_bp"),
                            blueprint, hasBlueprint ? () -> scope(true) : null);
                } else {
                    V2.medium(c, tr("selected", batch.size()), 9.5F, ShopTheme.text2(), x, y + 32.0F, w, Text.Align.LEFT);
                }
                body(c);
                for (var field : textFields) field.render(c, mx, my, dt);
                float btnY = y + h - BTN_H;
                if (!error.isEmpty()) {
                    V2.medium(c, error, 9.0F, ShopTheme.adaptiveAccent(ShopTheme.red()), x, btnY - 10.0F, w, Text.Align.LEFT);
                }
                float cancelW = Math.round(w * 0.32F);
                button(c, x, btnY, cancelW, tr("cancel"), false, this::onClose);
                primaryButton(c, x + cancelW + ShopTheme.CTRL_GAP, btnY, w - cancelW - ShopTheme.CTRL_GAP,
                        busy ? tr("uploading") : submitLabel(), this::apply);
            } finally {
                c.restoreToCount(dlgSaved);
            }
        });
        for (var widget : dialogRenderables) widget.extractRenderState(graphics, mx, my, tick);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (busy) return true;
        double mx = event.x(), my = event.y();
        int button = mouseButton(event);
        for (var field : textFields) {
            if (field.mouseClicked(mx, my, button)) {
                for (var other : textFields) if (other != field) other.blur();
                return true;
            }
        }
        if (button == 0) for (var hit : hits) {
            if (mx >= hit.x && mx < hit.x + hit.w && my >= hit.y && my < hit.y + hit.h) {
                for (var field : textFields) field.blur();
                try { hit.action.run(); }
                catch (IllegalArgumentException ex) { error = tr("invalid"); }
                return true;
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (busy) return true;
        double mx = event.x(), my = event.y();
        int button = mouseButton(event);
        for (var field : textFields) {
            if (field.mouseDragged(mx, my, button, dx, dy)) return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (busy) return true;
        double mx = event.x(), my = event.y();
        int button = mouseButton(event);
        boolean handled = false;
        for (var field : textFields) handled |= field.mouseReleased(mx, my, button);
        return handled || super.mouseReleased(event);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            for (var field : textFields) {
                if (field.handleEscapeKey()) return true;
            }
        }
        return super.keyPressed(event);
    }

    void send(Op op,Object field) {
        if (session != ShowcaseClientState.session || minecraft.gui.screen() != this) return;
        var message = new ShowcaseMutationPayload(blueprint ? Scope.BLUEPRINT : Scope.ENTRY,
                ctx.key().encode(), blueprint && sharedKey != null ? sharedKey.encode() : null, op,
                ShowcaseSavedData.JSON.toJson(field), batch);
        String encoded = ShowcaseSavedData.JSON.toJson(message);
        if (batch.size()>512 || encoded.length()>30000 ||
                encoded.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>31000) {
            error = tr("too_large");
            busy = false;
            return;
        }
        ClientPlayNetworking.send(message);
        onClose();
    }

    @Override public void removed() { ShowcaseClientState.cancelQuery(); }
    @Override public void onClose() { minecraft.gui.setScreen(ctx.parentScreen()); }
    @Override public boolean isPauseScreen() { return false; }
}
