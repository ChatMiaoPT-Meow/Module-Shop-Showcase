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

    private static final float LINK_H = 19.0F;
    private static final float LINK_STEP = LINK_H + ShopTheme.CTRL_GAP;

    private void position(OverlayFrame f) {
        float targetW = Math.min(196.0F, Math.max(136.0F, f.screenW() * 0.27F));
        float rightStart = source.x() + source.w() + ShopTheme.CTRL_GAP;
        float leftEnd = source.x() - ShopTheme.CTRL_GAP;
        float rightAvail = f.screenW() - ShopTheme.GAP - rightStart;
        float leftAvail = leftEnd - ShopTheme.GAP;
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
            w = Math.min(targetW, Math.max(120.0F, f.screenW() - ShopTheme.GAP * 2.0F));
            boolean mouseLeftHalf = f.mouseX() < f.panelX() + f.panelW() * 0.52F;
            toRight = mouseLeftHalf;
            x = mouseLeftHalf
                    ? Math.min(f.screenW() - w - ShopTheme.GAP, f.panelX() + f.panelW() - w - ShopTheme.STAGE_PAD)
                    : Math.max(ShopTheme.GAP, f.panelX() + ShopTheme.STAGE_PAD);
        }
        int linkCount = detail.links().size();
        float linksH = linkCount > 0 ? linkCount * LINK_STEP - ShopTheme.CTRL_GAP : 0.0F;
        float desiredH = ShopTheme.STAGE_PAD * 2.0F + 26.0F + (detail.mediaId() != null ? 92.0F : 0.0F)
                + (detail.description() != null ? 68.0F : 0.0F) + linksH;
        h = Math.min(f.screenH() - ShopTheme.GAP * 2.0F, Math.max(54.0F, desiredH));
        x = Math.clamp(x, ShopTheme.GAP, Math.max(ShopTheme.GAP, f.screenW() - w - ShopTheme.GAP));
        y = Math.clamp(source.y() - ShopTheme.GAP, ShopTheme.GAP, Math.max(ShopTheme.GAP, f.screenH() - h - ShopTheme.GAP));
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
            Draw.fill(c, 0, 0, f.screenW(), f.screenH(), 0, 0xA8080C16);
            var img = ClientShopMediaApi.getSkiaImage(detail.mediaId());
            if (img != null && img.getWidth() > 0 && img.getHeight() > 0) {
                float margin = ShopTheme.GAP + ShopTheme.STAGE_PAD;
                float maxW = Math.max(16.0F, f.screenW() - margin * 2.0F);
                float maxH = Math.max(16.0F, f.screenH() - margin * 2.0F);
                float scale = Math.min(maxW / img.getWidth(), maxH / img.getHeight());
                float dw = img.getWidth() * scale;
                float dh = img.getHeight() * scale;
                float fw = dw + ShopTheme.STAGE_PAD * 2.0F;
                float fh = dh + ShopTheme.STAGE_PAD * 2.0F;
                float fx = (f.screenW() - fw) * 0.5F;
                float fy = (f.screenH() - fh) * 0.5F;
                Draw.outerShadow(c, fx, fy, fw, fh, ShopTheme.CARD_R, 18.0F, 4.0F, ShopTheme.shadow());
                ShopTheme.popupPanel(c, fx, fy, fw, fh, ShopTheme.CARD_R);
                full = image(c, img, fx + ShopTheme.STAGE_PAD, fy + ShopTheme.STAGE_PAD, dw, dh, ShopTheme.STAGE_CARD_R);
            } else {
                full = Rect.makeXYWH(0, 0, 0, 0);
            }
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
        Draw.outerShadow(c, x, y, w, h, ShopTheme.CARD_R, 14.0F, 3.0F, ShopTheme.shadow());
        ShopTheme.popupPanel(c, x, y, w, h, ShopTheme.CARD_R);
        int panelSaved = c.save();
        try {
            c.clipRRect(io.github.humbleui.types.RRect.makeXYWH(x, y, w, h, ShopTheme.CARD_R),
                    io.github.humbleui.skija.ClipMode.INTERSECT, true);
            float pad = ShopTheme.STAGE_PAD;
            float left = x + pad, width = w - pad * 2.0F;
            float top = y + pad;
            photo = null;
            if (detail.mediaId() != null) {
                float imgH = Math.min(86.0F, h * 0.48F);
                photo = image(c, ClientShopMediaApi.getSkiaThumbnail(detail.mediaId(), 768),
                        left, top, width, imgH, ShopTheme.STAGE_CARD_R);
                if (photo.getWidth() >= 36.0F && photo.getHeight() >= 16.0F) {
                    String zoom = tr("zoom");
                    float badgeH = 9.0F;
                    float tagW = Math.min(photo.getWidth() - 6.0F,
                            V2.width(zoom, V2.FS_XS, ShopTheme.medium()) + 8.0F);
                    float bx = photo.getRight() - tagW - 3.0F;
                    float by = photo.getBottom() - badgeH - 3.0F;
                    Draw.fill(c, bx, by, tagW, badgeH, badgeH * 0.5F, 0xB8080C16);
                    V2.medium(c, zoom, V2.FS_XS, 0xFFFFFFFF, bx, by + badgeH * 0.5F, tagW, Text.Align.CENTER);
                }
                top += imgH + ShopTheme.CTRL_GAP;
            }
            String vanilla = ItemNames.vanillaDisplay(source.context().stack());
            V2.bold(c, Objects.requireNonNullElse(detail.displayName(), vanilla),
                    V2.FS_T, ShopTheme.text(), left, top + 5.0F, width, Text.Align.LEFT);
            if (detail.displayName() != null) {
                V2.text(c, vanilla, V2.FS_XS, ShopTheme.text3(), left, top + 14.0F, width, Text.Align.LEFT);
            }
            bodyTop = top + (detail.displayName() != null ? 20.5F : 12.5F);
            drawBody(c, left, width, Math.max(12.0F, y + h - pad - bodyTop), mx, my);
        } finally {
            c.restoreToCount(panelSaved);
        }
    }

    private void drawBody(Canvas c, float left, float width, float viewport, float mx, float my) {
        buttons.clear();
        float size = V2.FS_S, step = StyledText.lineHeight(size) + 1.5F;
        var lines = detail.description() == null ? List.<StyledText.Line>of()
                : StyledText.wrap(StyledText.parse(detail.description(), ShopTheme.text2()), width - 4.0F, size, 4096);
        int linkCount = detail.links().size();
        float linksH = linkCount > 0 ? linkCount * LINK_STEP - ShopTheme.CTRL_GAP : 0.0F;
        float descH = lines.isEmpty() ? 0.0F : lines.size() * step + (linkCount > 0 ? 3.0F : 0.0F);
        scroll.setContent(descH + linksH, viewport);
        scroll.update();
        float row = bodyTop - scroll.offset();
        c.save();
        Draw.clip(c, left, bodyTop, width, viewport);
        for (var line : lines) {
            if (row + step >= bodyTop && row < bodyTop + viewport) StyledText.draw(c, line, left, row, size);
            row += step;
        }
        if (!lines.isEmpty() && linkCount > 0) row += 3.0F;
        int accent = ShopTheme.adaptiveAccent(ShopTheme.accent());
        for (var link : detail.links()) {
            var rect = Rect.makeXYWH(left, row, width, LINK_H);
            buttons.put(rect, link);
            float hover = hit(rect, mx, my) ? 1.0F : 0.0F;
            ShopTheme.stageCard(c, left, row, width, LINK_H, ShopTheme.STAGE_CARD_R, hover);
            V2.semibold(c, "▶ " + link.label(), V2.FS_S, accent,
                    left + 5.0F, row + 6.0F, width - 10.0F, Text.Align.LEFT);
            V2.text(c, Ui.host(link.displayHost(), width - 10.0F, V2.FS_XS), V2.FS_XS, ShopTheme.text3(),
                    left + 5.0F, row + 13.5F, width - 10.0F, Text.Align.LEFT);
            row += LINK_STEP;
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
        else if (my >= bodyTop && my < y + h - ShopTheme.STAGE_PAD) {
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
