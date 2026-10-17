LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := purl_owned_fd_guard
LOCAL_SRC_FILES := owned_content_fd_guard.c
LOCAL_CFLAGS := -std=c11 -D_GNU_SOURCE -O2 -Wall -Wextra -Werror -fvisibility=hidden -fstack-protector-strong
ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
LOCAL_CFLAGS += -mno-outline-atomics
endif
LOCAL_LDFLAGS := -Wl,-z,defs,-z,relro,-z,now,-z,noexecstack -Wl,-z,max-page-size=16384,-z,common-page-size=16384
ifeq ($(PURL_STORAGE_DIAGNOSTIC),1)
LOCAL_CFLAGS += -DPURL_STORAGE_PROCESS=\"crypto.crab.app.purl.ownedrecovery:owned_content\"
LOCAL_SRC_FILES += ../../ownedContentRecovery/cpp/owned_content_fd_guard_diagnostic.c
else ifeq ($(PURL_STORAGE_DIAGNOSTIC),0)
LOCAL_CFLAGS += -DPURL_STORAGE_PROCESS=\"crypto.crab.app.purl:owned_content\"
else
$(error PURL_STORAGE_DIAGNOSTIC must be exactly 0 or 1)
endif
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := purl_i2p_fd_guard
LOCAL_SRC_FILES := i2p_fd_guard.c
LOCAL_CFLAGS := -std=c11 -D_GNU_SOURCE -O2 -Wall -Wextra -Werror -fvisibility=hidden -fstack-protector-strong
ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
LOCAL_CFLAGS += -mno-outline-atomics
endif
LOCAL_CFLAGS += -DPURL_I2P_PROCESS=\"crypto.crab.app.purl:i2p_prepare\"
LOCAL_LDFLAGS := -Wl,-z,defs,-z,relro,-z,now,-z,noexecstack -Wl,-z,max-page-size=16384,-z,common-page-size=16384
include $(BUILD_SHARED_LIBRARY)
