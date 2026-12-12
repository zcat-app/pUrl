package crypto.crab.app.purl.nym;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.Test;
import org.xbill.DNS.AAAARecord;
import org.xbill.DNS.CNAMERecord;
import org.xbill.DNS.DClass;
import org.xbill.DNS.Flags;
import org.xbill.DNS.Message;
import org.xbill.DNS.NSRecord;
import org.xbill.DNS.Name;
import org.xbill.DNS.Rcode;
import org.xbill.DNS.Section;
import org.xbill.DNS.Type;

import static org.junit.Assert.*;

public class NymDnsMessageTest {
    private static final Name SITE = Name.fromConstantString("site.purl-fixture.org.");
    private static final Name ALIAS = Name.fromConstantString("alias.purl-fixture.org.");

    @Test public void preservesRawFamilyAndUsesEarlierAliasTtlAfterHttpAge() throws Exception {
        final var query = NymDnsMessage.query(SITE, Type.AAAA);
        final var response = response(query);
        final byte[] raw = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, (byte) 255, (byte) 255, 8, 8, 4, 4};
        response.addRecord(new CNAMERecord(SITE, DClass.IN, 4, ALIAS), Section.ANSWER);
        response.addRecord(new AAAARecord(ALIAS, DClass.IN, 60, raw), Section.ANSWER);
        final long now = System.nanoTime();
        final var answer = parse(query, response.toWire(), List.of("1"), now);
        assertArrayEquals(raw, answer.addresses().get(0));
        assertEquals(now + TimeUnit.SECONDS.toNanos(3), answer.expiryNanos());
        assertNull(answer.follow());
        assertThrows(IOException.class, () -> parse(query, response.toWire(), List.of("4"), now));
    }

    @Test public void distinguishesFreshEmptyAnswersReferralsAndAliasFollowups() throws Exception {
        final var query = NymDnsMessage.query(SITE, Type.AAAA);
        final var response = response(query);
        final long now = System.nanoTime();
        final var empty = parse(query, response.toWire(), List.of(), now);
        assertTrue(empty.addresses().isEmpty());
        assertNull(empty.follow());
        assertThrows(IOException.class, () -> parse(query, response.toWire(), List.of("1"), now));
        response.addRecord(new NSRecord(Name.fromConstantString("example."), DClass.IN, 60, ALIAS),
                Section.AUTHORITY);
        assertThrows(IOException.class, () -> parse(query, response.toWire(), List.of(), now));
        response.addRecord(new CNAMERecord(SITE, DClass.IN, 60, ALIAS), Section.ANSWER);
        assertEquals(ALIAS, parse(query, response.toWire(), List.of(), now).follow());
        response.addRecord(new CNAMERecord(ALIAS, DClass.IN, 60, SITE), Section.ANSWER);
        assertThrows(IOException.class, () -> parse(query, response.toWire(), List.of(), now));
    }

    @Test public void rejectsMismatchedTruncatedFailedAndTrailingReplies() throws Exception {
        final var query = NymDnsMessage.query(SITE, Type.AAAA);
        final var response = response(query);
        final long now = System.nanoTime();
        final var wire = response.toWire();
        assertThrows(IOException.class, () -> parse(query, Arrays.copyOf(wire, wire.length + 1), List.of(), now));
        assertThrows(IOException.class, () -> parse(query, wire, List.of("1", "2"), now));
        assertThrows(IOException.class, () -> parse(query, wire, List.of("9223372036854775808"), now));
        assertThrows(IOException.class, () -> parse(NymDnsMessage.query(ALIAS, Type.AAAA), wire, List.of(), now));
        response.getHeader().setFlag(Flags.TC);
        assertThrows(IOException.class, () -> parse(query, response.toWire(), List.of(), now));
        response.getHeader().unsetFlag(Flags.TC);
        response.getHeader().setRcode(Rcode.SERVFAIL);
        assertThrows(IOException.class, () -> parse(query, response.toWire(), List.of(), now));
    }

    static Message response(Message query) {
        final var response = new Message(query.getHeader().getID());
        response.getHeader().setFlag(Flags.QR);
        response.addRecord(query.getQuestion(), Section.QUESTION);
        return response;
    }

    private static NymDnsMessage.Answer parse(Message query, byte[] wire, List<String> age, long now) throws IOException {
        return NymDnsMessage.parse(query, wire, age, now, now + TimeUnit.SECONDS.toNanos(20), new HashSet<>(), 16);
    }
}
