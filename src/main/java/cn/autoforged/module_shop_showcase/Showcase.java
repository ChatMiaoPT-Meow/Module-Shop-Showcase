package cn.autoforged.module_shop_showcase;

import cn.autoforged.module_shop.api.ModuleShopApi;
import cn.autoforged.module_shop.api.template.TemplateExtensionApi.TemplateExtension;
import cn.autoforged.module_shop_showcase.client.ShowcaseClientState;
import cn.autoforged.module_shop_showcase.data.ShowcaseSavedData;
import cn.autoforged.module_shop_showcase.network.ShowcaseNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@Mod(ShowcaseNetwork.ID)
public final class Showcase {
    public Showcase(IEventBus bus, Dist dist) {
        bus.addListener(ShowcaseNetwork::register);
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(Showcase::templates));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> ShowcaseSavedData.get(e.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player)
                ShowcaseNetwork.send(ShowcaseSavedData.get(player.level().getServer()), p -> PacketDistributor.sendToPlayer(player, p));
        });
        if (dist == Dist.CLIENT) ShowcaseClientState.install(bus);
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
