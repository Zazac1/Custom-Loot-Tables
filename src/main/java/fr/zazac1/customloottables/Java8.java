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

    public static String readString(Path path, Charset charset) throws IOException {
        return new String(Files.readAllBytes(path), charset);
    }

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
