package com.chetsada.boltrate.capture

class CaptureSurfaceSize(width: Int, height: Int) {
    var width: Int = width
        private set
    var height: Int = height
        private set

    fun update(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        if (width == this.width && height == this.height) return false
        this.width = width
        this.height = height
        return true
    }
}
