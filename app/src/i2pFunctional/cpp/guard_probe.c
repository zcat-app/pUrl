// Opt-in host-built JVMTI attach agent; never an application/JNI build input.
#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <signal.h>
#include <stdio.h>
#include <string.h>
#include <sys/prctl.h>
#include <sys/syscall.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <unistd.h>
#include <linux/sched.h>

static int child_result(long result) {
    if (result == 0) _exit(0); // Only async-signal-safe native work in the child.
    if (result < 0) return -errno;
    int status = -1;
    if (waitpid((pid_t)result, &status, 0) != result) return -1000;
    return WIFEXITED(status) && WEXITSTATUS(status) == 0 ? 1 : -1001;
}
static int process_clone(void) {
    errno = 0;
    return child_result(syscall(__NR_clone, SIGCHLD, 0, 0, 0, 0));
}
static void *thread_probe(void *result) {
    *(int *)result = process_clone();
    return NULL;
}
static void trapped_syscall(int number) { _exit(128 + number); }
static void child_signal_exit(void) {
    // A disposable child can record Android's TRAP without producing an app
    // crash dump. This disposition is never installed in either original process.
    struct sigaction action = {0}; action.sa_handler = trapped_syscall;
    sigemptyset(&action.sa_mask);
    if (sigaction(SIGSYS, &action, NULL)) _exit(126);
}
static int absent_exec_control(int at) {
    pid_t child = (pid_t)syscall(__NR_clone, SIGCHLD, 0, 0, 0, 0);
    if (child == 0) {
        child_signal_exit();
        char *const argv[] = {"/purl-owned-probe-no-such-executable", NULL};
        char *const env[] = {NULL};
        errno = 0;
#ifdef __NR_execveat
        if (at) syscall(__NR_execveat, AT_FDCWD, argv[0], argv, env, 0);
        else
#else
        (void)at;
#endif
            syscall(__NR_execve, argv[0], argv, env);
        _exit(errno > 0 && errno < 128 ? errno : 127);
    }
    int status = 0;
    if (child <= 0 || waitpid(child, &status, 0) != child) return -1000;
    return WIFSIGNALED(status) ? -1000 - WTERMSIG(status) : -WEXITSTATUS(status);
}

JNIEXPORT jint JNICALL Agent_OnAttach(JavaVM *vm, char *options, void *reserved) {
    (void)vm; (void)reserved;
    // Exact finite nonce only. The output namespace and executable path are fixed.
    if (!options || strlen(options) != 32) return JNI_ERR;
    for (int i = 0; i < 32; ++i)
        if (!((options[i] >= 'a' && options[i] <= 'f') || (options[i] >= '0' && options[i] <= '9'))) return JNI_ERR;
    char name[128] = {0};
    int cmd = open("/proc/self/cmdline", O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    if (cmd < 0) return JNI_ERR;
    ssize_t count = read(cmd, name, sizeof(name) - 1);
    if (close(cmd) || count < 1 || (strcmp(name, "crypto.crab.app.purl") && strcmp(name, "crypto.crab.app.purl:i2p_prepare"))) return JNI_ERR;
    char path[256];
    snprintf(path, sizeof(path), "/data/user/0/crypto.crab.app.purl/code_cache/i2p-guard-%s.txt", options);
    int out = open(path, O_WRONLY | O_CREAT | O_EXCL | O_CLOEXEC | O_NOFOLLOW, 0600);
    if (out < 0) return JNI_ERR;
    int clone = process_clone();
    int fork_result = -2000, vfork_result = -2000, clone3_result = -2000;
#ifdef __NR_fork
    errno = 0; fork_result = child_result(syscall(__NR_fork));
#endif
    // Raw vfork is unsafe in a C call frame when permitted. Test it only after
    // the guarded process clone has positively returned EPERM.
#ifdef __NR_vfork
    if (clone == -EPERM) {
        errno = 0; pid_t child = vfork();
        if (child == 0) _exit(0);
        vfork_result = child_result(child);
    }
#endif
#ifdef __NR_clone3
    // Android may TRAP this unknown syscall rather than return errno. Observe the
    // main baseline only in a disposable immediate-exit native child. The worker
    // does not weaken/bypass its inherited Android filter to test this syscall.
    clone3_result = -2002;
    if (clone == 1) {
        pid_t child = (pid_t)syscall(__NR_clone, SIGCHLD, 0, 0, 0, 0);
        if (child == 0) {
            child_signal_exit();
            struct clone_args args = {0}; args.exit_signal = SIGCHLD;
            errno = 0;
            int result = child_result(syscall(__NR_clone3, &args, sizeof(args)));
            _exit(result == -ENOSYS ? 38 : result == -EPERM ? 1 : result == 1 ? 0 : 127);
        }
        int status = 0;
        if (child > 0 && waitpid(child, &status, 0) == child)
            clone3_result = WIFSIGNALED(status) ? -WTERMSIG(status) : -100 - WEXITSTATUS(status);
    }
#endif
    char *const argv[] = {"/purl-owned-probe-no-such-executable", NULL};
    char *const env[] = {NULL};
    int exec_result, execat_result = -2002;
    if (clone == 1) {
        exec_result = absent_exec_control(0); execat_result = absent_exec_control(1);
    } else {
        errno = 0; syscall(__NR_execve, argv[0], argv, env); exec_result = -errno;
    }
    int threaded_clone = -2001; pthread_t thread;
    int thread_result = pthread_create(&thread, NULL, thread_probe, &threaded_clone);
    if (!thread_result) thread_result = pthread_join(thread, NULL);
    char receipt[768];
    int length = snprintf(receipt, sizeof(receipt),
        "nonce=%s\nprocess=%s\npid=%d\nuid=%d\nno_new_privs=%d\nseccomp=%d\nclone=%d\nfork=%d\nvfork=%d\nclone3=%d\nexec=%d\nexecat=%d\nthread=%d\nthread_clone=%d\n",
        options, name, getpid(), getuid(), prctl(PR_GET_NO_NEW_PRIVS, 0, 0, 0, 0),
        prctl(PR_GET_SECCOMP, 0, 0, 0, 0), clone, fork_result, vfork_result, clone3_result,
        exec_result, execat_result, thread_result, threaded_clone);
    int okay = length > 0 && length < (int)sizeof(receipt) && write(out, receipt, length) == length && fsync(out) == 0;
    if (close(out)) okay = 0;
    return okay ? JNI_OK : JNI_ERR;
}
