package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop.client.ui.render.Text;
import cn.autoforged.module_shop.client.ui.v2.V2;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Image;
import io.github.humbleui.types.Rect;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class Ui {
    static int mouseButton(MouseButtonEvent event) {
        if (event == null) return -1;
        return switch (event.button()) {
            case InputConstants.MOUSE_BUTTON_LEFT -> 0;
            case InputConstants.MOUSE_BUTTON_RIGHT -> 1;
            case InputConstants.MOUSE_BUTTON_MIDDLE -> 2;
            default -> event.button();
        };
    }

    static Component label(String key, Object... args) {
        return Component.translatable("module_shop_showcase." + key, args);
    }
    static String tr(String key, Object... args) { return label(key, args).getString(); }

    static void text(Canvas c, String s, float x, float y, float width, float size, int color) {
        V2.text(c, s, size, color, x, y, width, Text.Align.LEFT);
    }

    // Preserve the real host suffix on narrow panels, including long subdomains.
    static String host(String host, float width) {
        return host(host, width, 10.0F);
    }

    static String host(String host, float width, float fontSize) {
        if (Text.width(host, ShopTheme.regular(), fontSize) <= width) return host;
        int start = 0;
        while (start < host.length() && Text.width("…" + host.substring(start), ShopTheme.regular(), fontSize) > width)
            start++;
        return "…" + host.substring(start);
    }

    static Rect image(Canvas c, Image image, float x, float y, float w, float h) {
        return image(c, image, x, y, w, h, ShopTheme.STAGE_CARD_R);
    }

    static Rect image(Canvas c, Image image, float x, float y, float w, float h, float radius) {
        if (image == null) return Rect.makeXYWH(x, y, 0, 0);
        float scale = Math.min(w / image.getWidth(), h / image.getHeight());
        float dw = scale * image.getWidth(), dh = scale * image.getHeight();
        Rect dst = Rect.makeXYWH(x + (w - dw) / 2, y + (h - dh) / 2, dw, dh);
        float r = Math.min(radius, Math.min(dw, dh) * 0.5F);
        int saved = c.save();
        try {
            c.clipRRect(io.github.humbleui.types.RRect.makeXYWH(dst.getLeft(), dst.getTop(), dw, dh, r),
                    io.github.humbleui.skija.ClipMode.INTERSECT, true);
            c.drawImageRect(image, Rect.makeXYWH(0, 0, image.getWidth(), image.getHeight()),
                    dst, io.github.humbleui.skija.SamplingMode.LINEAR, null, false);
        } finally {
            c.restoreToCount(saved);
        }
        return dst;
    }
}
