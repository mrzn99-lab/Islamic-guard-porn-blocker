/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Device-bound, encrypted local folder backup & anti-cheat restore manager.
 *
 * Security guarantees:
 *   1. Uses persistent ANDROID_ID (survives uninstall & reinstall on the SAME phone,
 *      differs on every other phone).
 *   2. Payloads (iron_will.dat, blocks.dat) are encrypted with AES-256-GCM keyed from
 *      this device's ANDROID_ID + app salt — editing even 1 character breaks the auth tag.
 *   3. manifest.json binds account_id + exported_at_ms + ciphertext with SHA-256.
 *   4. Tamper self-destruct: if any file is edited/corrupted, the tampered backup files
 *      are immediately wiped so the edited copy is permanently destroyed.
 *   5. Streak pause: on restore, elapsed time while uninstalled (now - exported_at_ms)
 *      is shifted forward on iron_will.start_time so uninstalled days never count as streak.
 */
object LocalBackupManager {

    const val FOLDER_NAME = "IslamicGuardBackup"
    private const val FILE_MANIFEST = "manifest.json"
    private const val FILE_IRON_WILL = "iron_will.dat"
    private const val FILE_BLOCKS = "blocks.dat"
    private const val FORMAT_VERSION = 2
    private const val INTEGRITY_SALT = "IG_LOCAL_BACKUP_V2_9F306A7B_AES"
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128

    private val BLOCK_PREFS = listOf(
        "mrzn_stats",
        "smart_brain",
        "search_filter",
        "url_blocklist",
        "blocked_apps_prefs",
        "app_timer_prefs"
    )

    data class BackupResult(
        val ok: Boolean,
        val message: String,
        val detail: String = ""
    )

    private fun deviceSeed(ctx: Context): String {
        val aid = try {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
        } catch (_: Exception) { "" }.trim()
        return if (aid.length >= 8 && aid != "9774d56d682e549c") {
            aid
        } else {
            FriendChallengeManager.myId(ctx)
        }
    }

    /** Stable 8-char uppercase Account ID derived from ANDROID_ID (survives uninstall on same phone). */
    fun rawAccountId(ctx: Context): String {
        val digest = sha256Bytes("DEVICE|${deviceSeed(ctx)}|$INTEGRITY_SALT")
        val hex = StringBuilder(8)
        for (i in 0 until 4) {
            hex.append(String.format(Locale.US, "%02X", digest[i].toInt() and 0xFF))
        }
        return hex.toString()
    }

    fun accountCode(ctx: Context): String = "IG-${rawAccountId(ctx)}"

    fun defaultBackupDir(ctx: Context): File {
        val publicDocs = try {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                FOLDER_NAME
            )
            if (!dir.exists()) dir.mkdirs()
            if (dir.exists() && dir.canWrite()) dir else null
        } catch (_: Exception) { null }

        return publicDocs ?: File(
            ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: ctx.filesDir,
            FOLDER_NAME
        ).apply { if (!exists()) mkdirs() }
    }

    private fun appVersionName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "5.5.1"
    } catch (_: Exception) { "5.5.1" }

    private fun sha256Bytes(input: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))

    private fun sha256Hex(input: String): String {
        val bytes = sha256Bytes(input)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xFF))
        return sb.toString()
    }

    private fun deriveAesKey(ctx: Context): SecretKeySpec {
        val keyBytes = sha256Bytes("KEY|${deviceSeed(ctx)}|$INTEGRITY_SALT")
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun encryptPayload(ctx: Context, plaintext: String): String {
        val iv = ByteArray(GCM_IV_LEN)
        SecureRandom().nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveAesKey(ctx), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ct, 0, combined, iv.size, ct.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptPayload(ctx: Context, encoded: String): String {
        val combined = Base64.decode(encoded.trim(), Base64.DEFAULT)
        if (combined.size <= GCM_IV_LEN + 16) {
            throw IllegalStateException("Corrupted ciphertext")
        }
        val iv = combined.copyOfRange(0, GCM_IV_LEN)
        val ct = combined.copyOfRange(GCM_IV_LEN, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveAesKey(ctx), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    private fun computeChecksum(accountId: String, createdAtMs: Long, iwEnc: String, blEnc: String): String {
        return sha256Hex("$accountId|$createdAtMs|$iwEnc|$blEnc|$INTEGRITY_SALT")
    }

    private fun dumpPrefs(prefs: SharedPreferences): JSONObject {
        val out = JSONObject()
        for ((k, v) in prefs.all) {
            val entry = JSONObject()
            when (v) {
                is Boolean -> { entry.put("t", "b"); entry.put("v", v) }
                is Int -> { entry.put("t", "i"); entry.put("v", v) }
                is Long -> { entry.put("t", "l"); entry.put("v", v) }
                is Float -> { entry.put("t", "f"); entry.put("v", v.toDouble()) }
                is String -> { entry.put("t", "s"); entry.put("v", v) }
                is Set<*> -> {
                    entry.put("t", "ss")
                    val arr = JSONArray()
                    for (item in v.mapNotNull { it?.toString() }.sorted()) arr.put(item)
                    entry.put("v", arr)
                }
                else -> continue
            }
            out.put(k, entry)
        }
        return out
    }

    private fun restorePrefs(ctx: Context, prefName: String, data: JSONObject, ironWillPauseMs: Long = 0L) {
        val ed = ctx.applicationContext.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit()
        ed.clear()
        val now = System.currentTimeMillis()
        val keys = data.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val entry = data.optJSONObject(k) ?: continue
            when (entry.optString("t")) {
                "b" -> ed.putBoolean(k, entry.optBoolean("v"))
                "i" -> ed.putInt(k, entry.optInt("v"))
                "l" -> {
                    var value = entry.optLong("v")
                    // Pause streak during uninstalled period by shifting start_time forward
                    if (prefName == "iron_will" && k == "start_time" && value > 0L && ironWillPauseMs > 0L) {
                        value = (value + ironWillPauseMs).coerceAtMost(now)
                    }
                    ed.putLong(k, value)
                }
                "f" -> ed.putFloat(k, entry.optDouble("v", 0.0).toFloat())
                "s" -> ed.putString(k, entry.optString("v", ""))
                "ss" -> {
                    val arr = entry.optJSONArray("v") ?: JSONArray()
                    val set = HashSet<String>()
                    for (i in 0 until arr.length()) set.add(arr.optString(i))
                    ed.putStringSet(k, set)
                }
            }
        }
        ed.commit()
    }

    private fun buildEncryptedPayloads(ctx: Context): Triple<String, String, String> {
        val accountId = rawAccountId(ctx)
        val now = System.currentTimeMillis()
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date(now))

        val ironWillPlain = JSONObject().apply {
            put("account_id", accountId)
            put("exported_at_ms", now)
            put("mode", ModeManager.getMode(ctx))
            put("iron_will", dumpPrefs(ctx.applicationContext.getSharedPreferences("iron_will", Context.MODE_PRIVATE)))
        }.toString()

        val blocksPrefsObj = JSONObject()
        for (name in BLOCK_PREFS) {
            blocksPrefsObj.put(
                name,
                dumpPrefs(ctx.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE))
            )
        }
        val blocksPlain = JSONObject().apply {
            put("account_id", accountId)
            put("exported_at_ms", now)
            put("prefs", blocksPrefsObj)
        }.toString()

        val ironWillEnc = encryptPayload(ctx, ironWillPlain)
        val blocksEnc = encryptPayload(ctx, blocksPlain)
        val checksum = computeChecksum(accountId, now, ironWillEnc, blocksEnc)

        val manifestJson = JSONObject().apply {
            put("format_version", FORMAT_VERSION)
            put("app_name", "Islamic Guard")
            put("app_version", appVersionName(ctx))
            put("account_id", accountId)
            put("account_display", "IG-$accountId")
            put("created_at_ms", now)
            put("created_at_iso", iso)
            put("files", JSONArray().put(FILE_IRON_WILL).put(FILE_BLOCKS))
            put("sha256", checksum)
        }.toString(2)

        return Triple(manifestJson, ironWillEnc, blocksEnc)
    }

    fun exportToDefaultFolder(ctx: Context): BackupResult {
        val isBn = LanguageManager.isBangla(ctx)
        return try {
            val dir = defaultBackupDir(ctx)
            val (manifestJson, ironWillEnc, blocksEnc) = buildEncryptedPayloads(ctx)
            File(dir, FILE_MANIFEST).writeText(manifestJson, Charsets.UTF_8)
            File(dir, FILE_IRON_WILL).writeText(ironWillEnc, Charsets.UTF_8)
            File(dir, FILE_BLOCKS).writeText(blocksEnc, Charsets.UTF_8)
            BackupResult(
                ok = true,
                message = if (isBn) "এনক্রিপ্টেড ব্যাকআপ সম্পন্ন হয়েছে" else "Encrypted backup saved",
                detail = "${dir.absolutePath}\nAccount: ${accountCode(ctx)}\n(Tamper-protected • Streak pauses while uninstalled)"
            )
        } catch (e: Exception) {
            BackupResult(
                ok = false,
                message = if (isBn) "ব্যাকআপ সেভ করা যায়নি: ${e.message}" else "Backup failed: ${e.message}"
            )
        }
    }

    fun exportToTreeUri(ctx: Context, treeUri: Uri): BackupResult {
        val isBn = LanguageManager.isBangla(ctx)
        return try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val backupFolderUri = findOrCreateSubdir(ctx, treeUri, rootDocUri, FOLDER_NAME)
                ?: return BackupResult(
                    ok = false,
                    message = if (isBn) "ব্যাকআপ ফোল্ডার তৈরি করা যায়নি" else "Could not create backup folder"
                )

            val (manifestJson, ironWillEnc, blocksEnc) = buildEncryptedPayloads(ctx)
            writeSafText(ctx, treeUri, backupFolderUri, FILE_MANIFEST, manifestJson, "application/json")
            writeSafText(ctx, treeUri, backupFolderUri, FILE_IRON_WILL, ironWillEnc, "application/octet-stream")
            writeSafText(ctx, treeUri, backupFolderUri, FILE_BLOCKS, blocksEnc, "application/octet-stream")

            BackupResult(
                ok = true,
                message = if (isBn) "নির্বাচিত ফোল্ডারে এনক্রিপ্টেড ব্যাকআপ সেভ হয়েছে" else "Encrypted backup saved to selected folder",
                detail = "Folder: $FOLDER_NAME/\nAccount: ${accountCode(ctx)}"
            )
        } catch (e: Exception) {
            BackupResult(
                ok = false,
                message = if (isBn) "ব্যাকআপ ব্যর্থ: ${e.message}" else "Backup failed: ${e.message}"
            )
        }
    }

    fun importFromDefaultFolder(ctx: Context): BackupResult {
        val isBn = LanguageManager.isBangla(ctx)
        return try {
            val dir = defaultBackupDir(ctx)
            val mf = File(dir, FILE_MANIFEST)
            val iw = File(dir, FILE_IRON_WILL)
            val bl = File(dir, FILE_BLOCKS)
            if (!mf.exists() || !iw.exists() || !bl.exists()) {
                return BackupResult(
                    ok = false,
                    message = if (isBn) {
                        "ব্যাকআপ ফাইল পাওয়া যায়নি (${dir.name})"
                    } else {
                        "Backup files not found in ${dir.name}"
                    },
                    detail = dir.absolutePath
                )
            }
            verifyAndRestore(
                ctx,
                mf.readText(Charsets.UTF_8),
                iw.readText(Charsets.UTF_8),
                bl.readText(Charsets.UTF_8),
                onTampered = {
                    try { mf.delete() } catch (_: Exception) {}
                    try { iw.delete() } catch (_: Exception) {}
                    try { bl.delete() } catch (_: Exception) {}
                }
            )
        } catch (e: Exception) {
            BackupResult(
                ok = false,
                message = if (isBn) "রিস্টোর ব্যর্থ: ${e.message}" else "Restore failed: ${e.message}"
            )
        }
    }

    fun importFromTreeUri(ctx: Context, treeUri: Uri): BackupResult {
        val isBn = LanguageManager.isBangla(ctx)
        return try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)

            val folderUri = if (findChildUri(ctx, treeUri, rootDocUri, FILE_MANIFEST) != null) {
                rootDocUri
            } else {
                findChildUri(ctx, treeUri, rootDocUri, FOLDER_NAME) ?: rootDocUri
            }

            val mfUri = findChildUri(ctx, treeUri, folderUri, FILE_MANIFEST)
            val iwUri = findChildUri(ctx, treeUri, folderUri, FILE_IRON_WILL)
            val blUri = findChildUri(ctx, treeUri, folderUri, FILE_BLOCKS)
            if (mfUri == null || iwUri == null || blUri == null) {
                return BackupResult(
                    ok = false,
                    message = if (isBn) {
                        "ফোল্ডারে valid ব্যাকআপ ফাইল পাওয়া যায়নি"
                    } else {
                        "Valid backup files not found in the selected folder"
                    }
                )
            }

            val manifestRaw = readSafText(ctx, mfUri)
            val ironWillEnc = readSafText(ctx, iwUri)
            val blocksEnc = readSafText(ctx, blUri)
            verifyAndRestore(
                ctx,
                manifestRaw,
                ironWillEnc,
                blocksEnc,
                onTampered = {
                    try { DocumentsContract.deleteDocument(ctx.contentResolver, mfUri) } catch (_: Exception) {}
                    try { DocumentsContract.deleteDocument(ctx.contentResolver, iwUri) } catch (_: Exception) {}
                    try { DocumentsContract.deleteDocument(ctx.contentResolver, blUri) } catch (_: Exception) {}
                }
            )
        } catch (e: Exception) {
            BackupResult(
                ok = false,
                message = if (isBn) "রিস্টোর ব্যর্থ: ${e.message}" else "Restore failed: ${e.message}"
            )
        }
    }

    private fun verifyAndRestore(
        ctx: Context,
        manifestRaw: String,
        ironWillEnc: String,
        blocksEnc: String,
        onTampered: () -> Unit
    ): BackupResult {
        val isBn = LanguageManager.isBangla(ctx)
        val manifest = try { JSONObject(manifestRaw) } catch (_: Exception) {
            onTampered()
            return BackupResult(
                false,
                if (isBn) "ফাইল এডিট বা নষ্ট করা হয়েছে — ব্যাকআপ ধ্বংস করা হলো।" else "Backup file was tampered with and has been destroyed."
            )
        }

        val myId = rawAccountId(ctx)
        val backupId = manifest.optString("account_id", "").trim()
        val createdAtMs = manifest.optLong("created_at_ms", 0L)
        val storedHash = manifest.optString("sha256", "").trim().lowercase(Locale.US)

        if (backupId.isEmpty() || backupId != myId) {
            return BackupResult(
                ok = false,
                message = if (isBn) {
                    "এই ব্যাকআপ অন্য ডিভাইসের! চিটিং প্রতিরোধে রিস্টোর বাতিল করা হয়েছে।"
                } else {
                    "This backup belongs to a different device! Restore rejected."
                },
                detail = if (isBn) {
                    "আপনার ডিভাইস ID: IG-$myId\nব্যাকআপ ID: ${if (backupId.isBlank()) "নেই" else "IG-$backupId"}"
                } else {
                    "Your ID: IG-$myId\nBackup ID: ${if (backupId.isBlank()) "missing" else "IG-$backupId"}"
                }
            )
        }

        // Integrity check — if edited on this device, destroy the tampered backup files immediately
        val expectedHash = computeChecksum(backupId, createdAtMs, ironWillEnc, blocksEnc)
        if (createdAtMs <= 0L || storedHash.isEmpty() || storedHash != expectedHash) {
            onTampered()
            return BackupResult(
                ok = false,
                message = if (isBn) {
                    "ব্যাকআপ ফাইল এডিট বা পরিবর্তন করা হয়েছে! নিরাপত্তার জন্য ফাইলগুলো নষ্ট করে দেওয়া হয়েছে।"
                } else {
                    "Backup files were modified or tampered with! The edited backup has been destroyed."
                }
            )
        }

        val ironWillPlain = try { decryptPayload(ctx, ironWillEnc) } catch (_: Exception) {
            onTampered()
            return BackupResult(
                ok = false,
                message = if (isBn) {
                    "ব্যাকআপ এনক্রিপশন ভেঙে গেছে — ফাইলগুলো নষ্ট করে দেওয়া হয়েছে।"
                } else {
                    "Backup decryption failed (tampered). Files have been destroyed."
                }
            )
        }
        val blocksPlain = try { decryptPayload(ctx, blocksEnc) } catch (_: Exception) {
            onTampered()
            return BackupResult(
                ok = false,
                message = if (isBn) {
                    "ব্যাকআপ এনক্রিপশন ভেঙে গেছে — ফাইলগুলো নষ্ট করে দেওয়া হয়েছে।"
                } else {
                    "Backup decryption failed (tampered). Files have been destroyed."
                }
            )
        }

        val iwObj = try { JSONObject(ironWillPlain) } catch (_: Exception) {
            onTampered()
            return BackupResult(false, if (isBn) "নষ্ট ব্যাকআপ ধ্বংস করা হয়েছে।" else "Corrupted backup destroyed.")
        }
        val blObj = try { JSONObject(blocksPlain) } catch (_: Exception) {
            onTampered()
            return BackupResult(false, if (isBn) "নষ্ট ব্যাকআপ ধ্বংস করা হয়েছে।" else "Corrupted backup destroyed.")
        }

        val exportedAt = iwObj.optLong("exported_at_ms", 0L)
        if (iwObj.optString("account_id") != myId ||
            blObj.optString("account_id") != myId ||
            exportedAt != createdAtMs
        ) {
            onTampered()
            return BackupResult(
                ok = false,
                message = if (isBn) {
                    "ফাইলের ভেতরের তথ্য মেলেনি — নিরাপত্তার জন্য ব্যাকআপ নষ্ট করা হয়েছে।"
                } else {
                    "Payload verification failed — backup destroyed."
                }
            )
        }

        // Compute paused duration so days while the app was uninstalled DO NOT increase streak
        val now = System.currentTimeMillis()
        val pausedMs = (now - exportedAt).coerceAtLeast(0L)

        iwObj.optJSONObject("iron_will")?.let {
            restorePrefs(ctx, "iron_will", it, ironWillPauseMs = pausedMs)
        }

        val prefsGroup = blObj.optJSONObject("prefs")
        if (prefsGroup != null) {
            for (name in BLOCK_PREFS) {
                prefsGroup.optJSONObject(name)?.let { restorePrefs(ctx, name, it) }
            }
            try {
                val p = ctx.applicationContext.getSharedPreferences("blocked_apps_prefs", Context.MODE_PRIVATE)
                BlockedAppsManager.setEnabled(ctx, p.getBoolean("ba_enabled", false))
                BlockedAppsManager.setBlocked(ctx, p.getStringSet("ba_packages", emptySet()) ?: emptySet())
            } catch (_: Exception) {}
        }

        try { IronWillWidget.updateAll(ctx) } catch (_: Exception) {}
        try { BadgeWidget.updateAll(ctx) } catch (_: Exception) {}
        try { MissionWidget.updateAll(ctx) } catch (_: Exception) {}

        val pausedHours = pausedMs / (60L * 60L * 1000L)
        val pausedDays = pausedHours / 24L
        val pauseNote = when {
            pausedDays > 0L -> if (isBn) "\nবিরতি (অ্যাপ ছাড়া সময়): $pausedDays দিন (স্ট্রিকে যোগ হয়নি)" else "\nPaused time skipped: ${pausedDays}d (not added to streak)"
            pausedHours > 0L -> if (isBn) "\nবিরতি: $pausedHours ঘণ্টা (স্ট্রিকে যোগ হয়নি)" else "\nPaused time skipped: ${pausedHours}h (not added to streak)"
            else -> ""
        }
        val savedDate = manifest.optString("created_at_iso", "").ifBlank { "-" }
        return BackupResult(
            ok = true,
            message = if (isBn) "ব্যাকআপ সফলভাবে রিস্টোর হয়েছে!" else "Backup restored successfully!",
            detail = "Device ID: IG-$myId\nSaved: $savedDate$pauseNote"
        )
    }

    private fun findChildUri(ctx: Context, treeUri: Uri, parentDocUri: Uri, name: String): Uri? {
        val parentDocId = DocumentsContract.getDocumentId(parentDocUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val proj = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        ctx.contentResolver.query(childrenUri, proj, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val docId = c.getString(0) ?: continue
                val disp = c.getString(1) ?: continue
                if (disp == name) return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            }
        }
        return null
    }

    private fun findOrCreateSubdir(ctx: Context, treeUri: Uri, parentDocUri: Uri, name: String): Uri? {
        findChildUri(ctx, treeUri, parentDocUri, name)?.let { return it }
        return DocumentsContract.createDocument(
            ctx.contentResolver,
            parentDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            name
        )
    }

    private fun writeSafText(
        ctx: Context,
        treeUri: Uri,
        parentDirUri: Uri,
        fileName: String,
        content: String,
        mime: String
    ) {
        val existing = findChildUri(ctx, treeUri, parentDirUri, fileName)
        val targetUri = existing ?: DocumentsContract.createDocument(
            ctx.contentResolver,
            parentDirUri,
            mime,
            fileName
        ) ?: throw IllegalStateException("Unable to create $fileName")

        ctx.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: throw IllegalStateException("Unable to open output stream for $fileName")
    }

    private fun readSafText(ctx: Context, uri: Uri): String {
        ctx.contentResolver.openInputStream(uri)?.use { inp ->
            return inp.bufferedReader(Charsets.UTF_8).readText()
        }
        throw IllegalStateException("Unable to read backup file")
    }
}
