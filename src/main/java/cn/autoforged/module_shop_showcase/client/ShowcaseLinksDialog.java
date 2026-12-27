package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop.client.ui.render.Text;
import cn.autoforged.module_shop.client.ui.v2.V2;
import cn.autoforged.module_shop.client.ui.widget.SkiaTextField;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.data.ShowcasePatch.Field;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.Op;
import io.github.humbleui.skija.Canvas;
import java.util.*;
import static cn.autoforged.module_shop_showcase.client.Ui.*;

final class ShowcaseLinksDialog extends ShowcaseDialog {
    private record Draft(String label, String url) {}
    private final List<Draft> rows = new ArrayList<>();
    private SkiaTextField name, url;
    private int index;

    ShowcaseLinksDialog(ActionContext ctx) {
        super("links", ctx, List.of());
        load();
    }

    private void load() {
        rows.clear();
        for (var link : current().links()) rows.add(new Draft(link.label(), link.url()));
        if (rows.isEmpty()) rows.add(new Draft("", ""));
        index = 0;
    }

    private void store() { rows.set(index, new Draft(name.value(), url.value())); }
    private void show(int i) {
        index = i;
        name.setValue(rows.get(i).label());
        url.setValue(rows.get(i).url());
        error = "";
    }

    @Override void changeScope() { load(); show(0); }
    @Override void fields() {
        if (name != null) store();
        name = skiaInput(74, 48, rows.get(index).label(), tr("label"));
        url = skiaInput(98, 2048, rows.get(index).url(), "https://");
    }
    @Override void body(Canvas c) {
        float rowY = y + 48.0F;
        float pillW = 20.0F;
        float pillStep = pillW + ShopTheme.CTRL_GAP;
        for (int i = 0; i < rows.size(); i++) {
            int target = i;
            button(c, x + i * pillStep, rowY, pillW, "" + (i + 1), i == index, () -> { store(); show(target); });
        }
        float rmW = 44.0F;
        float addW = 44.0F;
        float rmX = x + w - rmW;
        if (rows.size() < 6) {
            button(c, rmX - ShopTheme.CTRL_GAP - addW, rowY, addW, tr("add"), false, () -> {
                store();
                rows.add(new Draft("", ""));
                show(rows.size() - 1);
            });
        }
        button(c, rmX, rowY, rmW, tr("remove"), false, () -> {
            rows.remove(index);
            if (rows.isEmpty()) rows.add(new Draft("", ""));
            show(Math.min(index, rows.size() - 1));
        });
        boolean valid = ShowcaseLink.validateHttpsUrl(url.value());
        int statusColor = ShopTheme.adaptiveAccent(valid ? ShopTheme.green() : ShopTheme.red());
        V2.medium(c, valid ? Ui.host(java.net.URI.create(url.value()).getHost(), w, 9.0F) : tr("https"),
                9.0F, statusColor, x, y + 128.0F, w, Text.Align.LEFT);
    }

    @Override void apply() {
        store();
        var links = new ArrayList<ShowcaseLink>();
        for (int i=0;i<rows.size();i++) {
            var row = rows.get(i);
            if (row.label().isEmpty() && row.url().isEmpty()) continue;
            try { links.add(new ShowcaseLink(row.label(),row.url())); }
            catch (IllegalArgumentException invalid) { show(i); error = tr("bad_link"); return; }
        }
        send(Op.SET_LINKS,links.isEmpty() ? Field.clear() : Field.set(links));
    }
}
