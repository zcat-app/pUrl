package crypto.crab.app.purl.model;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.CRC32;

import static org.junit.Assert.*;

public class SelectedPostCodecTest {
    @Test public void independentWireRetainsOrderedRecordsAndExactMetadata() throws Exception {
        final var source = "HTTPS://bücher.example:00443/a%2fb?q=x#fragment";
        final var png = image(2, 1, 6, new byte[]{1, 2, 3});
        final var wire = wire(utf8(source), utf8("unverified\n作者"), utf8("no date inference"),
                textBytes(utf8("first\t😀")), imageBytes(2, 1, png), textBytes(utf8("last")));
        final var result = SelectedPostCodec.decode(wire);
        assertEquals(source, result.getSource());
        assertEquals("unverified\n作者", result.getAuthor());
        assertEquals("no date inference", result.getDate());
        assertEquals(3, result.getRecords().size());
        assertEquals("first\t😀", result.getRecords().get(0).getText());
        assertFalse(result.getRecords().get(1).isText());
        assertEquals(2, result.getRecords().get(1).getWidth());
        assertEquals(1, result.getRecords().get(1).getHeight());
        assertArrayEquals(png, result.getRecords().get(1).getPngBytes());
        assertEquals("last", result.getRecords().get(2).getText());
        assertArrayEquals(wire, result.getWireBytes());
        final var sender = SelectedPostCodec.create(source, result.getAuthor(), result.getDate(),
                Arrays.asList(SelectedPostCodec.text("first\t😀"), SelectedPostCodec.png(2, 1, png),
                        SelectedPostCodec.text("last")));
        assertArrayEquals(wire, sender.getWireBytes());
    }

    @Test public void inertDescriptionPreservesEveryRecordWithoutExposingCompressedRaster() throws Exception {
        final var wire=SelectedPostCodec.create("https://example.invalid/","unverified","sender date",List.of(
            SelectedPostCodec.text("full first 😀"),SelectedPostCodec.png(2,1,image(2,1,6,new byte[]{1,2,3})),
            SelectedPostCodec.text("full last"))).getWireBytes();
        final var d=SelectedPostCodec.describeOwned(wire);
        assertEquals("https://example.invalid/",d.source());assertEquals("unverified",d.author());assertEquals("sender date",d.date());
        assertEquals(3,d.records().size());assertEquals("full first 😀",d.records().get(0).text());
        assertNull(d.records().get(1).text());assertEquals(2,d.records().get(1).width());assertEquals(1,d.records().get(1).height());
        assertEquals("full last",d.records().get(2).text());
        assertThrows(UnsupportedOperationException.class,()->d.records().clear());
        Arrays.fill(wire,(byte)0);assertEquals("full first 😀",d.records().get(0).text());
    }
    @Test public void inertDescriptionValidatesTheWholePackageIncludingUnshownTail() throws Exception {
        final var wire=SelectedPostCodec.create("","","",List.of(SelectedPostCodec.text("first"),SelectedPostCodec.text("last"))).getWireBytes();
        for(int i=0;i<wire.length;i++) {
            final var truncated=Arrays.copyOf(wire,i);
            assertThrows(IllegalArgumentException.class,()->SelectedPostCodec.describeOwned(truncated));
        }
        final var trailing=Arrays.copyOf(wire,wire.length+1);
        assertThrows(IllegalArgumentException.class,()->SelectedPostCodec.describeOwned(trailing));
    }

    @Test public void boundedStreamingFramingMatchesIndependentWireAndFullValidationRemainsRequired() throws Exception {
        final var png=image(2,1,6,new byte[]{1,2,3});final var output=new ByteArrayOutputStream();
        output.write(SelectedPostCodec.frameHeader("https://example.invalid/","author","date",3));
        output.write(SelectedPostCodec.frameText("first 😀"));output.write(SelectedPostCodec.framePng(2,1,png.length));
        output.write(png);output.write(SelectedPostCodec.frameText("last"));
        assertArrayEquals(wire(utf8("https://example.invalid/"),utf8("author"),utf8("date"),
            textBytes(utf8("first 😀")),imageBytes(2,1,png),textBytes(utf8("last"))),output.toByteArray());
        assertEquals(3,SelectedPostCodec.describeOwned(output.toByteArray()).records().size());
        assertThrows(IllegalArgumentException.class,()->SelectedPostCodec.frameHeader("https://u:p@example.invalid/","","",1));
        assertThrows(IllegalArgumentException.class,()->SelectedPostCodec.frameHeader("","","",65));
        assertThrows(IllegalArgumentException.class,()->SelectedPostCodec.frameText(""));
        assertThrows(IllegalArgumentException.class,()->SelectedPostCodec.framePng(4096,4096,1));
        final var partial=SelectedPostCodec.frameHeader("","","",1);
        assertThrows(IllegalArgumentException.class,()->SelectedPostCodec.describeOwned(partial));
    }

    @Test public void independentLiteralMagicHasNoTerminator() throws Exception {
        // Literal wire fixture: eight magic bytes, four u16s, three empty u32s, one text record.
        final byte[] known = {80, 85, 82, 76, 80, 79, 83, 84, 0, 1, 0, 0, 0, 1, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 1, 88};
        assertEquals("X", SelectedPostCodec.decode(known).getRecords().get(0).getText());
        assertArrayEquals(known, SelectedPostCodec.create("", "", "",
                Collections.singletonList(SelectedPostCodec.text("X"))).getWireBytes());
        final var terminated = new byte[known.length + 1];
        System.arraycopy(known, 0, terminated, 0, 8);
        System.arraycopy(known, 8, terminated, 9, known.length - 8);
        rejects(terminated);
        final var missingT = new byte[known.length - 1];
        System.arraycopy(known, 0, missingT, 0, 7);
        System.arraycopy(known, 8, missingT, 7, known.length - 8);
        rejects(missingT);
    }

    @Test public void unsignedLengthsTruncationAndUnknownFieldsRejectWholeReceipt() throws Exception {
        final var valid = wire(new byte[0], new byte[0], new byte[0], textBytes(utf8("x")));
        for (int length = 0; length < valid.length; length++) rejects(Arrays.copyOf(valid, length));
        for (final int offset : new int[]{0, 7, 8, 9, 10, 11, 14, 15, 28, 29, 30, 31}) {
            final var altered = valid.clone();
            altered[offset] ^= 0x40;
            rejects(altered);
        }
        for (final int lengthOffset : new int[]{16, 20, 24, 32}) {
            final var altered = valid.clone();
            Arrays.fill(altered, lengthOffset, lengthOffset + 4, (byte) 0xFF);
            rejects(altered);
            altered[lengthOffset] = (byte) 0x80;
            rejects(altered);
        }
        final var unsignedCount = valid.clone();
        unsignedCount[12] = (byte) 0xFF;
        unsignedCount[13] = (byte) 0xFF;
        rejects(unsignedCount);
        final var noText = valid.clone();
        Arrays.fill(noText, 32, 36, (byte) 0);
        rejects(noText);
        rejects(Arrays.copyOf(valid, valid.length + 1));
        rejects(wire(new byte[0], new byte[0], new byte[0]));
        rejects(null);
        invalid(() -> SelectedPostCodec.text(null));
        invalid(() -> SelectedPostCodec.png(1, 1, null));
        invalid(() -> SelectedPostCodec.create(null, "", "", Collections.singletonList(SelectedPostCodec.text("x"))));
    }

    @Test public void receiverRejectsMalformedUtf8InEveryStringField() throws Exception {
        final byte[][] malformed = {{(byte) 0x80}, {(byte) 0xC0, (byte) 0xAF},
                {(byte) 0xE0, (byte) 0x80, (byte) 0x80},
                {(byte) 0xF0, (byte) 0x80, (byte) 0x80, (byte) 0x80},
                {(byte) 0xED, (byte) 0xA0, (byte) 0x80},
                {(byte) 0xF4, (byte) 0x90, (byte) 0x80, (byte) 0x80},
                {(byte) 0xF5, (byte) 0x80, (byte) 0x80, (byte) 0x80},
                {(byte) 0xC2}, {(byte) 0xE2, (byte) 0x82}};
        for (final var bytes : malformed) {
            rejects(wire(bytes, new byte[0], new byte[0], textBytes(utf8("x"))));
            rejects(wire(new byte[0], bytes, new byte[0], textBytes(utf8("x"))));
            rejects(wire(new byte[0], new byte[0], bytes, textBytes(utf8("x"))));
            rejects(wire(new byte[0], new byte[0], new byte[0], textBytes(bytes)));
        }
    }

    @Test public void controlsAndBidiRejectButBoundaryCharactersRemainLiteral() throws Exception {
        for (int codePoint = 0; codePoint <= 0x9F; codePoint++) {
            if (Character.getType(codePoint) != Character.CONTROL || codePoint == '\n' || codePoint == '\t') continue;
            rejects(wire(new byte[0], utf8(Character.toString((char) codePoint)), new byte[0], textBytes(utf8("x"))));
            rejects(wire(new byte[0], new byte[0], utf8(Character.toString((char) codePoint)), textBytes(utf8("x"))));
            rejects(wire(utf8("https://example.test/" + Character.toString((char) codePoint)),
                    new byte[0], new byte[0], textBytes(utf8("x"))));
            rejects(wire(new byte[0], new byte[0], new byte[0], textBytes(utf8(Character.toString((char) codePoint)))));
        }
        for (final int codePoint : new int[]{0x202A, 0x202B, 0x202C, 0x202D, 0x202E,
                0x2066, 0x2067, 0x2068, 0x2069}) {
            final var bytes = utf8(Character.toString((char) codePoint));
            rejects(wire(new byte[0], new byte[0], bytes, textBytes(utf8("x"))));
            rejects(wire(new byte[0], bytes, new byte[0], textBytes(utf8("x"))));
            rejects(wire(utf8("https://example.test/" + Character.toString((char) codePoint)),
                    new byte[0], new byte[0], textBytes(utf8("x"))));
            rejects(wire(new byte[0], new byte[0], new byte[0], textBytes(bytes)));
        }
        final var preserved = "\n\t\\u202e\u2029\u202f\u2065\u206a😀";
        final var valid = wire(new byte[0], utf8(preserved), utf8(preserved), textBytes(utf8(preserved)));
        final var result = SelectedPostCodec.decode(valid);
        assertEquals(preserved, result.getAuthor());
        assertEquals(preserved, result.getRecords().get(0).getText());
        assertArrayEquals(valid, result.getWireBytes());
        rejects(wire(new byte[0], new byte[0], new byte[0], textBytes(utf8("a\r\nb"))));
    }

    @Test public void senderNormalizationIsExplicitAndDoesNotRepairReceivedBytes() throws Exception {
        final var original = "a\r\nb\rc\u202a\u202e\u2066\u2069😀";
        final var normalized = SelectedPostCodec.normalizeSenderText(original);
        assertTrue(normalized.isChanged());
        assertEquals("a\nb\nc\\u202a\\u202e\\u2066\\u2069😀", normalized.getText());
        assertFalse(SelectedPostCodec.normalizeSenderText(normalized.getText()).isChanged());
        assertEquals(normalized.getText(), SelectedPostCodec.text(normalized.getText()).getText());
        rejects(wire(new byte[0], new byte[0], new byte[0], textBytes(utf8(original))));
        invalid(() -> SelectedPostCodec.text(original));
        invalid(() -> SelectedPostCodec.text("\uD800"));
        invalid(() -> SelectedPostCodec.text("\uDC00"));
        invalid(() -> SelectedPostCodec.normalizeSenderText("\uD800"));
        invalid(() -> SelectedPostCodec.normalizeSenderText("\u0000"));
        for (final int codePoint : new int[]{0x202A, 0x202B, 0x202C, 0x202D, 0x202E,
                0x2066, 0x2067, 0x2068, 0x2069}) {
            assertEquals("\\u" + Integer.toHexString(codePoint), SelectedPostCodec.normalizeSenderText(
                    Character.toString((char) codePoint)).getText());
        }
    }

    @Test public void sourceIsInertHttpMetadataWithCredentialsAndMalformedHostsRefused() throws Exception {
        for (final var source : new String[]{"https://example.test/path?q=%0A", "HTTP://example.test./",
                "https://bücher.example/", "http://127.0.0.1:0/", "https://[::1]:65535/",
                "http://test.onion/", "https://test.i2p/"}) {
            assertEquals(source, SelectedPostCodec.decode(wire(utf8(source), new byte[0], new byte[0],
                    textBytes(utf8("x")))).getSource());
        }
        for (final var source : new String[]{"http://user:password@example.test/", "http://@example.test/",
                "http://%75ser@example.test/", "http://user%40example.test/", "http://%40example.test/",
                "http:///path", "http:/path", "http://", "https:path", "ftp://example.test/",
                "//example.test/", "http://example.test:/", "http://example.test:65536/",
                "http://example.test:99999999999999999/", "http://example.test:-1/",
                "http://example.test:abc/", "http://example.test:1:2/", "http://[invalid]/",
                "http://a b/", "http://example.test/\t", "http://example.test/\n",
                "http://example.test/\u00a0", "http://-bad.example/", "http://bad_.example/",
                "http://256.1.1.1/", "http://127.1/", "http://a..example/", "http://%65xample.test/"}) {
            rejects(wire(utf8(source), new byte[0], new byte[0], textBytes(utf8("x"))));
            invalid(() -> SelectedPostCodec.create(source, "", "", Collections.singletonList(SelectedPostCodec.text("x"))));
        }
    }

    @Test public void metadataAndTextByteLimitsDoNotSplitUnicodeOrTruncate() throws Exception {
        final var source = "http://example.test/" + "x".repeat(2048 - 20);
        assertEquals(2048, utf8(source).length);
        final var author = "😀".repeat(256);
        final var date = "é".repeat(64);
        final var text = "😀".repeat(8192);
        assertEquals(text, SelectedPostCodec.decode(wire(utf8(source), utf8(author), utf8(date),
                textBytes(utf8(text)))).getRecords().get(0).getText());
        rejects(wire(utf8(source + "x"), new byte[0], new byte[0], textBytes(utf8("x"))));
        rejects(wire(new byte[0], utf8(author + "x"), new byte[0], textBytes(utf8("x"))));
        rejects(wire(new byte[0], new byte[0], utf8(date + "x"), textBytes(utf8("x"))));
        rejects(wire(new byte[0], new byte[0], new byte[0], textBytes(utf8(text + "x"))));
        invalid(() -> SelectedPostCodec.text(text + "x"));
        invalid(() -> SelectedPostCodec.text(""));
        invalid(() -> SelectedPostCodec.create("", "", "", Collections.emptyList()));
    }

    @Test public void recordAndTextAggregateLimitsApplyAcrossOrderedRecords() throws Exception {
        final var records = new ArrayList<byte[]>();
        for (int i = 0; i < 64; i++) records.add(textBytes(utf8("x")));
        assertEquals(64, decodeRecords(records).getRecords().size());
        records.add(textBytes(utf8("x")));
        rejects(wire(new byte[0], new byte[0], new byte[0], records.toArray(new byte[0][])));
        final var sender = new ArrayList<SelectedPostCodec.Record>();
        for (int i = 0; i < 65; i++) sender.add(SelectedPostCodec.text("x"));
        invalid(() -> SelectedPostCodec.create("", "", "", sender));
        records.clear();
        sender.clear();
        for (int i = 0; i < 8; i++) {
            records.add(textBytes(utf8("x".repeat(32768))));
            sender.add(SelectedPostCodec.text("x".repeat(32768)));
        }
        assertEquals(8, decodeRecords(records).getRecords().size());
        SelectedPostCodec.create("", "", "", sender);
        records.add(textBytes(utf8("x")));
        sender.add(SelectedPostCodec.text("x"));
        rejects(wire(new byte[0], new byte[0], new byte[0], records.toArray(new byte[0][])));
        invalid(() -> SelectedPostCodec.create("", "", "", sender));
    }

    @Test public void imageCountsDimensionsAndAggregatePixelsAreBoundedBeforeDecode() throws Exception {
        final var tiny = image(1, 1, 2, new byte[]{0});
        final var records = new ArrayList<byte[]>();
        for (int i = 0; i < 8; i++) records.add(imageBytes(1, 1, tiny));
        assertEquals(8, decodeRecords(records).getRecords().size());
        records.add(imageBytes(1, 1, tiny));
        rejects(wire(new byte[0], new byte[0], new byte[0], records.toArray(new byte[0][])));
        final var tooManyImages = new ArrayList<SelectedPostCodec.Record>();
        for (int i = 0; i < 9; i++) tooManyImages.add(SelectedPostCodec.png(1, 1, tiny));
        invalid(() -> SelectedPostCodec.create("", "", "", tooManyImages));
        final var max = image(2000, 2000, 6, new byte[]{0});
        records.clear();
        for (int i = 0; i < 4; i++) records.add(imageBytes(2000, 2000, max));
        assertEquals(4, decodeRecords(records).getRecords().size());
        records.add(imageBytes(1, 1, tiny));
        rejects(wire(new byte[0], new byte[0], new byte[0], records.toArray(new byte[0][])));
        final var sender = new ArrayList<SelectedPostCodec.Record>();
        for (int i = 0; i < 4; i++) sender.add(SelectedPostCodec.png(2000, 2000, max));
        SelectedPostCodec.create("", "", "", sender);
        sender.add(SelectedPostCodec.png(1, 1, tiny));
        invalid(() -> SelectedPostCodec.create("", "", "", sender));
        for (final long[] dimensions : new long[][]{{0, 1}, {1, 0}, {4097, 1}, {1, 4097},
                {2000, 2001}, {4096, 4096}, {0xFFFF_FFFFL, 0xFFFF_FFFFL}}) {
            rejects(wire(new byte[0], new byte[0], new byte[0], imageBytes(dimensions[0], dimensions[1], tiny)));
        }
        final var wide = image(4096, 1, 2, new byte[]{0});
        assertEquals(4096, SelectedPostCodec.decode(wire(new byte[0], new byte[0], new byte[0],
                imageBytes(4096, 1, wide))).getRecords().get(0).getWidth());
        rejects(wire(new byte[0], new byte[0], new byte[0], imageBytes(2, 1, tiny)));
        rejects(wire(new byte[0], new byte[0], new byte[0], rawRecord(2, new byte[7])));
    }

    @Test public void pngEnvelopeChecksEveryCrcOrderStaticParametersAndEnd() throws Exception {
        final var header = header(1, 1, 6);
        final var idat = chunk("IDAT", new byte[]{0});
        final var end = chunk("IEND", new byte[0]);
        final var valid = png(header, idat, idat, end);
        assertArrayEquals(valid, SelectedPostCodec.png(1, 1, valid).getPngBytes());
        for (final var bytes : new byte[][]{png(idat, header, end), png(header, end),
                png(header, header, idat, end), png(header, idat), png(header, idat, end, idat),
                png(header, chunk("tEXt", utf8("hidden")), idat, end),
                png(header, chunk("acTL", new byte[8]), idat, end),
                png(header, idat, chunk("IEND", new byte[]{0})),
                png(header, chunk("ABCD", new byte[0]), idat, end)}) rejectPng(bytes);
        for (final int offset : new int[]{0, 16, 29, 41, valid.length - 1}) {
            final var corrupted = valid.clone();
            corrupted[offset] ^= 1;
            rejectPng(corrupted);
        }
        for (int length = 0; length < valid.length; length++) rejectPng(Arrays.copyOf(valid, length));
        final var unsigned = valid.clone();
        Arrays.fill(unsigned, 8, 12, (byte) 0xFF);
        rejectPng(unsigned);
        for (final int[] mutation : new int[][]{{8, 16}, {9, 0}, {9, 3}, {10, 1}, {11, 1}, {12, 1}}) {
            final var fields = headerFields(1, 1, 6);
            fields[mutation[0]] = (byte) mutation[1];
            rejectPng(png(chunk("IHDR", fields), idat, end));
        }
        rejectPng(png(chunk("IHDR", Arrays.copyOf(headerFields(1, 1, 6), 12)), idat, end));
        rejectPng(png(header(2, 1, 6), idat, end));
    }

    @Test public void envelopeValidityDoesNotClaimCompressedPixelsAreValid() throws Exception {
        // Deliberately invalid zlib bytes: accepted only as a CRC-correct structural envelope.
        final var structurallyValid = image(1, 1, 6, new byte[]{(byte) 0xFF});
        assertEquals(1, SelectedPostCodec.decode(wire(new byte[0], new byte[0], new byte[0],
                imageBytes(1, 1, structurallyValid))).getRecords().size());
    }

    @Test public void encodedImageAndWholePackageCapsIncludeAllFraming() throws Exception {
        // PNG overhead is signature8 + IHDR25 + IDAT12 + IEND12 = 57.
        final int pngCap = 4 * 1024 * 1024;
        final var largest = image(1, 1, 6, new byte[pngCap - 57]);
        assertEquals(pngCap, largest.length);
        SelectedPostCodec.png(1, 1, largest);
        rejectPng(image(1, 1, 6, new byte[pngCap - 56]));
        // Empty-metadata framing28 + four image-record overheads16 = 92 bytes.
        final var finalImage = image(1, 1, 6, new byte[pngCap - 57 - 92]);
        final var exact = wire(new byte[0], new byte[0], new byte[0], imageBytes(1, 1, largest),
                imageBytes(1, 1, largest), imageBytes(1, 1, largest), imageBytes(1, 1, finalImage));
        assertEquals(16 * 1024 * 1024, exact.length);
        assertEquals(4, SelectedPostCodec.decode(exact).getRecords().size());
        rejects(Arrays.copyOf(exact, exact.length + 1));
        final var record = SelectedPostCodec.png(1, 1, largest);
        invalid(() -> SelectedPostCodec.create("", "", "", Arrays.asList(record, record, record, record)));
    }

    @Test public void inputOutputAndCollectionMutationCannotChangeReceipt() throws Exception {
        final var png = image(1, 1, 6, new byte[]{0});
        final var originalPng = png.clone();
        final var imageRecord = SelectedPostCodec.png(1, 1, png);
        png[0] = 0;
        assertArrayEquals(originalPng, imageRecord.getPngBytes());
        imageRecord.getPngBytes()[0] = 0;
        assertArrayEquals(originalPng, imageRecord.getPngBytes());
        final var list = new ArrayList<SelectedPostCodec.Record>();
        list.add(imageRecord);
        final var created = SelectedPostCodec.create("", "", "", list);
        list.clear();
        assertEquals(1, created.getRecords().size());
        final var wire = wire(new byte[0], new byte[0], new byte[0], imageBytes(1, 1, originalPng));
        final var savedWire = wire.clone();
        final var decoded = SelectedPostCodec.decode(wire);
        Arrays.fill(wire, (byte) 0);
        assertArrayEquals(savedWire, decoded.getWireBytes());
        Arrays.fill(decoded.getWireBytes(), (byte) 0);
        Arrays.fill(decoded.getRecords().get(0).getPngBytes(), (byte) 0);
        assertArrayEquals(savedWire, decoded.getWireBytes());
        assertArrayEquals(originalPng, decoded.getRecords().get(0).getPngBytes());
        try { decoded.getRecords().clear(); fail("mutable record list"); }
        catch (UnsupportedOperationException expected) { /* immutable receipt */ }
    }

    private static SelectedPostCodec.Envelope decodeRecords(final List<byte[]> records) throws Exception {
        return SelectedPostCodec.decode(wire(new byte[0], new byte[0], new byte[0], records.toArray(new byte[0][])));
    }

    private static void rejectPng(final byte[] bytes) throws Exception {
        invalid(() -> SelectedPostCodec.png(1, 1, bytes));
        rejects(wire(new byte[0], new byte[0], new byte[0], imageBytes(1, 1, bytes)));
    }

    private static void rejects(final byte[] bytes) {
        invalid(() -> SelectedPostCodec.decode(bytes));
    }

    private static void invalid(final Runnable action) {
        try { action.run(); fail("accepted invalid envelope"); }
        catch (SelectedPostCodec.InvalidPackageException expected) { /* complete refusal */ }
    }

    private static byte[] utf8(final String value) { return value.getBytes(StandardCharsets.UTF_8); }

    // Independent fixture writer uses DataOutputStream rather than production codec helpers.
    private static byte[] wire(final byte[] source, final byte[] author, final byte[] date,
                               final byte[]... records) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        final var output = new DataOutputStream(bytes);
        output.write(new byte[]{80, 85, 82, 76, 80, 79, 83, 84});
        output.writeShort(1);
        output.writeShort(0);
        output.writeShort(records.length);
        output.writeShort(0);
        for (final var field : new byte[][]{source, author, date}) {
            output.writeInt(field.length);
            output.write(field);
        }
        for (final var record : records) output.write(record);
        return bytes.toByteArray();
    }

    private static byte[] textBytes(final byte[] text) throws IOException { return rawRecord(1, text); }

    private static byte[] imageBytes(final long width, final long height, final byte[] png) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        final var output = new DataOutputStream(bytes);
        output.writeInt((int) width);
        output.writeInt((int) height);
        output.write(png);
        return rawRecord(2, bytes.toByteArray());
    }

    private static byte[] rawRecord(final int type, final byte[] payload) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        final var output = new DataOutputStream(bytes);
        output.writeByte(type);
        output.writeByte(0);
        output.writeShort(0);
        output.writeInt(payload.length);
        output.write(payload);
        return bytes.toByteArray();
    }

    private static byte[] image(final int width, final int height, final int color, final byte[] data) throws IOException {
        return png(header(width, height, color), chunk("IDAT", data), chunk("IEND", new byte[0]));
    }

    private static byte[] png(final byte[]... chunks) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        bytes.write(new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10});
        for (final var chunk : chunks) bytes.write(chunk);
        return bytes.toByteArray();
    }

    private static byte[] header(final int width, final int height, final int color) throws IOException {
        return chunk("IHDR", headerFields(width, height, color));
    }

    private static byte[] headerFields(final int width, final int height, final int color) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        final var output = new DataOutputStream(bytes);
        output.writeInt(width);
        output.writeInt(height);
        output.write(new byte[]{8, (byte) color, 0, 0, 0});
        return bytes.toByteArray();
    }

    private static byte[] chunk(final String type, final byte[] payload) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        final var output = new DataOutputStream(bytes);
        final var typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        output.writeInt(payload.length);
        output.write(typeBytes);
        output.write(payload);
        final var crc = new CRC32();
        crc.update(typeBytes);
        crc.update(payload);
        output.writeInt((int) crc.getValue());
        return bytes.toByteArray();
    }
}
