package com.hafif.launcher.platform

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.graphics.drawable.Drawable
import android.os.Build
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.IconPackIndex
import com.hafif.launcher.bridge.RustCore
import java.io.IOException
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

data class InstalledIconPack(val packageName: String, val label: String)

class LoadedIconPack(
    val packageName: String,
    val resources: Resources,
    val componentMap: Map<String, String>,
    val iconBackNames: List<String>,
    val iconMaskName: String?,
    val iconUponName: String?,
    val scale: Float,
) {
    val mappedCount: Int get() = componentMap.size

    fun loadDrawableByName(name: String): Drawable? {
        @SuppressLint("DiscouragedApi")
        val id = resources.getIdentifier(name, "drawable", packageName)
        if (id == 0) return null
        return try {
            resources.getDrawable(id, null)
        } catch (_: Resources.NotFoundException) {
            null
        }
    }

    fun loadIconForApp(key: AppKey): Drawable? {
        val normalizedCls = if (key.activityName.startsWith(".")) {
            "${key.packageName}${key.activityName}"
        } else {
            key.activityName
        }
        val drawableName = componentMap["${key.packageName}/$normalizedCls"] ?: return null
        return loadDrawableByName(drawableName)
    }

    fun loadMaskLayers(): Triple<Drawable?, Drawable?, Drawable?> {
        val back = iconBackNames.firstOrNull()?.let(::loadDrawableByName)
        val mask = iconMaskName?.let(::loadDrawableByName)
        val upon = iconUponName?.let(::loadDrawableByName)
        return Triple(back, mask, upon)
    }
}

class IconPackManager(private val context: Context, private val rustCore: RustCore) {
    private val pm = context.packageManager
    private val maxXmlChars = 6 * 1024 * 1024
    private val themeActions = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.gau.go.launcherex.theme",
        "com.anddoes.launcher.THEME",
    )

    fun listInstalledIconPacks(): List<InstalledIconPack> {
        val found = LinkedHashMap<String, InstalledIconPack>()
        for (action in themeActions) {
            val intent = Intent(action)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            for (info in resolved) {
                val pkg = info.activityInfo.packageName
                if (pkg == context.packageName || pkg in found) continue
                val label = info.loadLabel(pm).toString().ifBlank { pkg }
                found[pkg] = InstalledIconPack(pkg, label)
            }
        }
        return found.values.sortedBy { it.label.lowercase() }
    }

    fun loadPack(packageName: String?): LoadedIconPack? {
        if (packageName.isNullOrBlank()) return null
        return try {
            val res = pm.getResourcesForApplication(packageName)
            val xml = readAppFilterXml(packageName, res) ?: return null
            if (xml.length > maxXmlChars) return null
            val index: IconPackIndex = rustCore.parseIconPackXml(packageName, xml).getOrNull() ?: return null
            val map = HashMap<String, String>(index.mappings.size)
            for (m in index.mappings) {
                map[m.component] = m.drawable
            }
            LoadedIconPack(
                packageName = index.packageName,
                resources = res,
                componentMap = map,
                iconBackNames = index.iconBack,
                iconMaskName = index.iconMask,
                iconUponName = index.iconUpon,
                scale = index.scale,
            )
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: Resources.NotFoundException) {
            null
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun readAppFilterXml(packageName: String, res: Resources): String? {
        try {
            return res.assets.open("appfilter.xml").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: IOException) {
            // res/xml/appfilter.xml yedek yolu
        }
        @SuppressLint("DiscouragedApi")
        val xmlId = res.getIdentifier("appfilter", "xml", packageName)
        if (xmlId == 0) return null
        return try {
            val parser = res.getXml(xmlId)
            parser.use { serializeAppFilter(it) }
        } catch (_: Resources.NotFoundException) {
            null
        } catch (_: XmlPullParserException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    private fun serializeAppFilter(parser: XmlResourceParser): String {
        val sb = StringBuilder(4096)
        sb.append("<resources>")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && sb.length < maxXmlChars) {
            if (event == XmlPullParser.START_TAG) {
                val tag = parser.name
                if (tag == "item" || tag == "iconback" || tag == "iconmask" || tag == "iconupon" || tag == "scale") {
                    sb.append('<').append(tag)
                    for (i in 0 until parser.attributeCount) {
                        val name = parser.getAttributeName(i)
                        val value = escapeXml(parser.getAttributeValue(i) ?: "")
                        sb.append(' ').append(name).append("=\"").append(value).append('"')
                    }
                    sb.append("/>")
                }
            }
            event = parser.next()
        }
        sb.append("</resources>")
        return sb.toString()
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
