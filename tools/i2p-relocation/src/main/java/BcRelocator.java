import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.util.TraceClassVisitor;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Host-only exact-name packaging tool. Never loads an input class or computes frames. */
public final class BcRelocator {
    private static final int MAX_ENTRIES = 8192;
    private static final int MAX_ENTRY_BYTES = 8 * 1024 * 1024;
    private static final int MAX_TOTAL_BYTES = 64 * 1024 * 1024;
    // Jan1 midnight equals JDK25 DOSTIME_BEFORE_1980 and generates timezone-dependent UT extras.
    private static final LocalDateTime ZIP_EPOCH = LocalDateTime.of(1980, 1, 2, 0, 0);
    private BcRelocator() { }

    static final class ExactRemapper extends Remapper {
        private final Map<String, String> names;
        ExactRemapper(Map<String, String> names) { super(org.objectweb.asm.Opcodes.ASM9); this.names = names; }
        @Override public String map(String name) { return names.getOrDefault(name, name); }
        // Remapper's default mapValue preserves strings. Deliberately do not override it.
    }

    static Map<String, String> readMap(Path path) throws IOException {
        final var names = new LinkedHashMap<String, String>();
        final var values = new HashSet<String>();
        for (String line : Files.readAllLines(path, java.nio.charset.StandardCharsets.UTF_8)) {
            String[] pair = line.split("\t", -1);
            require(pair.length == 2 && validName(pair[0]) && validName(pair[1]), "invalid map line");
            require(!pair[0].equals(pair[1]) && names.putIfAbsent(pair[0], pair[1]) == null
                    && values.add(pair[1]), "duplicate or identity map");
        }
        require(!names.isEmpty(), "empty map");
        return Collections.unmodifiableMap(names);
    }

    private static boolean validName(String name) {
        return name.matches("[A-Za-z_$][A-Za-z0-9_$]*(/[A-Za-z_$][A-Za-z0-9_$-]*)+")
                && !name.contains("..") && !name.startsWith("/");
    }

    static byte[] relocate(byte[] input, Map<String, String> names) {
        // Fresh pool: no stale unused original type constants survive via reader-backed copying.
        final var writer = new ClassWriter(0);
        new ClassReader(input).accept(new ClassRemapper(writer, new ExactRemapper(names)), 0);
        return writer.toByteArray();
    }

    static String canonical(byte[] input, Map<String, String> inverse) {
        final var output = new StringWriter();
        final var trace = new TraceClassVisitor(null, new Textifier(), new PrintWriter(output));
        if (inverse.isEmpty()) new ClassReader(input).accept(trace, 0);
        else new ClassReader(input).accept(new ClassRemapper(trace, new ExactRemapper(inverse)), 0);
        return output.toString();
    }

    static void equalSemantics(byte[] original, byte[] derived, Map<String, String> names) throws IOException {
        final var inverse = new HashMap<String, String>();
        names.forEach((a, b) -> inverse.put(b, a));
        require(canonical(original, Collections.emptyMap()).equals(canonical(derived, inverse)),
                "inverse-map structural/instruction/access/string mismatch: " + new ClassReader(original).getClassName());
    }

    static String mappedEntry(String name, Map<String, String> names) {
        if (!name.endsWith(".class")) return name;
        String internal = name.substring(0, name.length() - 6);
        return names.getOrDefault(internal, internal) + ".class";
    }

    static boolean needsRewrite(byte[] bytes, Map<String, String> names) {
        return !mappedTypes(bytes, names).isEmpty();
    }

    private static Set<String> mappedTypes(byte[] bytes, Map<String, String> names) {
        final var found = new HashSet<String>();
        // Non-null sink visits code, frames, annotations and descriptors without input class loading.
        final var sink = new ClassWriter(0);
        final var visitor = new ClassRemapper(sink, new Remapper(org.objectweb.asm.Opcodes.ASM9) {
            @Override public String map(String name) {
                if (name != null && names.containsKey(name)) found.add(name);
                return name;
            }
        });
        new ClassReader(bytes).accept(visitor, 0);
        return found;
    }

    static Map<String, byte[]> readJar(Path path) throws IOException {
        require(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(path)
                && path.toAbsolutePath().normalize().equals(path.toRealPath()), "input not regular or canonical");
        final var entries = new LinkedHashMap<String, byte[]>();
        long total = 0;
        try (var zip = new ZipFile(path.toFile())) {
            final var iterator = zip.entries();
            while (iterator.hasMoreElements()) {
                final var entry = iterator.nextElement();
                String name = entry.getName();
                safeEntry(name);
                require(entries.size() < MAX_ENTRIES && !entries.containsKey(name), "duplicate or too many entries");
                require(entry.getSize() >= 0 && entry.getSize() <= MAX_ENTRY_BYTES, "entry bound");
                total += entry.getSize();
                require(total <= MAX_TOTAL_BYTES, "jar expanded bound");
                try (var input = zip.getInputStream(entry)) {
                    byte[] body = input.readNBytes(MAX_ENTRY_BYTES + 1);
                    require(body.length == entry.getSize() && body.length <= MAX_ENTRY_BYTES, "entry bytes mismatch");
                    require(!name.endsWith("/") || body.length == 0, "nonempty directory entry");
                    entries.put(name, body);
                }
            }
        }
        return entries;
    }

    static void safeEntry(String name) throws IOException {
        require(!name.isEmpty() && !name.startsWith("/") && !name.contains("\\") && !name.contains("\0")
                && !name.contains(":") && !name.contains("//"), "unsafe entry");
        for (String component : name.split("/", -1)) require(!component.equals(".") && !component.equals(".."), "unsafe component");
    }

    static void writeStored(Path output, Map<String, byte[]> entries) throws IOException {
        require(!Files.exists(output, LinkOption.NOFOLLOW_LINKS), "output exists");
        require(Files.isDirectory(output.toAbsolutePath().getParent(), LinkOption.NOFOLLOW_LINKS)
                && output.toAbsolutePath().getParent().equals(output.toAbsolutePath().getParent().toRealPath()), "output parent not canonical");
        boolean complete = false;
        boolean created = false;
        Object ownedKey = null;
        try {
          final var stream = Files.newOutputStream(output, java.nio.file.StandardOpenOption.CREATE_NEW);
          created = true;
          try (stream) {
            ownedKey = Files.readAttributes(output, java.nio.file.attribute.BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).fileKey();
            require(ownedKey != null, "owned output file identity unavailable");
            try (var zip = new ZipOutputStream(stream)) {
            final var sorted = new ArrayList<>(entries.keySet());
            Collections.sort(sorted);
            for (String name : sorted) {
                safeEntry(name);
                byte[] bytes = entries.get(name);
                final var crc = new CRC32(); crc.update(bytes);
                final var entry = new ZipEntry(name);
                entry.setMethod(ZipEntry.STORED);
                entry.setTimeLocal(ZIP_EPOCH);
                entry.setSize(bytes.length); entry.setCompressedSize(bytes.length); entry.setCrc(crc.getValue());
                zip.putNextEntry(entry); zip.write(bytes); zip.closeEntry();
            }
            zip.finish();
            }
          }
          complete = true;
        } finally {
            if (!complete && created) {
                final var attributes = Files.readAttributes(output, java.nio.file.attribute.BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                require(ownedKey != null && attributes.isRegularFile() && ownedKey.equals(attributes.fileKey()),
                        "failed output cleanup identity changed; preserve unknown path");
                Files.delete(output); // exact CREATE_NEW owned file with unchanged identity only
            }
        }
    }

    static void admitMetadata(Map<String, byte[]> source) throws IOException {
        for (var item : source.entrySet()) {
            String name = item.getKey(); String upper = name.toUpperCase(java.util.Locale.ROOT);
            require(!upper.endsWith(".SF") && !upper.endsWith(".RSA") && !upper.endsWith(".DSA")
                    && !upper.endsWith(".EC") && !name.startsWith("META-INF/services/")
                    && !name.startsWith("META-INF/versions/") && !name.endsWith("module-info.class"),
                    "signed/service/module/multi-release metadata needs reassessment");
            if (name.equals("META-INF/MANIFEST.MF")) {
                final var manifest = new java.util.jar.Manifest(new java.io.ByteArrayInputStream(item.getValue()));
                final var attributes = new ArrayList<java.util.jar.Attributes>();
                attributes.add(manifest.getMainAttributes()); attributes.addAll(manifest.getEntries().values());
                for (var group : attributes) for (var key : group.keySet()) {
                    String k = key.toString().toLowerCase(java.util.Locale.ROOT);
                    require(!k.equals("sealed") && !k.contains("digest") && !k.equals("multi-release"),
                            "manifest identity/digest metadata needs reassessment");
                }
            } else if (name.endsWith(".class")) {
                final var node = new ClassNode(); new ClassReader(item.getValue()).accept(node, 0);
                require(node.attrs == null || node.attrs.isEmpty(), "unknown class attribute");
                for (var field : node.fields) require(field.attrs == null || field.attrs.isEmpty(), "unknown field attribute");
                for (var method : node.methods) require(method.attrs == null || method.attrs.isEmpty(), "unknown method/code attribute");
                require(node.module == null, "module metadata needs reassessment");
            } else if (!name.endsWith("/")) {
                String resource = new String(item.getValue(), java.nio.charset.StandardCharsets.ISO_8859_1).toLowerCase(java.util.Locale.ROOT);
                require(!resource.contains("bouncycastle"), "resource namespace needs reassessment");
            }
        }
    }

    static void transform(Path input, Path output, Map<String, String> names) throws IOException {
        final var source = readJar(input);
        admitMetadata(source);
        final var result = new LinkedHashMap<String, byte[]>();
        for (var item : source.entrySet()) {
            String name = item.getKey();
            if (name.endsWith("/")) continue; // rebuild exact necessary directory entries below
            byte[] bytes = item.getValue();
            if (name.endsWith(".class") && needsRewrite(bytes, names)) bytes = relocate(bytes, names);
            require(result.putIfAbsent(mappedEntry(name, names), bytes) == null, "output name collision");
        }
        // Keep original directories unless wholly stale under relocated packages.
        final var originalDirectories = new HashSet<String>();
        for (String name : source.keySet()) if (name.endsWith("/")) originalDirectories.add(name);
        final var directorySet = new HashSet<String>();
        for (String name : result.keySet()) {
            int slash = name.lastIndexOf('/');
            while (slash >= 0) { directorySet.add(name.substring(0, slash + 1)); slash = name.lastIndexOf('/', slash - 1); }
        }
        for (String name : originalDirectories) {
            if (!name.startsWith("org/bouncycastle/") && !name.equals("org/bouncycastle/")) directorySet.add(name);
        }
        for (String name : directorySet) require(result.putIfAbsent(name, new byte[0]) == null, "directory collision");
        writeStored(output, result);
    }

    static void rejectOldTypes(byte[] input, Map<String, String> names) throws IOException {
        final var found = mappedTypes(input, names);
        require(found.isEmpty(), "unrelocated structural types: " + found);
    }

    static void check(Path input, Path output, Map<String, String> names) throws IOException {
        final var source = readJar(input); final var target = readJar(output);
        final var expectedFiles = new HashSet<String>();
        for (var item : source.entrySet()) {
            String name = item.getKey(); if (name.endsWith("/")) continue;
            String destination = mappedEntry(name, names); expectedFiles.add(destination);
            byte[] actual = target.get(destination);
            require(actual != null, "missing output " + destination);
            if (name.endsWith(".class") && needsRewrite(item.getValue(), names)) {
                equalSemantics(item.getValue(), actual, names); rejectOldTypes(actual, names);
            }
            else require(java.util.Arrays.equals(item.getValue(), actual), "unaffected payload changed " + name);
        }
        for (String name : target.keySet()) if (!name.endsWith("/")) require(expectedFiles.contains(name), "extra output " + name);
    }

    static void require(boolean condition, String message) throws IOException { if (!condition) throw new IOException(message); }

    public static void main(String[] args) throws Exception {
        require(args.length == 4 && (args[0].equals("transform") || args[0].equals("check")),
                "usage: transform|check map.tsv input.jar output.jar");
        final var names = readMap(Path.of(args[1]));
        if (args[0].equals("transform")) transform(Path.of(args[2]), Path.of(args[3]), names);
        else check(Path.of(args[2]), Path.of(args[3]), names);
    }
}
