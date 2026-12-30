#include "kubelaunch_bridge.h"

#include <android/native_window_jni.h>
#include <EGL/egl.h>
#include <pthread.h>
#include <string.h>

#define EVENT_QUEUE_SIZE 512

static pthread_mutex_t g_window_mutex = PTHREAD_MUTEX_INITIALIZER;
static ANativeWindow* g_native_window = NULL;
static int32_t g_win_width = 0;
static int32_t g_win_height = 0;
static volatile int g_cursor_grabbed = 0;

static pthread_mutex_t g_queue_mutex = PTHREAD_MUTEX_INITIALIZER;
static KubeInputEvent g_event_queue[EVENT_QUEUE_SIZE];
static int g_head = 0;
static int g_tail = 0;

ANativeWindow* kube_get_native_window(void) {
    pthread_mutex_lock(&g_window_mutex);
    ANativeWindow* win = g_native_window;
    pthread_mutex_unlock(&g_window_mutex);
    return win;
}

void kube_get_window_size(int32_t* out_width, int32_t* out_height) {
    pthread_mutex_lock(&g_window_mutex);
    if (out_width) *out_width = g_win_width;
    if (out_height) *out_height = g_win_height;
    pthread_mutex_unlock(&g_window_mutex);
}

void kube_push_input_event(const KubeInputEvent* ev) {
    if (!ev) return;
    pthread_mutex_lock(&g_queue_mutex);
    int next = (g_head + 1) % EVENT_QUEUE_SIZE;
    if (next != g_tail) {
        g_event_queue[g_head] = *ev;
        g_head = next;
    }
    pthread_mutex_unlock(&g_queue_mutex);
}

int kube_poll_input_event(KubeInputEvent* out_event) {
    if (!out_event) return 0;
    pthread_mutex_lock(&g_queue_mutex);
    if (g_tail == g_head) {
        pthread_mutex_unlock(&g_queue_mutex);
        return 0;
    }
    *out_event = g_event_queue[g_tail];
    g_tail = (g_tail + 1) % EVENT_QUEUE_SIZE;
    pthread_mutex_unlock(&g_queue_mutex);
    return 1;
}

void kube_set_grabbed(int grabbed) {
    g_cursor_grabbed = grabbed ? 1 : 0;
}

int kube_is_grabbed(void) {
    return g_cursor_grabbed;
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeSetSurface(
    JNIEnv* env, jobject thiz, jobject surface, jint width, jint height
) {
    (void)thiz;
    pthread_mutex_lock(&g_window_mutex);
    if (g_native_window) {
        ANativeWindow_release(g_native_window);
        g_native_window = NULL;
    }
    if (surface) {
        g_native_window = ANativeWindow_fromSurface(env, surface);
        g_win_width = width;
        g_win_height = height;
        ANativeWindow_setBuffersGeometry(g_native_window, width, height, 0);
    } else {
        g_win_width = 0;
        g_win_height = 0;
    }
    pthread_mutex_unlock(&g_window_mutex);

    KubeInputEvent resize_ev = {
        .type = KUBE_EVENT_WINDOW_RESIZE,
        .x = (double)width,
        .y = (double)height
    };
    kube_push_input_event(&resize_ev);
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeSendKey(
    JNIEnv* env, jobject thiz, jint glfwKey, jint action, jint mods
) {
    (void)env; (void)thiz;
    KubeInputEvent ev = {
        .type = KUBE_EVENT_KEY,
        .code = glfwKey,
        .action = action,
        .mods = mods
    };
    kube_push_input_event(&ev);
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeSendCursorDelta(
    JNIEnv* env, jobject thiz, jdouble dx, jdouble dy
) {
    (void)env; (void)thiz;
    KubeInputEvent ev = {
        .type = KUBE_EVENT_CURSOR_DELTA,
        .x = dx,
        .y = dy
    };
    kube_push_input_event(&ev);
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeSendMouseButton(
    JNIEnv* env, jobject thiz, jint button, jint action
) {
    (void)env; (void)thiz;
    KubeInputEvent ev = {
        .type = KUBE_EVENT_MOUSE_BUTTON,
        .code = button,
        .action = action
    };
    kube_push_input_event(&ev);
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeProbeEglInfo(JNIEnv* env, jobject thiz) {
    (void)thiz;
    EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (display == EGL_NO_DISPLAY) {
        return (*env)->NewStringUTF(env, "EGL no disponible");
    }
    EGLint major = 0, minor = 0;
    if (!eglInitialize(display, &major, &minor)) {
        return (*env)->NewStringUTF(env, "eglInitialize falló");
    }
    const char* vendor = eglQueryString(display, EGL_VENDOR);
    const char* version = eglQueryString(display, EGL_VERSION);
    char out[256];
    snprintf(out, sizeof(out), "EGL %d.%d | %s (%s)", major, minor,
             vendor ? vendor : "?", version ? version : "?");
    eglTerminate(display);
    return (*env)->NewStringUTF(env, out);
}
