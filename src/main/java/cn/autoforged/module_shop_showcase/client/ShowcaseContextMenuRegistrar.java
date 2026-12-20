package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ClientShopMediaApi;
import cn.autoforged.module_shop.api.client.ItemContextMenuApi;
import cn.autoforged.module_shop.api.client.ItemContextMenuApi.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static cn.autoforged.module_shop_showcase.client.Ui.label;

public final class ShowcaseContextMenuRegistrar {
    private static final Predicate<ActionContext> SINGLE = c -> c.adminUnlocked() && c.revealed();
    private static final Predicate<BatchSelectionContext> BATCH_VISIBLE = BatchSelectionContext::adminUnlocked;
    private static final Predicate<BatchSelectionContext> BATCH_ENABLED = c -> c.adminUnlocked()
            && !c.selected().isEmpty() && c.selected().stream().allMatch(ActionContext::revealed);

    public static void register() {
        menu("rename",10,c -> open(new ShowcaseRenameDialog(c)));
        menu("image",20,c -> pick(c,List.of()));
        menu("desc",30,c -> open(new ShowcaseDescDialog(c)));
        menu("links",40,c -> open(new ShowcaseLinksDialog(c)));
        menu("reset",50,c -> open(new ShowcaseResetDialog(c,List.of())));
        batch("batch_image",10,items -> pick(items.getFirst(),items));
        batch("batch_clear",20,items -> open(new ShowcaseResetDialog(items.getFirst(),items)));
    }

    private static void menu(String key,int order,Consumer<ActionContext> action) {
        ItemContextMenuApi.register(new MenuSpec("module_shop_showcase:"+key,Slot.DISPLAY,order,
                () -> label(key),"","",SINGLE,SINGLE,List.of(),c -> {
                    if (SINGLE.test(c)) action.accept(c);
                }));
    }

    private static void batch(String key,int order,Consumer<List<ActionContext>> action) {
        ItemContextMenuApi.registerBatch(new BatchSpec("module_shop_showcase:"+key,order,() -> label(key),
                BATCH_VISIBLE,BATCH_ENABLED,c -> {
                    if (BATCH_ENABLED.test(c))
                        action.accept(List.copyOf(c.selected()));
                }));
    }

    private static void open(Screen dialog) { Minecraft.getInstance().gui.setScreen(dialog); }

    private static void pick(ActionContext ctx,List<ActionContext> items) {
        var mc = Minecraft.getInstance();
        long session = ShowcaseClientState.session;
        ClientShopMediaApi.pickLocalImage(file -> mc.execute(() -> {
            if (session != ShowcaseClientState.session || file == null || mc.gui.screen() != ctx.parentScreen()) return;
            try {
                open(new ShowcaseImageConfirmDialog(ctx,items,file));
            } catch (Exception invalid) {
                if (mc.player != null) mc.player.sendSystemMessage(label("image_error"));
            }
        }), error -> mc.execute(() -> {
            if (session == ShowcaseClientState.session && mc.player != null && error != null && !error.isBlank())
                mc.player.sendSystemMessage(label("image_error"));
        }));
    }
}
