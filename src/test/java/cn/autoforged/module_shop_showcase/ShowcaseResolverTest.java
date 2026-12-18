package cn.autoforged.module_shop_showcase;

import cn.autoforged.module_shop.api.identity.*;
import cn.autoforged.module_shop_showcase.data.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static cn.autoforged.module_shop_showcase.data.ShowcasePatch.Field.*;
import static org.junit.jupiter.api.Assertions.*;
import cn.autoforged.module_shop.api.client.ItemPresentationApi.*;
import cn.autoforged.module_shop.api.client.ItemContextMenuApi;
import cn.autoforged.module_shop_showcase.client.ShowcaseContextMenuRegistrar;
import cn.autoforged.module_shop_showcase.client.ShowcaseClientState;
import cn.autoforged.module_shop_showcase.network.ShowcaseSyncPayload;
import cn.autoforged.module_shop_showcase.network.ShowcaseNetwork;

class ShowcaseResolverTest {
    private final ShowcasePatch bp = new ShowcasePatch(set("模型"),set("a".repeat(64)),set("§a说明"),
            set(List.of(new ShowcaseLink("site","https://example.org"))));

    @Test void onlyFiveDisplayActionsForRevealedAdmin() {
        ShowcaseContextMenuRegistrar.register();
        for (boolean admin : List.of(false,true)) for (boolean revealed : List.of(false,true)) {
            var ctx = new ItemContextMenuApi.ActionContext(new EntryKey("mall","1"),0,null,null,
                    revealed,admin,"mall",null);
            var actions = ItemContextMenuApi.resolveMenu(ctx);
            assertEquals(admin && revealed ? List.of(10,20,30,40,50) : List.of(),
                    actions.stream().map(ItemContextMenuApi.MenuSpec::order).toList());
            assertTrue(actions.stream().allMatch(a -> a.slot()==ItemContextMenuApi.Slot.DISPLAY));
        }
    }

    @Test void mergeAndReset() {
        var entry = new ShowcasePatch(set("定制"),clear(),inherit(),clear());
        var r = ShowcaseResolver.resolve(entry,bp);
        assertEquals("定制",r.displayName());
        assertNull(r.mediaId());
        assertEquals("§a说明",r.description());
        assertTrue(r.links().isEmpty());
        assertTrue(r.hasEntryOverride() && r.hasBlueprintOverride());
        var reset = ShowcaseResolver.resolve(null,bp);
        assertEquals("模型",reset.displayName());
        assertEquals("a".repeat(64),reset.mediaId());
        assertEquals(1,reset.links().size());
        assertFalse(reset.hasEntryOverride());
        var vanilla = ShowcaseResolver.resolve(null,null);
        assertNull(vanilla.displayName());
        assertFalse(vanilla.hasRichDetail());
        assertNull(ShowcaseResolver.resolve(new ShowcasePatch(clear(),null,clear(),null),bp).description());
    }

    @Test void syncCommitsOnlyCompleteRevision() {
        var data = new ShowcaseSavedData();
        var entries = new HashMap<String,ShowcasePatch>();
        for (int i=0;i<140;i++) entries.put("mall|"+i,new ShowcasePatch(set("new"),null,set("x".repeat(2000)),null));
        data.replace(new ShowcaseSavedData.Table(entries,Map.of()),false);
        List<ShowcaseSyncPayload> packets = new ArrayList<>();
        ShowcaseNetwork.send(data,packets::add);
        assertTrue(packets.size()>1);
        var provider = new ShowcaseClientState();
        var key = EntryKey.parse(packets.getFirst().entryPatches().keySet().iterator().next()).orElseThrow();
        var ctx = new DisplayContext(key,null,null,true,"mall");
        try {
            for (var packet : packets) {
                ShowcaseClientState.sync(packet);
                if (!packet.last()) assertSame(PresentationPatch.EMPTY,provider.resolve(ctx));
            }
            assertEquals("new",provider.resolve(ctx).displayName().orElseThrow());
        } finally {
            ShowcaseClientState.sync(new ShowcaseSyncPayload(0,Map.of(),Map.of(),true,true));
        }
    }

    @Test void isolatedBlueprintsAndHiddenCards() {
        var provider = new ShowcaseClientState();
        var map = new HashMap<String,ShowcasePatch>();
        for (int i=0;i<50;i++) map.put(new BlueprintKey("machine","variant"+i).encode(),
                new ShowcasePatch(set("alias"),set("%064x".formatted(i)),null,null));
        var entry = new EntryKey("daily_shop","same-item");
        ShowcaseClientState.sync(new ShowcaseSyncPayload(7,Map.of(),map,true,true));
        try {
            for (int i=0;i<50;i++) {
                var key = new BlueprintKey("machine","variant"+i);
                var visible = provider.resolve(new DisplayContext(entry,key,null,true,"daily"));
                assertEquals("%064x".formatted(i),visible.mediaId().orElseThrow());
                assertTrue(visible.detailId().isPresent());
                assertEquals(7,visible.revision());
                assertSame(PresentationPatch.EMPTY,provider.resolve(new DisplayContext(entry,key,null,false,"daily")));
            }
        } finally {
            ShowcaseClientState.sync(new ShowcaseSyncPayload(0,Map.of(),Map.of(),true,true));
        }
    }
}
