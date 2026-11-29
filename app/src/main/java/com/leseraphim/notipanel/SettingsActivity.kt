package com.leseraphim.notipanel

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/** 설정 화면 (ColorOS 설정 앱 모양) */
class SettingsActivity : AppCompatActivity() {

    private lateinit var p: OsPalette
    private lateinit var content: LinearLayout

    private lateinit var rowOverlay: Row
    private lateinit var rowListener: Row
    private lateinit var rowA11y: Row
    private lateinit var rowFix: Row
    private lateinit var keepInfo: TextView
    private lateinit var homeInfo: TextView
    private lateinit var swEnable: OsSwitch

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
    private fun dp(v: Int) = dp(v.toFloat()).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = OsPalette(this)

        // 화면 끝까지 그리기 + 상단바 아이콘 색
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !p.night
            isAppearanceLightNavigationBars = !p.night
        }

        buildScreen()

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    // ───────── 화면 구성 ─────────

    private fun buildScreen() {
        val root = FrameLayout(this).apply { setBackgroundColor(p.bg) }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(14), dp(24))
        }
        scroll.addView(content)
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))

        // 위쪽 고정 제목줄 (스크롤하면 뒤가 살짝 비치는 배경이 생김)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        val headerBg = ColorDrawable(p.bg).apply { alpha = 0 }
        header.background = headerBg
        val back = ImageView(this).apply {
            setImageResource(R.drawable.ic_back)
            imageTintList = ColorStateList.valueOf(p.text)
            scaleType = ImageView.ScaleType.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(p.card) }
            elevation = dp(3f)
            outlineProvider = ViewOutlineProvider.BACKGROUND
            setOnClickListener { finish() }
            contentDescription = getString(R.string.back)
        }
        header.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        val title = TextView(this).apply {
            text = getString(R.string.settings_title)
            setTextColor(p.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(14), 0, 0, 0)
        }
        header.addView(title)
        root.addView(header, FrameLayout.LayoutParams(-1, dp(64)))

        scroll.setOnScrollChangeListener { _, _, y, _, _ ->
            headerBg.alpha = ((y / dp(40f)).coerceIn(0f, 1f) * 240).toInt()
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            header.setPadding(dp(16) + bars.left, bars.top, dp(16) + bars.right, 0)
            header.layoutParams = (header.layoutParams as FrameLayout.LayoutParams).apply {
                height = bars.top + dp(64)
            }
            scroll.setPadding(bars.left, bars.top + dp(64), bars.right, bars.bottom)
            insets
        }
        setContentView(root)

        fillContent()
    }

    private fun fillContent() {
        val ver = packageManager.getPackageInfo(packageName, 0).versionName
        label("v$ver · Powered By LeSeraphim", top = 8)

        // ── 켜기 ──
        card {
            swEnable = switchRow(it, getString(R.string.set_enable), null, false) { on ->
                if (on && !Settings.canDrawOverlays(this)) {
                    swEnable.setChecked(false, true)
                    Toast.makeText(this, getString(R.string.toast_need_overlay), Toast.LENGTH_SHORT).show()
                    return@switchRow
                }
                Prefs.get(this).edit().putBoolean(Prefs.KEY_ENABLED, on).apply()
                if (on) OverlayService.start(this) else OverlayService.stop(this)
            }
            navRow(it, getString(R.string.set_show5), getString(R.string.set_show5_sub)) {
                val svc = OverlayService.instance
                if (svc == null) Toast.makeText(this, getString(R.string.toast_enable_first), Toast.LENGTH_SHORT).show()
                else svc.testShow()
            }
        }

        // ── 권한 ──
        label(getString(R.string.sec_perm))
        card {
            rowOverlay = navRow(it, getString(R.string.perm_overlay), null) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            rowListener = navRow(it, getString(R.string.perm_listener), null) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            rowA11y = navRow(it, getString(R.string.perm_a11y), getString(R.string.perm_a11y_sub)) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            rowFix = navRow(it, getString(R.string.perm_fix), getString(R.string.perm_fix_sub)) {
                Toast.makeText(this, getString(R.string.toast_fixing), Toast.LENGTH_SHORT).show()
                PermissionFixer.restore(this) { ok ->
                    runOnUiThread {
                        Toast.makeText(
                            this, if (ok) getString(R.string.toast_fix_ok) else getString(R.string.toast_fix_fail),
                            Toast.LENGTH_LONG
                        ).show()
                        refreshState()
                    }
                }
            }
            rowFix.title.setTextColor(p.blue)
            rowFix.setVisible(false)
        }
        keepInfo = footer("").apply { setTextIsSelectable(true) }

        // ── 모양 ──
        label(getString(R.string.sec_look))
        lateinit var leftRow: Row
        lateinit var swLeft: OsSwitch
        lateinit var modeInfo: TextView
        fun showModeInfo(button: Boolean) {
            modeInfo.text = if (button) getString(R.string.mode_button_info)
                            else getString(R.string.mode_bar_info)
            swLeft.isEnabled = !button
            leftRow.view.isEnabled = !button
            leftRow.title.alpha = if (button) 0.35f else 1f
        }
        card {
            segmentRow(it, listOf(getString(R.string.mode_bar), getString(R.string.mode_button)), if (Prefs.buttonMode(this)) 1 else 0) { i ->
                Prefs.get(this).edit().putBoolean(Prefs.KEY_BUTTON_MODE, i == 1).apply()
                showModeInfo(i == 1)
            }
            swLeft = switchRow(it, getString(R.string.set_left), null, Prefs.sideLeft(this)) { c ->
                Prefs.get(this).edit().putBoolean(Prefs.KEY_SIDE_LEFT, c).apply()
            }
            leftRow = lastRow!!
        }
        modeInfo = footer("")
        showModeInfo(Prefs.buttonMode(this))

        // ── 언제 보일지 ──
        label(getString(R.string.sec_display))
        card {
            segmentRow(it, listOf(getString(R.string.show_always), getString(R.string.show_noti_only)), if (Prefs.showNotiOnly(this)) 1 else 0) { i ->
                Prefs.get(this).edit().putBoolean(Prefs.KEY_SHOW_NOTI_ONLY, i == 1).apply()
            }
        }
        footer(getString(R.string.footer_noti_only))

        // ── 사이드바 ──
        label(getString(R.string.sec_sidebar))
        card {
            switchRow(it, getString(R.string.auto_tone), getString(R.string.auto_tone_sub), Prefs.autoTone(this)) { c ->
                Prefs.get(this).edit().putBoolean(Prefs.KEY_AUTO_TONE, c).apply()
            }
            sliderRow(it, getString(R.string.opacity), null, 50, 100, Prefs.opacity(this), Prefs.KEY_OPACITY) { "$it%" }
            sliderRow(it, getString(R.string.position), getString(R.string.position_sub), 5, 95, Prefs.barPos(this), Prefs.KEY_BAR_POS) { "$it%" }
            sliderRow(it, getString(R.string.length), getString(R.string.length_sub), 3, 30, Prefs.barLen(this), Prefs.KEY_BAR_LEN) { "$it%" }
            sliderRow(it, getString(R.string.thickness), null, 2, 14, Prefs.barW(this), Prefs.KEY_BAR_W) { "${it}dp" }
        }

        // ── 패널 ──
        label(getString(R.string.sec_panel))
        card {
            switchRow(it, getString(R.string.stack), getString(R.string.stack_sub), Prefs.stackOn(this)) { c ->
                Prefs.get(this).edit().putBoolean(Prefs.KEY_STACK, c).apply()
            }
            switchRow(it, getString(R.string.hide_ongoing), getString(R.string.hide_ongoing_sub), Prefs.hideOngoing(this)) { c ->
                Prefs.get(this).edit().putBoolean(Prefs.KEY_HIDE_ONGOING, c).apply()
            }
        }
        label(getString(R.string.sec_blur))
        card {
            switchRow(it, getString(R.string.sys_blur), getString(R.string.sys_blur_sub), Prefs.sysBlur(this)) { c ->
                Prefs.get(this).edit().putBoolean(Prefs.KEY_SYS_BLUR, c).apply()
            }
            switchRow(it, getString(R.string.panel_shot), getString(R.string.panel_shot_sub), Prefs.panelShot(this)) { c ->
                Prefs.get(this).edit().putBoolean(Prefs.KEY_PANEL_SHOT, c).apply()
            }
            sliderRow(it, getString(R.string.card_dark), getString(R.string.card_dark_sub), 0, 100, Prefs.cardDark(this), Prefs.KEY_CARD) { "$it%" }
            sliderRow(it, getString(R.string.panel_blur), null, 0, 150, Prefs.blur(this), Prefs.KEY_BLUR) { "$it" }
            sliderRow(it, getString(R.string.panel_clear), getString(R.string.panel_clear_sub), 0, 100, Prefs.panelClear(this), Prefs.KEY_CLEAR) { "$it%" }
        }

        // ── 상태 ──
        label(getString(R.string.sec_status))
        homeInfo = footer("", top = 0)
        val wm = getSystemService(WindowManager::class.java)
        footer(when {
            Build.VERSION.SDK_INT < 31 -> getString(R.string.blur_old)
            !wm.isCrossWindowBlurEnabled -> getString(R.string.blur_off)
            else -> getString(R.string.blur_ok)
        }, top = 4)
        footer(getString(R.string.footer_howto), top = 4)
    }

    // ───────── 구성 도우미 ─────────

    /** 카드 안 한 줄 */
    inner class Row(val view: LinearLayout, val title: TextView, val sub: TextView, val value: TextView) {
        fun setVisible(v: Boolean) {
            view.visibility = if (v) View.VISIBLE else View.GONE
            (view.tag as? View)?.visibility = view.visibility      // 위 구분선도 함께
        }
    }
    private var lastRow: Row? = null

    private fun label(text: String, top: Int = 18) {
        content.addView(TextView(this).apply {
            this.text = text
            setTextColor(p.sub)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(12), dp(top), dp(12), dp(8))
        })
    }

    private fun footer(text: String, top: Int = 8): TextView = TextView(this).apply {
        this.text = text
        setTextColor(p.sub)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setLineSpacing(0f, 1.15f)
        setPadding(dp(12), dp(top), dp(12), 0)
        content.addView(this)
    }

    private fun card(build: (LinearLayout) -> Unit) {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(p.card); cornerRadius = dp(24f) }
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(24f))
            }
            setPadding(0, dp(4), 0, dp(4))
        }
        build(c)
        content.addView(c)
    }

    private fun addToCard(card: LinearLayout, row: View) {
        if (card.childCount > 0) {
            val line = View(this).apply { setBackgroundColor(p.divider) }
            card.addView(line, LinearLayout.LayoutParams(-1, maxOf(1, dp(0.6f).toInt())).apply {
                marginStart = dp(20); marginEnd = dp(20)
            })
            row.tag = line
        }
        card.addView(row)
    }

    private fun baseRow(card: LinearLayout, title: String, sub: String?): Row {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)
            setPadding(dp(20), dp(14), dp(20), dp(14))
            background = RippleDrawable(ColorStateList.valueOf(p.pressed), null, ColorDrawable(Color.WHITE))
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val t = TextView(this).apply {
            text = title
            setTextColor(p.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        }
        val s = TextView(this).apply {
            text = sub ?: ""
            visibility = if (sub == null) View.GONE else View.VISIBLE
            setTextColor(p.sub)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(3), 0, 0)
        }
        texts.addView(t); texts.addView(s)
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val v = TextView(this).apply {
            setTextColor(p.sub)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(12), 0, dp(6), 0)
        }
        row.addView(v)
        addToCard(card, row)
        return Row(row, t, s, v).also { lastRow = it }
    }

    private fun navRow(card: LinearLayout, title: String, sub: String?, onClick: () -> Unit): Row {
        val r = baseRow(card, title, sub)
        r.view.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_arrow_right)
            imageTintList = ColorStateList.valueOf(p.sub)
            alpha = 0.6f
        }, LinearLayout.LayoutParams(dp(16), dp(16)))
        r.view.setOnClickListener { onClick() }
        return r
    }

    private fun switchRow(card: LinearLayout, title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit): OsSwitch {
        val r = baseRow(card, title, sub)
        r.value.visibility = View.GONE
        val sw = OsSwitch(this, p).apply { setChecked(checked); this.onChange = onChange }
        r.view.addView(sw)
        r.view.setOnClickListener { sw.toggle() }
        return sw
    }

    /** 제목·값 한 줄 + 아래 두꺼운 슬라이드바 */
    private fun sliderRow(
        card: LinearLayout, title: String, sub: String?, from: Int, to: Int, value: Int, key: String,
        fmt: (Int) -> String
    ) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(10))
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = title; setTextColor(p.text); setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        })
        if (sub != null) texts.addView(TextView(this).apply {
            text = sub; setTextColor(p.sub); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(3), 0, 0)
        })
        top.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val v = TextView(this).apply {
            setTextColor(p.blue)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            text = fmt(value.coerceIn(from, to))
        }
        top.addView(v)
        box.addView(top)
        val slider = OsSlider(this, p, from, to, value).apply {
            onChange = { i ->
                v.text = fmt(i)
                Prefs.get(this@SettingsActivity).edit().putInt(key, i).apply()
            }
        }
        box.addView(slider, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        addToCard(card, box)
    }

    /** 두 개 중 하나 고르는 알약 모양 버튼 */
    private fun segmentRow(card: LinearLayout, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
        val wrap = FrameLayout(this).apply { setPadding(dp(16), dp(12), dp(16), dp(12)) }
        val track = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(p.off); cornerRadius = dp(20f) }
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        val pill = View(this).apply {
            background = GradientDrawable().apply {
                setColor(if (p.night) Color.parseColor("#636366") else Color.WHITE); cornerRadius = dp(17f)
            }
            elevation = dp(1f)
        }
        // 흰 알약(그림자 있음)보다 글씨가 위에 그려지게
        val labels = LinearLayout(this).apply { elevation = dp(2f); outlineProvider = null }
        var cur = selected
        val tvs = options.mapIndexed { i, s ->
            TextView(this).apply {
                text = s
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            }.also { labels.addView(it, LinearLayout.LayoutParams(0, dp(36), 1f)) }
        }
        fun paintAll() = tvs.forEachIndexed { i, t ->
            t.setTextColor(if (i == cur) p.text else p.sub)
            t.typeface = Typeface.create(if (i == cur) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        }
        paintAll()
        tvs.forEachIndexed { i, t ->
            t.setOnClickListener {
                if (cur == i) return@setOnClickListener
                cur = i
                pill.animate().translationX(pill.width.toFloat() * i).setDuration(220)
                    .setInterpolator(android.view.animation.PathInterpolator(0.3f, 0f, 0.1f, 1f)).start()
                paintAll()
                t.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                onSelect(i)
            }
        }
        track.addView(pill, FrameLayout.LayoutParams(0, dp(36)))
        track.addView(labels, FrameLayout.LayoutParams(-1, dp(36)))
        track.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
            val w = (r - l - dp(6)) / options.size
            if (pill.layoutParams.width != w) {
                pill.layoutParams = pill.layoutParams.apply { width = w }
                pill.translationX = w.toFloat() * cur
            }
        }
        wrap.addView(track, FrameLayout.LayoutParams(-1, -2))
        addToCard(card, wrap)
    }

    // ───────── 상태 갱신 ─────────

    override fun onResume() {
        super.onResume()
        refreshState()
    }

    private fun refreshState() {
        val overlayOk = Settings.canDrawOverlays(this)
        rowOverlay.value.text = if (overlayOk) getString(R.string.allowed) else getString(R.string.need_allow)
        rowOverlay.value.setTextColor(if (overlayOk) p.sub else p.blue)

        val cn = ComponentName(this, NotiListenerService::class.java).flattenToString()
        val listenerOk = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(cn) == true
        rowListener.value.text = if (listenerOk) getString(R.string.allowed) else getString(R.string.need_allow)
        rowListener.value.setTextColor(if (listenerOk) p.sub else p.blue)

        val a11yCn = ComponentName(this, A11yService::class.java).flattenToString()
        val a11yOk = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.contains(a11yCn) == true
        rowA11y.value.text = if (a11yOk) getString(R.string.state_on) else getString(R.string.state_off)
        rowA11y.value.setTextColor(if (a11yOk) p.sub else p.blue)

        // 루트 되는 폰에서만 루트 버튼 보이기 + 권한 자동 유지 상태 안내
        val secureOk = PermissionFixer.hasSecureSettings(this)
        PermissionFixer.checkRoot { rooted ->
            runOnUiThread {
                rowFix.setVisible(rooted)
                keepInfo.text = when {
                    secureOk -> getString(R.string.keep_secure)
                    rooted -> getString(R.string.keep_root)
                    else -> getString(R.string.keep_adb, packageName)
                }
            }
        }

        homeInfo.text = A11yService.status(this)

        val on = Prefs.enabled(this) && overlayOk
        swEnable.setChecked(on)
        if (on) OverlayService.start(this)
    }
}
