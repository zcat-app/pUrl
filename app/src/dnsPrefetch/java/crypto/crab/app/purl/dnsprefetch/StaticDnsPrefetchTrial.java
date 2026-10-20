package crypto.crab.app.purl.dnsprefetch;

import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.BooleanSupplier;

/** Opt-in, bounded UTF-8 discriminator. Not a production response filter or DNS guarantee. */
public final class StaticDnsPrefetchTrial {
    public static final int MAX_BYTES = 256 * 1024;
    private static final int MAX_PATCHES = 128;

    public static final class Result {
        public final byte[] bytes;
        public final int changedAttributes;
        private Result(byte[] bytes, int changedAttributes) {
            this.bytes = bytes;
            this.changedAttributes = changedAttributes;
        }
    }

    private static final class Patch {
        final int start, end;
        final String replacement;
        Patch(int start, int end, String replacement) {
            this.start = start; this.end = end; this.replacement = replacement;
        }
    }

    /** Only actual HTML link rel attributes are replaced; all other source bytes survive. */
    public static Result filter(byte[] bytes, BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if (bytes.length > MAX_BYTES) throw new IOException("Trial HTML byte bound");
        final String source = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString();
        final var parser = Parser.htmlParser().setTrackPosition(true).setTrackErrors(32).setMaxDepth(128);
        // String parsing does not perform the browser/byte-stream UTF-8 BOM removal.
        // Keep the original BOM in output and translate parser positions back to it.
        final int offset = source.startsWith("\ufeff") ? 1 : 0;
        final var document = parser.parseInput(source.substring(offset), "");
        check(cancelled);
        // A diagnostic refusal is evidence of incompatibility, never a protected pass-through.
        if (!parser.getErrors().isEmpty()) throw new IOException("Trial HTML parse ambiguity");
        final var patches = new ArrayList<Patch>();
        int nodes = 0;
        for (final var iterator = document.nodeStream().iterator(); iterator.hasNext();) {
            check(cancelled);
            final var node = iterator.next();
            if (++nodes > 8192) throw new IOException("Trial HTML node bound");
            if (!(node instanceof Element element) || !element.elementIs("link", Parser.NamespaceHtml)) continue;
            final var attribute = element.attribute("rel");
            if (attribute == null) continue;
            final var kept = new ArrayList<String>();
            boolean removed = false;
            for (final String token : attribute.getValue().split("[\\t\\n\\f\\r ]+")) {
                if (token.equalsIgnoreCase("dns-prefetch")) removed = true;
                else if (!token.isEmpty()) kept.add(token);
            }
            if (!removed) continue;
            if (patches.size() == MAX_PATCHES) throw new IOException("Trial HTML patch bound");
            final var range = attribute.sourceRange();
            final var tag = element.sourceRange();
            if (!range.isTracked() || !tag.isTracked()) throw new IOException("Untracked trial HTML attribute");
            final int start = range.nameRange().startPos() + offset, nameEnd = range.nameRange().endPos() + offset;
            final int valueStart = range.valueRange().startPos() + offset, valueEnd = range.valueRange().endPos() + offset;
            if (start < tag.startPos() + offset || nameEnd < start || valueStart < nameEnd
                    || valueEnd < valueStart || valueEnd > tag.endPos() + offset || valueEnd > source.length()
                    || !source.substring(start, nameEnd).equalsIgnoreCase("rel"))
                throw new IOException("Ambiguous trial HTML attribute range");
            int end = valueEnd;
            if (valueStart > 0 && (source.charAt(valueStart - 1) == '\'' || source.charAt(valueStart - 1) == '"')) {
                if (valueEnd >= source.length() || source.charAt(valueEnd) != source.charAt(valueStart - 1))
                    throw new IOException("Ambiguous trial HTML quote");
                ++end;
            }
            if (!Parser.unescapeEntities(source.substring(valueStart, valueEnd), true).equals(attribute.getValue()))
                throw new IOException("Ambiguous trial HTML value");
            final String value = String.join(" ", kept).replace("&", "&amp;").replace("\"", "&quot;")
                    .replace("<", "&lt;").replace(">", "&gt;");
            patches.add(new Patch(start, end, source.substring(start, nameEnd) + "=\"" + value + "\""));
        }
        patches.sort(Comparator.comparingInt(patch -> patch.start));
        final var result = new StringBuilder(source.length());
        int position = 0;
        for (final var patch : patches) {
            check(cancelled);
            if (patch.start < position) throw new IOException("Overlapping trial HTML attributes");
            result.append(source, position, patch.start).append(patch.replacement);
            position = patch.end;
        }
        result.append(source, position, source.length());
        check(cancelled);
        final byte[] output = result.toString().getBytes(StandardCharsets.UTF_8);
        if (output.length > MAX_BYTES) throw new IOException("Trial output byte bound");
        return new Result(output, patches.size());
    }

    private static void check(BooleanSupplier cancelled) throws IOException {
        if (cancelled.getAsBoolean()) throw new IOException("Trial cancelled");
    }

    private StaticDnsPrefetchTrial() { }
}
