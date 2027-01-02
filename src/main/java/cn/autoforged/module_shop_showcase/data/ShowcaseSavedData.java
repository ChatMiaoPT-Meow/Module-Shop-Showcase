package cn.autoforged.module_shop_showcase.data;

import cn.autoforged.module_shop.api.ModuleShopApi;
import cn.autoforged.module_shop.api.catalog.ShopScope;
import cn.autoforged.module_shop.api.identity.*;
import com.google.gson.*;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.DataResult;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;

public final class ShowcaseSavedData extends SavedData {
    public static final Gson JSON = new Gson();
    private Map<String, ShowcasePatch> entryPatches = Map.of();
    private Map<String, ShowcasePatch> blueprintPatches = Map.of();
    private long revision;
    private boolean defaultsChecked;

    public record Table(Map<String, ShowcasePatch> entryPatches, Map<String, ShowcasePatch> blueprintPatches) {}
    public Table table() { return new Table(entryPatches, blueprintPatches); }
    public long revision() { return revision; }

    private static volatile MinecraftServer activeServer;

    private static final SavedDataType<ShowcaseSavedData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("module_shop_showcase", "module_shop_showcase"),
            ShowcaseSavedData::new,
            CompoundTag.CODEC.flatXmap(tag -> {
                try {
                    var srv = activeServer != null ? activeServer : ModuleShopApi.server();
                    var regs = srv == null ? null : srv.registryAccess();
                    return DataResult.success(load(tag, regs));
                } catch (RuntimeException ex) {
                    return DataResult.error(() -> "Invalid showcase data: " + ex);
                }
            }, data -> {
                try {
                    var srv = activeServer != null ? activeServer : ModuleShopApi.server();
                    var regs = srv == null ? null : srv.registryAccess();
                    return DataResult.success(data.save(new CompoundTag(), regs));
                } catch (RuntimeException ex) {
                    return DataResult.error(() -> "Cannot encode showcase data: " + ex);
                }
            }),
            net.minecraft.util.datafix.DataFixTypes.LEVEL);

    public static ShowcaseSavedData get(MinecraftServer server) {
        activeServer = server;
        var data = server.overworld().getDataStorage().computeIfAbsent(TYPE);
        if (!data.defaultsChecked) {
            data.defaultsChecked = true;
            var file = (FabricLoader.getInstance() != null ? FabricLoader.getInstance().getConfigDir() : java.nio.file.Path.of("config")).resolve("module_shop_showcase/defaults.json");
            if (Files.isRegularFile(file)) {
                try {
                    data.importJson(JsonParser.parseString(Files.readString(file)).getAsJsonObject(), true, true);
                } catch (IOException | RuntimeException ex) {
                    LogUtils.getLogger().warn("Cannot import showcase defaults", ex);
                }
            }
        }
        return data;
    }

    public static String checkKey(String key, boolean blueprint) {
        if (key == null || key.length() > 1024 || key.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid key");
        String encoded = blueprint ? BlueprintKey.parse(key).filter(BlueprintKey::isValid).orElseThrow().encode()
                : EntryKey.parse(key).filter(EntryKey::isValid).orElseThrow().encode();
        if (!encoded.equals(key)) throw new IllegalArgumentException("Noncanonical key");
        return key;
    }

    public void replace(Table table, boolean checkMedia) {
        var entries = Map.copyOf(table.entryPatches());
        var blueprints = Map.copyOf(table.blueprintPatches());
        entries.keySet().forEach(k -> checkKey(k, false));
        blueprints.keySet().forEach(k -> checkKey(k, true));
        if (checkMedia) collect(new Table(entries, blueprints), id -> {
            if (!ModuleShopApi.media().exists(id)) throw new IllegalArgumentException("Missing media");
        });
        revision = Math.incrementExact(revision);
        entryPatches = entries;
        blueprintPatches = blueprints;
        setDirty();
    }

    public JsonObject exportJson() { return JSON.toJsonTree(table()).getAsJsonObject(); }

    public void importJson(JsonObject obj, boolean defaults, boolean checkMedia) {
        if (!(obj.get("entryPatches") instanceof JsonObject || obj.get("blueprintPatches") instanceof JsonObject)
                || obj.has("entryPatches") && !obj.get("entryPatches").isJsonObject()
                || obj.has("blueprintPatches") && !obj.get("blueprintPatches").isJsonObject())
            throw new IllegalArgumentException("Missing patch tables");
        Table raw = JSON.fromJson(obj, Table.class);
        Map<String, ShowcasePatch> entries = new HashMap<>(), blueprints = new HashMap<>();
        if (raw.entryPatches() != null) entries.putAll(raw.entryPatches());
        if (raw.blueprintPatches() != null) blueprints.putAll(raw.blueprintPatches());
        if (defaults) {
            entries.putAll(entryPatches);
            blueprints.putAll(blueprintPatches);
        }
        replace(new Table(entries, blueprints), checkMedia);
    }

    private static void collect(Table table, Consumer<String> out) {
        Stream.concat(table.entryPatches().values().stream(), table.blueprintPatches().values().stream())
                .map(p -> p.mediaId().value()).filter(Objects::nonNull).distinct().forEach(out);
    }

    public void collectReferencedMediaIds(Consumer<String> out) { collect(table(), out); }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putByteArray("table", JSON.toJson(table()).getBytes(StandardCharsets.UTF_8));
        tag.putLong("revision", revision);
        return tag;
    }

    public static ShowcaseSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new ShowcaseSavedData();
        byte[] raw = tag.getByteArray("table").orElseThrow(() -> new IllegalArgumentException("Missing showcase table"));
        data.importJson(JsonParser.parseString(new String(raw, StandardCharsets.UTF_8))
                .getAsJsonObject(), false, false);
        data.revision = Math.max(0, tag.getLongOr("revision", 0L));
        data.setDirty(false);
        return data;
    }

    public static final String BASE_ITEM_PROVIDER = "item";

    /**
     * 跨商店复用键：带变体/蓝图身份的物品使用其 BlueprintKey（不串染同底板其他型号）；
     * 无变体身份的普通物品使用 {@code item:<registry_id>}（且仅匹配同样无变体身份的纯物品）。
     */
    public static BlueprintKey sharedKey(ItemStack stack, BlueprintKey extracted) {
        if (extracted != null && extracted.isValid()) return extracted;
        if (stack == null || stack.isEmpty()) return null;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? null : new BlueprintKey(BASE_ITEM_PROVIDER, id.toString());
    }

    public static int countBlueprintMatches(MinecraftServer server, BlueprintKey key) {
        if (!server.isSameThread() || !key.isValid()) throw new IllegalArgumentException();
        int count = 0;
        for (var scope : List.of(ShopScope.MALL, ShopScope.DAILY_SHOP, ShopScope.DAILY_BUYBACK))
            for (var row : ModuleShopApi.catalog().entries(scope)) {
                var effective = sharedKey(row.stack(), BlueprintFingerprintRegistry.extract(row.stack()).orElse(null));
                if (key.equals(effective)) count++;
            }
        return count;
    }
}
