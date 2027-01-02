package cn.autoforged.module_shop_showcase.network;

import cn.autoforged.module_shop.api.ModuleShopApi;
import cn.autoforged.module_shop.api.identity.*;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.data.ShowcasePatch.Field;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.*;
import com.google.gson.reflect.TypeToken;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import java.util.*;
import java.util.function.Consumer;

import static cn.autoforged.module_shop_showcase.data.ShowcaseSavedData.*;

public final class ShowcaseNetwork {
    public static final String ID = "module_shop_showcase";

    static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(ID, name));
    }

    private static <T> StreamCodec<FriendlyByteBuf,T> codec(Class<T> type, int limit) {
        return StreamCodec.of((buf, value) -> buf.writeUtf(JSON.toJson(value), limit),
                buf -> Objects.requireNonNull(JSON.fromJson(buf.readUtf(limit), type)));
    }

    public static void registerCommon() {
        PayloadTypeRegistry.clientboundPlay().register(ShowcaseSyncPayload.TYPE, codec(ShowcaseSyncPayload.class, 300000));
        PayloadTypeRegistry.clientboundPlay().register(ShowcaseCountResultPayload.TYPE, codec(ShowcaseCountResultPayload.class, 256));
        PayloadTypeRegistry.serverboundPlay().register(ShowcaseMutationPayload.TYPE, codec(ShowcaseMutationPayload.class, 30000));
        PayloadTypeRegistry.serverboundPlay().register(ShowcaseCountQueryPayload.TYPE, codec(ShowcaseCountQueryPayload.class, 8192));
        ServerPlayNetworking.registerGlobalReceiver(ShowcaseMutationPayload.TYPE,
                (p, c) -> mutate(c.player(), p));
        ServerPlayNetworking.registerGlobalReceiver(ShowcaseCountQueryPayload.TYPE, (p, c) -> {
            var player = c.player();
            if (!ModuleShopApi.adminAuth().requireUnlockedAdmin(player)) return;
            try {
                var key = BlueprintKey.parse(checkKey(p.blueprintKey(), true)).orElseThrow();
                ServerPlayNetworking.send(player, new ShowcaseCountResultPayload(p.request(),
                        countBlueprintMatches(player.level().getServer(), key)));
            } catch (RuntimeException invalid) { reject(player); }
        });
    }

    public static void send(ShowcaseSavedData data, Consumer<ShowcaseSyncPayload> out) {
        // Keep even tables with long descriptions below the play payload limit.
        var entries = new HashMap<String, ShowcasePatch>();
        var blueprints = new HashMap<String, ShowcasePatch>();
        int size = 0;
        boolean first = true;
        for (boolean bp : new boolean[]{false,true}) {
            var source = bp ? data.table().blueprintPatches() : data.table().entryPatches();
            for (var row : source.entrySet()) {
                int length = JSON.toJson(row.getKey()).length() + JSON.toJson(row.getValue()).length() + 2;
                if (size + length > 240000) {
                    out.accept(new ShowcaseSyncPayload(data.revision(), Map.copyOf(entries),
                            Map.copyOf(blueprints), first, false));
                    entries.clear();
                    blueprints.clear();
                    first = false;
                    size = 0;
                }
                (bp ? blueprints : entries).put(row.getKey(), row.getValue());
                size += length;
            }
        }
        out.accept(new ShowcaseSyncPayload(data.revision(), entries, blueprints, first, true));
    }

    public static void broadcast(ShowcaseSavedData data) {
        var server = ModuleShopApi.server();
        if (server == null) return;
        send(data, payload -> {
            for (var player : server.getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(player, payload);
            }
        });
    }

    private static void reject(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable(ID + ".invalid"));
    }

    private static void validateEntry(String id, String blueprint) {
        EntryKey key = EntryKey.parse(checkKey(id, false)).orElseThrow();
        var scope = ShopScopes.toShopScope(key.scope());
        if (scope.isEmpty() && !Set.of(ShopScopes.AUCTION,ShopScopes.STALL,ShopScopes.DEMAND,
                ShopScopes.EXCHANGE,ShopScopes.SHIPPING,ShopScopes.MAIL).contains(key.scope()))
            throw new IllegalArgumentException("Unknown shop scope");
        if (scope.isPresent()) {
            var row = ModuleShopApi.catalog().find(scope.get(), key.entryId()).orElseThrow();
            var effective = sharedKey(row.stack(), BlueprintFingerprintRegistry.extract(row.stack()).orElse(null));
            if (blueprint != null && (effective == null || !blueprint.equals(effective.encode())))
                throw new IllegalArgumentException();
        }
    }

    private static void mutate(ServerPlayer player, ShowcaseMutationPayload p) {
        if (!ModuleShopApi.adminAuth().requireUnlockedAdmin(player)) return;
        var data = get(player.level().getServer());
        int count;
        try {
            boolean batch = p.op() == Op.BATCH_CLEAR || p.op() == Op.BATCH_SET_MEDIA;
            boolean bp = Objects.requireNonNull(p.targetScope()) == Scope.BLUEPRINT;
            if (batch && (bp || p.batchEntryKeys().isEmpty() || p.batchEntryKeys().size() > 512)
                    || !batch && !p.batchEntryKeys().isEmpty()) throw new IllegalArgumentException();
            String blueprint = p.blueprintKey() == null ? null : checkKey(p.blueprintKey(), true);
            if (bp && blueprint == null || batch && blueprint != null) throw new IllegalArgumentException();
            validateEntry(p.entryKey(), blueprint);
            Set<String> ids = batch ? Set.copyOf(p.batchEntryKeys()) : Set.of(bp ? blueprint : p.entryKey());
            if (batch) {
                if (!ids.contains(p.entryKey())) throw new IllegalArgumentException();
                for (String id : ids) validateEntry(id, null);
            }
            var table = data.table();
            var map = new HashMap<>(bp ? table.blueprintPatches() : table.entryPatches());
            // A batch binds one verified hash, irrespective of the number of entries.
            Field<String> batchMedia = p.op()==Op.BATCH_SET_MEDIA ? update(ShowcasePatch.EMPTY,p).mediaId() : null;
            if (batchMedia!=null && batchMedia.value()==null) throw new IllegalArgumentException();
            for (String id : ids) {
                var old = map.getOrDefault(id, ShowcasePatch.EMPTY);
                var next = batchMedia == null ? update(old,p)
                        : new ShowcasePatch(old.displayName(),batchMedia,old.description(),old.links());
                if (next.equals(ShowcasePatch.EMPTY)) map.remove(id);
                else map.put(id, next);
            }
            data.replace(bp ? new Table(table.entryPatches(), map) : new Table(map, table.blueprintPatches()), false);
            count = ids.size();
        } catch (RuntimeException invalid) {
            reject(player);
            return;
        }
        broadcast(data);
        player.sendSystemMessage(Component.translatable(ID + ".saved", count));
    }

    private static ShowcasePatch update(ShowcasePatch old, ShowcaseMutationPayload p) {
        if (p.op() == Op.RESET_SCOPE || p.op() == Op.BATCH_CLEAR) return ShowcasePatch.EMPTY;
        var name = old.displayName();
        var media = old.mediaId();
        var desc = old.description();
        var links = old.links();
        String json = p.payloadJson();
        if (p.op() == Op.SET_LINKS) {
            links = Objects.requireNonNull(JSON.fromJson(json, new TypeToken<Field<List<ShowcaseLink>>>(){}));
        } else {
            var value = Objects.requireNonNull(JSON.fromJson(json, new TypeToken<Field<String>>(){}));
            switch (p.op()) {
                case SET_NAME -> name = value;
                case SET_DESC -> desc = value;
                case SET_MEDIA, BATCH_SET_MEDIA -> media = value;
                default -> throw new IllegalArgumentException();
            }
        }
        var result = new ShowcasePatch(name, media, desc, links);
        if (media != old.mediaId() && media.value() != null && !ModuleShopApi.media().exists(media.value()))
            throw new IllegalArgumentException();
        return result;
    }
}
