#include <jni.h>
#include <dirent.h>
#include <errno.h>
#include <stdatomic.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/capability.h>
#include <sys/mman.h>
#include <sys/resource.h>
#include <sys/prctl.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <stddef.h>
#include <linux/audit.h>
#include <linux/filter.h>
#include <linux/seccomp.h>
#include <linux/sched.h>

#if defined(__aarch64__)
#define PURL_AUDIT_ARCH AUDIT_ARCH_AARCH64
#elif defined(__arm__)
#define PURL_AUDIT_ARCH AUDIT_ARCH_ARM
#elif defined(__x86_64__)
#define PURL_AUDIT_ARCH AUDIT_ARCH_X86_64
#elif defined(__i386__)
#define PURL_AUDIT_ARCH AUDIT_ARCH_I386
#else
#error Unsupported I2P process architecture
#endif

// The diagnostic build must explicitly substitute its exact .i2pfeasibility worker identity.
// No runtime argument, suffix match or caller-selected limit can change this identity or cap.
#ifndef PURL_I2P_PROCESS
#define PURL_I2P_PROCESS "crypto.crab.app.purl:i2p_prepare"
#endif

enum { NEW, INITIALIZING, READY, FAILED };
static atomic_int state = NEW;
static pid_t owner_pid;
static uid_t owner_uid;

// Apply to every existing thread before opening router state. Descendants may only be
// threads in this same process, so authenticated process retirement also retires writers.
// No filesystem, socket, Binder or ordinary pthread operation is otherwise restricted.
static int confine_writers(void) {
    const unsigned int thread_flags = CLONE_VM | CLONE_SIGHAND | CLONE_THREAD;
    const struct sock_filter filter[] = {
        BPF_STMT(BPF_LD | BPF_W | BPF_ABS, offsetof(struct seccomp_data, arch)),
        BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, PURL_AUDIT_ARCH, 1, 0),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ERRNO | EPERM),
        BPF_STMT(BPF_LD | BPF_W | BPF_ABS, offsetof(struct seccomp_data, nr)),
#if defined(__x86_64__)
        BPF_JUMP(BPF_JMP | BPF_JGE | BPF_K, 0x40000000U, 0, 1),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ERRNO | EPERM),
#endif
        BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, __NR_execve, 0, 1),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ERRNO | EPERM),
#ifdef __NR_execveat
        BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, __NR_execveat, 0, 1),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ERRNO | EPERM),
#endif
#ifdef __NR_fork
        BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, __NR_fork, 0, 1),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ERRNO | EPERM),
#endif
#ifdef __NR_vfork
        BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, __NR_vfork, 0, 1),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ERRNO | EPERM),
#endif
#ifdef __NR_clone3
        // Its flags are behind a pointer; require the ordinary inspectable clone ABI.
        BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, __NR_clone3, 0, 1),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ERRNO | ENOSYS),
#endif
        BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, __NR_clone, 1, 0),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ALLOW),
        BPF_STMT(BPF_LD | BPF_W | BPF_ABS, offsetof(struct seccomp_data, args[0])),
        BPF_STMT(BPF_ALU | BPF_AND | BPF_K, thread_flags),
        BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, thread_flags, 1, 0),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ERRNO | EPERM),
        BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_ALLOW)
    };
    const struct sock_fprog program = {
        .len = (unsigned short)(sizeof(filter) / sizeof(filter[0])),
        .filter = (struct sock_filter *)filter
    };
    return prctl(PR_SET_NO_NEW_PRIVS, 1, 0, 0, 0) == 0
            && syscall(__NR_seccomp, SECCOMP_SET_MODE_FILTER, SECCOMP_FILTER_FLAG_TSYNC, &program) == 0
            && prctl(PR_GET_SECCOMP, 0, 0, 0, 0) == SECCOMP_MODE_FILTER;
}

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
    if (!end || (size_t)(end - command) != strlen(PURL_I2P_PROCESS)
            || memcmp(command, PURL_I2P_PROCESS, strlen(PURL_I2P_PROCESS)) != 0) return 0;
    for (const char *p = end; p < command + count; ++p) if (*p != '\0') return 0;
    return 1;
}

// The cap constrains new allocations, not descriptors inherited before it was lowered.
// Observe only this process after lowering the cap. Never close a foreign descriptor.
static int no_high_descriptors(void) {
    int fd = open("/proc/self/fd", O_RDONLY | O_DIRECTORY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return 0;
    if (fd >= 1024) { (void)close(fd); return 0; }
    DIR *directory = fdopendir(fd);
    if (!directory) { (void)close(fd); return 0; }
    unsigned char seen[1024 / 8] = {0};
    unsigned int entries = 0, dots = 0;
    int okay = 1;
    for (;;) {
        errno = 0;
        struct dirent *entry = readdir(directory);
        if (!entry) { if (errno != 0) okay = 0; break; }
        // At most 1024 distinct low numeric entries plus dot and dot-dot.
        if (++entries > 1026) { okay = 0; break; }
        const size_t length = strnlen(entry->d_name, sizeof(entry->d_name));
        if ((length == 1 && entry->d_name[0] == '.')
                || (length == 2 && entry->d_name[0] == '.' && entry->d_name[1] == '.')) {
            const unsigned int dot = length == 1 ? 1U : 2U;
            if (entry->d_type != DT_DIR || (dots & dot)) { okay = 0; break; }
            dots |= dot;
            continue;
        }
        if (length == 0 || length > 10 || entry->d_type != DT_LNK) { okay = 0; break; }
        unsigned int number = 0;
        for (size_t i = 0; i < length; ++i) {
            const unsigned char digit = (unsigned char)entry->d_name[i];
            if (digit < '0' || digit > '9' || number >= 1024) { okay = 0; break; }
            number = number * 10 + (unsigned int)(digit - '0');
        }
        if (!okay || number >= 1024 || (length > 1 && entry->d_name[0] == '0')) { okay = 0; break; }
        const unsigned int byte = number / 8, bit = 1U << (number % 8);
        if (seen[byte] & bit) { okay = 0; break; }
        seen[byte] = (unsigned char)(seen[byte] | bit);
    }
    if (dots != 3U || !(seen[(unsigned int)fd / 8] & (1U << ((unsigned int)fd % 8)))) okay = 0;
    if (closedir(directory) != 0) okay = 0;
    return okay;
}

// Internal linkage boundary used by the opt-in diagnostic translation unit only.
// Every authoritative Java entry still requires I2pFdGuard.requireAdmitted().
__attribute__((visibility("hidden"))) int purl_i2p_fd_guard_ready(void) {
    struct rlimit limits;
    if (atomic_load(&state) == READY && owner_pid == getpid() && owner_uid == getuid()
            && caller_unprivileged() && getrlimit(RLIMIT_NOFILE, &limits) == 0
            && limits.rlim_cur == 1024 && limits.rlim_max == 1024
            && prctl(PR_GET_NO_NEW_PRIVS, 0, 0, 0, 0) == 1
            && prctl(PR_GET_SECCOMP, 0, 0, 0, 0) == SECCOMP_MODE_FILTER) return 1;
    atomic_store(&state, FAILED);
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_crypto_crab_app_purl_i2p_I2pFdGuard_nativeInitialize(JNIEnv *env, jclass cls) {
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
            || !no_high_descriptors() || getrlimit(RLIMIT_NOFILE, &after) != 0
            || after.rlim_cur != 1024 || after.rlim_max != 1024 || !caller_unprivileged()
            || !confine_writers()) {
        atomic_store(&state, FAILED); return JNI_FALSE;
    }
    owner_pid = getpid(); owner_uid = getuid();
    expected = INITIALIZING;
    return atomic_compare_exchange_strong(&state, &expected, READY) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_crypto_crab_app_purl_i2p_I2pFdGuard_nativeVerify(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    return purl_i2p_fd_guard_ready() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_crypto_crab_app_purl_i2p_I2pFdGuard_nativeFence(JNIEnv *env, jclass cls) {
    (void)env; (void)cls; atomic_store(&state, FAILED);
}

// Return the selected ABI's NDK header constant without granting/initializing admission.
JNIEXPORT jint JNICALL
Java_crypto_crab_app_purl_i2p_I2pFdGuard_nativeCloseOnExecFlag(JNIEnv *env, jclass cls) {
    (void)env; (void)cls; return O_CLOEXEC;
}

// Map a verified anonymous 512-byte terminal record directly via mmap without touching /proc/self/fd{,info}.
// Grants no FD-guard admission.
JNIEXPORT jobject JNICALL
Java_crypto_crab_app_purl_i2p_I2pFdGuard_nativeMapTerminal(JNIEnv *env, jclass cls, jint fd, jint bytes) {
    (void)cls;
    if (fd < 0 || bytes != 512) return NULL;
    struct stat st;
    if (fstat(fd, &st) != 0 || !S_ISREG(st.st_mode) || (st.st_mode & 07777) != 0600
            || st.st_uid != getuid() || st.st_nlink != 0 || st.st_size != bytes) return NULL;
    int file_flags = fcntl(fd, F_GETFL, 0);
    int fd_flags = fcntl(fd, F_GETFD, 0);
    if (file_flags < 0 || fd_flags < 0
            || (file_flags & O_ACCMODE) != O_RDWR || (fd_flags & FD_CLOEXEC) == 0) return NULL;
    void *ptr = mmap(NULL, (size_t)bytes, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
    if (ptr == MAP_FAILED) return NULL;
    jobject buf = (*env)->NewDirectByteBuffer(env, ptr, (jlong)bytes);
    if (!buf) { (void)munmap(ptr, (size_t)bytes); return NULL; }
    return buf;
}

JNIEXPORT void JNICALL
Java_crypto_crab_app_purl_i2p_I2pFdGuard_nativeUnmapTerminal(JNIEnv *env, jclass cls, jobject buf, jint bytes) {
    (void)cls;
    if (!buf || bytes != 512) return;
    void *ptr = (*env)->GetDirectBufferAddress(env, buf);
    jlong cap = (*env)->GetDirectBufferCapacity(env, buf);
    if (ptr && cap == (jlong)bytes) (void)munmap(ptr, (size_t)bytes);
}
