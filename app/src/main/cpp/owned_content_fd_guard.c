#include <jni.h>
#include <stdatomic.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/capability.h>
#include <sys/resource.h>
#include "owned_threads.h"

// The diagnostic build must explicitly substitute its exact .ownedrecovery application ID.
// No runtime argument, suffix match or caller-selected limit can change this identity or cap.
#ifndef PURL_STORAGE_PROCESS
#define PURL_STORAGE_PROCESS "crypto.crab.app.purl:owned_content"
#endif

enum { NEW, INITIALIZING, READY, FAILED };
static atomic_int state = NEW;
static pid_t owner_pid;
static uid_t owner_uid;

static int caller_unprivileged(void) {
    struct __user_cap_header_struct header = { _LINUX_CAPABILITY_VERSION_3, 0 };
    struct __user_cap_data_struct data[2] = {{0}, {0}};
    // capget is a calling-thread observation, NOT a census of existing ART/Binder threads.
    if (getuid() < 10000 || getuid() != geteuid() || capget(&header, data) != 0) return 0;
    for (int i = 0; i < 2; ++i)
        if (data[i].effective || data[i].permitted || data[i].inheritable) return 0;
    return 1;
}

static int exact_process(void) {
    char command[256];
    int fd = open("/proc/self/cmdline", O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return 0;
    // One bounded proc read; short/failed/ambiguous reads refuse. No owned namespace exists yet.
    ssize_t count = read(fd, command, sizeof(command));
    if (close(fd) != 0 || count <= 0 || count == (ssize_t)sizeof(command)) return 0;
    const char *end = memchr(command, '\0', (size_t)count);
    return end && (size_t)(end - command) == strlen(PURL_STORAGE_PROCESS)
        && memcmp(command, PURL_STORAGE_PROCESS, strlen(PURL_STORAGE_PROCESS)) == 0;
}

// Internal linkage boundary used by the opt-in diagnostic translation unit only.
// Every authoritative Java entry still requires OwnedContentFdGuard.requireAdmitted().
__attribute__((visibility("hidden"))) int purl_owned_fd_guard_ready(void) {
    struct rlimit limits;
    if (atomic_load(&state) == READY && owner_pid == getpid() && owner_uid == getuid()
            && caller_unprivileged() && getrlimit(RLIMIT_NOFILE, &limits) == 0
            && limits.rlim_cur == 1024 && limits.rlim_max == 1024
            && prctl(PR_GET_SECCOMP, 0, 0, 0, 0) == SECCOMP_MODE_FILTER) return 1;
    atomic_store(&state, FAILED);
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_crypto_crab_app_purl_model_OwnedContentFdGuard_nativeInitialize(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    int expected = NEW;
    if (!atomic_compare_exchange_strong(&state, &expected, INITIALIZING)) {
        atomic_store(&state, FAILED); return JNI_FALSE;
    }
    struct rlimit before, after;
    const struct rlimit fixed = {1024, 1024};
    // Refuse an already tighter soft OR hard limit instead of relaxing it to the fixed cap.
    if (!exact_process() || !caller_unprivileged() || getrlimit(RLIMIT_NOFILE, &before) != 0
            || before.rlim_cur < 1024 || before.rlim_max < 1024
            || setrlimit(RLIMIT_NOFILE, &fixed) != 0
            || getrlimit(RLIMIT_NOFILE, &after) != 0
            || after.rlim_cur != 1024 || after.rlim_max != 1024 || !caller_unprivileged()
            || !purl_confine_owned_threads()) {
        atomic_store(&state, FAILED); return JNI_FALSE;
    }
    owner_pid = getpid(); owner_uid = getuid();
    expected = INITIALIZING;
    return atomic_compare_exchange_strong(&state, &expected, READY) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_crypto_crab_app_purl_model_OwnedContentFdGuard_nativeVerify(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    return purl_owned_fd_guard_ready() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_crypto_crab_app_purl_model_OwnedContentFdGuard_nativeFence(JNIEnv *env, jclass cls) {
    (void)env; (void)cls; atomic_store(&state, FAILED);
}

// API26 header value; no open/fcntl inheritance window or guessed Java constant.
JNIEXPORT jint JNICALL
Java_crypto_crab_app_purl_model_OwnedContentFdGuard_nativeCloseOnExecFlag(JNIEnv* env,jclass cls) {
    (void)env;(void)cls;return O_CLOEXEC;
}
