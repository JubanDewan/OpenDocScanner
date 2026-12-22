LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := opendoc_cv
LOCAL_SRC_FILES := \
    jni_bridge.cpp \
    edge_quad.cpp \
    filters.cpp \
    inpaint.cpp \
    segmentation.cpp \
    photo_restore.cpp
LOCAL_CPPFLAGS := -std=c++17 -O3 -ffast-math -Wall
LOCAL_LDLIBS := -llog -ljnigraphics -lm
include $(BUILD_SHARED_LIBRARY)
