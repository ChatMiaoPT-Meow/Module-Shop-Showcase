package cn.autoforged.module_shop_showcase;

import cn.autoforged.module_shop.api.identity.*;
import cn.autoforged.module_shop_showcase.data.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static cn.autoforged.module_shop_showcase.data.ShowcasePatch.Field.*;
import static org.junit.jupiter.api.Assertions.*;
import cn.autoforged.module_shop.api.media.ShopMediaApi;
import cn.autoforged.module_shop.api.template.TemplateExtensionApi;
import net.minecraft.nbt.CompoundTag;

class ShowcaseLinkAndDataTest {
    @Test void whitelist() {
        for (var s : List.of("javascript:alert(1)","http://x","file:///x","https:///x",
                "https://a@b","https://a\nb","https://a/%0d%0A","https://a:65536","https://a/%E2%80%A8","https://a/#%E2%80%AE","https://a/\u202e",
                "https://a/"+"x".repeat(2048))) {
            assertFalse(ShowcaseLink.validateHttpsUrl(s));
            assertThrows(IllegalArgumentException.class,() -> new ShowcaseLink("bad",s));
        }
        assertEquals("video.example.org",new ShowcaseLink("▶","https://video.example.org:443/v?a=1").displayHost());
    }

    @Test void bounds() {
        assertEquals("abc",new ShowcasePatch(set("a\nb\tc"),null,null,null).displayName().value());
        assertThrows(IllegalArgumentException.class,() -> new ShowcasePatch(set("x".repeat(49)),null,null,null));
        assertThrows(IllegalArgumentException.class,() -> new ShowcasePatch(null,set("A".repeat(64)),null,null));
        assertThrows(IllegalArgumentException.class,() -> new ShowcasePatch(null,null,set("x".repeat(2001)),null));
        assertThrows(IllegalArgumentException.class,() -> new ShowcasePatch(null,null,null,
                set(Collections.nCopies(7,new ShowcaseLink("link","https://example.org")))));
    }

    @Test void templateRegistryCollectsMedia() throws Exception {
        // Capture at the API boundary. The host hash filter is absent from the API-only jar.
        var collected = new ArrayList<String>();
        var media = new ShopMediaApi();
        var registry = new TemplateExtensionApi(media);
        var from = new ShowcaseSavedData();
        var to = new ShowcaseSavedData();
        String hash = "f".repeat(64);
        var patch = new ShowcasePatch(null,set(hash),null,null);
        from.replace(new ShowcaseSavedData.Table(Map.of("mall|widget",patch),Map.of()),false);
        var registration = registry.register(new TemplateExtensionApi.TemplateExtension(
                "module_shop_showcase",from::exportJson,obj -> to.importJson(obj,false,false),
                out -> from.collectReferencedMediaIds(collected::add)));
        registry.importJson(registry.exportJson());
        assertEquals(from.table(),to.table());
        media.collectAllRegisteredReferences();
        assertEquals(List.of(hash),collected);
        registration.close();
        media.collectAllRegisteredReferences();
        assertEquals(1,collected.size());
    }

    @Test void worldTemplateAndReferences() {
        var data = new ShowcaseSavedData();
        var hash = "b".repeat(64);
        var patch = new ShowcasePatch(clear(),set(hash),set("§a段落\n第二行"),
                set(List.of(new ShowcaseLink("官网","https://example.com"))));
        String id = new EntryKey("mall","one").encode();
        data.replace(new ShowcaseSavedData.Table(Map.of(id,patch),
                Map.of(new BlueprintKey("machine","one").encode(),patch)),false);
        var loaded = ShowcaseSavedData.load(data.save(new CompoundTag(),null),null);
        assertEquals(data.table(),loaded.table());
        assertEquals(1,loaded.revision());
        var copy = new ShowcaseSavedData();
        copy.importJson(loaded.exportJson(),false,false);
        assertEquals(data.table(),copy.table());
        List<String> ids = new ArrayList<>();
        copy.collectReferencedMediaIds(ids::add);
        assertEquals(List.of(hash),ids);
        var defaults = data.exportJson();
        defaults.getAsJsonObject("entryPatches").add(id,new com.google.gson.JsonObject());
        copy.importJson(defaults,true,false);
        assertEquals(patch,copy.table().entryPatches().get(id));
        defaults.getAsJsonObject("entryPatches").add("bad",new com.google.gson.JsonObject());
        assertThrows(RuntimeException.class,() -> copy.importJson(defaults,false,false));
        assertEquals(2,copy.revision());
        assertEquals(data.table(),copy.table());
    }
}
