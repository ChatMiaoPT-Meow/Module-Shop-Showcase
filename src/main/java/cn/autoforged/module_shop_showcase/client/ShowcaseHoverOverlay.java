package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.*;
import cn.autoforged.module_shop.api.client.ShopOverlayApi.*;
import cn.autoforged.module_shop.client.ui.ItemNames;
import cn.autoforged.module_shop.client.ui.render.*;
import cn.autoforged.module_shop.client.ui.v2.V2;
import cn.autoforged.module_shop.client.ui.widget.ScrollController;
import cn.autoforged.module_shop_showcase.data.*;
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.types.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.*;

import static cn.autoforged.module_shop_showcase.client.HoverBridge.State.*;
import static cn.autoforged.module_shop_showcase.client.Ui.*;

public final class ShowcaseHoverOverlay implements ShopOverlay {
    private final HoverBridge bridge = new HoverBridge();
    private final ScrollController scroll = new ScrollController();
    private final Map<Rect,ShowcaseLink> buttons = new LinkedHashMap<>();
    private HoveredSlot source;
    private ResolvedShowcase detail;
    private float x,y,w,h,edge,bodyTop;
    private Rect photo, full;
    private boolean waitForExit, returning;
    private float lastX,lastY;

    private static boolean hit(Rect rect, double mx, double my) {
        return rect != null && mx >= rect.getLeft() && mx < rect.getRight()
                && my >= rect.getTop() && my < rect.getBottom();
    }

    private boolean over(double mx, double my) {
        return mx >= x && mx < x+w && my >= y && my < y+h;
    }

    private boolean same(HoveredSlot slot) {
        return source != null && slot != null && slot.context().revealed()
                && Objects.equals(source.context().key(),slot.context().key())
                && Objects.equals(source.context().blueprintKey(),slot.context().blueprintKey())
                && Objects.equals(source.context().pageId(),slot.context().pageId())
                && source.x() == slot.x() && source.y() == slot.y();
    }

    private void position(OverlayFrame f) {
        float targetW = Math.min(196.0F, Math.max(136.0F, f.screenW() * 0.27F));
        float rightStart = source.x() + source.w() + 5.0F;
        float leftEnd = source.x() - 5.0F;
        float rightAvail = f.screenW() - 4.0F - rightStart;
        float leftAvail = leftEnd - 4.0F;
        boolean toRight;
        if (rightAvail >= targetW) {
            toRight = true;
            w = targetW;
            x = rightStart;
        } else if (leftAvail >= targetW) {
            toRight = false;
            w = targetW;
            x = leftEnd - w;
        } else {
            // Wide list row fallback: dock cleanly to opposite side of cursor without squishing popover.
            w = Math.min(targetW, Math.max(120.0F, f.screenW() - 8.0F));
            boolean mouseLeftHalf = f.mouseX() < f.panelX() + f.panelW() * 0.52F;
            toRight = mouseLeftHalf;
            x = mouseLeftHalf
                    ? Math.min(f.screenW() - w - 4.0F, f.panelX() + f.panelW() - w - 6.0F)
                    : Math.max(4.0F, f.panelX() + 6.0F);
        }
        float desiredH = 38.0F + (detail.mediaId() != null ? 92.0F : 0.0F)
                + (detail.description() != null ? 68.0F : 0.0F) + 22.0F * detail.links().size();
        h = Math.min(f.screenH() - 8.0F, Math.max(54.0F, desiredH));
        x = Math.clamp(x, 4.0F, Math.max(4.0F, f.screenW() - w - 4.0F));
        y = Math.clamp(source.y() - 8.0F, 4.0F, Math.max(4.0F, f.screenH() - h - 4.0F));
        edge = toRight ? x : x + w;
    }

    @Override public void render(Canvas c, OverlayFrame f) {
        var slot = f.hovered();
        float mx = f.mouseX(), my = f.mouseY();
        if (slot != null && !slot.context().revealed() && bridge.state()!=LIGHTBOX
                && !(bridge.visible() && over(mx,my))) {
            onScreenClosed();
            return;
        }
        if (returning && (lastX!=mx || lastY!=my)) returning = false;
        lastX = mx;
        lastY = my;
        if (bridge.state() == LIGHTBOX) {
            Draw.fill(c,0,0,f.screenW(),f.screenH(),0,Draw.alpha(ShopTheme.sheet(),0.96f));
            full = image(c,ClientShopMediaApi.getSkiaImage(detail.mediaId()),10,10,f.screenW()-20,f.screenH()-20);
            return;
        }
        if (waitForExit && same(slot)) return;
        waitForExit = false;
        if (source != null) {
            position(f);
            bridge.move(Util.getMillis(),same(slot),returning || over(mx,my),mx,my,edge,y,y+h);
            if (bridge.state() == IDLE) onScreenClosed();
        }
        if (source == null && slot != null && slot.context().revealed()) {
            var ctx = slot.context();
            var result = ShowcaseClientState.lookup(ctx.key(), ctx.stack(), ctx.blueprintKey());
            if (!result.hasRichDetail()) return;
            detail = result;
            source = slot;
            bridge.move(Util.getMillis(),true,false,mx,my,0,0,0);
        }
        if (!bridge.visible()) return;
        Draw.outerShadow(c, x, y, w, h, 7.0F, 12.0F, 3.0F, ShopTheme.shadow());
        int panelSaved = c.save();
        try {
            c.clipRRect(io.github.humbleui.types.RRect.makeXYWH(x, y, w, h, 7.0F),
                    io.github.humbleui.skija.ClipMode.INTERSECT, true);
            Draw.fill(c, x, y, w, h, 7.0F, ShopTheme.sheet() | 0xFF000000);
            ShopTheme.dialogPanel(c, x, y, w, h);
            float left = x + 7.0F, width = w - 14.0F;
            float top = y + 6.0F;
            photo = null;
            if (detail.mediaId() != null) {
                float height = Math.min(86.0F, h * 0.48F);
                photo = image(c, ClientShopMediaApi.getSkiaThumbnail(detail.mediaId(), 768), left, top, width, height);
                if (photo.getWidth() >= 36.0F && photo.getHeight() >= 16.0F) {
                    String zoom = tr("zoom");
                    float tagW = Math.min(photo.getWidth() - 6.0F, Text.width(zoom, ShopTheme.regular(), V2.FS_XS) + 7.0F);
                    float bx = photo.getRight() - tagW - 3.0F;
                    float by = photo.getBottom() - 10.5F;
                    Draw.fill(c, bx, by, tagW, 8.5F, 2.5F, 0xB80A0C12);
                    Text.drawLine(c, zoom, ShopTheme.regular(), V2.FS_XS, 0xFFFFFFFF,
                            bx, by + 4.25F, tagW, Text.Align.CENTER);
                }
                top += height + 4.0F;
            }
            String vanilla = ItemNames.vanillaDisplay(source.context().stack());
            Text.drawLine(c, Objects.requireNonNullElse(detail.displayName(), vanilla), ShopTheme.bold(),
                    V2.FS_T, ShopTheme.text(), left, top + 5.0F, width, Text.Align.LEFT);
            if (detail.displayName() != null) {
                text(c, vanilla, left, top + 14.5F, width, V2.FS_XS, ShopTheme.text3());
            }
            bodyTop = top + (detail.displayName() != null ? 21.0F : 13.0F);
            drawBody(c, left, width, Math.max(12.0F, y + h - 6.0F - bodyTop));
        } finally {
            c.restoreToCount(panelSaved);
        }
        Draw.stroke(c, x, y, w, h, 7.0F, 0.75F, ShopTheme.border());
    }

    private void drawBody(Canvas c, float left, float width, float viewport) {
        buttons.clear();
        float size = V2.FS_S, step = StyledText.lineHeight(size) + 1.5F;
        var lines = detail.description() == null ? List.<StyledText.Line>of()
                : StyledText.wrap(StyledText.parse(detail.description(), ShopTheme.text2()), width - 4.0F, size, 4096);
        scroll.setContent(lines.size() * step + detail.links().size() * 21.0F, viewport);
        scroll.update();
        float row = bodyTop - scroll.offset();
        c.save();
        Draw.clip(c, left, bodyTop, width, viewport);
        for (var line : lines) {
            if (row + step >= bodyTop && row < bodyTop + viewport) StyledText.draw(c, line, left, row, size);
            row += step;
        }
        for (var link : detail.links()) {
            buttons.put(Rect.makeXYWH(left, row, width, 18.0F), link);
            Draw.fill(c, left, row, width, 18.0F, 3.0F, ShopTheme.accentTint());
            text(c, "▶ " + link.label(), left + 4.0F, row + 5.5F, width - 8.0F, V2.FS_S, ShopTheme.accent());
            text(c, Ui.host(link.displayHost(), width - 8.0F, V2.FS_XS), left + 4.0F, row + 13.0F,
                    width - 8.0F, V2.FS_XS, ShopTheme.text2());
            row += 21.0F;
        }
        c.restore();
    }

    @Override public boolean suppressesVanillaTooltip(OverlayFrame f) {
        return bridge.visible() && !f.shiftDown() && (f.hovered()==null || f.hovered().context().revealed()) && (same(f.hovered()) || over(f.mouseX(),f.mouseY())
                || bridge.state()==LIGHTBOX || bridge.state()==BRIDGE && f.hovered()==null);
    }

    @Override public boolean mouseScrolled(OverlayFrame f,double mx,double my,double delta) {
        if (bridge.state()==LIGHTBOX) return true;
        if (!bridge.visible() || !over(mx,my)) return false;
        scroll.wheel(delta);
        return true;
    }

    @Override public boolean mouseClicked(OverlayFrame f,double mx,double my,int button) {
        if (bridge.state()==LIGHTBOX) {
            if (!hit(full,mx,my)) {
                bridge.escape();
                returning = true;
            }
            return true;
        }
        if (!bridge.visible() || !over(mx,my)) return false;
        if (button != 0) return true;
        if (hit(photo,mx,my)) bridge.enlarge();
        else if (my >= bodyTop && my < y+h-8) {
            for (var row : buttons.entrySet()) {
                if (!hit(row.getKey(),mx,my)) continue;
                String url = row.getValue().url();
                if (ShowcaseLink.validateHttpsUrl(url)) {
                    URI uri = URI.create(url);
                    var mc = Minecraft.getInstance();
                    mc.gui.setScreen(new ConfirmLinkScreen(ok -> {
                        if (ok && ShowcaseLink.validateHttpsUrl(url)) Blaze3D.openUri(uri);
                        mc.gui.setScreen(f.screen());
                    }, uri, false));
                }
                break;
            }
        }
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key != InputConstants.KEY_ESCAPE || !bridge.visible()) return false;
        bridge.escape();
        returning = bridge.visible();
        waitForExit = !returning;
        return true;
    }

    @Override public void onScreenClosed() {
        bridge.reset();
        returning = false;
        waitForExit = false;
        source = null;
        detail = null;
        photo = full = null;
        buttons.clear();
        scroll.reset();
    }
}
