package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop.client.ui.ItemNames;
import cn.autoforged.module_shop.client.ui.render.Text;
import cn.autoforged.module_shop.client.ui.v2.V2;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.Op;
import io.github.humbleui.skija.Canvas;
import java.util.*;
import static cn.autoforged.module_shop_showcase.client.Ui.*;

final class ShowcaseResetDialog extends ShowcaseDialog {
    ShowcaseResetDialog(ActionContext ctx,List<ActionContext> batch) {
        super(batch.isEmpty() ? "reset" : "batch_clear",ctx,batch);
    }

    @Override void body(Canvas c) {
        float boxY = y + 49.0F;
        float boxH = 108.0F;
        ShopTheme.stageCard(c, x, boxY, w, boxH, ShopTheme.STAGE_CARD_R, 0.0F);
        float ix = x + 10.0F;
        float iw = w - 20.0F;
        if (!batch.isEmpty()) {
            V2.text(c, tr("batch_hint"), 9.5F, ShopTheme.text2(), ix, boxY + boxH * 0.5F, iw, Text.Align.LEFT);
            return;
        }
        var result = ShowcaseClientState.lookup(blueprint ? ctx.key() : null, blueprint ? null : sharedKey);
        V2.semibold(c, tr(result.hasBlueprintOverride() ? "inherits" : result.hasEntryOverride() ? "keeps" : "vanilla"),
                9.5F, ShopTheme.adaptiveAccent(ShopTheme.accent()), ix, boxY + 17.0F, iw, Text.Align.LEFT);
        V2.bold(c, Objects.requireNonNullElse(result.displayName(), ItemNames.vanillaDisplay(ctx.stack())),
                12.5F, ShopTheme.text(), ix, boxY + 40.0F, iw, Text.Align.LEFT);
        V2.medium(c, tr("summary", tr(result.mediaId() == null ? "no" : "yes"), result.links().size()),
                9.5F, ShopTheme.text2(), ix, boxY + 65.0F, iw, Text.Align.LEFT);
        V2.text(c, Objects.requireNonNullElse(result.description(), tr("no_desc")),
                9.5F, ShopTheme.text3(), ix, boxY + 87.0F, iw, Text.Align.LEFT);
    }

    @Override String submitLabel() { return tr("confirm_reset"); }
    @Override void apply() { send(batch.isEmpty() ? Op.RESET_SCOPE : Op.BATCH_CLEAR,null); }
}
