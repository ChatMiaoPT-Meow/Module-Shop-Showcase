package cn.autoforged.module_shop_showcase.network;

import cn.autoforged.module_shop.api.ModuleShopApi;
import cn.autoforged.module_shop.api.identity.*;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.data.ShowcasePatch.Field;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.*;
import com.google.gson.reflect.TypeToken;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static cn.autoforged.module_shop_showcase.data.ShowcaseSavedData.*;

public final class ShowcaseNetwork {
    public static final String ID = "module_shop_showcase";
    private static final String PROTOCOL = "1";
    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    // 延迟初始化 SimpleChannel：让单元测试调用 send() 时不触发 Forge NetworkRegistry 静态初始化。
    private static final class ChannelHolder {
        static final SimpleChannel INSTANCE = NetworkRegistry.ChannelBuilder
                .named(new ResourceLocation(ID, "main"))
                .networkProtocolVersion(() -> PROTOCOL)
                .clientAcceptedVersions(PROTOCOL::equals)
                .serverAcceptedVersions(PROTOCOL::equals)
                .simpleChannel();
    }

    private ShowcaseNetwork() {}

    private static <T> void encodeJson(T value, FriendlyByteBuf buf, int limit) {
        buf.writeUtf(JSON.toJson(value), limit);
    }

    private static <T> T decodeJson(FriendlyByteBuf buf, Class<T> type, int limit) {
        return Objects.requireNonNull(JSON.fromJson(buf.readUtf(limit), type));
    }

    public static void register() {
        if (!REGISTERED.compareAndSet(false, true)) return;
        SimpleChannel channel = ChannelHolder.INSTANCE;
        int id = 0;
        channel.messageBuilder(ShowcaseSyncPayload.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> encodeJson(msg, buf, 300000))
                .decoder(buf -> decodeJson(buf, ShowcaseSyncPayload.class, 300000))
                .consumerMainThread(ShowcaseNetwork::handleSync)
                .add();
        channel.messageBuilder(ShowcaseCountResultPayload.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> encodeJson(msg, buf, 256))
                .decoder(buf -> decodeJson(buf, ShowcaseCountResultPayload.class, 256))
                .consumerMainThread(ShowcaseNetwork::handleCountResult)
                .add();
        channel.messageBuilder(ShowcaseMutationPayload.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> encodeJson(msg, buf, 30000))
                .decoder(buf -> decodeJson(buf, ShowcaseMutationPayload.class, 30000))
                .consumerMainThread(ShowcaseNetwork::handleMutation)
                .add();
        channel.messageBuilder(ShowcaseCountQueryPayload.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> encodeJson(msg, buf, 8192))
                .decoder(buf -> decodeJson(buf, ShowcaseCountQueryPayload.class, 8192))
                .consumerMainThread(ShowcaseNetwork::handleCountQuery)
                .add();
    }

    private static void handleSync(ShowcaseSyncPayload payload, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                cn.autoforged.module_shop_showcase.client.ShowcaseClientState.sync(payload));
    }

    private static void handleCountResult(ShowcaseCountResultPayload payload, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                cn.autoforged.module_shop_showcase.client.ShowcaseClientState.counted(payload));
    }

    private static void handleMutation(ShowcaseMutationPayload payload, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().setPacketHandled(true);
        if (player != null) mutate(player, payload);
    }

    private static void handleCountQuery(ShowcaseCountQueryPayload payload, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().setPacketHandled(true);
        if (player == null) return;
        if (!ModuleShopApi.adminAuth().requireUnlockedAdmin(player)) return;
        try {
            var key = BlueprintKey.parse(checkKey(payload.blueprintKey(), true)).orElseThrow();
            sendToPlayer(player, new ShowcaseCountResultPayload(payload.request(),
                    countBlueprintMatches(player.server, key)));
        } catch (RuntimeException invalid) { reject(player); }
    }

    public static void sendToPlayer(ServerPlayer player, Object payload) {
        ChannelHolder.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }

    public static void sendToAllPlayers(Object payload) {
        ChannelHolder.INSTANCE.send(PacketDistributor.ALL.noArg(), payload);
    }

    public static void sendToServer(Object payload) {
        ChannelHolder.INSTANCE.sendToServer(payload);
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
        send(data, ShowcaseNetwork::sendToAllPlayers);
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
        var data = get(player.server);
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
            Field<List<ShowcaseLink>> parsed = JSON.fromJson(json, new TypeToken<Field<List<ShowcaseLink>>>() {}.getType());
            links = Objects.requireNonNull(parsed);
        } else {
            Field<String> value = Objects.requireNonNull(JSON.fromJson(json, new TypeToken<Field<String>>() {}.getType()));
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
