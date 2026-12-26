package com.example.vnwidget

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object AppUpdater {
    private const val REPO_OWNER = "cuongnm71"
    private const val REPO_NAME = "nhat-thoi"
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    private const val USER_AGENT = "NhatThoi-Android"
    private const val MAX_REDIRECTS = 5
    private const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    private const val PREF_LAST_CHECK = "last_update_check_ts"
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    data class ReleaseInfo(
        val versionName: String,
        val notes: String,
        val htmlUrl: String,
        val apkUrl: String?,
        val apkSizeBytes: Long
    )

    private val checking = AtomicBoolean(false)
    @Volatile
    private var checkedSession = false
    @Volatile
    private var pendingInstallRelease: ReleaseInfo? = null

    fun checkOnLaunch(activity: Activity, ui: Ui) {
        if (checkedSession) return
        val appCtx = activity.applicationContext
        val prefs = appCtx.getSharedPreferences(Weather.PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(PREF_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) {
            checkedSession = true
            return
        }
        if (!checking.compareAndSet(false, true)) return
        val currentVersion = currentVersionName(appCtx)
        val actRef = WeakReference(activity)
        val uiRef = WeakReference(ui)

        Thread {
            try {
                val release = fetchLatestRelease()
                checkedSession = true
                prefs.edit().putLong(PREF_LAST_CHECK, System.currentTimeMillis()).apply()
                if (release != null && isNewerVersion(release.versionName, currentVersion)) {
                    mainHandler.post {
                        val act = actRef.get() ?: return@post
                        val u = uiRef.get() ?: return@post
                        if (!act.isFinishing && !act.isDestroyed) {
                            showUpdateDialog(act, u, currentVersion, release)
                        }
                    }
                }
            } catch (_: Throwable) {
                // Silent fail on network or API errors during background launch check
            } finally {
                checking.set(false)
            }
        }.start()
    }

    fun onResume(activity: Activity, ui: Ui) {
        val pending = pendingInstallRelease ?: return
        pendingInstallRelease = null
        if (activity.packageManager.canRequestPackageInstalls()) {
            startDownloadAndInstall(activity, ui, pending)
        }
    }

    fun currentVersionName(context: Context): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.trim().orEmpty().ifEmpty { "0.0" }
        } catch (_: Throwable) {
            "0.0"
        }
    }

    internal fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V")
        val core = trimmed.substringBefore('-').substringBefore('+').trim()
        return core.ifEmpty { trimmed }
    }

    internal fun isNewerVersion(remoteRaw: String, currentRaw: String): Boolean {
        val remoteParts = parseVersionParts(remoteRaw)
        val currentParts = parseVersionParts(currentRaw)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val clean = normalizeVersion(raw)
        if (clean.isEmpty()) return emptyList()
        return clean.split('.').mapNotNull { seg ->
            val digits = seg.takeWhile { it.isDigit() }
            digits.toIntOrNull()
        }
    }

    private fun fetchLatestRelease(): ReleaseInfo? {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val json = JSONObject(body)
            if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
                return null
            }

            val tagName = json.optString("tag_name", "").trim()
            if (tagName.isEmpty()) return null

            val notes = json.optString("body", "").trim()
            val htmlUrl = json.optString("html_url", "").trim()

            var apkUrl: String? = null
            var apkSize = -1L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        val dl = asset.optString("browser_download_url", "").trim()
                        if (isTrustedHttpsUrl(dl)) {
                            apkUrl = dl
                            apkSize = asset.optLong("size", -1L)
                            break
                        }
                    }
                }
            }

            return ReleaseInfo(
                versionName = normalizeVersion(tagName),
                notes = notes,
                htmlUrl = htmlUrl,
                apkUrl = apkUrl,
                apkSizeBytes = apkSize
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun isTrustedHttpsUrl(urlStr: String): Boolean {
        if (!urlStr.startsWith("https://", ignoreCase = true)) return false
        return try {
            val host = URL(urlStr).host.lowercase(Locale.US)
            host == "github.com" ||
                host.endsWith(".github.com") ||
                host == "githubusercontent.com" ||
                host.endsWith(".githubusercontent.com")
        } catch (_: Throwable) {
            false
        }
    }

    private fun showUpdateDialog(
        activity: Activity,
        ui: Ui,
        currentVersion: String,
        release: ReleaseInfo
    ) {
        val box = ui.dialogContainer()
        val dlg = AlertDialog.Builder(activity).setView(box).create()

        ui.put(
            box,
            ui.tv("C\u00F3 b\u1EA3n c\u1EADp nh\u1EADt m\u1EDBi", Type.TITLE, Pal.DARK, bold = true)
        )

        val badgeRow = ui.row().apply { gravity = Gravity.CENTER_VERTICAL }
        val verText = "v$currentVersion  \u2192  v${release.versionName}"
        val verPill = ui.tv(verText, Type.CAPTION, Pal.INDIGO, bold = true, tabular = true).apply {
            background = ui.rect(Pal.INDIGO_L, Radius.SM, Pal.INDIGO_15, 1)
            setPadding(ui.dp(Space.MD), ui.dp(Space.XS), ui.dp(Space.MD), ui.dp(Space.XS))
        }
        badgeRow.addView(verPill, ui.params(ui.WRAP, ui.WRAP))

        if (release.apkSizeBytes > 0L) {
            val sizeLabel = formatBytes(release.apkSizeBytes)
            val sizeTv = ui.tv(
                "  \u2022  $sizeLabel",
                Type.CAPTION,
                Pal.SUB,
                tabular = true
            )
            badgeRow.addView(sizeTv, ui.params(ui.WRAP, ui.WRAP))
        }
        ui.put(box, badgeRow, Space.SM)

        if (release.notes.isNotEmpty()) {
            ui.put(
                box,
                ui.tv("Chi ti\u1EBFt c\u1EADp nh\u1EADt:", Type.CAPTION, Pal.SUB, bold = true),
                Space.MD
            )
            val notesScroll = ScrollView(activity).apply {
                background = ui.rect(Pal.FIELD, Radius.MD, Pal.BORDER, 1)
                val pad = ui.dp(Space.MD)
                setPadding(pad, pad, pad, pad)
            }
            val notesTv = ui.tv(release.notes, Type.CAPTION, Pal.BODY)
            notesScroll.addView(notesTv, LinearLayout.LayoutParams(ui.MATCH, ui.WRAP))
            val lp = ui.params(ui.MATCH, ui.WRAP, top = Space.XS)
            if (release.notes.length > 260) {
                lp.height = ui.dp(150)
            }
            box.addView(notesScroll, lp)
        }

        val btnRow = ui.row()
        btnRow.addView(
            ui.btn("\u0110\u1EC3 sau", Pal.FIELD, Pal.SUB) {
                dlg.dismiss()
            },
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        btnRow.addView(
            ui.btn("C\u1EADp nh\u1EADt", Pal.INDIGO, Color.WHITE) {
                dlg.dismiss()
                beginUpdateFlow(activity, ui, release)
            },
            ui.params(0, ui.WRAP, weight = 1f)
        )
        ui.put(box, btnRow, Space.LG)

        dlg.setCanceledOnTouchOutside(true)
        dlg.show()
        ui.styleDialogWindow(dlg, 0.90f, 400)
    }

    private fun beginUpdateFlow(activity: Activity, ui: Ui, release: ReleaseInfo) {
        if (release.apkUrl.isNullOrEmpty()) {
            openReleasePage(activity, ui, release.htmlUrl)
            return
        }

        if (!activity.packageManager.canRequestPackageInstalls()) {
            showInstallPermissionDialog(activity, ui, release)
            return
        }

        startDownloadAndInstall(activity, ui, release)
    }

    private fun showInstallPermissionDialog(
        activity: Activity,
        ui: Ui,
        release: ReleaseInfo
    ) {
        val box = ui.dialogContainer()
        val dlg = AlertDialog.Builder(activity).setView(box).create()

        ui.put(
            box,
            ui.tv(
                "C\u1EA5p quy\u1EC1n c\u00E0i \u0111\u1EB7t \u1EE9ng d\u1EE5ng",
                Type.TITLE,
                Pal.DARK,
                bold = true
            )
        )
        ui.put(
            box,
            ui.tv(
                "Vui l\u00F2ng b\u1EADt cho ph\u00E9p c\u00E0i \u0111\u1EB7t \u1EE9ng d\u1EE5ng t\u1EEB ngu\u1ED3n n\u00E0y \u0111\u1EC3 ti\u1EBFn h\u00E0nh c\u1EADp nh\u1EADt.",
                Type.BODY,
                Pal.BODY
            ),
            Space.SM
        )

        val btnRow = ui.row()
        btnRow.addView(
            ui.btn("H\u1EE7y", Pal.FIELD, Pal.SUB) {
                pendingInstallRelease = null
                dlg.dismiss()
            },
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        btnRow.addView(
            ui.btn("M\u1EDF c\u00E0i \u0111\u1EB7t", Pal.INDIGO, Color.WHITE) {
                dlg.dismiss()
                pendingInstallRelease = release
                try {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                    activity.startActivity(intent)
                } catch (_: Throwable) {
                    pendingInstallRelease = null
                    openReleasePage(activity, ui, release.htmlUrl)
                }
            },
            ui.params(0, ui.WRAP, weight = 1f)
        )
        ui.put(box, btnRow, Space.LG)

        dlg.show()
        ui.styleDialogWindow(dlg, 0.88f, 380)
    }

    private fun startDownloadAndInstall(activity: Activity, ui: Ui, release: ReleaseInfo) {
        val apkUrl = release.apkUrl ?: run {
            openReleasePage(activity, ui, release.htmlUrl)
            return
        }

        val cancelled = AtomicBoolean(false)
        val box = ui.dialogContainer()
        val progressDlg = AlertDialog.Builder(activity).setView(box).create()
        progressDlg.setCancelable(false)
        progressDlg.setCanceledOnTouchOutside(false)

        ui.put(
            box,
            ui.tv(
                "\u0110ang t\u1EA3i b\u1EA3n c\u1EADp nh\u1EADt...",
                Type.TITLE,
                Pal.DARK,
                bold = true
            )
        )
        val statusTv = ui.tv(
            "\u0110ang k\u1EBFt n\u1ED1i...",
            Type.CAPTION,
            Pal.SUB,
            tabular = true
        )
        ui.put(box, statusTv, Space.SM)

        val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            max = 100
            progressTintList = ColorStateList.valueOf(Pal.INDIGO)
            indeterminateTintList = ColorStateList.valueOf(Pal.INDIGO)
        }
        ui.put(box, bar, Space.MD)

        val cancelBtn = ui.btn("H\u1EE7y", Pal.FIELD, Pal.SUB) {
            cancelled.set(true)
            progressDlg.dismiss()
            ui.toast("\u0110\u00E3 h\u1EE7y t\u1EA3i b\u1EA3n c\u1EADp nh\u1EADt")
        }
        ui.put(box, cancelBtn, Space.MD)

        progressDlg.show()
        ui.styleDialogWindow(progressDlg, 0.88f, 380)

        val appCtx = activity.applicationContext
        val actRef = WeakReference(activity)
        val uiRef = WeakReference(ui)
        val dlgRef = WeakReference(progressDlg)
        val barRef = WeakReference(bar)
        val statusRef = WeakReference(statusTv)
        Thread {
            val target = UpdateApkProvider.apkFile(appCtx)
            val partFile = File(target.parentFile, "${target.name}.part")
            val backupFile = File(target.parentFile, "${target.name}.bak")
            var success = false
            try {
                downloadApk(apkUrl, partFile, release.apkSizeBytes, cancelled) { downloaded, total ->
                    mainHandler.post {
                        val act = actRef.get() ?: return@post
                        val dlg = dlgRef.get() ?: return@post
                        val b = barRef.get() ?: return@post
                        val s = statusRef.get() ?: return@post
                        if (cancelled.get() || act.isFinishing || act.isDestroyed || !dlg.isShowing) return@post
                        if (total > 0L) {
                            b.isIndeterminate = false
                            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            b.progress = pct
                            s.text = "${formatBytes(downloaded)} / ${formatBytes(total)} ($pct%)"
                        } else {
                            b.isIndeterminate = true
                            s.text = formatBytes(downloaded)
                        }
                    }
                }
                if (!cancelled.get()) {
                    val hadTarget = target.exists()
                    if (hadTarget) {
                        if (backupFile.exists()) backupFile.delete()
                        target.renameTo(backupFile)
                    }
                    val moved = partFile.renameTo(target)
                    if (!moved) {
                        partFile.copyTo(target, overwrite = true)
                        partFile.delete()
                    }
                    success = target.exists() && target.length() > 0L
                    if (success) {
                        if (backupFile.exists()) backupFile.delete()
                    } else if (backupFile.exists()) {
                        if (target.exists()) target.delete()
                        backupFile.renameTo(target)
                    }
                }
            } catch (_: Throwable) {
                success = false
                if (backupFile.exists() && (!target.exists() || target.length() == 0L)) {
                    if (target.exists()) target.delete()
                    backupFile.renameTo(target)
                }
            } finally {
                if (!success && partFile.exists()) {
                    partFile.delete()
                }
            }

            mainHandler.post {
                val act = actRef.get() ?: return@post
                val dlg = dlgRef.get()
                if (!act.isFinishing && !act.isDestroyed && dlg != null && dlg.isShowing) {
                    try {
                        dlg.dismiss()
                    } catch (_: Throwable) {
                    }
                }
                if (cancelled.get() || act.isFinishing || act.isDestroyed) {
                    return@post
                }
                val u = uiRef.get() ?: return@post
                if (success) {
                    launchApkInstaller(act, u, release.htmlUrl)
                } else {
                    showDownloadErrorDialog(act, u, release)
                }
            }
        }.start()
    }

    private fun downloadApk(
        initialUrl: String,
        dest: File,
        fallbackTotal: Long,
        cancelled: AtomicBoolean,
        onProgress: (Long, Long) -> Unit
    ) {
        var currentUrl = initialUrl
        var conn: HttpURLConnection? = null
        var redirects = 0
        while (redirects <= MAX_REDIRECTS) {
            if (!isTrustedHttpsUrl(currentUrl)) {
                throw SecurityException("Untrusted download host")
            }
            val next = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = next.responseCode
            if (code in 301..308 && code != 304) {
                val loc = next.getHeaderField("Location").orEmpty()
                next.disconnect()
                if (loc.isEmpty()) throw IllegalStateException("Empty redirect location")
                currentUrl = URL(URL(currentUrl), loc).toString()
                redirects++
                continue
            }
            if (code != HttpURLConnection.HTTP_OK) {
                next.disconnect()
                throw IllegalStateException("HTTP $code")
            }
            conn = next
            break
        }
        val active = conn ?: throw IllegalStateException("Too many redirects")
        try {
            val contentLen = active.contentLengthLong.let { if (it > 0L) it else fallbackTotal }
            BufferedInputStream(active.inputStream).use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var totalRead = 0L
                    var lastNotify = 0L
                    while (!cancelled.get()) {
                        val read = input.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                        totalRead += read
                        val now = System.currentTimeMillis()
                        if (now - lastNotify >= 120L || (contentLen > 0L && totalRead >= contentLen)) {
                            lastNotify = now
                            onProgress(totalRead, contentLen)
                        }
                    }
                    output.flush()
                    if (!cancelled.get() && contentLen > 0L && totalRead != contentLen) {
                        throw IllegalStateException("Incomplete download: $totalRead/$contentLen")
                    }
                }
            }
        } finally {
            active.disconnect()
        }
    }

    private fun launchApkInstaller(activity: Activity, ui: Ui, fallbackHtmlUrl: String) {
        try {
            val apkUri = UpdateApkProvider.uriFor(activity)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (_: Throwable) {
            ui.toast("Kh\u00F4ng th\u1EC3 m\u1EDF tr\u00ECnh c\u00E0i \u0111\u1EB7t")
            openReleasePage(activity, ui, fallbackHtmlUrl)
        }
    }

    private fun showDownloadErrorDialog(activity: Activity, ui: Ui, release: ReleaseInfo) {
        val box = ui.dialogContainer()
        val dlg = AlertDialog.Builder(activity).setView(box).create()

        ui.put(
            box,
            ui.tv("C\u1EADp nh\u1EADt th\u1EA5t b\u1EA1i", Type.TITLE, Pal.DARK, bold = true)
        )
        ui.put(
            box,
            ui.tv(
                "Kh\u00F4ng th\u1EC3 t\u1EA3i b\u1EA3n c\u1EADp nh\u1EADt. Vui l\u00F2ng th\u1EED l\u1EA1i ho\u1EB7c t\u1EA3i tr\u1EF1c ti\u1EBFp tr\u00EAn GitHub.",
                Type.BODY,
                Pal.BODY
            ),
            Space.SM
        )

        val btnRow = ui.row()
        btnRow.addView(
            ui.btn("\u0110\u00F3ng", Pal.FIELD, Pal.SUB) { dlg.dismiss() },
            ui.params(0, ui.WRAP, weight = 1f, right = Space.SM)
        )
        if (release.htmlUrl.isNotEmpty()) {
            btnRow.addView(
                ui.btn("M\u1EDF GitHub", Pal.INDIGO, Color.WHITE) {
                    dlg.dismiss()
                    openReleasePage(activity, ui, release.htmlUrl)
                },
                ui.params(0, ui.WRAP, weight = 1f)
            )
        }
        ui.put(box, btnRow, Space.LG)

        dlg.show()
        ui.styleDialogWindow(dlg, 0.88f, 380)
    }

    private fun openReleasePage(activity: Activity, ui: Ui, url: String) {
        if (!isTrustedHttpsUrl(url)) {
            ui.toast("Li\u00EAn k\u1EBFt c\u1EADp nh\u1EADt kh\u00F4ng h\u1EE3p l\u1EC7")
            return
        }
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Throwable) {
            ui.toast("Kh\u00F4ng th\u1EC3 m\u1EDF li\u00EAn k\u1EBFt")
        }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }
}
