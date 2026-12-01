package com.rexity.mobilestudio.feature.studio

import androidx.compose.ui.geometry.Offset
import com.rexity.mobilestudio.core.model.Vector3Data
import kotlin.math.*

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )
    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, 0f)
    }
}

data class OrbitCamera(
    val target: Vec3 = Vec3(0f, 1f, 0f),
    val distance: Float = 28f,
    val yaw: Float = 0.65f,   // horizontal angle in radians
    val pitch: Float = 0.42f,  // vertical elevation in radians
    val fovDegrees: Float = 60f
) {
    fun eyePosition(): Vec3 {
        val clampedPitch = pitch.coerceIn(-1.35f, 1.45f)
        val cp = cos(clampedPitch)
        val sp = sin(clampedPitch)
        val cy = cos(yaw)
        val sy = sin(yaw)
        val offset = Vec3(
            x = distance * cp * sy,
            y = distance * sp,
            z = distance * cp * cy
        )
        return target + offset
    }

    fun rightVector(): Vec3 {
        val forward = (target - eyePosition()).normalized()
        return forward.cross(Vec3(0f, 1f, 0f)).normalized()
    }

    fun cameraUpVector(): Vec3 {
        val forward = (target - eyePosition()).normalized()
        val right = rightVector()
        return right.cross(forward).normalized()
    }
}

object Viewport3DMath {

    fun rotateEulerDegrees(point: Vec3, deg: Vector3Data): Vec3 {
        val rx = Math.toRadians(deg.x.toDouble()).toFloat()
        val ry = Math.toRadians(deg.y.toDouble()).toFloat()
        val rz = Math.toRadians(deg.z.toDouble()).toFloat()

        // Rotate around X
        val cx = cos(rx); val sx = sin(rx)
        val y1 = point.y * cx - point.z * sx
        val z1 = point.y * sx + point.z * cx
        var p = Vec3(point.x, y1, z1)

        // Rotate around Y
        val cy = cos(ry); val sy = sin(ry)
        val x2 = p.x * cy + p.z * sy
        val z2 = -p.x * sy + p.z * cy
        p = Vec3(x2, p.y, z2)

        // Rotate around Z
        val cz = cos(rz); val sz = sin(rz)
        val x3 = p.x * cz - p.y * sz
        val y3 = p.x * sz + p.y * cz
        return Vec3(x3, y3, p.z)
    }

    fun worldToScreen(
        world: Vec3,
        camera: OrbitCamera,
        viewportWidth: Float,
        viewportHeight: Float
    ): Pair<Offset, Float>? {
        val eye = camera.eyePosition()
        val forward = (camera.target - eye).normalized()
        val right = forward.cross(Vec3(0f, 1f, 0f)).normalized()
        val up = right.cross(forward).normalized()

        val rel = world - eye
        val camX = rel.dot(right)
        val camY = rel.dot(up)
        val camZ = rel.dot(forward) // positive = in front of camera

        if (camZ <= 0.25f) return null

        val aspect = (viewportWidth / viewportHeight.coerceAtLeast(1f)).coerceAtLeast(0.2f)
        val halfFovTan = tan(Math.toRadians((camera.fovDegrees * 0.5).toDouble())).toFloat()
        val projScale = 1f / halfFovTan

        val ndcX = (camX * projScale) / (camZ * aspect)
        val ndcY = (camY * projScale) / camZ

        val screenX = (ndcX * 0.5f + 0.5f) * viewportWidth
        val screenY = (-ndcY * 0.5f + 0.5f) * viewportHeight

        return Offset(screenX, screenY) to camZ
    }
}
