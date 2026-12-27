package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.data.ShowcasePatch.Field;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.Op;
import io.github.humbleui.skija.Canvas;
import java.util.*;
import static cn.autoforged.module_shop_showcase.client.Ui.*;
import net.minecraft.client.gui.components.MultiLineEditBox;

final class ShowcaseDescDialog extends ShowcaseDialog {
    private MultiLineEditBox box;

    ShowcaseDescDialog(ActionContext ctx) { super("desc",ctx,List.of()); }

    @Override int dialogHeight() { return 200; }

    @Override void fields() {
        String value = box == null ? current().description() : box.getValue();
        box = addRenderableWidget(MultiLineEditBox.builder()
                .setX(x)
                .setY(y + 49)
                .setPlaceholder(label("desc"))
                .build(font, w, 96, title));
        box.setCharacterLimit(2000);
        box.setValue(Objects.requireNonNullElse(value, ""));
        setInitialFocus(box);
    }
    @Override void changeScope() { box.setValue(Objects.requireNonNullElse(current().description(), "")); }
    @Override void body(Canvas c) {
        text(c, tr("desc_hint"), x, y + 157, w, 9.0F, ShopTheme.text2());
    }
    @Override void apply() {
        String value = box.getValue().replaceAll("&(?=[0-9a-fk-orA-FK-OR])","§");
        send(Op.SET_DESC,value.isBlank() ? Field.clear() : Field.set(value));
    }
}
