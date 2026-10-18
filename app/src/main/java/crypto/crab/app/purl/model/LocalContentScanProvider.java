package crypto.crab.app.purl.model;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Extension contract only: no provider, engine, definitions, updater or successful
 * fallback is installed. This report is not a publication/decoder capability.
 * A future separately approved adapter must verify current exact coverage, engine/
 * options/definitions/policy generation and freshness before the requested action.
 */
public interface LocalContentScanProvider {
    enum Role { ORIGINAL_SNAPSHOT, DECODED_RASTER, FINAL_PACKAGE, FINAL_RASTER }
    enum Outcome { NO_DETECTION, DETECTED, UNAVAILABLE, CANCELLED, ERROR, INCOMPLETE }
    record Identity(UUID owner,long operation,long generation,Role role,long length,byte[] sha256) {
        public Identity {
            if(owner==null || operation<1 || generation<1 || role==null || length<0
                    || length>16L*1024*1024 || sha256==null || sha256.length!=32)
                throw new IllegalArgumentException("Invalid scan target identity");
            sha256=sha256.clone();
        }
        @Override public byte[] sha256(){return sha256.clone();}
    }
    /** Borrowed, charged immutable bytes. The owning adapter checks generation on
     * every copy and invalidates this access on cancel/retirement. No path or FD. */
    interface Input {
        Identity identity();
        int copyInto(long offset,byte[] destination,int destinationOffset,int maximum) throws IOException;
    }
    record Report(Outcome outcome,String engine,String options,String definitions,
                  long policyGeneration,long completedElapsedRealtime,List<Identity> coverage) {
        public Report {
            if(outcome==null || engine==null || options==null || definitions==null
                    || policyGeneration<1 || completedElapsedRealtime<0 || coverage==null || coverage.size()>512)
                throw new IllegalArgumentException("Invalid scan report");
            coverage=List.copyOf(coverage);
        }
    }
    Report scan(List<Input> exactOwnedInputs,BooleanSupplier cancelled) throws IOException;
}
