package com.example.settlr.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.settlr.data.model.CURRENCY_CODES
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Local user profile and app preferences persisted per signed-in user.
 */
data class UserProfileSettings(
    val avatarPath: String? = null,
    val avatarUrl: String? = null,
    val avatarVersion: Int = 0,
    val phoneNumber: String = "",
    val iban: String = "",
    val defaultCurrency: String = "PLN",
    val pushNotificationsEnabled: Boolean = true,
    val biometricsEnabled: Boolean = false
)

/**
 * Manages persistence, formatting, and validation of local user profile settings
 * (avatar photo, phone number for BLIK, IBAN bank account, and default currency).
 */
object UserProfilePreferences {

    private const val PREFS_NAME = "settlr_profile_prefs"
    private const val KEY_AVATAR_PATH = "avatar_path"
    private const val KEY_AVATAR_URL = "avatar_url"
    private const val KEY_PHONE = "phone_number"
    private const val KEY_IBAN = "iban"
    private const val KEY_PAYMENT_DETAILS_UNSYNCED = "payment_details_unsynced"
    private const val KEY_DEFAULT_CURRENCY = "default_currency"
    private const val KEY_PUSH_NOTIFICATIONS = "push_notifications"
    private const val KEY_BIOMETRICS = "biometrics"
    private const val AVATAR_MAX_DIM_PX = 512

    private fun userKey(baseKey: String, userId: String?): String {
        val safeId = userId?.takeIf { it.isNotBlank() } ?: "default"
        return "${baseKey}_$safeId"
    }

    fun load(context: Context, userId: String?): UserProfileSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawAvatarPath = prefs.getString(userKey(KEY_AVATAR_PATH, userId), null)
        val validAvatarPath = rawAvatarPath?.takeIf { File(it).exists() }
        val storedCurrency = prefs.getString(userKey(KEY_DEFAULT_CURRENCY, userId), "PLN") ?: "PLN"
        val safeCurrency = if (storedCurrency in CURRENCY_CODES) storedCurrency else "PLN"

        return UserProfileSettings(
            avatarPath = validAvatarPath,
            avatarUrl = prefs.getString(userKey(KEY_AVATAR_URL, userId), null),
            phoneNumber = prefs.getString(userKey(KEY_PHONE, userId), "") ?: "",
            iban = prefs.getString(userKey(KEY_IBAN, userId), "") ?: "",
            defaultCurrency = safeCurrency,
            pushNotificationsEnabled = prefs.getBoolean(userKey(KEY_PUSH_NOTIFICATIONS, userId), true),
            biometricsEnabled = prefs.getBoolean(userKey(KEY_BIOMETRICS, userId), false)
        )
    }

    /** Forgets everything stored for [userId] on this device, including the avatar file. */
    fun clear(context: Context, userId: String?) {
        val keys = listOf(
            KEY_AVATAR_PATH, KEY_AVATAR_URL, KEY_PHONE, KEY_IBAN, KEY_PAYMENT_DETAILS_UNSYNCED,
            KEY_DEFAULT_CURRENCY, KEY_PUSH_NOTIFICATIONS, KEY_BIOMETRICS
        )
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            keys.forEach { remove(userKey(it, userId)) }
        }.apply()
        avatarTargetFile(context, userId).delete()
    }

    fun savePhoneNumber(context: Context, userId: String?, phoneNumber: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(userKey(KEY_PHONE, userId), phoneNumber)
            .apply()
    }

    /** True when the phone number / IBAN were changed on this device but not saved in Supabase yet. */
    fun isPaymentDetailsSyncPending(context: Context, userId: String?): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(userKey(KEY_PAYMENT_DETAILS_UNSYNCED, userId), false)

    fun setPaymentDetailsSyncPending(context: Context, userId: String?, pending: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(userKey(KEY_PAYMENT_DETAILS_UNSYNCED, userId), pending)
            .apply()
    }

    fun saveIban(context: Context, userId: String?, iban: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(userKey(KEY_IBAN, userId), iban)
            .apply()
    }

    fun saveDefaultCurrency(context: Context, userId: String?, currency: String) {
        val safeCurrency = if (currency in CURRENCY_CODES) currency else "PLN"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(userKey(KEY_DEFAULT_CURRENCY, userId), safeCurrency)
            .apply()
    }

    fun savePushNotifications(context: Context, userId: String?, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(userKey(KEY_PUSH_NOTIFICATIONS, userId), enabled)
            .apply()
    }

    fun saveBiometrics(context: Context, userId: String?, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(userKey(KEY_BIOMETRICS, userId), enabled)
            .apply()
    }

    /**
     * Copies and downscales the selected gallery image into app-private storage so it
     * remains readable across restarts without requiring persistent URI grants.
     */
    fun saveAvatarFromUri(context: Context, userId: String?, uri: Uri): String? {
        val tempFile = File.createTempFile("avatar_src_", ".tmp", context.cacheDir)
        return try {
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false

            if (!copied || tempFile.length() <= 0L) return null

            val bitmap = decodeAvatarBitmap(tempFile) ?: return null
            val targetFile = avatarTargetFile(context, userId)

            try {
                FileOutputStream(targetFile).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) {
                        return null
                    }
                }
            } finally {
                bitmap.recycle()
            }

            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(userKey(KEY_AVATAR_PATH, userId), targetFile.absolutePath)
                .apply()

            targetFile.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            tempFile.delete()
        }
    }

    /**
     * Persists the remote Supabase avatar URL for the given user.
     */
    fun saveAvatarUrl(context: Context, userId: String?, avatarUrl: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(userKey(KEY_AVATAR_URL, userId), avatarUrl)
            .apply()
    }

    /**
     * Saves downloaded avatar image bytes to local app storage along with its remote URL.
     */
    fun saveAvatarBytes(
        context: Context,
        userId: String?,
        bytes: ByteArray,
        avatarUrl: String?
    ): String? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val targetFile = avatarTargetFile(context, userId)
            FileOutputStream(targetFile).use { out ->
                out.write(bytes)
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(userKey(KEY_AVATAR_PATH, userId), targetFile.absolutePath)
                .putString(userKey(KEY_AVATAR_URL, userId), avatarUrl)
                .apply()
            targetFile.absolutePath
        }.getOrNull()
    }

    private fun avatarTargetFile(context: Context, userId: String?): File {
        val safeId = (userId?.takeIf { it.isNotBlank() } ?: "default")
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(context.filesDir, "avatar_$safeId.jpg")
    }

    private fun decodeAvatarBitmap(sourceFile: File): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(sourceFile)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                // Software allocator is required so Bitmap.compress succeeds reliably.
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val (targetW, targetH) = calculateTargetSize(
                    width = info.size.width,
                    height = info.size.height,
                    maxDim = AVATAR_MAX_DIM_PX
                )
                decoder.setTargetSize(targetW, targetH)
            }
        }

        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(
            width = boundsOptions.outWidth,
            height = boundsOptions.outHeight,
            maxDim = AVATAR_MAX_DIM_PX
        )
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOptions) ?: return null

        val orientation = runCatching {
            ExifInterface(sourceFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotated = applyExifOrientation(decoded, orientation)
        if (rotated !== decoded) {
            decoded.recycle()
        }
        return rotated
    }

    fun loadAvatarBitmap(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
        }.getOrNull()
    }

    /**
     * Computes scaled dimensions preserving aspect ratio so neither side exceeds [maxDim].
     */
    internal fun calculateTargetSize(width: Int, height: Int, maxDim: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return maxDim to maxDim
        val maxSide = maxOf(width, height)
        if (maxSide <= maxDim) return width to height
        val scale = maxDim.toFloat() / maxSide.toFloat()
        val targetW = (width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (height * scale).roundToInt().coerceAtLeast(1)
        return targetW to targetH
    }

    internal fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while (width / inSampleSize > maxDim * 2 || height / inSampleSize > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Validates and formats a phone number for BLIK / profile display.
     * Accepts 9-digit Polish numbers (normalized to `+48 XXX XXX XXX`) or international `+...` numbers.
     */
    fun normalizeAndValidatePhone(raw: String): Result<String> {
        val compact = raw.trim().replace(Regex("[\\s\\-()]"), "")
        if (compact.isEmpty()) {
            return Result.failure(IllegalArgumentException("Wpisz numer telefonu"))
        }

        val withPlus = when {
            compact.startsWith("+") -> compact
            compact.startsWith("00") -> "+${compact.drop(2)}"
            compact.length == 9 && compact.all { it.isDigit() } -> "+48$compact"
            else -> compact
        }

        val digitsOnly = withPlus.removePrefix("+")
        if (!digitsOnly.all { it.isDigit() } || digitsOnly.length !in 9..15) {
            return Result.failure(
                IllegalArgumentException("Podaj poprawny numer telefonu (np. +48 501 234 567)")
            )
        }

        val formatted = if (withPlus.startsWith("+48") && digitsOnly.length == 11) {
            val local = digitsOnly.drop(2)
            "+48 ${local.substring(0, 3)} ${local.substring(3, 6)} ${local.substring(6, 9)}"
        } else if (withPlus.startsWith("+")) {
            withPlus
        } else {
            "+$digitsOnly"
        }
        return Result.success(formatted)
    }

    /**
     * Validates and normalizes an IBAN or 26-digit Polish bank account number (NRB).
     */
    fun normalizeAndValidateIban(raw: String): Result<String> {
        val compact = raw.trim().replace(Regex("\\s+"), "").uppercase()
        if (compact.isEmpty()) {
            return Result.failure(IllegalArgumentException("Wpisz numer konta (IBAN)"))
        }

        val normalized = if (compact.length == 26 && compact.all { it.isDigit() }) {
            "PL$compact"
        } else {
            compact
        }

        if (normalized.startsWith("PL")) {
            val rest = normalized.drop(2)
            if (rest.length != 26 || !rest.all { it.isDigit() }) {
                return Result.failure(
                    IllegalArgumentException("Polski numer konta powinien składać się z PL i 26 cyfr")
                )
            }
            return Result.success(normalized)
        }

        val genericIbanRegex = Regex("^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$")
        if (!genericIbanRegex.matches(normalized)) {
            return Result.failure(
                IllegalArgumentException("Podaj poprawny numer IBAN (np. PL 84 1050 ...)")
            )
        }
        return Result.success(normalized)
    }

    /**
     * Formats an IBAN for compact profile display (e.g. `PL 84 1050 •••• 9201`).
     */
    fun formatIbanForDisplay(rawIban: String): String {
        val clean = rawIban.trim().replace(Regex("\\s+"), "").uppercase()
        if (clean.isEmpty()) return "Nie ustawiono"
        return if (clean.startsWith("PL") && clean.length >= 12) {
            "PL ${clean.substring(2, 4)} ${clean.substring(4, 8)} •••• ${clean.takeLast(4)}"
        } else if (clean.length >= 10) {
            "${clean.take(4)} •••• ${clean.takeLast(4)}"
        } else {
            clean
        }
    }

    /**
     * Formats an IBAN in 4-character groups for prefilling the edit input.
     */
    fun formatIbanForInput(rawIban: String): String {
        val clean = rawIban.trim().replace(Regex("\\s+"), "").uppercase()
        if (clean.isEmpty()) return ""
        return clean.chunked(4).joinToString(" ")
    }

    fun currencyDisplayName(code: String): String = when (code.trim().uppercase()) {
        "PLN" -> "PLN (Polski złoty)"
        "USD" -> "USD (Dolar amerykański)"
        "EUR" -> "EUR (Euro)"
        else -> code
    }

    fun currencyFullLabel(code: String): String = when (code.trim().uppercase()) {
        "PLN" -> "Polski złoty"
        "USD" -> "Dolar amerykański"
        "EUR" -> "Euro"
        else -> code
    }
}
