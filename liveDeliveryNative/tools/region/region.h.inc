// Internal synchronous collector copy; no JNI export or Java Source API change.
typedef struct purl_Source_read_region_return {
 int32_t count;
 int32_t exception;
} purl_Source_read_region_return;
struct purl_Source_read_region_return purl_Source_read_region(int32_t refnum, int64_t operation, int64_t sourceGeneration, int64_t offset, nbyteslice destination);

// Concrete Android-only original Receive inlet. Cgo exports live in deliverycore,
// not generated main; actual cgo declaration/export ABI must pass the build gate.
struct purl_receive_capture_return { int32_t r0; int32_t r1; };
extern struct purl_receive_capture_return purl_receive_capture(int32_t client, int32_t adapter, int64_t *facts, uint8_t *code, int32_t length, int32_t confirmed);
int64_t purl_receive_call(int32_t refnum, int32_t command, int64_t operation, int64_t generation, int64_t first, int64_t second, void *bytes, int32_t count);
int32_t purl_receive_event(int32_t refnum, int32_t command, int64_t operation, int64_t first, int64_t second, int32_t offer);

// Private original Send owner; cgo ABI/linkage remains an actual generation gate.
extern int32_t purl_send_start(int32_t client, int32_t operation, int32_t adapter, int64_t *facts, uint8_t *job);
int32_t purl_send_matches(int32_t adapter, int32_t source, int32_t events);
