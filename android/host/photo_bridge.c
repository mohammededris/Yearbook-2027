#include <jni.h>
#include <stdint.h>
#include <stddef.h>
#include <stdlib.h>
#include <string.h>

static JavaVM *g_photo_vm = NULL;
static jclass g_activity_cls = NULL;
static jmethodID g_open_picker_mid = NULL;
static jmethodID g_delete_photo_mid = NULL;
static jmethodID g_open_goal_dialog_mid = NULL;
static jmethodID g_open_edit_goal_mid = NULL;
static jmethodID g_confirm_delete_goal_mid = NULL;
static jmethodID g_open_settings_mid = NULL;
static jmethodID g_open_memory_dialog_mid = NULL;
static jmethodID g_confirm_delete_memory_mid = NULL;
static jmethodID g_set_theme_mid = NULL;
static jmethodID g_export_video_mid = NULL;

static jstring yearbook_new_jstring(JNIEnv *env, const uint8_t *utf8, uint64_t len) {
    if (!utf8 || len == 0) return (*env)->NewStringUTF(env, "");
    char *buf = (char *)malloc((size_t)len + 1u);
    if (!buf) return (*env)->NewStringUTF(env, "");
    memcpy(buf, utf8, (size_t)len);
    buf[len] = '\0';
    jstring js = (*env)->NewStringUTF(env, buf);
    free(buf);
    return js;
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
    g_open_picker_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openPhotoPicker", "(II)V");
    g_delete_photo_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "deletePhoto", "(II)V");
    g_open_goal_dialog_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openGoalDialog", "(Ljava/lang/String;)V");
    g_open_edit_goal_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openEditGoalDialog", "(JLjava/lang/String;)V");
    g_confirm_delete_goal_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "confirmDeleteGoal", "(JLjava/lang/String;)V");
    g_open_settings_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openSettingsDialog", "(Ljava/lang/String;II)V");
    g_open_memory_dialog_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openMemoryDialog", "(Ljava/lang/String;IIILjava/lang/String;)V");
    g_confirm_delete_memory_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "confirmDeleteMemory", "(IILjava/lang/String;)V");
    g_set_theme_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "setThemeDark", "(Z)V");
    g_export_video_mid = (*env)->GetStaticMethodID(env, g_activity_cls, "openVideoExportDialog", "(I)V");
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

__attribute__((visibility("default")))
void yearbook_open_photo_picker(uint32_t month, uint32_t day) {
    if (!g_activity_cls || !g_open_picker_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_picker_mid, (jint)month, (jint)day);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}

__attribute__((visibility("default")))
void yearbook_delete_photo(uint32_t month, uint32_t day) {
    if (!g_activity_cls || !g_delete_photo_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_delete_photo_mid, (jint)month, (jint)day);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}

__attribute__((visibility("default")))
void yearbook_open_goal_dialog(const uint8_t *prefill, uint64_t len) {
    if (!g_activity_cls || !g_open_goal_dialog_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    jstring js = yearbook_new_jstring(env, prefill, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_goal_dialog_mid, js);
    if (js) (*env)->DeleteLocalRef(env, js);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}

__attribute__((visibility("default")))
void yearbook_open_edit_goal_dialog(uint64_t id, const uint8_t *title, uint64_t len) {
    if (!g_activity_cls || !g_open_edit_goal_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    jstring js = yearbook_new_jstring(env, title, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_edit_goal_mid, (jlong)id, js);
    if (js) (*env)->DeleteLocalRef(env, js);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}

__attribute__((visibility("default")))
void yearbook_confirm_delete_goal(uint64_t id, const uint8_t *title, uint64_t len) {
    if (!g_activity_cls || !g_confirm_delete_goal_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    jstring js = yearbook_new_jstring(env, title, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_confirm_delete_goal_mid, (jlong)id, js);
    if (js) (*env)->DeleteLocalRef(env, js);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}

__attribute__((visibility("default")))
void yearbook_open_settings(const uint8_t *code, uint64_t len, uint32_t weekend, uint32_t week_start) {
    if (!g_activity_cls || !g_open_settings_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    jstring js = yearbook_new_jstring(env, code, len);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_settings_mid, js, (jint)weekend, (jint)week_start);
    if (js) (*env)->DeleteLocalRef(env, js);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}

__attribute__((visibility("default")))
void yearbook_open_memory_dialog(const uint8_t *title, uint64_t tlen, uint32_t month, uint32_t day, uint32_t mood, const uint8_t *prefill, uint64_t plen) {
    if (!g_activity_cls || !g_open_memory_dialog_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    jstring jt = yearbook_new_jstring(env, title, tlen);
    jstring jp = yearbook_new_jstring(env, prefill, plen);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_open_memory_dialog_mid, jt, (jint)month, (jint)day, (jint)mood, jp);
    if (jt) (*env)->DeleteLocalRef(env, jt);
    if (jp) (*env)->DeleteLocalRef(env, jp);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}

__attribute__((visibility("default")))
void yearbook_confirm_delete_memory(uint32_t month, uint32_t day, const uint8_t *label, uint64_t llen) {
    if (!g_activity_cls || !g_confirm_delete_memory_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    jstring jl = yearbook_new_jstring(env, label, llen);
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_confirm_delete_memory_mid, (jint)month, (jint)day, jl);
    if (jl) (*env)->DeleteLocalRef(env, jl);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}

__attribute__((visibility("default")))
void yearbook_set_theme(uint32_t dark) {
    if (!g_activity_cls || !g_set_theme_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_set_theme_mid, (jboolean)(dark ? JNI_TRUE : JNI_FALSE));
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}

__attribute__((visibility("default")))
void yearbook_export_video(uint32_t month_filter) {
    if (!g_activity_cls || !g_export_video_mid) return;
    int did_attach = 0;
    JNIEnv *env = yearbook_attach_env(&did_attach);
    if (!env) return;
    (*env)->CallStaticVoidMethod(env, g_activity_cls, g_export_video_mid, (jint)month_filter);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (did_attach) (*g_photo_vm)->DetachCurrentThread(g_photo_vm);
}
