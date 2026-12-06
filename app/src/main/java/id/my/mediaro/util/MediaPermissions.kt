package id.my.mediaro.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object MediaPermissions {
    fun hasReadPermission(context: Context): Boolean {
        val permissions = readPermissions()
        if (permissions.isEmpty()) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return permissions.any { isGranted(context, it) }
        }
        return isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun requestReadPermissions(): Array<String> = readPermissions()

    fun needsLegacyWritePermission(): Boolean =
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.P

    fun hasLegacyWritePermission(context: Context): Boolean =
        !needsLegacyWritePermission() ||
            isGranted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)

    fun requestLegacyWritePermissions(): Array<String> =
        if (needsLegacyWritePermission()) {
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            emptyArray()
        }

    private fun readPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_IMAGES,
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
