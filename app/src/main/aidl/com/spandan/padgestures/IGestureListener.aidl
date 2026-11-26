package com.spandan.padgestures;

interface IGestureListener {
    oneway void onGesture(String gestureKey, String actionName) = 1;
}
