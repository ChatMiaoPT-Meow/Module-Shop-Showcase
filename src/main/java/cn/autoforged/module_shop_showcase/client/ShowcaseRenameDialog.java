package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.data.ShowcasePatch.Field;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.Op;
import io.github.humbleui.skija.Canvas;
import java.util.*;
import static cn.autoforged.module_shop_showcase.client.Ui.*;
import net.minecraft.client.gui.components.EditBox;

final class ShowcaseRenameDialog extends ShowcaseDialog {
    private EditBox box;

    ShowcaseRenameDialog(ActionContext ctx) { super("rename",ctx,List.of()); }

    @Override void fields() {
        box = input(88,48,box==null ? current().displayName() : box.getValue(),tr("rename"));
        setInitialFocus(box);
    }
    @Override void changeScope() { box.setValue(Objects.requireNonNullElse(current().displayName(),"")); }
    @Override void body(Canvas c) {
        text(c,tr("name_hint"),x,y+72,w,11,ShopTheme.text2());
    }
    @Override void apply() {
        send(Op.SET_NAME,box.getValue().isBlank() ? Field.clear() : Field.set(box.getValue()));
    }
}
