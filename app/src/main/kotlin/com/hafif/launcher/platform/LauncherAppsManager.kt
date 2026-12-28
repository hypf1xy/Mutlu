package com.hafif.launcher.platform

import android.app.ActivityOptions
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.res.Resources
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import android.view.View
import com.hafif.launcher.bridge.AppEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.ShortcutRef
import com.hafif.launcher.ui.AnchorRect
import kotlin.math.roundToInt

data class AppShortcutItem(val info: ShortcutInfo, val label: String)

data class PrivateSpaceState(
    val available: Boolean = false,
    val isLocked: Boolean = false,
    val userHandle: UserHandle? = null,
)

data class LaunchBounds(
    val screenLeft: Int,
    val screenTop: Int,
    val screenRight: Int,
    val screenBottom: Int,
    val relStartX: Int,
    val relStartY: Int,
    val width: Int,
    val height: Int,
) {
    fun toScreenRect(): Rect = Rect(screenLeft, screenTop, screenRight, screenBottom)
}

internal fun computeLaunchBounds(
    anchor: AnchorRect,
    viewScreenX: Int,
    viewScreenY: Int,
): LaunchBounds? {
    val w = (anchor.right - anchor.left).roundToInt()
    val h = (anchor.bottom - anchor.top).roundToInt()
    if (w <= 0 || h <= 0) return null
    val relX = anchor.left.roundToInt()
    val relY = anchor.top.roundToInt()
    val sLeft = viewScreenX + relX
    val sTop = viewScreenY + relY
    return LaunchBounds(
        screenLeft = sLeft,
        screenTop = sTop,
        screenRight = sLeft + w,
        screenBottom = sTop + h,
        relStartX = relX,
        relStartY = relY,
        width = w,
        height = h,
    )
}

internal fun isUserUninstallablePackage(
    packageName: String,
    selfPackageName: String,
    appFlags: Int,
): Boolean {
    if (packageName == selfPackageName) return false
    val systemMask = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
    return (appFlags and systemMask) == 0
}

class LauncherAppsManager(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val roleManager = context.getSystemService(RoleManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeCallback: LauncherApps.Callback? = null

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            try {
                val params = LauncherApps.ArchiveCompatibilityParams().apply {
                    setEnableIconOverlay(false)
                    setEnableUnarchivalConfirmation(true)
                }
                launcherApps.setArchiveCompatibility(params)
            } catch (_: SecurityException) {
                // Varsayılan ana ekran değilken bazı ROM'lar sessizce reddedebilir.
            }
        }
    }

    fun loadAllApps(): List<AppEntry> {
        val result = ArrayList<AppEntry>(128)
        val profiles = try {
            launcherApps.profiles
        } catch (_: SecurityException) {
            emptyList()
        }
        for (user in profiles) {
            if (isPrivateProfile(user) && isProfileQuiet(user)) {
                continue
            }
            val serial = userManager.getSerialNumberForUser(user).coerceAtLeast(0L).toULong()
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (_: SecurityException) {
                emptyList()
            }
            for (info in activities) {
                val isArchived = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    info.activityInfo.applicationInfo.isArchived
                } else {
                    false
                }
                result.add(
                    AppEntry(
                        packageName = info.applicationInfo.packageName,
                        activityName = info.name,
                        label = info.label?.toString()?.takeIf { it.isNotBlank() }
                            ?: info.applicationInfo.packageName,
                        userSerial = serial,
                        isArchived = isArchived,
                    ),
                )
            }
        }
        return result
    }

    /**
     * Tum profillerdeki uygulama metadata'larini tek IPC gecisiyle dondurur.
     * Drawable nesneleri burada decode edilmez; preload dongusunde uygulama basina cagirilir.
     */
    fun loadLauncherActivityInfos(): Map<String, LauncherActivityInfo> {
        val map = HashMap<String, LauncherActivityInfo>(160)
        val profiles = try {
            launcherApps.profiles
        } catch (_: SecurityException) {
            emptyList()
        }
        for (user in profiles) {
            if (isPrivateProfile(user) && isProfileQuiet(user)) {
                continue
            }
            val serial = userManager.getSerialNumberForUser(user).coerceAtLeast(0L).toULong()
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (_: SecurityException) {
                emptyList()
            }
            for (info in activities) {
                val stableId = "${info.applicationInfo.packageName}/${info.name}#$serial"
                map[stableId] = info
            }
        }
        return map
    }

    /** Tekil LauncherActivityInfo'dan ikon drawable'ini guvenle ceker. */
    fun loadBadgedIcon(info: LauncherActivityInfo): Drawable? = try {
        info.getBadgedIcon(0)
    } catch (_: Resources.NotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    /** Yalnızca zaten listelenen paketler için kurulum/güncelleme zamanını döndürür (sıfır ekstra izin). */
    fun loadPackageUpdateTimes(packages: Collection<String>): Map<String, Long> {
        val pm = context.packageManager
        val out = HashMap<String, Long>(packages.size)
        for (pkg in packages) {
            try {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                out[pkg] = maxOf(info.firstInstallTime, info.lastUpdateTime)
            } catch (_: PackageManager.NameNotFoundException) {
                // Erişilemeyen paket atlanır.
            } catch (_: RuntimeException) {
                // Sistem servisi gecici hatasi.
            }
        }
        return out
    }

    fun registerPackageCallback(onPackageChanged: (String?) -> Unit) {
        unregisterPackageCallback()
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) = onPackageChanged(packageName)
            override fun onPackageAdded(packageName: String, user: UserHandle) = onPackageChanged(packageName)
            override fun onPackageChanged(packageName: String, user: UserHandle) = onPackageChanged(packageName)
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
                onPackageChanged(null)
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
                onPackageChanged(null)
        }
        launcherApps.registerCallback(cb, mainHandler)
        activeCallback = cb
    }

    fun unregisterPackageCallback() {
        activeCallback?.let { launcherApps.unregisterCallback(it) }
        activeCallback = null
    }

    fun loadIconDrawable(key: AppKey): Drawable? {
        val user = userForSerial(key.userSerial) ?: return null
        return try {
            launcherApps.getActivityList(key.packageName, user)
                .firstOrNull { it.name == key.activityName }
                ?.getBadgedIcon(0)
        } catch (_: SecurityException) {
            null
        }
    }

    fun launchApp(
        key: AppKey,
        isArchived: Boolean,
        sourceAnchor: AnchorRect? = null,
        sourceView: View? = null,
    ): Result<Boolean> {
        val user = userForSerial(key.userSerial)
            ?: return Result.failure(IllegalStateException("Profil bulunamadı"))
        return runCatching {
            val bounds = if (sourceAnchor != null && sourceView != null) {
                val loc = IntArray(2)
                sourceView.getLocationOnScreen(loc)
                computeLaunchBounds(sourceAnchor, loc[0], loc[1])
            } else {
                null
            }
            val optsBundle = if (bounds != null && sourceView != null) {
                val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    ActivityOptions.makeClipRevealAnimation(
                        sourceView,
                        bounds.relStartX,
                        bounds.relStartY,
                        bounds.width,
                        bounds.height,
                    )
                } else {
                    ActivityOptions.makeScaleUpAnimation(
                        sourceView,
                        bounds.relStartX,
                        bounds.relStartY,
                        bounds.width,
                        bounds.height,
                    )
                }
                options.toBundle()
            } else {
                null
            }
            launcherApps.startMainActivity(
                ComponentName(key.packageName, key.activityName),
                user,
                bounds?.toScreenRect(),
                optsBundle,
            )
            isArchived && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        }
    }

    fun openAppInfo(key: AppKey): Result<Unit> {
        val user = userForSerial(key.userSerial)
            ?: return Result.failure(IllegalStateException("Profil bulunamadı"))
        return runCatching {
            launcherApps.startAppDetailsActivity(
                ComponentName(key.packageName, key.activityName),
                user,
                null,
                null,
            )
        }
    }

    fun canUninstall(key: AppKey): Boolean {
        if (key.packageName == context.packageName) return false
        val user = userForSerial(key.userSerial)
        val appInfo = try {
            if (user != null) {
                launcherApps.getApplicationInfo(key.packageName, 0, user)
            } else {
                null
            }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        } ?: try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(key.packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(key.packageName, 0)
            }
        } catch (_: PackageManager.NameNotFoundException) {
            return false
        } catch (_: RuntimeException) {
            return false
        }
        return isUserUninstallablePackage(key.packageName, context.packageName, appInfo.flags)
    }

    fun requestUninstall(key: AppKey): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", key.packageName, null)).apply {
            userForSerial(key.userSerial)?.let { putExtra(Intent.EXTRA_USER, it) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun loadShortcuts(key: AppKey, maxCount: Int = 4): List<AppShortcutItem> {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val user = userForSerial(key.userSerial) ?: return emptyList()
        return try {
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(key.packageName)
                setActivity(ComponentName(key.packageName, key.activityName))
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
                )
            }
            launcherApps.getShortcuts(query, user)
                ?.take(maxCount)
                ?.map { info ->
                    AppShortcutItem(
                        info = info,
                        label = info.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                            ?: info.longLabel?.toString()
                            ?: info.id,
                    )
                } ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: IllegalStateException) {
            emptyList()
        } catch (e: RuntimeException) {
            Log.w("LauncherAppsManager", "loadShortcuts hatasi", e)
            emptyList()
        }
    }

    /** Yalnızca zaten listelenen paketler için çevrimdışı ApplicationInfo.category önerisini okur (sıfır yeni izin). */
    fun loadPackageCategories(packages: Collection<String>): Map<String, Int> {
        val pm = context.packageManager
        val out = HashMap<String, Int>(packages.size)
        for (pkg in packages) {
            try {
                val ai = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
                if (ai.category != ApplicationInfo.CATEGORY_UNDEFINED) {
                    out[pkg] = ai.category
                }
            } catch (_: PackageManager.NameNotFoundException) {
                // Erişilemeyen paket atlanır.
            } catch (_: RuntimeException) {
                // Sistem servisi gecici hatasi.
            }
        }
        return out
    }

    fun categorySuggestionLabel(category: Int, isTurkish: Boolean): String? = when (category) {
        ApplicationInfo.CATEGORY_GAME -> if (isTurkish) "Oyun" else "Games"
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> if (isTurkish) "Medya" else "Media"
        ApplicationInfo.CATEGORY_IMAGE -> if (isTurkish) "Fotoğraf" else "Photos"
        ApplicationInfo.CATEGORY_SOCIAL -> if (isTurkish) "Sosyal" else "Social"
        ApplicationInfo.CATEGORY_NEWS -> if (isTurkish) "Haber" else "News"
        ApplicationInfo.CATEGORY_MAPS -> if (isTurkish) "Harita" else "Maps"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> if (isTurkish) "Üretkenlik" else "Productivity"
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && category == ApplicationInfo.CATEGORY_ACCESSIBILITY) {
            if (isTurkish) "Araçlar" else "Tools"
        } else {
            null
        }
    }

    fun launchShortcut(shortcut: ShortcutInfo): Result<Unit> = runCatching {
        launcherApps.startShortcut(shortcut, null, null)
    }

    fun launchShortcutByRef(ref: ShortcutRef): Result<Unit> {
        val user = userForSerial(ref.userSerial)
            ?: return Result.failure(IllegalStateException("Profil bulunamadi"))
        return runCatching {
            launcherApps.startShortcut(ref.packageName, ref.shortcutId, null, null, user)
        }
    }

    fun loadShortcutIconDrawable(ref: ShortcutRef): Drawable? {
        if (!launcherApps.hasShortcutHostPermission()) return null
        val user = userForSerial(ref.userSerial) ?: return null
        return try {
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(ref.packageName)
                setShortcutIds(listOf(ref.shortcutId))
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST,
                )
            }
            val info = launcherApps.getShortcuts(query, user)?.firstOrNull() ?: return null
            launcherApps.getShortcutIconDrawable(info, 0)
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalStateException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    fun loadPinShortcutIcon(info: ShortcutInfo): Drawable? = try {
        launcherApps.getShortcutIconDrawable(info, 0)
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalStateException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    fun extractPinItemRequest(intent: Intent?): LauncherApps.PinItemRequest? {
        val action = intent?.action ?: return null
        if (action != LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT &&
            action != LauncherApps.ACTION_CONFIRM_PIN_APPWIDGET
        ) {
            return null
        }
        return try {
            val req = launcherApps.getPinItemRequest(intent)
            if (req != null && req.isValid) req else null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    fun userSerialForHandle(user: UserHandle): ULong =
        userManager.getSerialNumberForUser(user).coerceAtLeast(0L).toULong()

    fun isDefaultHome(): Boolean =
        roleManager?.isRoleHeld(RoleManager.ROLE_HOME) == true

    fun createDefaultHomeIntent(): Intent {
        val rm = roleManager
        return if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
            rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
        } else {
            Intent(Settings.ACTION_HOME_SETTINGS)
        }
    }

    private fun isPrivateProfile(user: UserHandle): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
        return try {
            val info = launcherApps.getLauncherUserInfo(user)
            info?.userType == UserManager.USER_TYPE_PROFILE_PRIVATE
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun isProfileQuiet(user: UserHandle): Boolean = try {
        userManager.isQuietModeEnabled(user)
    } catch (_: SecurityException) {
        true
    } catch (_: RuntimeException) {
        true
    }

    fun getPrivateSpaceState(): PrivateSpaceState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return PrivateSpaceState()
        }
        val profiles = try {
            launcherApps.profiles
        } catch (_: SecurityException) {
            return PrivateSpaceState()
        }
        val privateUser = profiles.firstOrNull { isPrivateProfile(it) } ?: return PrivateSpaceState()
        return PrivateSpaceState(
            available = true,
            isLocked = isProfileQuiet(privateUser),
            userHandle = privateUser,
        )
    }

    fun setPrivateSpaceLocked(user: UserHandle, lock: Boolean): Boolean = try {
        userManager.requestQuietModeEnabled(lock, user)
    } catch (_: SecurityException) {
        false
    } catch (_: RuntimeException) {
        false
    }

    private fun userForSerial(serial: ULong): UserHandle? {
        val target = serial.toLong()
        return userManager.getUserForSerialNumber(target)
            ?: launcherApps.profiles.firstOrNull { userManager.getSerialNumberForUser(it) == target }
    }
}
