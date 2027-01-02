package cn.autoforged.module_shop_showcase;

import cn.autoforged.module_shop.api.ModuleShopApi;
import cn.autoforged.module_shop.api.template.TemplateExtensionApi.TemplateExtension;
import cn.autoforged.module_shop_showcase.data.ShowcaseSavedData;
import cn.autoforged.module_shop_showcase.network.ShowcaseNetwork;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public final class Showcase implements ModInitializer {
    @Override
    public void onInitialize() {
        ShowcaseNetwork.registerCommon();
        templates();
        ServerLifecycleEvents.SERVER_STARTED.register(ShowcaseSavedData::get);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                ShowcaseNetwork.send(ShowcaseSavedData.get(server), p -> ServerPlayNetworking.send(handler.player, p)));
    }

    private static ShowcaseSavedData current() {
        var server = ModuleShopApi.server();
        if (server == null || !server.isSameThread()) throw new IllegalStateException("Server thread required");
        return ShowcaseSavedData.get(server);
    }

    private static void templates() {
        // TemplateExtensionApi registers its collector with ShopMediaApi. The host owns
        // authorization of template operations and supplies no player to this callback.
        ModuleShopApi.templates().register(new TemplateExtension(ShowcaseNetwork.ID,
                () -> current().exportJson(), json -> {
                    var data = current();
                    data.importJson(json, false, true);
                    ShowcaseNetwork.broadcast(data);
                }, out -> current().collectReferencedMediaIds(out)));
    }
}
