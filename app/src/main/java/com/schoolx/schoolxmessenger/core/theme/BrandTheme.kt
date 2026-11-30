package com.schoolx.schoolxmessenger.core.theme

// [2026-11-22] White-label colours: ONE place for the whole app (same rules as iOS BrandTheme.swift).
//
// The SchoolX team picks a school's two brand colours on the website (SchoolXManagment → school → App colours).
// At sign-in / app start the app loads them (GET /app-theme) and every BRAND colour follows them: headers,
// bottom navigation, buttons, links, chips, light brand backgrounds — in Kotlin code, Compose and XML layouts.
// Status colours (Present green, Absent red, Late amber, OD purple, Emergency red) and greys never change.
//
// How: brand-coloured values go through BrandTheme.shift / parse / c. Blue / indigo colours become the school's
// MAIN colour (same lightness as before), violet / purple ones its SECOND colour. With the default theme nothing
// changes. XML layout colours are recoloured when an activity lays out (BrandRecolor below).
//
// DEFAULT_PRIMARY / DEFAULT_SECONDARY are the colours the screens are DRAWN in (blue + violet): the reference
// every brand colour is moved from. [2026-11-25] The SchoolX brand itself is now violet (the Student ID logo):
// BRAND_PRIMARY / BRAND_SECONDARY, used from the first screen and returned by the server for schools without
// white-label colours. Change those two to rebrand the whole app.

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView

object BrandTheme {
    const val DEFAULT_PRIMARY = "#2563EB"     // blue (colors.xml primary)
    const val DEFAULT_SECONDARY = "#7C3AED"   // violet (gradients)
    const val BRAND_PRIMARY = "#7C3AED"       // [2026-11-25] SchoolX violet (logo)
    const val BRAND_SECONDARY = "#6D28D9"     // [2026-11-25] deeper violet: gradients stay in the logo's violet (no indigo)

    /** status colours that sit in the purple range but must never change (OD) */
    private val FIXED = setOf(0x7E22CE, 0xF3E8FF, 0x6B21A8, 0xE9D5FF, 0x9333EA)

    private var prefs: SharedPreferences? = null
    private var filesDir: java.io.File? = null

    /** [2026-11-23] White-label school logo (uploaded on the website), kept on the phone so the splash screen can
     *  show it before any network call. null = the built-in SchoolX graduation cap. */
    var logo: android.graphics.Bitmap? = null
        private set
    private var primaryHex = BRAND_PRIMARY
    private var secondaryHex = BRAND_SECONDARY
    /** true only when the colours equal the drawn colours (blue + violet): nothing to recolour */
    @Volatile var isDefault = false
        private set
    /** bumped on every change: views recoloured for an older version are recoloured again */
    @Volatile var version = 1
        private set

    /** [2026-11-23] app name shown in the app (white-label schools, paid add-on); "SchoolX" otherwise */
    var appName = "SchoolX"
        private set

    val primary: Int get() = Color.parseColor(primaryHex)
    val secondary: Int get() = Color.parseColor(secondaryHex)

    fun init(app: Application) {
        prefs = app.getSharedPreferences("sx_theme", Context.MODE_PRIVATE)
        filesDir = app.filesDir
        migrateOldDefault()
        prefs?.getString("current", null)?.let { apply(it) }
        appName = prefs?.getString("current.name", null) ?: "SchoolX"
        logo = prefs?.getString("current.school", null)?.let { loadLogo(it) }
        BrandRecolor.install(app)
    }

    /** Call before building the main screens: the school's saved colours (default for a school not seen yet). */
    fun activate(schoolId: String?) {
        val p = prefs ?: return
        appName = p.getString(if (!schoolId.isNullOrEmpty()) "school.$schoolId.name" else "current.name", null) ?: "SchoolX"
        // [2026-11-23] logo of this school (or of the last opened school)
        if (!schoolId.isNullOrEmpty()) p.edit().putString("current.school", schoolId).apply()
        logo = (schoolId?.takeIf { it.isNotEmpty() } ?: p.getString("current.school", null))?.let { loadLogo(it) }
        if (!schoolId.isNullOrEmpty()) apply(p.getString("school.$schoolId", null) ?: "$BRAND_PRIMARY|$BRAND_SECONDARY")
        else p.getString("current", null)?.let { apply(it) }
    }

    /** [2026-11-25] Colours saved before the violet brand: the old SchoolX default (blue + violet) came from the
     *  server for every school without its own colours. Replace it once with the brand colours of this app version;
     *  a white-label school's own colours come back with the next /app-theme. */
    private fun migrateOldDefault() {
        val p = prefs ?: return
        if (p.getBoolean("brand.v2", false)) return
        val old = "$DEFAULT_PRIMARY|$DEFAULT_SECONDARY"
        val e = p.edit()
        p.all.forEach { (k, v) ->
            if ((k == "current" || (k.startsWith("school.") && k.count { it == '.' } == 1)) && (v as? String)?.equals(old, ignoreCase = true) == true)
                e.putString(k, "$BRAND_PRIMARY|$BRAND_SECONDARY")
        }
        e.putBoolean("brand.v2", true).apply()
    }

    /** Save the colours the server returned; true when they differ from what is shown (caller recreates the screen).
     *  [2026-11-25] whiteLabel false (the school has no colours of its own): the SchoolX brand colours built into
     *  this app are used, whatever default the server sends, so the app looks right even before a server update. */
    fun store(schoolId: String, primaryHex: String?, secondaryHex: String?, name: String? = null, whiteLabel: Boolean = true): Boolean {
        val n = name?.takeIf { it.isNotBlank() } ?: "SchoolX"
        prefs?.edit()?.putString("school.$schoolId.name", n)?.putString("current.name", n)?.apply()
        val nameChanged = n != appName
        appName = n
        val p = if (!whiteLabel) BRAND_PRIMARY else (primaryHex ?: return nameChanged)
        val sec = if (!whiteLabel) BRAND_SECONDARY else secondaryHex
        val value = "$p|${sec ?: p}"
        prefs?.edit()?.putString("school.$schoolId", value)?.apply()
        val changed = !value.equals("${this.primaryHex}|${this.secondaryHex}", ignoreCase = true)
        if (changed) apply(value)
        return changed || nameChanged
    }

    /** [2026-11-23] Saves the school's logo from GET /app-theme (downloads only when the URL changed).
     *  true when the logo changed (caller recreates the screen). Call from a coroutine. */
    suspend fun storeLogo(schoolId: String, url: String?): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val p = prefs ?: return@withContext false
        val newUrl = url?.trim().orEmpty()
        val key = "school.$schoolId.logo"
        var changed = false
        if (newUrl != p.getString(key, "").orEmpty() || (newUrl.isNotEmpty() && loadLogo(schoolId) == null)) {
            if (newUrl.isEmpty()) {
                logoFile(schoolId)?.delete(); p.edit().putString(key, "").apply(); changed = true
            } else {
                val bytes = try {
                    val c = java.net.URL(newUrl).openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 10000; c.readTimeout = 15000
                    try { if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null } finally { c.disconnect() }
                } catch (_: Exception) { null }
                if (bytes != null && android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) != null) {
                    logoFile(schoolId)?.writeBytes(bytes); p.edit().putString(key, newUrl).apply(); changed = true
                }
            }
        }
        p.edit().putString("current.school", schoolId).apply()
        logo = loadLogo(schoolId)
        changed
    }

    private fun logoFile(schoolId: String): java.io.File? =
        filesDir?.let { java.io.File(it, "sx_logo_" + schoolId.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".img") }

    private fun loadLogo(schoolId: String): android.graphics.Bitmap? {
        if (prefs?.getString("school.$schoolId.logo", "").isNullOrEmpty()) return null
        val f = logoFile(schoolId) ?: return null
        return if (f.exists()) try { android.graphics.BitmapFactory.decodeFile(f.absolutePath) } catch (_: Exception) { null } else null
    }

    private fun apply(value: String) {
        val parts = value.split("|")
        val hex = Regex("^#?[0-9A-Fa-f]{6}$")
        val p = parts.getOrNull(0)?.takeIf { hex.matches(it) } ?: return
        val s = parts.getOrNull(1)?.takeIf { hex.matches(it) } ?: p
        primaryHex = (if (p.startsWith("#")) p else "#$p").uppercase()
        secondaryHex = (if (s.startsWith("#")) s else "#$s").uppercase()
        isDefault = primaryHex == DEFAULT_PRIMARY && secondaryHex == DEFAULT_SECONDARY
        prefs?.edit()?.putString("current", "$primaryHex|$secondaryHex")?.apply()
        version++
    }

    /** Brand colour -> the school's colour; anything else (status, greys, white, black) unchanged. */
    fun shift(color: Int): Int {
        if (isDefault) return color
        if ((color and 0xFFFFFF) in FIXED) return color
        // [2026-11-23] the school's own colours (splash, role cards) are already final
        if ((color and 0xFFFFFF) == (primary and 0xFFFFFF) || (color and 0xFFFFFF) == (secondary and 0xFFFFFF)) return color
        val hsv = FloatArray(3); Color.colorToHSV(color, hsv)
        val (h, s, v) = Triple(hsv[0], hsv[1], hsv[2])
        val light = v >= 0.95f
        // greys, slate text and near-black navy text stay; only real brand colours move
        val need = if (light) 0.06f else if (v < 0.30f) 0.70f else 0.45f
        if (s < need) return color
        val (target, ref) = when {
            h >= 195f && h < 252f -> primary to Color.parseColor(DEFAULT_PRIMARY)
            h >= 252f && h <= 300f -> secondary to Color.parseColor(DEFAULT_SECONDARY)
            else -> return color
        }
        val t = FloatArray(3); Color.colorToHSV(target, t)
        val r = FloatArray(3); Color.colorToHSV(ref, r)
        val diff = Math.abs(h - t[0]); if (minOf(diff, 360 - diff) < 1.5f) return color   // already the school's colour
        // [2026-11-23] Bright colours (the main button blue, light tints) = the school colour mixed with white as much
        // as the original blue is mixed with white. Before, a bright blue kept its brightness, so a dark theme like
        // Teal #0F766E came out as washed-out light cyan on buttons and headers. (Same rule as iOS.)
        if (v >= 0.85f) {
            val m = if (r[1] > 0) (s / r[1]).coerceAtMost(1f) else 1f   // 1 = full school colour, 0.15 = pale tint
            fun mix(c: Int) = (255 - (255 - c) * m).toInt().coerceIn(0, 255)
            return Color.argb(Color.alpha(color), mix(Color.red(target)), mix(Color.green(target)), mix(Color.blue(target)))
        }
        // darker shades (headers, pressed states, navy text) keep the same darkness relative to the theme
        val ns = (s * (if (r[1] > 0) t[1] / r[1] else 1f)).coerceIn(0f, 1f)
        val nv = (v * (if (r[2] > 0) t[2] / r[2] else 1f)).coerceIn(0f, 1f)
        return Color.HSVToColor(Color.alpha(color), floatArrayOf(t[0], ns, nv))
    }

    /** Color.parseColor + shift */
    fun parse(hex: String): Int = shift(Color.parseColor(hex))

    private val STATES = arrayOf(
        intArrayOf(-android.R.attr.state_enabled), intArrayOf(android.R.attr.state_checked), intArrayOf(android.R.attr.state_selected),
        intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_focused), intArrayOf(android.R.attr.state_activated), intArrayOf()
    )

    /** Shifts a colour list, keeping the colour of each common state (checked / selected / pressed / disabled). */
    fun shift(list: ColorStateList?): ColorStateList? {
        if (list == null || isDefault) return list
        if (!list.isStateful) return ColorStateList.valueOf(shift(list.defaultColor))
        return ColorStateList(STATES, STATES.map { shift(list.getColorForState(it, list.defaultColor)) }.toIntArray())
    }

    /** Compose colour (0xAARRGGBB) + shift */
    fun c(argb: Long): androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(shift(argb.toInt()))
}

/** Recolours brand colours from XML layouts / drawables when an activity lays out. Does nothing with the default theme. */
object BrandRecolor {
    private const val TAG_KEY = 0x5A7E0001

    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                val root = activity.window?.decorView ?: return
                if (root.getTag(TAG_KEY) == "listening") return
                root.setTag(TAG_KEY, "listening")
                // every layout pass (new screens, list rows, fragments) recolours views not done for this theme yet
                root.viewTreeObserver.addOnGlobalLayoutListener { if (!BrandTheme.isDefault) walk(root) }
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {
                if (!BrandTheme.isDefault) {
                    a.window?.statusBarColor?.let { a.window.statusBarColor = BrandTheme.shift(it) }
                    a.window?.decorView?.let { walk(it) }
                }
            }
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    fun walk(v: View) {
        recolor(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
    }

    private fun recolor(v: View) {
        if (v.getTag(TAG_KEY) == BrandTheme.version) return
        v.setTag(TAG_KEY, BrandTheme.version)
        // Compose draws its own colours (SX tokens already follow the theme)
        if (v.javaClass.name.startsWith("androidx.compose")) return
        v.background?.let { shiftDrawable(it) }
        v.backgroundTintList?.let { v.backgroundTintList = BrandTheme.shift(it) }
        when (v) {
            is TextView -> {
                v.setTextColor(BrandTheme.shift(v.textColors) ?: v.textColors)
                v.compoundDrawableTintList?.let { v.compoundDrawableTintList = BrandTheme.shift(it) }
                v.compoundDrawables.forEach { d -> d?.let { shiftDrawable(it) } }
                if (v is com.google.android.material.button.MaterialButton) {
                    v.strokeColor?.let { v.strokeColor = BrandTheme.shift(it) }
                    v.iconTint?.let { v.iconTint = BrandTheme.shift(it) }
                    v.rippleColor?.let { v.rippleColor = BrandTheme.shift(it) }
                }
            }
            is ImageView -> {
                v.imageTintList?.let { v.imageTintList = BrandTheme.shift(it) }
                if (v.imageTintList == null) v.drawable?.let { shiftDrawable(it) }
            }
            is ProgressBar -> {
                v.indeterminateTintList?.let { v.indeterminateTintList = BrandTheme.shift(it) }
                v.progressTintList?.let { v.progressTintList = BrandTheme.shift(it) }
            }
        }
        when (v) {
            is com.google.android.material.card.MaterialCardView -> {
                v.cardBackgroundColor.let { v.setCardBackgroundColor(BrandTheme.shift(it)) }
                v.strokeColorStateList?.let { v.setStrokeColor(BrandTheme.shift(it)) }
            }
            is androidx.cardview.widget.CardView -> v.setCardBackgroundColor(BrandTheme.shift(v.cardBackgroundColor))
            is com.google.android.material.bottomnavigation.BottomNavigationView -> {
                v.itemIconTintList = BrandTheme.shift(v.itemIconTintList)
                v.itemTextColor = BrandTheme.shift(v.itemTextColor)
                v.itemActiveIndicatorColor?.let { v.itemActiveIndicatorColor = BrandTheme.shift(it) }
            }
            is com.google.android.material.tabs.TabLayout -> {
                v.tabTextColors?.let { v.tabTextColors = BrandTheme.shift(it) }
                v.setSelectedTabIndicatorColor(BrandTheme.primary)
            }
            is com.google.android.material.floatingactionbutton.FloatingActionButton ->
                v.backgroundTintList?.let { v.backgroundTintList = BrandTheme.shift(it) }
            is androidx.swiperefreshlayout.widget.SwipeRefreshLayout -> v.setColorSchemeColors(BrandTheme.primary)
            is androidx.appcompat.widget.SwitchCompat -> {
                v.thumbTintList?.let { v.thumbTintList = BrandTheme.shift(it) }
                v.trackTintList?.let { v.trackTintList = BrandTheme.shift(it) }
            }
            else -> {}
        }
    }

    private fun shiftDrawable(d: Drawable) {
        when (d) {
            is ColorDrawable -> d.color = BrandTheme.shift(d.color)
            is GradientDrawable -> {
                d.mutate()
                val gd = d
                gd.colors?.let { cs -> gd.colors = cs.map { BrandTheme.shift(it) }.toIntArray() }
                    ?: gd.color?.let { gd.color = BrandTheme.shift(it) }
            }
            is LayerDrawable -> for (i in 0 until d.numberOfLayers) d.getDrawable(i)?.let { shiftDrawable(it) }
            is com.google.android.material.shape.MaterialShapeDrawable -> d.fillColor?.let { d.fillColor = BrandTheme.shift(it) }
            else -> d.mutate().let { m -> (m as? android.graphics.drawable.DrawableContainer)?.current?.let { if (it !== d) shiftDrawable(it) } }
        }
    }
}
