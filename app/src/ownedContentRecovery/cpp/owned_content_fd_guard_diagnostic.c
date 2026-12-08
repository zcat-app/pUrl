// Compile ONLY into the opt-in diagnostic library, never the ordinary library/APK.
#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <stdint.h>
#include <stdatomic.h>
#include <stdlib.h>
#include <unistd.h>
#include <sys/capability.h>
#include <sys/resource.h>
#include <sys/stat.h>

extern int purl_owned_fd_guard_ready(void);
static int pressure[1024], pressure_count;
static atomic_int pressure_once;

static void fail(JNIEnv *env, const char *message) {
    if ((*env)->ExceptionCheck(env)) return;
    jclass cls = (*env)->FindClass(env, "java/lang/AssertionError");
    if (cls) (*env)->ThrowNew(env, cls, message);
}
static jlongArray longs(JNIEnv *env, const jlong *values, int count) {
    jlongArray result = (*env)->NewLongArray(env, count);
    if (result) (*env)->SetLongArrayRegion(env, result, 0, count, values);
    return result;
}

JNIEXPORT jlongArray JNICALL
Java_crypto_crab_app_purl_model_OwnedContentFdGuardDiagnostic_nativeSnapshot(JNIEnv *env, jclass cls) {
    (void)cls;
    struct rlimit limits;
    struct __user_cap_header_struct header = { _LINUX_CAPABILITY_VERSION_3, 0 };
    struct __user_cap_data_struct data[2] = {{0}, {0}};
    if (getrlimit(RLIMIT_NOFILE, &limits) || capget(&header, data)) {
        fail(env, "Limit/capability observation unavailable"); return NULL;
    }
    jlong values[] = {getpid(), gettid(), getuid(), (jlong)limits.rlim_cur, (jlong)limits.rlim_max,
        (jlong)(((uint64_t)data[1].effective << 32) | data[0].effective),
        (jlong)(((uint64_t)data[1].permitted << 32) | data[0].permitted),
        (jlong)(((uint64_t)data[1].inheritable << 32) | data[0].inheritable)};
    return longs(env, values, 8);
}

JNIEXPORT jlongArray JNICALL
Java_crypto_crab_app_purl_model_OwnedContentFdGuardDiagnostic_nativeDescriptorNumbers(JNIEnv *env, jclass cls, jstring path) {
    (void)cls;
    if (!purl_owned_fd_guard_ready() || !path) { fail(env, "Guard/path missing"); return NULL; }
    const char *text = (*env)->GetStringUTFChars(env, path, NULL);
    if (!text) return NULL;
    struct stat identity, observed;
    int result = stat(text, &identity);
    (*env)->ReleaseStringUTFChars(env, path, text);
    if (result || !S_ISREG(identity.st_mode)) { fail(env, "Unique synthetic regular file missing"); return NULL; }
    jlong numbers[2048]; int count = 0;
    // Diagnostic bound only; no directory enumeration and no Java hidden FileDescriptor fields.
    for (int fd = 0; fd < 2048; ++fd) {
        if (!fstat(fd, &observed) && identity.st_dev == observed.st_dev && identity.st_ino == observed.st_ino)
            numbers[count++] = fd;
    }
    return longs(env, numbers, count);
}

JNIEXPORT jint JNICALL
Java_crypto_crab_app_purl_model_OwnedContentFdGuardDiagnostic_nativeExhaust(JNIEnv *env, jclass cls) {
    (void)cls;
    if (!purl_owned_fd_guard_ready() || atomic_exchange(&pressure_once, 1)) {
        fail(env, "Pressure fixture unadmitted/repeated"); return -1;
    }
    for (int i = 0; i < 1024; ++i) {
        int fd = open("/dev/null", O_RDONLY | O_CLOEXEC);
        if (fd < 0) {
            if (errno != EMFILE) { fail(env, "Pressure failure was not EMFILE"); return -1; }
            return pressure_count;
        }
        pressure[pressure_count++] = fd;
        if (fd >= 1024) { fail(env, "Pressure original open high"); return -1; }
    }
    fail(env, "Bound exhausted without observing EMFILE"); return -1;
}

JNIEXPORT void JNICALL
Java_crypto_crab_app_purl_model_OwnedContentFdGuardDiagnostic_nativeReleasePressure(JNIEnv *env, jclass cls) {
    (void)cls;
    int count = pressure_count; pressure_count = 0;
    for (int i = 0; i < count; ++i) if (close(pressure[i])) fail(env, "Pressure close uncertain");
}

// Actual bionic fatal-handler entry, diagnostic-only. No guessed signal or production hook.
JNIEXPORT void JNICALL
Java_crypto_crab_app_purl_model_OwnedContentFdGuardDiagnostic_nativeAbort(JNIEnv *env, jclass cls) {
    (void)cls;
    if (!purl_owned_fd_guard_ready()) { fail(env, "Unadmitted fatal fixture"); return; }
    abort();
}
