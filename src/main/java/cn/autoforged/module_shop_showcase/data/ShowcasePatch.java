package cn.autoforged.module_shop_showcase.data;

import java.util.List;
import java.util.Objects;

public record ShowcasePatch(Field<String> displayName, Field<String> mediaId,
                            Field<String> description, Field<List<ShowcaseLink>> links) {
    public record Field<T>(FieldState state, T value) {
        public Field {
            if ((Objects.requireNonNull(state) == FieldState.SET) != (value != null))
                throw new IllegalArgumentException("Invalid field state");
        }
        public static <T> Field<T> inherit() { return new Field<>(FieldState.INHERIT, null); }
        public static <T> Field<T> clear() { return new Field<>(FieldState.CLEAR, null); }
        public static <T> Field<T> set(T value) { return new Field<>(FieldState.SET, value); }
        T apply(T base) {
            return switch (state) {
                case SET -> value;
                case CLEAR -> null;
                case INHERIT -> base;
            };
        }
    }

    public static final ShowcasePatch EMPTY = new ShowcasePatch(null, null, null, null);

    public ShowcasePatch {
        displayName = text(displayName, 48, false);
        description = text(description, 2000, true);
        if (mediaId == null) mediaId = Field.inherit();
        if (mediaId.value() != null && !mediaId.value().matches("[a-f0-9]{64}"))
            throw new IllegalArgumentException("Invalid SHA-256");
        if (links == null) links = Field.inherit();
        if (links.value() != null) {
            if (links.value().size() > 6) throw new IllegalArgumentException("Too many links");
            links = Field.set(List.copyOf(links.value()));
        }
    }

    static String clean(String s, int max, boolean multiline) {
        String value = s.replace("\r\n", "\n").replaceAll(multiline
                ? "[\\p{C}&&[^\\n]]" : "[\\p{C}\\p{Zl}\\p{Zp}]", "");
        if (value.codePointCount(0, value.length()) > max) throw new IllegalArgumentException("Too long");
        return value;
    }

    private static Field<String> text(Field<String> field, int max, boolean multiline) {
        if (field == null) return Field.inherit();
        if (field.value() == null) return field;
        String value = clean(field.value(), max, multiline);
        return value.isBlank() ? Field.clear() : Field.set(value);
    }
}
