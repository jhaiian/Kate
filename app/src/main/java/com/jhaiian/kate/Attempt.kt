package com.jhaiian.kate

inline fun attempt(block: () -> Unit) {
    try {
        block()
    } catch (_: Throwable) {
    }
}
