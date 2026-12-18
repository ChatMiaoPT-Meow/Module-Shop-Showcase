package cn.autoforged.module_shop_showcase.data;

import java.util.List;

public record ResolvedShowcase(String displayName, String mediaId, String description,
                               List<ShowcaseLink> links, boolean hasEntryOverride, boolean hasBlueprintOverride) {
    public boolean hasRichDetail() { return mediaId != null || description != null || !links.isEmpty(); }
}
