package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop.client.ui.ItemNames;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.Op;
import io.github.humbleui.skija.Canvas;
import java.util.*;
import static cn.autoforged.module_shop_showcase.client.Ui.*;

final class ShowcaseResetDialog extends ShowcaseDialog {
    ShowcaseResetDialog(ActionContext ctx,List<ActionContext> batch) {
        super(batch.isEmpty() ? "reset" : "batch_clear",ctx,batch);
    }

    @Override void body(Canvas c) {
        if (!batch.isEmpty()) {
            text(c,tr("batch_hint"),x,y+90,w,11,ShopTheme.text2());
            return;
        }
        var result = ShowcaseClientState.lookup(blueprint ? ctx.key() : null,blueprint ? null : ctx.blueprintKey());
        text(c,tr(result.hasBlueprintOverride() ? "inherits" : result.hasEntryOverride() ? "keeps" : "vanilla"),
                x,y+65,w,11,ShopTheme.accent());
        text(c,Objects.requireNonNullElse(result.displayName(),ItemNames.vanillaDisplay(ctx.stack())),
                x,y+89,w,14,ShopTheme.text());
        text(c,tr("summary",tr(result.mediaId()==null ? "no" : "yes"),result.links().size()),
                x,y+115,w,11,ShopTheme.text2());
        text(c,Objects.requireNonNullElse(result.description(),tr("no_desc")),x,y+139,w,11,ShopTheme.text2());
    }

    @Override String submitLabel() { return tr("confirm_reset"); }
    @Override void apply() { send(batch.isEmpty() ? Op.RESET_SCOPE : Op.BATCH_CLEAR,null); }
}
