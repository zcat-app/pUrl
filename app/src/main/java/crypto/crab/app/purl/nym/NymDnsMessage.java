package crypto.crab.app.purl.nym;

import crypto.crab.app.purl.utils.NymDestinationPolicy;

import java.io.IOException;
import java.net.ProtocolException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.xbill.DNS.CNAMERecord;
import org.xbill.DNS.DClass;
import org.xbill.DNS.Flags;
import org.xbill.DNS.Message;
import org.xbill.DNS.Name;
import org.xbill.DNS.Opcode;
import org.xbill.DNS.Rcode;
import org.xbill.DNS.Record;
import org.xbill.DNS.SOARecord;
import org.xbill.DNS.Section;
import org.xbill.DNS.Type;

/** DNS wire-message policy. Only the caller's authenticated HTTPS response enters this parser. */
final class NymDnsMessage {
    record Answer(List<byte[]> addresses, long expiryNanos, Name follow) { }

    static Message query(Name name, int type) {
        final var query = Message.newQuery(Record.newRecord(name, type, DClass.IN));
        query.getHeader().setID(0);
        return query;
    }

    static Answer parse(Message query, byte[] wire, List<String> ageHeaders,
                        long started, long deadline, Set<Name> visited, int maxAliases) throws IOException {
        final var response = new Message(wire);
        final var header = response.getHeader();
        final var question = query.getQuestion();
        if (response.numBytes() != wire.length || header.getID() != query.getHeader().getID()
                || header.getOpcode() != Opcode.QUERY || !header.getFlag(Flags.QR) || header.getFlag(Flags.TC)
                || response.getRcode() != Rcode.NOERROR || header.getCount(Section.QUESTION) != 1
                || !question.equals(response.getQuestion())) {
            throw new ProtocolException("Invalid Nym DNS reply");
        }
        final long age = httpAge(ageHeaders);
        final var aliases = new HashMap<Name, CNAMERecord>();
        final var addressRecords = new ArrayList<Record>();
        for (var record : response.getSection(Section.ANSWER)) {
            if (record.getDClass() != DClass.IN) throw new ProtocolException("Wrong Nym DNS class");
            if (record instanceof CNAMERecord alias) {
                final var previous = aliases.putIfAbsent(alias.getName(), alias);
                if (previous != null) throw new ProtocolException("Ambiguous Nym DNS alias");
            } else if (record.getType() == Type.A || record.getType() == Type.AAAA) {
                addressRecords.add(record);
            }
        }

        Name target = question.getName();
        long expiry = deadline;
        int aliasesFollowed = 0;
        while (true) {
            final var alias = aliases.get(target);
            if (alias == null) break;
            if (!visited.add(target) || visited.size() > maxAliases) {
                throw new ProtocolException("Nym DNS alias loop or limit");
            }
            expiry = NymDohResolver.earlier(expiry, expiry(started, deadline, alias.getTTL(), age));
            target = alias.getTarget();
            if (!NymDestinationPolicy.permitsHost(target.toString(true), 443)) {
                throw new ProtocolException("Nym DNS alias refused");
            }
            aliasesFollowed++;
        }
        if (visited.contains(target) || aliases.size() != aliasesFollowed) {
            throw new ProtocolException("Unrelated Nym DNS alias");
        }

        final var addresses = new ArrayList<byte[]>();
        for (var record : addressRecords) {
            if (!target.equals(record.getName()) || record.getType() != question.getType()) {
                throw new ProtocolException("Unrelated Nym DNS address");
            }
            addresses.add(record.rdataToWireCanonical());
            expiry = NymDohResolver.earlier(expiry, expiry(started, deadline, record.getTTL(), age));
        }
        if (!addresses.isEmpty()) return new Answer(addresses, expiry, null);

        boolean referral = false;
        boolean negative = false;
        for (var record : response.getSection(Section.AUTHORITY)) {
            if (record.getDClass() != DClass.IN) continue;
            if (record.getType() == Type.NS) referral = true;
            if (record instanceof SOARecord soa && target.subdomain(soa.getName())) {
                negative = true;
                expiry = NymDohResolver.earlier(expiry,
                        expiry(started, deadline, Math.min(soa.getTTL(), soa.getMinimum()), age));
            }
        }
        if (negative) return new Answer(List.of(), expiry, null);
        if (aliasesFollowed > 0) return new Answer(List.of(), expiry, target);
        if (referral || age > 0) throw new ProtocolException("Unproved Nym DNS empty answer");
        return new Answer(List.of(), expiry, null);
    }

    private static long httpAge(List<String> headers) throws ProtocolException {
        if (headers.isEmpty()) return 0;
        if (headers.size() == 1 && headers.get(0).matches("[0-9]+")) {
            try { return Long.parseLong(headers.get(0)); }
            catch (NumberFormatException overflow) { /* Unusable HTTP age. */ }
        }
        throw new ProtocolException("Invalid Nym DNS HTTP age");
    }

    private static long expiry(long started, long deadline, long ttl, long age) throws ProtocolException {
        // DNS TTL zero allows this transaction only. No result is cached by this resolver.
        if (ttl == 0 && age == 0) return deadline;
        if (ttl <= age) throw new ProtocolException("Expired Nym DNS reply");
        final long expiration = started + TimeUnit.SECONDS.toNanos(ttl - age);
        if (expiration - System.nanoTime() <= 0) throw new ProtocolException("Expired Nym DNS reply");
        return expiration;
    }

    private NymDnsMessage() { }
}
