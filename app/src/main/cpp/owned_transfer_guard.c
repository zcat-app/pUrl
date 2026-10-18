#include <jni.h>
#include <stdatomic.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/capability.h>
#include "owned_threads.h"
#ifndef PURL_TRANSFER_PROCESS
#define PURL_TRANSFER_PROCESS "crypto.crab.app.purl:live_transfer"
#endif
static atomic_int admitted;
static pid_t owner_pid;
static uid_t owner_uid;
static int role(void) {
    char name[256];int fd=open("/proc/self/cmdline",O_RDONLY|O_CLOEXEC|O_NOFOLLOW);
    if(fd<0)return 0;
    ssize_t n=read(fd,name,sizeof(name));
    if(close(fd) || n<=0 || n==(ssize_t)sizeof(name))return 0;
    const char* end=memchr(name,0,(size_t)n);
    return end && (size_t)(end-name)==strlen(PURL_TRANSFER_PROCESS)
            && !memcmp(name,PURL_TRANSFER_PROCESS,strlen(PURL_TRANSFER_PROCESS));
}
static int unprivileged(void) {
    struct __user_cap_header_struct h={_LINUX_CAPABILITY_VERSION_3,0};
    struct __user_cap_data_struct d[2]={{0},{0}};
    uid_t uid=getuid();
    if(uid<10000 || uid%100000>=90000 || uid!=geteuid() || capget(&h,d))return 0;
    for(int i=0;i<2;i++)if(d[i].effective || d[i].permitted || d[i].inheritable)return 0;
    return 1;
}
JNIEXPORT jboolean JNICALL
Java_crypto_crab_app_purl_live_OwnedTransferBoundary_nativeInitialize(JNIEnv* env,jclass cls) {
    (void)env;(void)cls;int expected=0;
    if(!atomic_compare_exchange_strong(&admitted,&expected,-1))return JNI_FALSE;
    if(!role() || !unprivileged() || !purl_confine_owned_threads())return JNI_FALSE;
    owner_pid=getpid();owner_uid=getuid();atomic_store(&admitted,1);return JNI_TRUE;
}
JNIEXPORT jboolean JNICALL
Java_crypto_crab_app_purl_live_OwnedTransferBoundary_nativeVerify(JNIEnv* env,jclass cls) {
    (void)env;(void)cls;
    return atomic_load(&admitted)==1 && owner_pid==getpid() && owner_uid==getuid()
            && unprivileged() && prctl(PR_GET_NO_NEW_PRIVS,0,0,0,0)==1
            && prctl(PR_GET_SECCOMP,0,0,0,0)==SECCOMP_MODE_FILTER ? JNI_TRUE:JNI_FALSE;
}
