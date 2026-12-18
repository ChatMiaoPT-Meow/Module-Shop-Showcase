package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop.client.ui.widget.SkiaTextField;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.data.ShowcasePatch.Field;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.Op;
import io.github.humbleui.skija.Canvas;
import java.util.*;
import static cn.autoforged.module_shop_showcase.client.Ui.*;

final class ShowcaseRenameDialog extends ShowcaseDialog {
    private SkiaTextField box;

    ShowcaseRenameDialog(ActionContext ctx) { super("rename", ctx, List.of()); }

    @Override int dialogHeight() { return 132; }

    @Override void fields() {
        String prev = box == null ? current().displayName() : box.value();
        box = skiaInput(70, 48, prev, tr("rename"));
        setInitialFocus(box.editBox());
    }
    @Override void changeScope() { box.setValue(Objects.requireNonNullElse(current().displayName(), "")); }
    @Override void body(Canvas c) {
        text(c, tr("name_hint"), x, y + 58, w, 9.5F, ShopTheme.text2());
    }
    @Override void apply() {
        send(Op.SET_NAME, box.value().isBlank() ? Field.clear() : Field.set(box.value()));
    }
}
