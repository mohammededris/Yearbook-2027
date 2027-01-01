#include <jni.h>
#include <stdint.h>
#include <stddef.h>
#include <stdlib.h>
#include <string.h>

static JavaVM *g_photo_vm = NULL;
static jclass g_activity_cls = NULL;
static jmethodID g_open_picker_mid = NULL;
static jmethodID g_request_photo_mid = NULL;
static jmethodID g_request_photo_dates_mid = NULL;
static jmethodID g_delete_photo_mid = NULL;
static jmethodID g_open_tl_dialog_mid = NULL;
static jmethodID g_open_edit_tl_mid = NULL;
static jmethodID g_confirm_delete_tl_mid = NULL;
static jmethodID g_set_tl_onboard_done_mid = NULL;
static jmethodID g_save_timelapses_mid = NULL;
static jmethodID g_open_goal_dialog_mid = NULL;
static jmethodID g_open_edit_goal_mid = NULL;
static jmethodID g_confirm_delete_goal_mid = NULL;
static jmethodID g_open_settings_mid = NULL;
static jmethodID g_open_memory_dialog_mid = NULL;
static jmethodID g_confirm_delete_memory_mid = NULL;
static jmethodID g_set_theme_mid = NULL;
static jmethodID g_export_video_mid = NULL;
static jmethodID g_save_snapshot_mid = NULL;
static jmethodID g_load_snapshot_mid = NULL;
static jclass g_string_cls = NULL;
static jmethodID g_string_utf8_ctor = NULL;
static jstring g_utf8_name = NULL;

// Build a Java String from standard UTF-8 (ART's NewStringUTF rejects 4-byte emojis).
static jstring yearbook_new_jstring(JNIEnv *env, const uint8_t *utf8, uint64_t len) {
    if (!utf8 || len == 0) return (*env)->NewStringUTF(env, "");
    if (len > (uint64_t)INT32_MAX) len = (uint64_t)INT32_MAX;
    if (g_string_cls && g_string_utf8_ctor && g_utf8_name) {
        jbyteArray arr = (*env)->NewByteArray(env, (jsize)len);
        if (arr) {
            (*env)->SetByteArrayRegion(env, arr, 0, (jsize)len, (const jbyte *)utf8);
            jstring js = (jstring)(*env)->NewObject(env, g_string_cls, g_string_utf8_ctor, arr, g_utf8_name);
            (*env)->DeleteLocalRef(env, arr);
            if ((*env)->ExceptionCheck(env)) {
                (*env)->ExceptionClear(env);
                js = NULL;
            }
            if (js) return js;
        }
    }
    return (*env)->NewStringUTF(env, "");
}

void yearbook_photo_bridge_init(JavaVM *vm) {
    g_photo_vm = vm;
    JNIEnv *env = NULL;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK || !env) return;
    jclass local = (*env)->FindClass(env, "com/edris/yearbook2027/MainActivity");
    if (!local) {
        (*env)->ExceptionClear(env);
        return;
    }
    g_activity_cls = (jclass)(*env)->NewGlobalRef(env, local);
    (*env)->DeleteLocalRef(env, local);
    if (!g_activity_cls) return;
    g_open_picker_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openPhotoPicker", "(IIIZLjava/lang/String;)V");
    g_request_photo_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "requestPhoto", "(III)V");
    g_request_photo_dates_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "requestPhotoDates", "(I)V");
    g_delete_photo_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "deletePhoto", "(III)V");
    g_open_tl_dialog_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openTimelapseDialog", "()V");
    g_open_edit_tl_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openEditTimelapseDialog", "(ILjava/lang/String;)V");
    g_confirm_delete_tl_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "confirmDeleteTimelapse", "(ILjava/lang/String;)V");
    g_set_tl_onboard_done_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "setTlOnboardDone", "(Z)V");
    g_save_timelapses_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "saveTimelapses", "(Ljava/lang/String;)V");
    g_open_goal_dialog_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openGoalDialog", "(ZLjava/lang/String;)V");
    g_open_edit_goal_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openEditGoalDialog", "(ZJLjava/lang/String;)V");
    g_confirm_delete_goal_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "confirmDeleteGoal", "(ZJLjava/lang/String;)V");
    g_open_settings_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openSettingsDialog", "(Ljava/lang/String;IILjava/lang/String;)V");
    g_open_memory_dialog_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openMemoryDialog", "(Ljava/lang/String;IIILjava/lang/String;)V");
    g_confirm_delete_memory_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "confirmDeleteMemory", "(IILjava/lang/String;)V");
    g_set_theme_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "setThemeDark", "(Z)V");
    g_export_video_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openVideoExportDialog", "(IILjava/lang/String;)V");
    g_save_snapshot_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "saveSnapshot", "([B)V");
    g_load_snapshot_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "loadSnapshot", "()[B");
    jclass str_local = (*env)->FindClass(env, "java/lang/String");
    if (str_local) {
        g_string_cls = (jclass)(*env)->NewGlobalRef(env, str_local);
        (*env)->DeleteLocalRef(env, str_local);
        if (g_string_cls) {
            g_string_utf8_ctor = (*env)->GetMethodID(env, g_string_cls, "<init>", "([BLjava/lang/String;)V");
        }
    }
    jstring utf8_local = (*env)->NewStringUTF(env, "UTF-8");
    if (utf8_local) {
        g_utf8_name = (jstring)(*env)->NewGlobalRef(env, utf8_local);
        (*env)->DeleteLocalRef(env, utf8_local);
    }
}

static JNIEnv *yearbook_attach_env(int *did_attach) {
    *did_attach = 0;
    if (!g_photo_vm) return NULL;
    JNIEnv *env = NULL;
    jint rc = (*g_photo_vm)->GetEnv(g_photo_vm, (void **)&env, JNI_VERSION_1_6);
    if (rc == JNI_EDETACHED) {
        if ((*g_photo_vm)->AttachCurrentThread(g_photo_vm, &env, NULL) != JNI_OK) return NULL;
        *did_attach = 1;
    } else if (rc != JNI_OK) {
        return NULL;
    }
    return env;
}

#define YB_BEGIN(mid) \
    do { \
        if (!g_activity_cls || !(mid)) return; \
        int did_attach = 0; \
        JNIEnv *env = yearbook_attach_env(&did_attach); \
        if (!env) return;

#define YB_END() \
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env); \
        if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm); \
    } while (0)

__attribute__((visibility("default")))
void yearbook_open_photo_picker(uint32_t tl_id, uint32_t month, uint32_t day, uint32_t front_cam, const uint8_t *name, uint64_t len) {
    YB_BEGIN(g_open_picker_mid)
    jstring js = yearbook_new_jstring(env, name, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_picker_mid, (jint)tl_id, (jint)month, (jint)day, (jboolean)(front_cam ? JNI_TRUE : JNI_FALSE), js);
    if (js) (*env)->DeleteLocalRef(env, js);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_request_photo(uint32_t tl_id, uint32_t month, uint32_t day) {
    YB_BEGIN(g_request_photo_mid)
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_request_photo_mid, (jint)tl_id, (jint)month, (jint)day);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_request_photo_dates(uint32_t tl_id) {
    YB_BEGIN(g_request_photo_dates_mid)
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_request_photo_dates_mid, (jint)tl_id);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_delete_photo(uint32_t tl_id, uint32_t month, uint32_t day) {
    YB_BEGIN(g_delete_photo_mid)
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_delete_photo_mid, (jint)tl_id, (jint)month, (jint)day);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_open_timelapse_dialog(void) {
    YB_BEGIN(g_open_tl_dialog_mid)
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_tl_dialog_mid);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_open_edit_timelapse_dialog(uint32_t tl_id, const uint8_t *name, uint64_t len) {
    YB_BEGIN(g_open_edit_tl_mid)
    jstring js = yearbook_new_jstring(env, name, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_edit_tl_mid, (jint)tl_id, js);
    if (js) (*env)->DeleteLocalRef(env, js);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_confirm_delete_timelapse(uint32_t tl_id, const uint8_t *name, uint64_t len) {
    YB_BEGIN(g_confirm_delete_tl_mid)
    jstring js = yearbook_new_jstring(env, name, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_confirm_delete_tl_mid, (jint)tl_id, js);
    if (js) (*env)->DeleteLocalRef(env, js);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_set_tl_onboard_done(uint32_t done) {
    YB_BEGIN(g_set_tl_onboard_done_mid)
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_set_tl_onboard_done_mid, (jboolean)(done ? JNI_TRUE : JNI_FALSE));
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_save_timelapses(const uint8_t *data, uint64_t len) {
    YB_BEGIN(g_save_timelapses_mid)
    jstring js = yearbook_new_jstring(env, data, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_save_timelapses_mid, js);
    if (js) (*env)->DeleteLocalRef(env, js);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_open_goal_dialog(uint32_t is_ick, const uint8_t *prefill, uint64_t len) {
    YB_BEGIN(g_open_goal_dialog_mid)
    jstring js = yearbook_new_jstring(env, prefill, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_goal_dialog_mid, (jboolean)(is_ick ? JNI_TRUE : JNI_FALSE), js);
    if (js) (*env)->DeleteLocalRef(env, js);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_open_edit_goal_dialog(uint32_t is_ick, uint64_t id, const uint8_t *title, uint64_t len) {
    YB_BEGIN(g_open_edit_goal_mid)
    jstring js = yearbook_new_jstring(env, title, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_edit_goal_mid, (jboolean)(is_ick ? JNI_TRUE : JNI_FALSE), (jlong)id, js);
    if (js) (*env)->DeleteLocalRef(env, js);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_confirm_delete_goal(uint32_t is_ick, uint64_t id, const uint8_t *title, uint64_t len) {
    YB_BEGIN(g_confirm_delete_goal_mid)
    jstring js = yearbook_new_jstring(env, title, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_confirm_delete_goal_mid, (jboolean)(is_ick ? JNI_TRUE : JNI_FALSE), (jlong)id, js);
    if (js) (*env)->DeleteLocalRef(env, js);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_open_settings(const uint8_t *code, uint64_t len, uint32_t weekend, uint32_t week_start, const uint8_t *snapshot, uint64_t slen) {
    YB_BEGIN(g_open_settings_mid)
    jstring js = yearbook_new_jstring(env, code, len);
    jstring jsnap = yearbook_new_jstring(env, snapshot, slen);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_settings_mid, js, (jint)weekend, (jint)week_start, jsnap);
    if (js) (*env)->DeleteLocalRef(env, js);
    if (jsnap) (*env)->DeleteLocalRef(env, jsnap);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_open_memory_dialog(const uint8_t *title, uint64_t tlen, uint32_t month, uint32_t day, uint32_t mood, const uint8_t *prefill, uint64_t plen) {
    YB_BEGIN(g_open_memory_dialog_mid)
    jstring jt = yearbook_new_jstring(env, title, tlen);
    jstring jp = yearbook_new_jstring(env, prefill, plen);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_memory_dialog_mid, jt, (jint)month, (jint)day, (jint)mood, jp);
    if (jt) (*env)->DeleteLocalRef(env, jt);
    if (jp) (*env)->DeleteLocalRef(env, jp);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_confirm_delete_memory(uint32_t month, uint32_t day, const uint8_t *label, uint64_t llen) {
    YB_BEGIN(g_confirm_delete_memory_mid)
    jstring jl = yearbook_new_jstring(env, label, llen);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_confirm_delete_memory_mid, (jint)month, (jint)day, jl);
    if (jl) (*env)->DeleteLocalRef(env, jl);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_set_theme(uint32_t dark) {
    YB_BEGIN(g_set_theme_mid)
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_set_theme_mid, (jboolean)(dark ? JNI_TRUE : JNI_FALSE));
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_export_video(uint32_t tl_id, uint32_t month_filter, const uint8_t *name, uint64_t len) {
    YB_BEGIN(g_export_video_mid)
    jstring js = yearbook_new_jstring(env, name, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_export_video_mid, (jint)tl_id, (jint)month_filter, js);
    if (js) (*env)->DeleteLocalRef(env, js);
    YB_END();
}

__attribute__((visibility("default")))
void yearbook_save_snapshot(const uint8_t *data, uint64_t len) {
    if (!data || len == 0 || len > (uint64_t)INT32_MAX) return;
    YB_BEGIN(g_save_snapshot_mid)
    jbyteArray arr = (*env)->NewByteArray(env, (jsize)len);
    if (arr) {
        (*env)->SetByteArrayRegion(env, arr, 0, (jsize)len, (const jbyte *)data);
        (*env)->CallStaticVoidMethod(env, g_activity_cls, g_save_snapshot_mid, arr);
        (*env)->DeleteLocalRef(env, arr);
    }
    YB_END();
}

__attribute__((visibility("default")))
uint64_t yearbook_load_snapshot(uint8_t *out, uint64_t cap) {
    if (!g_activity_cls || !g_load_snapshot_mid) return 0;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return 0;
    uint64_t result = 0;
    jbyteArray arr = (jbyteArray)(*env)->CallStaticObjectMethod(env, g_activity_cls, g_load_snapshot_mid);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        arr = NULL;
    }
    if (arr) {
        jsize len = (*env)->GetArrayLength(env, arr);
        if (len > 0) {
            result = (uint64_t)len;
            if (out && cap >= result) {
                (*env)->GetByteArrayRegion(env, arr, 0, len, (jbyte *)out);
            }
        }
        (*env)->DeleteLocalRef(env, arr);
    }
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
    return result;
}
