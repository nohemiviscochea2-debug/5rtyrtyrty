#ifndef KUBELAUNCH_BRIDGE_H
#define KUBELAUNCH_BRIDGE_H

#include <jni.h>
#include <stdint.h>
#include <android/native_window.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef enum {
    KUBE_EVENT_NONE = 0,
    KUBE_EVENT_KEY = 1,
    KUBE_EVENT_CHAR = 2,
    KUBE_EVENT_MOUSE_BUTTON = 3,
    KUBE_EVENT_CURSOR_POS = 4,
    KUBE_EVENT_CURSOR_DELTA = 5,
    KUBE_EVENT_SCROLL = 6,
    KUBE_EVENT_WINDOW_RESIZE = 7,
    KUBE_EVENT_GAMEPAD_BUTTON = 8,
    KUBE_EVENT_GAMEPAD_AXIS = 9
} KubeEventType;

typedef struct {
    int32_t type;
    int32_t code;
    int32_t action;
    int32_t mods;
    double x;
    double y;
} KubeInputEvent;

// Exported hooks consumed by patched GLFW / lwjgl2-glfw / MojoSDL runtimes
ANativeWindow* kube_get_native_window(void);
void kube_get_window_size(int32_t* out_width, int32_t* out_height);
int kube_poll_input_event(KubeInputEvent* out_event);
void kube_push_input_event(const KubeInputEvent* ev);
void kube_set_grabbed(int grabbed);
int kube_is_grabbed(void);
void kube_log_line(const char* level, const char* tag, const char* message);

#ifdef __cplusplus
}
#endif

#endif // KUBELAUNCH_BRIDGE_H
