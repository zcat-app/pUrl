#include <jni.h>
#include <stdatomic.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <signal.h>
#include <pthread.h>
#include <time.h>
#include <sys/capability.h>
#include <sys/resource.h>
#include "owned_threads.h"

// Only this non-exported isolated Service; no caller-supplied process or policy.
#ifndef PURL_RASTER_PROCESS
#define PURL_RASTER_PROCESS "crypto.crab.app.purl:post_raster"
#endif
enum { NEW, STARTING, READY, FAILED };
static atomic_int state = NEW;
static pid_t owner_pid;
static uid_t owner_uid;
static struct timespec deadline;

__attribute__((noreturn)) static void terminate(void) {
    atomic_store(&state, FAILED);
    syscall(SYS_kill, getpid(), SIGKILL);
    _exit(129);
}
static int role(void) {
    char name[256];
    int fd = open("/proc/self/cmdline", O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return 0;
    ssize_t n = read(fd, name, sizeof(name));
    if (close(fd) || n <= 0 || n == (ssize_t)sizeof(name)) return 0;
    const char* end = memchr(name, 0, (size_t)n);
    if(!end)return 0;
    const char* declared=PURL_RASTER_PROCESS;
    const char* component=PURL_RASTER_PROCESS ":crypto.crab.app.purl.model.OwnedRasterService";
    size_t length=(size_t)(end-name);
    return (length==strlen(declared) && !memcmp(name,declared,length))
            || (length==strlen(component) && !memcmp(name,component,length));
}
static int unprivileged(void) {
    struct __user_cap_header_struct h = { _LINUX_CAPABILITY_VERSION_3, 0 };
    struct __user_cap_data_struct d[2] = {{0},{0}};
    uid_t uid = getuid();
    if (uid != geteuid() || uid % 100000 < 90000 || capget(&h,d)) return 0;
    for (int i=0;i<2;i++) if(d[i].effective || d[i].permitted || d[i].inheritable) return 0;
    return 1;
}
static int verified(void) {
    struct rlimit r;
    return atomic_load(&state)==READY && owner_pid==getpid() && owner_uid==getuid()
            && unprivileged() && prctl(PR_GET_SECCOMP,0,0,0,0)==SECCOMP_MODE_FILTER
            && !getrlimit(RLIMIT_NOFILE,&r) && r.rlim_cur==1024 && r.rlim_max==1024;
}
static void* watchdog(void* unused) {
    (void)unused;
    int r;
    do { r=clock_nanosleep(CLOCK_BOOTTIME,TIMER_ABSTIME,&deadline,NULL); } while(r==EINTR);
    terminate();
}
JNIEXPORT jboolean JNICALL
Java_crypto_crab_app_purl_model_OwnedRasterNative_nativeInitialize(JNIEnv* env,jclass cls) {
    (void)env;(void)cls;
    int expected=NEW;
    if(!atomic_compare_exchange_strong(&state,&expected,STARTING)) terminate();
    struct rlimit before,after; const struct rlimit fixed={1024,1024};
    // The TSYNC install is before the first HELLO or payload. It covers existing
    // threads; every later thread inherits it. Non-thread clone and exec refuse,
    // including crash-handler helpers, rather than relying on a queried handler.
    if(!role() || !unprivileged() || getrlimit(RLIMIT_NOFILE,&before)
            || before.rlim_cur<1024 || before.rlim_max<1024
            || setrlimit(RLIMIT_NOFILE,&fixed) || getrlimit(RLIMIT_NOFILE,&after)
            || after.rlim_cur!=1024 || after.rlim_max!=1024
            || !purl_confine_owned_threads() || clock_gettime(CLOCK_BOOTTIME,&deadline)) {
        atomic_store(&state,FAILED); return JNI_FALSE;
    }
    owner_pid=getpid();owner_uid=getuid();deadline.tv_sec+=60;
    atomic_store(&state,READY);
    pthread_t thread;
    if(pthread_create(&thread,NULL,watchdog,NULL) || pthread_detach(thread)) terminate();
    return verified()?JNI_TRUE:JNI_FALSE;
}
JNIEXPORT jboolean JNICALL
Java_crypto_crab_app_purl_model_OwnedRasterNative_nativeVerify(JNIEnv* env,jclass cls) {
    (void)env;(void)cls;struct timespec now;
    if(clock_gettime(CLOCK_BOOTTIME,&now) || now.tv_sec>deadline.tv_sec
            || (now.tv_sec==deadline.tv_sec && now.tv_nsec>=deadline.tv_nsec)) terminate();
    return verified()?JNI_TRUE:JNI_FALSE;
}
JNIEXPORT void JNICALL
Java_crypto_crab_app_purl_model_OwnedRasterNative_nativeTerminate(JNIEnv* env,jclass cls) {
    (void)env;(void)cls;terminate();
}

int purl_validate_jpeg(JNIEnv* env,jbyteArray bytes,jint width,jint height);
JNIEXPORT jboolean JNICALL
Java_crypto_crab_app_purl_model_OwnedRasterNative_nativeCompleteJpeg(JNIEnv* env,jclass cls,jbyteArray bytes,jint width,jint height) {
    (void)cls;
    if(!verified())terminate();
    int accepted=purl_validate_jpeg(env,bytes,width,height);
    if(!verified())terminate();
    return accepted?JNI_TRUE:JNI_FALSE;
}
