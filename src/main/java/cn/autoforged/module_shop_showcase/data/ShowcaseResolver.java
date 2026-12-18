package cn.autoforged.module_shop_showcase.data;

import java.util.List;
import java.util.Objects;

public final class ShowcaseResolver {
    private ShowcaseResolver() {}

    public static ResolvedShowcase resolve(ShowcasePatch entry, ShowcasePatch blueprint) {
        var e = Objects.requireNonNullElse(entry, ShowcasePatch.EMPTY);
        var b = Objects.requireNonNullElse(blueprint, ShowcasePatch.EMPTY);
        var links = e.links().apply(b.links().apply(null));
        return new ResolvedShowcase(e.displayName().apply(b.displayName().apply(null)),
                e.mediaId().apply(b.mediaId().apply(null)), e.description().apply(b.description().apply(null)),
                links == null ? List.of() : links, !e.equals(ShowcasePatch.EMPTY), !b.equals(ShowcasePatch.EMPTY));
    }
}
