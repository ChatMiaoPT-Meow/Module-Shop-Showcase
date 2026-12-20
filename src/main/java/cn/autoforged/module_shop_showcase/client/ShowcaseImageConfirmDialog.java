package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.data.ShowcasePatch.Field;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.Op;
import io.github.humbleui.skija.Canvas;
import java.util.*;
import static cn.autoforged.module_shop_showcase.client.Ui.*;
import cn.autoforged.module_shop.api.client.ClientShopMediaApi;
import io.github.humbleui.skija.Image;
import java.nio.file.*;
import java.io.IOException;

final class ShowcaseImageConfirmDialog extends ShowcaseDialog {
    private final Path file;
    private final Image preview;
    private final long bytes;

    ShowcaseImageConfirmDialog(ActionContext ctx,List<ActionContext> items,Path file) throws IOException {
        super(items.isEmpty() ? "image" : "batch_image",ctx,items);
        this.file = file;
        bytes = Files.size(file);
        if (bytes<=0 || bytes>32*1024*1024) throw new IOException();
        preview = Image.makeDeferredFromEncodedBytes(Files.readAllBytes(file));
        if (preview==null) throw new IOException();
        if ((long)preview.getWidth()*preview.getHeight()>64000000) {
            preview.close();
            throw new IOException();
        }
    }

    @Override void body(Canvas c) {
        image(c,preview,x,y+52,w,88);
        text(c,preview.getWidth()+" × "+preview.getHeight()+"   ·   "+bytes+" B",x,y+154,w,11,ShopTheme.text2());
    }
    @Override String submitLabel() { return tr("upload"); }
    @Override void apply() {
        busy = true;
        ClientShopMediaApi.uploadFileWithPrecheck(file,1024,new ClientShopMediaApi.UploadCallback() {
            @Override public void onUploaded(String hash,int width,int height) {
                minecraft.execute(() -> send(batch.isEmpty() ? Op.SET_MEDIA : Op.BATCH_SET_MEDIA,Field.set(hash)));
            }
            @Override public void onFailed(String reason) {
                minecraft.execute(() -> {
                    if (session==ShowcaseClientState.session && minecraft.gui.screen()==ShowcaseImageConfirmDialog.this) {
                        busy = false;
                        error = tr("image_error");
                    }
                });
            }
        });
    }
    @Override public void removed() {
        super.removed();
        preview.close();
    }
}
