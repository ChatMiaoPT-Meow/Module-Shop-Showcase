package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.*;
import cn.autoforged.module_shop.api.client.ItemPresentationApi.*;
import cn.autoforged.module_shop.api.identity.*;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.network.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

import java.util.*;
import java.util.function.IntConsumer;

public final class ShowcaseClientState implements ClientModInitializer, ItemPresentationProvider {
    private static Map<String, ShowcasePatch> entries = Map.of(), blueprints = Map.of();
    private static final Map<String, ShowcasePatch> incoming = new HashMap<>(), incomingBp = new HashMap<>();
    private static long revision, request;
    static long session;
    private static IntConsumer countCallback;
    private static Runnable closeOverlay = () -> {};

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(ShowcaseSyncPayload.TYPE, (p, c) -> sync(p));
        ClientPlayNetworking.registerGlobalReceiver(ShowcaseCountResultPayload.TYPE, (p, c) -> counted(p));
        ItemPresentationApi.register(new ShowcaseClientState());
        if (FabricLoader.getInstance().isModLoaded("atomlib") && ShopTheme.atomLibAvailable()) {
            ShowcaseContextMenuRegistrar.register();
            var overlay = new ShowcaseHoverOverlay();
            ShopOverlayApi.register(100, overlay);
            closeOverlay = overlay::onScreenClosed;
        }
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> logout());
    }

    public static void sync(ShowcaseSyncPayload p) {
        if (p.first()) {
            incoming.clear();
            incomingBp.clear();
        }
        incoming.putAll(p.entryPatches());
        incomingBp.putAll(p.blueprintPatches());
        if (!p.last()) return;
        entries = Map.copyOf(incoming);
        blueprints = Map.copyOf(incomingBp);
        incoming.clear();
        incomingBp.clear();
        revision = p.revision();
        closeOverlay.run();
        ItemPresentationApi.notifyChanged();
    }

    static void logout() {
        session++;
        countCallback = null;
        sync(new ShowcaseSyncPayload(0, Map.of(), Map.of(), true, true));
    }

    static void query(BlueprintKey key, IntConsumer callback) {
        countCallback = callback;
        ClientPlayNetworking.send(new ShowcaseCountQueryPayload(++request, key.encode()));
    }

    static void cancelQuery() { countCallback = null; }

    public static void counted(ShowcaseCountResultPayload p) {
        if (request == p.request() && countCallback != null) {
            countCallback.accept(p.count());
            countCallback = null;
        }
    }

    static ResolvedShowcase lookup(EntryKey entry, BlueprintKey bp) {
        return ShowcaseResolver.resolve(entry == null ? null : entries.get(entry.encode()),
                bp == null ? null : blueprints.get(bp.encode()));
    }

    static ResolvedShowcase lookup(EntryKey entry, net.minecraft.world.item.ItemStack stack, BlueprintKey bp) {
        return lookup(entry, ShowcaseSavedData.sharedKey(stack, bp));
    }

    @Override public String id() { return ShowcaseNetwork.ID; }
    @Override public int priority() { return 100; }
    @Override public PresentationPatch resolve(DisplayContext ctx) {
        if (!ctx.revealed()) return PresentationPatch.EMPTY;
        var shared = ShowcaseSavedData.sharedKey(ctx.stack(), ctx.blueprintKey());
        var result = lookup(ctx.key(), shared);
        if (!result.hasRichDetail() && result.displayName() == null) return PresentationPatch.EMPTY;
        String detail = result.hasRichDetail() ? id() + ":" +
                (ctx.key() != null ? ctx.key().encode() : shared.encode()) : null;
        return PresentationPatch.of(result.displayName(), result.mediaId(), detail, revision);
    }
}
