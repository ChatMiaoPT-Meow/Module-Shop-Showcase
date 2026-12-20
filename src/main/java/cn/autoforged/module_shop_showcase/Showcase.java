package cn.autoforged.module_shop_showcase;

import cn.autoforged.module_shop.api.ModuleShopApi;
import cn.autoforged.module_shop.api.template.TemplateExtensionApi.TemplateExtension;
import cn.autoforged.module_shop_showcase.data.ShowcaseSavedData;
import cn.autoforged.module_shop_showcase.network.ShowcaseNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(ShowcaseNetwork.ID)
public final class Showcase {
    public Showcase() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ShowcaseNetwork.register();
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(Showcase::templates));
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent e) -> ShowcaseSavedData.get(e.getServer()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player)
                ShowcaseNetwork.send(ShowcaseSavedData.get(player.server), p -> ShowcaseNetwork.sendToPlayer(player, p));
        });
        if (FMLEnvironment.dist == Dist.CLIENT) {
            cn.autoforged.module_shop_showcase.client.ShowcaseClientState.install(bus);
        }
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
