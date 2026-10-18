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

# Source-built scalar JPEG validation; extraction/hash verification is an offline Gradle dependency.
include $(CLEAR_VARS)
LOCAL_MODULE := purl_owned_jpeg
LOCAL_SRC_FILES := \
    $(PURL_JPEG_SOURCE)/src/jcomapi.c \
    $(PURL_JPEG_SOURCE)/src/jdapimin.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdapistd-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdapistd-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdapistd-16.c \
    $(PURL_JPEG_SOURCE)/src/jdatasrc.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdcoefct-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdcoefct-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdcolor-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdcolor-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdcolor-16.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jddctmgr-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jddctmgr-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jddiffct-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jddiffct-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jddiffct-16.c \
    $(PURL_JPEG_SOURCE)/src/jdhuff.c \
    $(PURL_JPEG_SOURCE)/src/jdicc.c \
    $(PURL_JPEG_SOURCE)/src/jdinput.c \
    $(PURL_JPEG_SOURCE)/src/jdlhuff.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdlossls-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdlossls-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdlossls-16.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdmainct-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdmainct-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdmainct-16.c \
    $(PURL_JPEG_SOURCE)/src/jdmarker.c \
    $(PURL_JPEG_SOURCE)/src/jdmaster.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdmerge-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdmerge-12.c \
    $(PURL_JPEG_SOURCE)/src/jdphuff.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdpostct-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdpostct-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdpostct-16.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdsample-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdsample-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jdsample-16.c \
    $(PURL_JPEG_SOURCE)/src/jdtrans.c \
    $(PURL_JPEG_SOURCE)/src/jerror.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jidctflt-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jidctflt-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jidctfst-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jidctfst-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jidctint-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jidctint-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jidctred-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jidctred-12.c \
    $(PURL_JPEG_SOURCE)/src/jmemmgr.c \
    $(PURL_JPEG_SOURCE)/src/jmemnobs.c \
    $(PURL_JPEG_SOURCE)/src/jpeg_nbits.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jquant1-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jquant1-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jquant2-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jquant2-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jutils-8.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jutils-12.c \
    $(PURL_JPEG_SOURCE)/src/wrapper/jutils-16.c
LOCAL_C_INCLUDES := $(LOCAL_PATH)/jpeg-config $(PURL_JPEG_SOURCE)/src
LOCAL_CFLAGS := -std=c11 -O2 -fvisibility=hidden -ffunction-sections -fdata-sections -fstack-protector-strong
ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
LOCAL_CFLAGS += -mno-outline-atomics
endif
include $(BUILD_STATIC_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := purl_owned_raster
LOCAL_SRC_FILES := owned_raster_guard.c owned_jpeg_validation.c
LOCAL_C_INCLUDES := $(LOCAL_PATH)/jpeg-config $(PURL_JPEG_SOURCE)/src
LOCAL_STATIC_LIBRARIES := purl_owned_jpeg
LOCAL_CFLAGS := -std=c11 -D_GNU_SOURCE -O2 -Wall -Wextra -Werror -fvisibility=hidden -fstack-protector-strong
ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
LOCAL_CFLAGS += -mno-outline-atomics
endif
LOCAL_LDFLAGS := -Wl,-z,defs,-z,relro,-z,now,-z,noexecstack -Wl,-z,max-page-size=16384,-z,common-page-size=16384
LOCAL_CFLAGS += -DPURL_RASTER_PROCESS=\"crypto.crab.app.purl:post_raster\"
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := purl_owned_ui
LOCAL_SRC_FILES := owned_ui_guard.c
LOCAL_CFLAGS := -std=c11 -D_GNU_SOURCE -O2 -Wall -Wextra -Werror -fvisibility=hidden -fstack-protector-strong
ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
LOCAL_CFLAGS += -mno-outline-atomics
endif
LOCAL_LDFLAGS := -Wl,-z,defs,-z,relro,-z,now,-z,noexecstack -Wl,-z,max-page-size=16384,-z,common-page-size=16384
LOCAL_CFLAGS += -DPURL_UI_PROCESS=\"crypto.crab.app.purl\"
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := purl_owned_transfer
LOCAL_SRC_FILES := owned_transfer_guard.c
LOCAL_CFLAGS := -std=c11 -D_GNU_SOURCE -O2 -Wall -Wextra -Werror -fvisibility=hidden -fstack-protector-strong
ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
LOCAL_CFLAGS += -mno-outline-atomics
endif
LOCAL_LDFLAGS := -Wl,-z,defs,-z,relro,-z,now,-z,noexecstack -Wl,-z,max-page-size=16384,-z,common-page-size=16384
include $(BUILD_SHARED_LIBRARY)
