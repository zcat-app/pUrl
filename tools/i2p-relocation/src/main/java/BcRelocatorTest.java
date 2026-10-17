import org.objectweb.asm.Attribute;
import org.objectweb.asm.ByteVector;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Synthetic bytecode/file tests only. No defineClass/Class.forName/input-code execution. */
public final class BcRelocatorTest implements Opcodes {
    private static final String OLD = "org/bouncycastle/synthetic/A";
    private static final String HELPER = "org/bouncycastle/synthetic/B";
    private static final String BASE = "org/bouncycastle/base/Base";
    private static final String NEW = "crypto/crab/app/purl/i2pvendored/bc213/synthetic/A";
    private static final String EXTERNAL = "org/bouncycastle/jce/provider/BouncyCastleProvider";
    private static final Map<String, String> MAP = Map.of(OLD, NEW,
            HELPER, "crypto/crab/app/purl/i2pvendored/bc213/synthetic/B",
            BASE, "crypto/crab/app/purl/i2pvendored/bc213/base/Base");
    private static Path root;
    private static final List<Path> OWNED = new ArrayList<>();
    private static final List<String> PASSED = new ArrayList<>();
    private BcRelocatorTest() { }
    interface Action { void run() throws Exception; }
    static void expectFailure(Action action) throws Exception {
        try { action.run(); } catch (IOException | IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected bounded refusal");
    }
    static void test(String name, Action action) throws Exception {
        try { action.run(); } catch (Throwable problem) { throw new AssertionError("Synthetic case: " + name, problem); }
        PASSED.add(name);
    }
    static void assertThat(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    static Path own(String name) { Path p = root.resolve(name); OWNED.add(p); return p; }
    static byte[] fixture() {
        final var w = new ClassWriter(0);
        w.visit(V1_7, ACC_PUBLIC | ACC_SUPER, OLD, "<T:L" + OLD + ";>L" + BASE + ";", BASE, null);
        w.visitSource("A.java", null);
        w.visitInnerClass(HELPER, OLD, "B", ACC_STATIC);
        w.visitAnnotation("Ljava/lang/Deprecated;", true).visitEnd();
        w.visitField(ACC_PRIVATE, "peer", "L" + OLD + ";", null, null).visitEnd();
        w.visitField(ACC_PUBLIC, "external", "L" + EXTERNAL + ";", null, null).visitEnd();
        w.visitField(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "provider", "Ljava/lang/String;", null, "BC").visitEnd();
        final var method = w.visitMethod(ACC_PUBLIC | ACC_STATIC, "identity", "(L" + OLD + ";)L" + OLD + ";", null,
                new String[]{"java/io/IOException"});
        method.visitCode(); final var start = new org.objectweb.asm.Label(); final var end = new org.objectweb.asm.Label();
        method.visitLabel(start); method.visitLineNumber(7, start);
        method.visitFieldInsn(GETSTATIC, HELPER, "packageField", "I"); method.visitInsn(POP);
        method.visitLdcInsn("org.bouncycastle.jce.provider.BouncyCastleProvider"); method.visitInsn(POP);
        method.visitLdcInsn("org.bouncycastle.synthetic.A"); method.visitInsn(POP); // exact class string deliberately unchanged
        method.visitLdcInsn("BC"); method.visitInsn(POP);
        method.visitVarInsn(ALOAD, 0); method.visitJumpInsn(IFNULL, end);
        method.visitVarInsn(ALOAD, 0); method.visitFieldInsn(GETFIELD, BASE, "protectedField", "I"); method.visitInsn(POP);
        method.visitVarInsn(ALOAD, 0); method.visitTypeInsn(CHECKCAST, OLD); method.visitInsn(ARETURN);
        method.visitLabel(end); method.visitFrame(F_SAME, 0, null, 0, null);
        method.visitInsn(ACONST_NULL); method.visitInsn(ARETURN);
        method.visitLocalVariable("value", "L" + OLD + ";", "TT;", start, end, 0);
        method.visitMaxs(1, 1); method.visitEnd(); w.visitEnd(); return w.toByteArray();
    }
    static byte[] simple(String name, int access, boolean unknown) {
        final var w = new ClassWriter(0); w.visit(V1_7, access | ACC_SUPER, name, null, "java/lang/Object", null);
        w.visitField(ACC_STATIC, "packageField", "I", null, null).visitEnd();
        if (name.equals(BASE)) w.visitField(ACC_PROTECTED, "protectedField", "I", null, null).visitEnd();
        if (unknown) w.visitAttribute(new Attribute("PurlUnknown") {
            @Override protected ByteVector write(ClassWriter writer, byte[] code, int length, int maxStack, int maxLocals) {
                return new ByteVector().putInt(0x12345678);
            }
        });
        w.visitEnd(); return w.toByteArray();
    }
    static byte[] mutate(byte[] bytes, java.util.function.Consumer<ClassNode> change) {
        final var node = new ClassNode(); new ClassReader(bytes).accept(node, 0); change.accept(node);
        final var w = new ClassWriter(0); node.accept(w); return w.toByteArray();
    }
    static byte[] arrayCloneEnumFixture() {
        final var writer = new ClassWriter(0);
        writer.visit(V1_7, ACC_PUBLIC | ACC_FINAL | ACC_SUPER | ACC_ENUM, OLD,
                "Ljava/lang/Enum<L" + OLD + ";>;", "java/lang/Enum", null);
        writer.visitField(ACC_PUBLIC | ACC_STATIC | ACC_FINAL | ACC_ENUM, "VALUE", "L" + OLD + ";", null, null).visitEnd();
        writer.visitField(ACC_PRIVATE | ACC_STATIC | ACC_FINAL | ACC_SYNTHETIC, "$VALUES", "[L" + OLD + ";", null, null).visitEnd();
        final var constructor = writer.visitMethod(ACC_PRIVATE, "<init>", "(Ljava/lang/String;I)V", null, null);
        constructor.visitCode(); constructor.visitVarInsn(ALOAD, 0); constructor.visitVarInsn(ALOAD, 1);
        constructor.visitVarInsn(ILOAD, 2); constructor.visitMethodInsn(INVOKESPECIAL, "java/lang/Enum", "<init>", "(Ljava/lang/String;I)V", false);
        constructor.visitInsn(RETURN); constructor.visitMaxs(3, 3); constructor.visitEnd();
        final var values = writer.visitMethod(ACC_PUBLIC | ACC_STATIC, "values", "()[L" + OLD + ";", null, null);
        values.visitCode(); values.visitFieldInsn(GETSTATIC, OLD, "$VALUES", "[L" + OLD + ";");
        values.visitMethodInsn(INVOKEVIRTUAL, "[L" + OLD + ";", "clone", "()Ljava/lang/Object;", false);
        values.visitTypeInsn(CHECKCAST, "[L" + OLD + ";"); values.visitInsn(ARETURN); values.visitMaxs(1, 0); values.visitEnd();
        final var initial = writer.visitMethod(ACC_STATIC, "<clinit>", "()V", null, null);
        initial.visitCode(); initial.visitTypeInsn(Opcodes.NEW, OLD); initial.visitInsn(DUP);
        initial.visitLdcInsn("VALUE"); initial.visitInsn(ICONST_0);
        initial.visitMethodInsn(INVOKESPECIAL, OLD, "<init>", "(Ljava/lang/String;I)V", false);
        initial.visitFieldInsn(PUTSTATIC, OLD, "VALUE", "L" + OLD + ";");
        initial.visitInsn(ICONST_1); initial.visitTypeInsn(ANEWARRAY, OLD); initial.visitInsn(DUP); initial.visitInsn(ICONST_0);
        initial.visitFieldInsn(GETSTATIC, OLD, "VALUE", "L" + OLD + ";"); initial.visitInsn(AASTORE);
        initial.visitFieldInsn(PUTSTATIC, OLD, "$VALUES", "[L" + OLD + ";");
        initial.visitInsn(RETURN); initial.visitMaxs(4, 0); initial.visitEnd(); writer.visitEnd(); return writer.toByteArray();
    }
    static MethodInsnNode arrayCloneCall(ClassNode node) {
        MethodInsnNode found = null;
        for (var method : node.methods) if (method.name.equals("values")) {
            for (var instruction : method.instructions) if (instruction instanceof MethodInsnNode) {
                assertThat(found == null, "duplicate fixture clone call"); found = (MethodInsnNode) instruction;
            }
        }
        assertThat(found != null && found.getOpcode() == INVOKEVIRTUAL && found.name.equals("clone"), "actual fixture clone invocation");
        return found;
    }
    static byte[] literalOnly() {
        final var writer = new ClassWriter(0);
        writer.visit(V1_7, ACC_PUBLIC | ACC_SUPER, "net/purl/synthetic/LiteralOnly", null, "java/lang/Object", null);
        writer.visitField(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "literal", "Ljava/lang/String;", null, OLD).visitEnd();
        writer.visitEnd(); return writer.toByteArray();
    }
    static Map<String, byte[]> source() {
        final var entries = new LinkedHashMap<String, byte[]>();
        entries.put(OLD + ".class", fixture()); entries.put(HELPER + ".class", simple(HELPER, 0, false));
        entries.put(BASE + ".class", simple(BASE, ACC_PUBLIC, false));
        entries.put("net/purl/synthetic/LiteralOnly.class", literalOnly());
        entries.put("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nBaseRevision: synthetic\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        entries.put("owned/resource.txt", "resource payload\n".getBytes(StandardCharsets.UTF_8)); return entries;
    }
    static Path jar(String name, Map<String, byte[]> entries) throws Exception {
        Path path = own(name); BcRelocator.writeStored(path, entries); return path;
    }
    static void checkMutation(String name, java.util.function.Consumer<ClassNode> mutation) throws Exception {
        byte[] original = fixture(); byte[] derived = BcRelocator.relocate(original, MAP);
        expectFailure(() -> BcRelocator.equalSemantics(original, mutate(derived, mutation), MAP));
    }
    static void assertStoredEnvelope(Path path, Map<String, byte[]> expected) throws Exception {
        assertThat(Files.size(path) <= 4096, "owned envelope fixture bound");
        byte[] body = Files.readAllBytes(path);
        final var raw = java.nio.ByteBuffer.wrap(body).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        final var sorted = new ArrayList<>(expected.keySet()); Collections.sort(sorted);
        try (var zip = new java.util.zip.ZipFile(path.toFile())) {
            assertThat(zip.getComment() == null || zip.getComment().isEmpty(), "archive comment");
            final var entries = zip.entries();
            for (String name : sorted) {
                assertThat(entries.hasMoreElements(), "missing central entry"); final var entry = entries.nextElement();
                assertThat(entry.getName().equals(name) && entry.getMethod() == ZipEntry.STORED, "central order/method");
                assertThat(entry.getTimeLocal().equals(java.time.LocalDateTime.of(1980, 1, 2, 0, 0)), "central DOS date");
                assertThat(entry.getExtra() == null || entry.getExtra().length == 0, "central generated extra");
                assertThat(entry.getComment() == null || entry.getComment().isEmpty(), "entry comment");
                byte[] payload = expected.get(name); final var crc = new java.util.zip.CRC32(); crc.update(payload);
                assertThat(entry.getSize() == payload.length && entry.getCompressedSize() == payload.length
                        && entry.getCrc() == crc.getValue(), "central size/CRC");
                try (var stream = zip.getInputStream(entry)) {
                    assertThat(Arrays.equals(stream.readNBytes(4097), payload), "wire ZIP payload");
                }
            }
            assertThat(!entries.hasMoreElements(), "extra central entry");
        }
        int cursor = 0;
        for (String name : sorted) {
            assertThat(cursor + 30 <= body.length && raw.getInt(cursor) == 0x04034b50, "local header");
            int flags = Short.toUnsignedInt(raw.getShort(cursor + 6));
            int nameSize = Short.toUnsignedInt(raw.getShort(cursor + 26));
            int extraSize = Short.toUnsignedInt(raw.getShort(cursor + 28));
            int payloadSize = raw.getInt(cursor + 18);
            assertThat((flags & 8) == 0 && Short.toUnsignedInt(raw.getShort(cursor + 8)) == ZipEntry.STORED, "local descriptor/method");
            assertThat(Short.toUnsignedInt(raw.getShort(cursor + 10)) == 0
                    && Short.toUnsignedInt(raw.getShort(cursor + 12)) == 0x22, "local Jan2 DOS date/time");
            assertThat(extraSize == 0, "local generated extra");
            byte[] payload = expected.get(name); final var crc = new java.util.zip.CRC32(); crc.update(payload);
            assertThat(nameSize >= 0 && payloadSize == payload.length && raw.getInt(cursor + 22) == payload.length
                    && Integer.toUnsignedLong(raw.getInt(cursor + 14)) == crc.getValue()
                    && cursor + 30 + nameSize + extraSize + payloadSize <= body.length, "local bounds/size/CRC");
            String actualName = new String(body, cursor + 30, nameSize, StandardCharsets.UTF_8);
            assertThat(actualName.equals(name), "local name");
            cursor += 30 + nameSize + extraSize + payloadSize;
        }
        assertThat(cursor + 4 <= body.length && raw.getInt(cursor) == 0x02014b50, "central follows local payloads");
    }

    public static void main(String[] args) throws Throwable {
        if (args.length != 1) throw new IllegalArgumentException("one fresh test parent required");
        Path parent = Path.of(args[0]).toRealPath(); root = Files.createDirectory(parent.resolve("synthetic-files"));
        Throwable primaryFailure = null;
        try {
            test("exactTypesAndMetadata", () -> {
                byte[] original = fixture(), changed = BcRelocator.relocate(original, MAP);
                assertThat(new ClassReader(changed).getClassName().equals(NEW), "declaration not moved");
                BcRelocator.equalSemantics(original, changed, MAP); BcRelocator.rejectOldTypes(changed, MAP);
                ClassNode node = new ClassNode(); new ClassReader(changed).accept(node, 0);
                assertThat(node.fields.get(1).desc.equals("L" + EXTERNAL + ";"), "absent full-provider type over-relocated");
                assertThat(node.fields.get(0).access == ACC_PRIVATE, "private access changed");
                assertThat(node.superName.equals(MAP.get(BASE)), "protected package ancestor not mapped");
            });
            test("providerAndReflectiveStringsUnchanged", () -> {
                String trace = BcRelocator.canonical(BcRelocator.relocate(fixture(), MAP), Collections.emptyMap());
                assertThat(!BcRelocator.needsRewrite(literalOnly(), MAP), "literal-only caller selected for rewriting");
                assertThat(trace.contains("org.bouncycastle.jce.provider.BouncyCastleProvider")
                        && trace.contains("org.bouncycastle.synthetic.A") && trace.contains("\"BC\""), "string rewrite");
            });
            test("underRelocationRejected", () -> expectFailure(() -> BcRelocator.rejectOldTypes(fixture(), MAP)));
            test("unknownExternalOverRelocationRejected", () -> checkMutation("external", node -> node.fields.get(1).desc = "Lwrong/Provider;"));
            test("instructionMutationRejected", () -> checkMutation("instruction", node -> {
                for (var insn : node.methods.get(0).instructions) if (insn.getOpcode() == CHECKCAST) {
                    ((TypeInsnNode) insn).desc = "java/lang/Object"; break;
                }
            }));
            test("accessMutationRejected", () -> checkMutation("access", node -> node.fields.get(0).access = ACC_PUBLIC));
            test("stringMutationRejected", () -> checkMutation("string", node -> {
                for (var insn : node.methods.get(0).instructions) if (insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst.equals("BC")) {
                    ((LdcInsnNode) insn).cst = "PURL_BC"; break;
                }
            }));
            test("frameMutationRejected", () -> checkMutation("frame", node -> {
                for (var insn : node.methods.get(0).instructions) if (insn instanceof org.objectweb.asm.tree.FrameNode) {
                    ((org.objectweb.asm.tree.FrameNode) insn).type = F_SAME1;
                    ((org.objectweb.asm.tree.FrameNode) insn).stack = new ArrayList<>(List.of("java/lang/Object")); break;
                }
            }));
            test("deterministicStoredOwnedJars", () -> {
                Path input = jar("valid.jar", source()), first = own("first.jar"), second = own("second.jar");
                BcRelocator.transform(input, first, MAP); BcRelocator.transform(input, second, MAP);
                BcRelocator.check(input, first, MAP); BcRelocator.check(input, second, MAP);
                assertThat(Arrays.equals(Files.readAllBytes(first), Files.readAllBytes(second)), "ZIP nondeterminism");
                Map<String, byte[]> contents = BcRelocator.readJar(first);
                assertThat(Arrays.equals(contents.get("owned/resource.txt"), source().get("owned/resource.txt")), "resource bytes changed");
            });
            test("storedEnvelopeHasNoExtrasAcrossTimeZones", () -> {
                final var originalZone = java.util.TimeZone.getDefault();
                final var fixtureEntries = Map.of("owned/", new byte[0], "owned/empty", new byte[0], "owned/value", new byte[]{3, 7, 11});
                byte[] reference = null;
                try {
                    String[] zones = {"UTC", "Europe/Prague", "America/Los_Angeles"};
                    for (int index = 0; index < zones.length; index++) {
                        final var zone = java.util.TimeZone.getTimeZone(zones[index]);
                        assertThat(zone.getID().equals(zones[index]), "host timezone fixture unavailable");
                        java.util.TimeZone.setDefault(zone);
                        Path output = own("envelope-zone-" + index + ".jar");
                        BcRelocator.writeStored(output, fixtureEntries); assertStoredEnvelope(output, fixtureEntries);
                        byte[] actual = Files.readAllBytes(output);
                        if (reference == null) reference = actual;
                        else assertThat(Arrays.equals(reference, actual), "timezone-dependent complete ZIP bytes");
                    }
                } finally { java.util.TimeZone.setDefault(originalZone); }
            });
            test("existingBorrowedOutputPreserved", () -> {
                Path input = jar("borrow-input.jar", source()), output = own("borrow-output.jar");
                byte[] sentinel = new byte[]{3, 7, 11}; Files.write(output, sentinel);
                expectFailure(() -> BcRelocator.transform(input, output, MAP));
                assertThat(Arrays.equals(Files.readAllBytes(output), sentinel), "borrowed output changed/deleted");
                Path partial = own("partial-output.jar");
                expectFailure(() -> BcRelocator.writeStored(partial, Map.of("../escape", new byte[]{1})));
                assertThat(!Files.exists(partial), "failed owned output not cleaned");
                Path replaced = own("replaced-output.jar"), backup = own("original-output-inode.jar");
                final var swapping = new LinkedHashMap<String, byte[]>() {
                    private static final long serialVersionUID = 1L;
                    @Override public byte[] get(Object key) {
                        try {
                            Files.move(replaced, backup); Files.write(replaced, sentinel);
                        } catch (IOException failure) { throw new java.io.UncheckedIOException(failure); }
                        throw new IllegalArgumentException("controlled output-identity replacement");
                    }
                };
                swapping.put("owned/resource", new byte[]{1});
                expectFailure(() -> BcRelocator.writeStored(replaced, swapping));
                assertThat(Arrays.equals(Files.readAllBytes(replaced), sentinel) && Files.exists(backup),
                        "changed cleanup identity followed/deleted");

            });
            test("symlinkInputAndParentRefused", () -> {
                Path input = jar("link-source.jar", source()), alias = own("input-alias.jar"); Files.createSymbolicLink(alias, input);
                expectFailure(() -> BcRelocator.transform(alias, own("link-output.jar"), MAP));
                assertThat(Files.isRegularFile(input), "borrowed alias target deleted");
                Path directory = own("actual-directory"); Files.createDirectory(directory);
                Path parentAlias = own("parent-alias"); Files.createSymbolicLink(parentAlias, directory);
                expectFailure(() -> BcRelocator.transform(input, parentAlias.resolve("unsafe.jar"), MAP));
                assertThat(!Files.exists(directory.resolve("unsafe.jar")), "followed alias parent");
            });
            test("outputClassCollisionRefused", () -> {
                Map<String, byte[]> entries = source(); entries.put(NEW + ".class", simple(NEW, ACC_PUBLIC, false));
                Path input = jar("collision.jar", entries), output = own("collision-output.jar");
                expectFailure(() -> BcRelocator.transform(input, output, MAP)); assertThat(!Files.exists(output), "partial collision output");
            });
            test("unsafeZipPathRefused", () -> {
                Path input = own("unsafe.zip");
                try (var zip = new ZipOutputStream(Files.newOutputStream(input))) {
                    zip.putNextEntry(new ZipEntry("../borrowed")); zip.write(1); zip.closeEntry();
                }
                expectFailure(() -> BcRelocator.readJar(input));
            });
            test("unknownAttributeRefused", () -> {
                var entries = source(); entries.put(OLD + ".class", simple(OLD, ACC_PUBLIC, true));
                Path input = jar("attribute.jar", entries), output = own("attribute-output.jar");
                expectFailure(() -> BcRelocator.transform(input, output, MAP)); assertThat(!Files.exists(output), "unknown attribute output");
            });
            test("signedServiceModuleAndResourceMetadataRefused", () -> {
                String[] names = {"META-INF/X.SF", "META-INF/X.RSA", "META-INF/services/java.security.Provider", "META-INF/versions/9/X.class", "module-info.class", "owned/namespace.txt"};
                for (int i = 0; i < names.length; i++) {
                    var entries = source(); entries.put(names[i], "org.bouncycastle.synthetic.A".getBytes(StandardCharsets.UTF_8));
                    Path input = jar("metadata-" + i + ".jar", entries), output = own("metadata-output-" + i + ".jar");
                    expectFailure(() -> BcRelocator.transform(input, output, MAP)); assertThat(!Files.exists(output), "metadata output");
                }
                var entries = source(); entries.put("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nSealed: true\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                expectFailure(() -> BcRelocator.transform(jar("sealed.jar", entries), own("sealed-output.jar"), MAP));
            });
            test("underRelocatedJarRejected", () -> {
                Path input = jar("under-input.jar", source()), output = own("under-output.jar");
                BcRelocator.transform(input, output, MAP);
                var entries = BcRelocator.readJar(output); entries.put(NEW + ".class", fixture());
                Path corrupt = jar("under-corrupt.jar", entries); expectFailure(() -> BcRelocator.check(input, corrupt, MAP));
            });
            test("arrayCloneMemberOwnerNormalization", () -> {
                byte[] original = arrayCloneEnumFixture(), derived = BcRelocator.relocate(original, MAP);
                BcRelocator.equalSemantics(original, derived, MAP); BcRelocator.rejectOldTypes(derived, MAP);
                final var node = new ClassNode(); new ClassReader(derived).accept(node, 0);
                final var call = arrayCloneCall(node);
                assertThat(call.owner.equals("[L" + NEW + ";") && call.desc.equals("()Ljava/lang/Object;") && !call.itf,
                        "array clone owner/name/descriptor changed");
                Path input = jar("array-input.jar", Map.of(OLD + ".class", original));
                Path output = own("array-good.jar"); BcRelocator.transform(input, output, MAP); BcRelocator.check(input, output, MAP);
                for (String kind : new String[]{"wrong_owner", "unrelocated_owner", "wrong_member", "wrong_descriptor", "lost_edge", "duplicated_edge"}) {
                    try {
                        byte[] altered = mutate(derived, changed -> {
                            final var clone = arrayCloneCall(changed);
                            if (kind.equals("wrong_owner")) clone.owner = "[Lwrong/Other;";
                            else if (kind.equals("unrelocated_owner")) clone.owner = "[L" + OLD + ";";
                            else if (kind.equals("wrong_member")) clone.name = "wrongClone";
                            else if (kind.equals("wrong_descriptor")) clone.desc = "()Ljava/lang/String;";
                            else for (var method : changed.methods) if (method.name.equals("values")) {
                                if (kind.equals("lost_edge")) {
                                    method.instructions.insertBefore(clone, new InsnNode(POP));
                                    method.instructions.set(clone, new InsnNode(ACONST_NULL));
                                } else {
                                    method.instructions.insertBefore(clone, new InsnNode(DUP));
                                    method.instructions.insertBefore(clone, new MethodInsnNode(INVOKEVIRTUAL, clone.owner, clone.name, clone.desc, false));
                                    method.instructions.insertBefore(clone, new InsnNode(POP)); method.maxStack = 2;
                                }
                            }
                        });
                        if (kind.equals("unrelocated_owner")) {
                            // Inverse equality intentionally accepts an already-original type;
                            // the separate production old-type guard must refuse that Code owner.
                            BcRelocator.equalSemantics(original, altered, MAP);
                            expectFailure(() -> BcRelocator.rejectOldTypes(altered, MAP));
                        } else {
                            expectFailure(() -> BcRelocator.equalSemantics(original, altered, MAP));
                        }
                        Path corrupt = jar("array-" + kind + ".jar", Map.of(NEW + ".class", altered));
                        expectFailure(() -> BcRelocator.check(input, corrupt, MAP));
                    } catch (Throwable problem) {
                        throw new AssertionError("Array clone negative: " + kind, problem);
                    }
                }
            });
            assertThat(PASSED.size() == 18, "exact synthetic method count");
            // Preserve a bounded synthetic corpus for the independent Python checker (never loaded).
            final var corpus = Files.createDirectory(parent.resolve("checker-fixtures"));
            Files.copy(root.resolve("valid.jar"), corpus.resolve("input.jar"));
            Files.copy(root.resolve("first.jar"), corpus.resolve("good.jar"));
            Files.copy(root.resolve("array-input.jar"), corpus.resolve("array-input.jar"));
            Files.copy(root.resolve("array-good.jar"), corpus.resolve("array-good.jar"));
            final var good = BcRelocator.readJar(corpus.resolve("good.jar"));
            for (String kind : new String[]{"under", "over", "access", "string", "member"}) {
                final var entries = new LinkedHashMap<>(good);
                byte[] altered = kind.equals("under") ? fixture() : mutate(good.get(NEW + ".class"), node -> {
                    if (kind.equals("over")) node.fields.get(1).desc = "Lwrong/Provider;";
                    if (kind.equals("access")) node.fields.get(0).access = ACC_PUBLIC;
                    if (kind.equals("string")) node.fields.get(2).value = "WRONG_BC";
                    if (kind.equals("member")) for (var insn : node.methods.get(0).instructions)
                        if (insn instanceof FieldInsnNode && ((FieldInsnNode) insn).name.equals("packageField")) {
                            ((FieldInsnNode) insn).name = "wrongField"; break;
                        }
                });
                entries.put(NEW + ".class", altered); BcRelocator.writeStored(corpus.resolve(kind + ".jar"), entries);
            }

            Files.writeString(parent.resolve("synthetic-result.json"), "{\"passed\":18,\"names\":[\"" + String.join("\",\"", PASSED) + "\"],\"inputClassExecution\":false}\n", StandardCharsets.UTF_8);
        } catch (Throwable problem) {
            primaryFailure = problem; throw problem;
        } finally {
            // Known minted paths only. A symlink is deleted as a link, never traversed.
            Collections.reverse(OWNED);
            IOException cleanupFailure = null;
            for (Path path : OWNED) {
                try { Files.deleteIfExists(path); } catch (IOException problem) {
                    if (cleanupFailure == null) cleanupFailure = problem; else cleanupFailure.addSuppressed(problem);
                }
            }
            try { Files.delete(root); } catch (IOException problem) {
                if (cleanupFailure == null) cleanupFailure = problem; else cleanupFailure.addSuppressed(problem);
            }
            if (cleanupFailure != null) {
                if (primaryFailure != null) primaryFailure.addSuppressed(cleanupFailure); else throw cleanupFailure;
            } // unexpected entries fail and preserve evidence; never recursively sweep
        }
    }
}
