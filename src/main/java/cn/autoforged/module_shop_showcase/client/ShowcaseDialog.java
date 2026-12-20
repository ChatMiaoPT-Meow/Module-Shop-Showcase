package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop.client.ui.ItemNames;
import cn.autoforged.module_shop.client.ui.render.*;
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
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.*;

import static cn.autoforged.module_shop_showcase.client.Ui.*;

abstract class ShowcaseDialog extends Screen {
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
    private final List<Hit> hits = new ArrayList<>();
    private final List<SkiaTextField> textFields = new ArrayList<>();
    private final Motion.Clock clock = new Motion.Clock();
    private record Hit(int x, int y, int w, Runnable action) {}

    ShowcaseDialog(String key, ActionContext ctx, List<ActionContext> items) {
        super(label(key));
        this.ctx = ctx;
        batch = items.stream().map(i -> i.key().encode()).distinct().toList();
        isVariant = ctx.blueprintKey() != null && ctx.blueprintKey().isValid();
        sharedKey = ShowcaseSavedData.sharedKey(ctx.stack(), ctx.blueprintKey());
        hasBlueprint = batch.isEmpty() && sharedKey != null && sharedKey.isValid();
    }

    int dialogHeight() { return 204; }

    @Override protected void init() {
        textFields.clear();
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
                .fontSize(10.0F);
        field.bounds(x, y + top, w, 20.0F).visible(true);
        field.setValue(Objects.requireNonNullElse(value, ""));
        addWidget(field.editBox());
        textFields.add(field);
        return field;
    }

    void fields() {}
    void changeScope() {}
    abstract void body(Canvas c);
    abstract void apply();
    String submitLabel() { return tr("save"); }

    void button(Canvas c, int left, int top, int width, String title, boolean active, Runnable action) {
        if (active) {
            Draw.fill(c, left, top, width, 20, 6, ShopTheme.accentTint());
            Draw.stroke(c, left, top, width, 20, 6, 0.8F, Draw.alpha(ShopTheme.accent(), 0.55F));
        } else {
            Draw.fill(c, left, top, width, 20, 6, ShopTheme.grayButton());
            Draw.stroke(c, left, top, width, 20, 6, 0.6F, ShopTheme.border());
        }
        Text.drawLine(c, title, ShopTheme.regular(), 10,
                action == null && !active ? ShopTheme.text3() : active ? ShopTheme.accent() : ShopTheme.text(),
                left, top + 10, width, Text.Align.CENTER);
        if (action != null) hits.add(new Hit(left, top, width, action));
    }

    void primaryButton(Canvas c, int left, int top, int width, String title, Runnable action) {
        ShopTheme.accentFill(c, left, top, width, 20, 6);
        Text.drawLine(c, title, ShopTheme.bold(), 10, 0xFFFFFFFF, left, top + 10, width, Text.Align.CENTER);
        if (action != null) hits.add(new Hit(left, top, width, action));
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
        hits.clear();
        SkiaFrame.draw(graphics, c -> {
            Draw.fill(c, 0, 0, width, height, 0, 0x6A080A12);
            float px = x - 12, py = y - 10, pw = w + 24, ph = h + 20;
            Draw.outerShadow(c, px, py, pw, ph, 10.0F, 16.0F, 4.0F, ShopTheme.shadow());
            int dlgSaved = c.save();
            try {
                c.clipRRect(io.github.humbleui.types.RRect.makeXYWH(px, py, pw, ph, 10.0F),
                        io.github.humbleui.skija.ClipMode.INTERSECT, true);
                Draw.fill(c, px, py, pw, ph, 10.0F, ShopTheme.sheet() | 0xFF000000);
                ShopTheme.dialogPanel(c, px, py, pw, ph);
                Text.drawLine(c, title.getString(), ShopTheme.bold(), 13, ShopTheme.text(), x, y + 8, w * 0.45F, Text.Align.LEFT);
                String target = ItemNames.vanillaDisplay(ctx.stack());
                if (!target.isBlank()) {
                    Text.drawLine(c, target, ShopTheme.regular(), 9.5F, ShopTheme.text3(), x + w * 0.45F, y + 8.5F, w * 0.55F, Text.Align.RIGHT);
                }
                if (batch.isEmpty()) {
                    int split = w / 3;
                    String sharedLabel = tr(isVariant ? "blueprint" : "same_item", count);
                    button(c, x, y + 24, split - 3, (blueprint ? "○ " : "● ") + tr("entry"), !blueprint, () -> scope(false));
                    button(c, x + split, y + 24, w - split, hasBlueprint ?
                            (blueprint ? "● " : "○ ") + sharedLabel : tr("no_bp"),
                            blueprint, hasBlueprint ? () -> scope(true) : null);
                } else {
                    text(c, tr("selected", batch.size()), x, y + 34, w, 10, ShopTheme.text2());
                }
                body(c);
                for (var field : textFields) field.render(c, mx, my, dt);
                int btnY = y + h - 22;
                if (!error.isEmpty()) {
                    text(c, error, x, btnY - 12, w, 9.5F, ShopTheme.red());
                }
                button(c, x, btnY, w / 3, tr("cancel"), false, this::onClose);
                primaryButton(c, x + w / 3 + 6, btnY, w - w / 3 - 6, busy ? tr("uploading") : submitLabel(), this::apply);
            } finally {
                c.restoreToCount(dlgSaved);
            }
            Draw.stroke(c, px, py, pw, ph, 10.0F, 0.85F, ShopTheme.border());
        });
        for (var widget : renderables) widget.extractRenderState(graphics, mx, my, tick);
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
            if (mx >= hit.x && mx < hit.x + hit.w && my >= hit.y && my < hit.y + 20) {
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
        ClientPacketDistributor.sendToServer(message);
        onClose();
    }

    @Override public void removed() { ShowcaseClientState.cancelQuery(); }
    @Override public void onClose() { minecraft.gui.setScreen(ctx.parentScreen()); }
    @Override public boolean isPauseScreen() { return false; }
}
