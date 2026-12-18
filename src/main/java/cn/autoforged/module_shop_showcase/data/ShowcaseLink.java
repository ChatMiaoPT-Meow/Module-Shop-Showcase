package cn.autoforged.module_shop_showcase.data;

import java.net.URI;

public record ShowcaseLink(String label, String url) {
    public ShowcaseLink {
        label = ShowcasePatch.clean(label, 48, false).strip();
        if (label.isBlank() || label.contains("§") || !validateHttpsUrl(url))
            throw new IllegalArgumentException("Invalid showcase link");
    }

    public static boolean validateHttpsUrl(String url) {
        if (url == null || url.length() > 2048 || !url.startsWith("https://")
                || url.matches("(?is).*(%[01][0-9a-f]|%7f|\\p{Cc}|\\p{Cf}).*")) return false;
        try {
            URI uri = URI.create(url);
            return uri.getSchemeSpecificPart().codePoints().noneMatch(ShowcaseLink::unsafe)
                    && (uri.getFragment()==null || uri.getFragment().codePoints().noneMatch(ShowcaseLink::unsafe))
                    && uri.getHost() != null && !uri.getHost().isBlank() && uri.getRawUserInfo() == null
                    && !uri.getRawAuthority().endsWith(":") && uri.getPort() != 0 && uri.getPort() <= 65535;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static boolean unsafe(int codePoint) {
        return Character.isISOControl(codePoint) || Character.getType(codePoint)==Character.FORMAT
                || codePoint==0x2028 || codePoint==0x2029;
    }

    public String displayHost() { return URI.create(url).getHost(); }
}
