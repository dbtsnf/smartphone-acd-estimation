package org.acd.study;

enum CameraPermission {
    START, REQUEST, DENIED;

    static CameraPermission decide(boolean granted, boolean receivedResult) {
        if (granted) return START;
        return receivedResult ? DENIED : REQUEST;
    }
}
