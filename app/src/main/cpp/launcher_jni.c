#include "kubelaunch_bridge.h"

#include <android/log.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define LOG_TAG "KubeLaunchJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Firma real de JLI_Launch en libjli.so (OpenJDK Android multiarch / 17-25)
typedef int (*JLI_Launch_func)(
    int argc, char** argv,
    int jargc, const char** jargv,
    int appclassc, const char** appclassv,
    const char* fullversion,
    const char* dotversion,
    const char* pname,
    const char* lname,
    jboolean javaargs,
    jboolean cpwildcard,
    jboolean javaw,
    jint ergo
);

// Firma real de JNI_CreateJavaVM en libjvm.so (fallback)
typedef jint (*JNI_CreateJavaVM_func)(JavaVM** pvm, void** penv, void* args);

static JavaVM* g_android_vm = NULL;
static jobject g_log_callback = NULL;
static jmethodID g_on_log_line_method = NULL;
static FILE* g_log_file = NULL;
static int g_stdout_pipe[2] = {-1, -1};
static pthread_t g_log_thread;
static volatile int g_log_running = 0;

jint JNI_OnLoad(JavaVM* vm, void* reserved) {
    (void)reserved;
    g_android_vm = vm;
    LOGI("libkubelaunch.so cargada (page size runtime: %ld bytes)", sysconf(_SC_PAGESIZE));
    return JNI_VERSION_1_6;
}

void kube_log_line(const char* level, const char* tag, const char* message) {
    if (!message) return;

    if (g_log_file) {
        fprintf(g_log_file, "[%s] [%s] %s\n", level ? level : "INFO", tag ? tag : "JVM", message);
        fflush(g_log_file);
    }

    if (g_android_vm && g_log_callback && g_on_log_line_method) {
        JNIEnv* env = NULL;
        int attached = 0;
        if ((*g_android_vm)->GetEnv(g_android_vm, (void**)&env, JNI_VERSION_1_6) == JNI_EDETACHED) {
            if ((*g_android_vm)->AttachCurrentThread(g_android_vm, &env, NULL) == JNI_OK) {
                attached = 1;
            }
        }
        if (env) {
            jstring jLevel = (*env)->NewStringUTF(env, level ? level : "INFO");
            jstring jMsg = (*env)->NewStringUTF(env, message);
            (*env)->CallVoidMethod(env, g_log_callback, g_on_log_line_method, jLevel, jMsg);
            if ((*env)->ExceptionCheck(env)) {
                (*env)->ExceptionClear(env);
            }
            (*env)->DeleteLocalRef(env, jLevel);
            (*env)->DeleteLocalRef(env, jMsg);
            if (attached) {
                (*g_android_vm)->DetachCurrentThread(g_android_vm);
            }
        }
    }
}

static void* log_reader_thread(void* arg) {
    (void)arg;
    char buf[4096];
    char line[4096];
    size_t line_pos = 0;

    while (g_log_running) {
        ssize_t n = read(g_stdout_pipe[0], buf, sizeof(buf) - 1);
        if (n <= 0) break;
        for (ssize_t i = 0; i < n; i++) {
            char c = buf[i];
            if (c == '\n' || line_pos >= sizeof(line) - 1) {
                line[line_pos] = '\0';
                if (line_pos > 0) {
                    const char* level = "INFO";
                    if (strstr(line, "ERROR") || strstr(line, "Exception") || strstr(line, "FATAL")) {
                        level = "ERROR";
                    } else if (strstr(line, "WARN")) {
                        level = "WARN";
                    }
                    kube_log_line(level, "MC", line);
                }
                line_pos = 0;
            } else if (c != '\r') {
                line[line_pos++] = c;
            }
        }
    }
    return NULL;
}

JNIEXPORT jboolean JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeInitLogger(
    JNIEnv* env, jobject thiz, jstring logPath, jobject callback
) {
    (void)thiz;
    const char* path = (*env)->GetStringUTFChars(env, logPath, NULL);
    if (g_log_file) {
        fclose(g_log_file);
        g_log_file = NULL;
    }
    g_log_file = fopen(path, "w");
    (*env)->ReleaseStringUTFChars(env, logPath, path);

    if (g_log_callback) {
        (*env)->DeleteGlobalRef(env, g_log_callback);
        g_log_callback = NULL;
    }
    if (callback) {
        g_log_callback = (*env)->NewGlobalRef(env, callback);
        jclass cls = (*env)->GetObjectClass(env, callback);
        g_on_log_line_method = (*env)->GetMethodID(env, cls, "onNativeLog", "(Ljava/lang/String;Ljava/lang/String;)V");
    }

    if (pipe(g_stdout_pipe) == 0) {
        dup2(g_stdout_pipe[1], STDOUT_FILENO);
        dup2(g_stdout_pipe[1], STDERR_FILENO);
        g_log_running = 1;
        pthread_create(&g_log_thread, NULL, log_reader_thread, NULL);
    }

    return g_log_file != NULL ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeSetEnv(
    JNIEnv* env, jobject thiz, jstring jKey, jstring jValue
) {
    (void)thiz;
    const char* key = (*env)->GetStringUTFChars(env, jKey, NULL);
    const char* value = (*env)->GetStringUTFChars(env, jValue, NULL);
    int res = setenv(key, value, 1);
    (*env)->ReleaseStringUTFChars(env, jKey, key);
    (*env)->ReleaseStringUTFChars(env, jValue, value);
    return res;
}

JNIEXPORT jlong JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeGetPageSize(JNIEnv* env, jobject thiz) {
    (void)env;
    (void)thiz;
    return (jlong)sysconf(_SC_PAGESIZE);
}

JNIEXPORT jint JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeLaunchJvm(
    JNIEnv* env,
    jobject thiz,
    jstring jJavaHome,
    jstring jGameDir,
    jstring jRendererLib,
    jobjectArray jArgs
) {
    (void)thiz;
    const char* java_home = (*env)->GetStringUTFChars(env, jJavaHome, NULL);
    const char* game_dir = (*env)->GetStringUTFChars(env, jGameDir, NULL);
    const char* renderer_lib = (*env)->GetStringUTFChars(env, jRendererLib, NULL);

    if (chdir(game_dir) != 0) {
        LOGE("No se pudo cambiar al directorio de instancia: %s (%s)", game_dir, strerror(errno));
    }

    // 1) Precargar librería de renderizado seleccionada (Holy GL4ES / LTW / Zink / Turnip / Freedreno)
    if (renderer_lib && strlen(renderer_lib) > 0) {
        void* r_handle = dlopen(renderer_lib, RTLD_NOW | RTLD_GLOBAL);
        if (!r_handle) {
            char msg[512];
            snprintf(msg, sizeof(msg), "ERROR al cargar renderizador %s: %s", renderer_lib, dlerror());
            kube_log_line("WARN", "Renderer", msg);
        } else {
            char msg[512];
            snprintf(msg, sizeof(msg), "Renderizador cargado correctamente: %s", renderer_lib);
            kube_log_line("INFO", "Renderer", msg);
        }
    }

    // 2) Buscar y cargar libjli.so de OpenJDK Android
    char jli_path[1024];
    snprintf(jli_path, sizeof(jli_path), "%s/lib/jli/libjli.so", java_home);
    void* jli_handle = dlopen(jli_path, RTLD_NOW | RTLD_GLOBAL);
    if (!jli_handle) {
        // Layout Java 8: lib/aarch64/jli/libjli.so o lib/arm/jli/libjli.so
        snprintf(jli_path, sizeof(jli_path), "%s/lib/aarch64/jli/libjli.so", java_home);
        jli_handle = dlopen(jli_path, RTLD_NOW | RTLD_GLOBAL);
    }
    if (!jli_handle) {
        snprintf(jli_path, sizeof(jli_path), "%s/lib/arm/jli/libjli.so", java_home);
        jli_handle = dlopen(jli_path, RTLD_NOW | RTLD_GLOBAL);
    }

    jsize argc = (*env)->GetArrayLength(env, jArgs);
    char** argv = (char**)calloc((size_t)argc + 1, sizeof(char*));
    for (jsize i = 0; i < argc; i++) {
        jstring s = (jstring)(*env)->GetObjectArrayElement(env, jArgs, i);
        const char* c = (*env)->GetStringUTFChars(env, s, NULL);
        argv[i] = strdup(c);
        (*env)->ReleaseStringUTFChars(env, s, c);
        (*env)->DeleteLocalRef(env, s);
    }

    int exit_code = -1;

    if (jli_handle) {
        JLI_Launch_func pJLI_Launch = (JLI_Launch_func)dlsym(jli_handle, "JLI_Launch");
        if (pJLI_Launch) {
            kube_log_line("INFO", "JVM", "Iniciando OpenJDK mediante JLI_Launch...");
            exit_code = pJLI_Launch(
                argc, argv,
                0, NULL,
                0, NULL,
                "1.0", "1.0",
                "java", "openjdk",
                JNI_FALSE, JNI_TRUE, JNI_FALSE, 0
            );
        } else {
            kube_log_line("ERROR", "JVM", "Símbolo JLI_Launch no encontrado en libjli.so");
            exit_code = -3;
        }
    } else {
        // Fallback: libjvm.so -> JNI_CreateJavaVM
        char jvm_path[1024];
        snprintf(jvm_path, sizeof(jvm_path), "%s/lib/server/libjvm.so", java_home);
        void* jvm_handle = dlopen(jvm_path, RTLD_NOW | RTLD_GLOBAL);
        if (!jvm_handle) {
            char msg[1200];
            snprintf(msg, sizeof(msg), "No se encontró libjli.so ni libjvm.so en %s: %s", java_home, dlerror());
            kube_log_line("ERROR", "JVM", msg);
            exit_code = -2;
        } else {
            JNI_CreateJavaVM_func pCreateVM = (JNI_CreateJavaVM_func)dlsym(jvm_handle, "JNI_CreateJavaVM");
            if (pCreateVM) {
                kube_log_line("INFO", "JVM", "libjvm.so localizada. Use libjli.so para arranque completo de MainClass.");
                exit_code = -4;
            } else {
                kube_log_line("ERROR", "JVM", "Símbolo JNI_CreateJavaVM no encontrado en libjvm.so");
                exit_code = -5;
            }
        }
    }

    for (jsize i = 0; i < argc; i++) {
        free(argv[i]);
    }
    free(argv);

    (*env)->ReleaseStringUTFChars(env, jJavaHome, java_home);
    (*env)->ReleaseStringUTFChars(env, jGameDir, game_dir);
    (*env)->ReleaseStringUTFChars(env, jRendererLib, renderer_lib);
    return exit_code;
}
