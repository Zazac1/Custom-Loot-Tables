package fr.zazac1.customloottables;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Java 8 equivalents used by the 1.16.5 port; no runtime library needed. */
public final class Java8 {
    private Java8() {}



    @SafeVarargs
    public static <T> List<T> list(T... items) {
        return listCopy(Arrays.asList(items));
    }

    public static <T> List<T> listCopy(Collection<? extends T> items) {
        List<T> result = new ArrayList<>();
        for (T item : items) result.add(Objects.requireNonNull(item));
        return Collections.unmodifiableList(result);
    }

    @SafeVarargs
    public static <T> Set<T> set(T... items) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(items)));
    }

    public static <K, V> java.util.Map<K, V> mapCopy(java.util.Map<? extends K, ? extends V> items) {
        java.util.Map<K, V> result = new java.util.LinkedHashMap<>();
        items.forEach((key, value) -> result.put(Objects.requireNonNull(key), Objects.requireNonNull(value)));
        return Collections.unmodifiableMap(result);
    }

    public static <T> Set<T> setCopy(Collection<? extends T> items) {
        Set<T> result = new LinkedHashSet<>();
        for (T item : items) result.add(Objects.requireNonNull(item));
        return Collections.unmodifiableSet(result);
    }

    @SuppressWarnings("unchecked")
    public static <T extends com.google.gson.JsonElement> T jsonCopy(T value) {
        return (T) new com.google.gson.JsonParser().parse(value.toString());
    }

    public static java.util.Set<String> keys(com.google.gson.JsonObject object) {
        java.util.Set<String> result = new LinkedHashSet<>();
        object.entrySet().forEach(entry -> result.add(entry.getKey()));
        return result;
    }

    public static String strip(String value) {
        Objects.requireNonNull(value);
        int start = 0, end = value.length();
        while (start < end) {
            int codePoint = value.codePointAt(start);
            if (!Character.isWhitespace(codePoint)) break;
            start += Character.charCount(codePoint);
        }
        while (end > start) {
            int codePoint = value.codePointBefore(end);
            if (!Character.isWhitespace(codePoint)) break;
            end -= Character.charCount(codePoint);
        }
        return value.substring(start, end);
    }

    public static boolean isBlank(String value) { return strip(value).isEmpty(); }

    public static String readString(Path path) throws IOException { return readString(path, StandardCharsets.UTF_8); }

    public static String readString(Path path, Charset charset) throws IOException {
        return new String(Files.readAllBytes(path), charset);
    }

    public static Path writeString(Path path, CharSequence text, OpenOption... options) throws IOException { return writeString(path, text, StandardCharsets.UTF_8, options); }

    public static Path writeString(Path path, CharSequence text, Charset charset, OpenOption... options)
            throws IOException {
        return Files.write(path, text.toString().getBytes(charset), options);
    }

    public static byte[] readAllBytes(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        return output.toByteArray();
    }
}
