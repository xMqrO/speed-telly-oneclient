package dev.sprintbridge.client;

/** Lets the mouse-helper mixin ask whether the bridge owns the camera. */
public final class CameraLock {
    public static boolean engaged() {
        return SprintBridge.controlsLook();
    }

    private CameraLock() {}
}
