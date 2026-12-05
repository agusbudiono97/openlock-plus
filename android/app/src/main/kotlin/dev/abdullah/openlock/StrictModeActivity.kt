package dev.abdullah.openlock

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import androidx.core.content.res.ResourcesCompat
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen Strict Mode barrier. This is presentation-only: the monitor and
 * Accessibility service remain responsible for enforcement and re-opening
 * this Activity. There is deliberately no early-unlock action here.
 */
class StrictModeActivity : Activity() {
    private var timer: CountDownTimer? = null
    private lateinit var countdown: TextView
    private lateinit var targetMessage: TextView
    private lateinit var targetIcon: ImageView
    private lateinit var attemptCount: TextView
    private lateinit var remainingValue: TextView
    private lateinit var preferences: android.content.SharedPreferences
    private var isDark = true
    private var activeEndMillis: Long = 0L

    private val bg: Int get() = if (isDark) 0xFF15121F.toInt() else 0xFFF8F8F4.toInt()
    private val panel: Int get() = if (isDark) 0xFF211D2D.toInt() else Color.WHITE
    private val panelAlt: Int get() = if (isDark) 0xFF1C1928.toInt() else 0xFFFDFCF8.toInt()
    private val ink: Int get() = if (isDark) 0xFFF4F0FA.toInt() else 0xFF171923.toInt()
    private val muted: Int get() = if (isDark) 0xFFB7AEC6.toInt() else 0xFF596171.toInt()
    private val soft: Int get() = if (isDark) 0xFF827A93.toInt() else 0xFF8992A1.toInt()
    private val line: Int get() = if (isDark) 0x24FFFFFF else 0xFFE7E8E9.toInt()
    private val amber: Int get() = 0xFFFFA51F.toInt()
    private val pink: Int get() = 0xFFED3E91.toInt()
    private val purple: Int get() = 0xFF9B4DDB.toInt()
    private val green: Int get() = 0xFF32B77A.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
        )
        isDark = LockPalette.resolve(this).isDark
        window.setBackgroundDrawableColor(bg)
        hideSystemBars()

        preferences = getSharedPreferences("strict_block_screen", MODE_PRIVATE)
        val attempts = if (savedInstanceState == null) {
            (preferences.getInt("blocked_attempts", 0) + 1).also {
                preferences.edit().putInt("blocked_attempts", it).apply()
            }
        } else {
            preferences.getInt("blocked_attempts", 0)
        }

        val store = ConfigStore.get(this)
        activeEndMillis = if (store.strictModeActive()) {
            store.strictModeEndMillis()
        } else {
            store.dnsGuardRemainingMillis()?.let { System.currentTimeMillis() + it } ?: 0L
        }

        setContentView(buildScreen(attempts))
        updateTargetLabel(intent)
        updateCountdown()
    }

    private fun buildScreen(attempts: Int): View {
        // Keep the action area outside the ScrollView so the close button is
        // always visible, even on shorter displays or with larger font scales.
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(bg)
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(bg)
        }
        scroll.addView(root, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        container.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // Header chips
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(chip("●  OPENLOCK • SECURE SHIELD ACTIVE", amber, true),
            LinearLayout.LayoutParams(0, dp(34), 1f))
        header.addView(spaceWidth(8))
        header.addView(chip("♧  PRO-V4", purple, false),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)))
        root.addView(header, matchWrap())

        // Protection ring with central shield lock.
        val ringFrame = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }
        val ring = ProtectionRingView(this, isDark)
        ringFrame.addView(ring, FrameLayout.LayoutParams(dp(248), dp(248), Gravity.CENTER))
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val lockBadge = TextView(this).apply {
            text = "▣"
            textSize = 35f
            gravity = Gravity.CENTER
            setTextColor(0xFF39220A.toInt())
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFFFFC65D.toInt(), 0xFFFF8D63.toInt(), 0xFFE94D9B.toInt())
            ).apply { cornerRadius = dp(18).toFloat() }
            elevation = dp(7).toFloat()
        }
        center.addView(lockBadge, LinearLayout.LayoutParams(dp(58), dp(58)))
        center.addView(label("● PERISAI AKTIF", 10f, amber, true).apply {
            letterSpacing = .08f
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(24)).apply {
            topMargin = dp(7)
        })
        ringFrame.addView(center, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        root.addView(ringFrame, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(270)
        ).apply { topMargin = dp(8) })

        root.addView(chip("♧  AUTONOMOUS", purple, false).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)).apply {
            topMargin = dp(-3)
        })
        root.addView(chip("♜  MODE DISIPLIN AKTIF", amber, true).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)).apply {
            topMargin = dp(18)
        })

        val title = TextView(this).apply {
            val phrase = "Waktunya Berhenti"
            text = android.text.SpannableString(phrase).apply {
                setSpan(android.text.style.ForegroundColorSpan(ink), 0, 9,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                // "Berhenti" starts at index 9; include the B in the amber span.
                setSpan(android.text.style.ForegroundColorSpan(amber), 9, phrase.length,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            textSize = 29f
            typeface = Typeface.create(
                ResourcesCompat.getFont(this@StrictModeActivity, R.font.mona_sans_semibold),
                Typeface.BOLD
            )
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        root.addView(title, matchWrap().apply { topMargin = dp(13) })

        root.addView(label(
            "Kamu sedang menjaga komitmen berharga ini.\nTetaplah fokus pada tujuan utamamu hari ini.",
            13f, muted, false
        ).apply {
            gravity = Gravity.CENTER
            setLineSpacing(dp(4).toFloat(), 1f)
        }, matchWrap().apply {
            topMargin = dp(12)
            bottomMargin = dp(18)
        })

        // Locked app card
        val appCard = card(panel, 22, 16)
        val appHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        appHeader.addView(label("APLIKASI TERKUNCI", 10f, muted, true),
            LinearLayout.LayoutParams(0, dp(24), 1f))
        appHeader.addView(chip("⊖ DIBATASI", pink, false))
        appCard.addView(appHeader, matchWrap())

        val appRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        targetIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Ikon aplikasi yang diblokir"
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(if (isDark) 0xFF35263B.toInt() else 0xFFFFF4DF.toInt())
                setStroke(dp(1), line)
            }
            setPadding(dp(9), dp(9), dp(9), dp(9))
        }
        appRow.addView(targetIcon, LinearLayout.LayoutParams(dp(54), dp(54)))
        val appTexts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        targetMessage = label("Aplikasi ini", 17f, ink, true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.START
        }
        appTexts.addView(targetMessage, matchWrap())
        appTexts.addView(label("Kategori: Aplikasi yang dibatasi", 11f, muted, false).apply {
            gravity = Gravity.START
        }, matchWrap().apply { topMargin = dp(3) })
        appTexts.addView(label("Aturan: Mode Disiplin   •   Level Eksekutif", 9f,
            if (isDark) 0xFFD4B6F5.toInt() else purple, true).apply {
            gravity = Gravity.START
        }, matchWrap().apply { topMargin = dp(5) })
        appRow.addView(appTexts, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(14) })
        appCard.addView(appRow, matchWrap().apply { topMargin = dp(12) })
        root.addView(appCard, matchWrap())

        // Statistics
        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val remainingCard = card(panel, 18, 14)
        remainingCard.addView(label("SISA PROTEKSI     ◷", 10f, muted, true), matchWrap())
        remainingValue = label("--:--:--", 19f, ink, true).apply { gravity = Gravity.START }
        countdown = remainingValue
        remainingCard.addView(remainingValue, matchWrap().apply { topMargin = dp(12) })
        remainingCard.addView(label("Hingga gerbang terbuka", 10f, amber, false), matchWrap().apply {
            topMargin = dp(3)
        })
        val progressTrack = View(this).apply {
            background = rounded(if (isDark) 0xFF403849.toInt() else 0xFFE9EDF0.toInt(), 20)
        }
        val progressFill = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(amber, pink)
            ).apply { cornerRadius = dp(8).toFloat() }
        }
        val progress = FrameLayout(this).apply {
            addView(progressTrack, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(5)
            ))
            addView(progressFill, FrameLayout.LayoutParams(dp(94), dp(5), Gravity.START))
        }
        remainingCard.addView(progress, matchWrap().apply { topMargin = dp(12) })

        val attemptsCard = card(panel, 18, 14)
        attemptsCard.addView(label("UPAYA DICEGAH     ◩", 10f, muted, true), matchWrap())
        attemptCount = label("$attempts Kali", 23f, ink, true).apply { gravity = Gravity.START }
        attemptsCard.addView(attemptCount, matchWrap().apply { topMargin = dp(10) })
        attemptsCard.addView(label("↗ Percobaan tercatat", 10f, green, true).apply {
            gravity = Gravity.START
        }, matchWrap().apply { topMargin = dp(3) })
        val bars = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        repeat(5) { index ->
            bars.addView(View(this@StrictModeActivity).apply {
                background = rounded(
                    when (index) {
                        0, 1, 2 -> amber
                        3 -> if (isDark) 0xFF765326.toInt() else 0xFFFFD77B.toInt()
                        else -> if (isDark) 0xFF393541.toInt() else 0xFFE7E9EC.toInt()
                    }, 3
                )
            }, LinearLayout.LayoutParams(0, dp(7), 1f).apply {
                if (index > 0) marginStart = dp(4)
            })
        }
        attemptsCard.addView(bars, matchWrap().apply { topMargin = dp(13) })
        stats.addView(remainingCard, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        stats.addView(spaceWidth(9))
        stats.addView(attemptsCard, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(stats, matchWrap().apply { topMargin = dp(10) })

        // Quote panel
        val quote = card(panelAlt, 18, 14)
        quote.addView(label("❝  “Disiplin adalah jembatan antara cita-cita\ndan pencapaian nyata.”",
            12f, muted, false).apply {
            gravity = Gravity.START
            setLineSpacing(dp(3).toFloat(), 1f)
        }, matchWrap())
        quote.addView(label("— OpenLock Focus Guardian", 10f, amber, true).apply {
            gravity = Gravity.START
        }, matchWrap().apply { topMargin = dp(7) })
        root.addView(quote, matchWrap().apply { topMargin = dp(10) })

        // Actual expiry, not a hard-coded sample date.
        val schedule = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(panel, 14).also { }
        }
        schedule.addView(label("▣  Perlindungan berakhir", 10f, muted, false),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        schedule.addView(label(expiryLabel(), 10f, ink, true))
        root.addView(schedule, matchWrap().apply { topMargin = dp(10) })

        // CTA: only goes to Android Home; it never unlocks or changes the deadline.
        val primary = TextView(this).apply {
            text = "⊙  Tutup & Kembali Fokus"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFF34200D.toInt())
            typeface = Typeface.create(
                ResourcesCompat.getFont(this@StrictModeActivity, R.font.mona_sans_semibold),
                Typeface.BOLD
            )
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(amber, 0xFFFF8A45.toInt(), pink)
            ).apply { cornerRadius = dp(12).toFloat() }
            isClickable = true
            isFocusable = true
            setOnClickListener { openHome() }
        }
        val secondary = TextView(this).apply {
            text = "⌁  Lihat Statistik Refleksi Hari Ini"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(ink)
            background = rounded(panel, 12).also {
                it.setStroke(dp(1), line)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { openOpenLockDashboard() }
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(12))
            setBackgroundColor(bg)
            elevation = dp(8).toFloat()
            addView(primary, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54)
            ))
            addView(secondary, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
            ).apply { topMargin = dp(8) })
        }
        container.addView(actions, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        return container
    }

    private fun updateTargetLabel(intent: Intent) {
        val target = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(target, 0)).toString()
        }.getOrDefault("Aplikasi ini")
        targetMessage.text = label
        targetIcon.setImageDrawable(runCatching {
            packageManager.getApplicationIcon(target)
        }.getOrElse { getDrawable(android.R.drawable.ic_lock_lock)!! })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateTargetLabel(intent)
        updateCountdown()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        // Keep Android's status bar visible while hiding only navigation controls.
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                (if (isDark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR)
            )
    }

    private fun updateCountdown() {
        timer?.cancel()
        val store = ConfigStore.get(this)
        val remaining = if (store.strictModeActive()) {
            store.strictModeRemainingMillis()
        } else {
            store.dnsGuardRemainingMillis()
        }
        if (remaining == null) {
            countdown.text = "Perlindungan aktif tanpa batas waktu"
            remainingValue.text = "∞"
            return
        }
        if (remaining <= 0L) {
            finish()
            return
        }
        timer = object : CountDownTimer(remaining, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val seconds = millisUntilFinished / 1000L
                val days = seconds / 86_400
                val hours = (seconds % 86_400) / 3_600
                val minutes = (seconds % 3_600) / 60
                val secs = seconds % 60
                val compact = if (days > 0) {
                    "%dd %02d:%02d:%02d".format(days, hours, minutes, secs)
                } else {
                    "%02d:%02d:%02d".format(hours, minutes, secs)
                }
                countdown.text = compact
                remainingValue.text = compact
            }

            override fun onFinish() {
                val current = ConfigStore.get(this@StrictModeActivity)
                if (current.strictModeActive() || current.dnsGuardActive()) {
                    updateCountdown()
                } else {
                    finish()
                }
            }
        }.start()
    }

    private fun expiryLabel(): String {
        if (activeEndMillis <= 0L) return "Tanpa batas waktu"
        return runCatching {
            SimpleDateFormat("dd MMM, HH:mm 'WIB'", Locale("id", "ID"))
                .format(Date(activeEndMillis))
        }.getOrDefault("Sesuai jadwal")
    }

    private fun openHome() {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
        finish()
    }

    private fun openOpenLockDashboard() {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(launch)
    }

    private fun chip(text: String, tint: Int, filled: Boolean): TextView = TextView(this).apply {
        this.text = text
        textSize = 9f
        gravity = Gravity.CENTER
        setPadding(dp(11), 0, dp(11), 0)
        setTextColor(if (filled) tint else ink)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(if (filled) (tint and 0x00FFFFFF) or 0x18000000 else panel)
            setStroke(dp(1), if (filled) (tint and 0x00FFFFFF) or 0x44000000 else line)
        }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            typeface = Typeface.create(
                ResourcesCompat.getFont(this@StrictModeActivity, R.font.mona_sans_regular),
                if (bold) Typeface.BOLD else Typeface.NORMAL
            )
            includeFontPadding = false
        }

    private fun card(color: Int, radius: Int, padding: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
        background = GradientDrawable().apply {
            cornerRadius = dp(radius).toFloat()
            setColor(color)
            setStroke(dp(1), line)
        }
        elevation = if (isDark) dp(2).toFloat() else dp(1).toFloat()
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun spaceWidth(value: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(value), 1)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    @Suppress("DEPRECATION")
    private fun android.view.Window.setBackgroundDrawableColor(color: Int) {
        setBackgroundDrawable(android.graphics.drawable.ColorDrawable(color))
        statusBarColor = color
        navigationBarColor = color
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Android API; overridden to keep the block screen in place")
    override fun onBackPressed() {
        // The barrier cannot be dismissed by Back while Strict Mode is active.
    }

    companion object {
        const val EXTRA_PACKAGE = "strict_mode_package"
    }
}

/** A clean 360-degree multicolor protection ring matching the reference screen. */
private class ProtectionRingView(
    context: android.content.Context,
    private val dark: Boolean,
) : View(context) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dots = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1)
        color = if (dark) 0x447F7894 else 0x337A8290
    }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val radius = side * .365f
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val stroke = dp(8).toFloat()

        // Fine dotted orbit.
        for (i in 0 until 84) {
            val angle = Math.toRadians(i * (360.0 / 84.0))
            val x1 = cx + kotlin.math.cos(angle).toFloat() * (radius + dp(17))
            val y1 = cy + kotlin.math.sin(angle).toFloat() * (radius + dp(17))
            val x2 = cx + kotlin.math.cos(angle).toFloat() * (radius + dp(19))
            val y2 = cy + kotlin.math.sin(angle).toFloat() * (radius + dp(19))
            canvas.drawLine(x1, y1, x2, y2, dots)
        }

        track.strokeWidth = stroke
        track.color = if (dark) 0x332E2938 else 0x22A4AAB3
        canvas.drawCircle(cx, cy, radius, track)

        val colors = intArrayOf(
            0xFFFF9A4A.toInt(), 0xFFFFB34D.toInt(), 0xFFED6F83.toInt(),
            0xFFDE68B4.toInt(), 0xFFB65CE0.toInt(), 0xFF974CE0.toInt(),
            0xFFFF9A4A.toInt()
        )
        val positions = floatArrayOf(0f, .20f, .42f, .60f, .78f, .92f, 1f)
        val shader = SweepGradient(cx, cy, colors, positions)
        ring.shader = shader
        ring.strokeWidth = stroke
        canvas.save()
        canvas.rotate(-90f, cx, cy)
        canvas.drawArc(rect, 0f, 360f, false, ring)
        canvas.restore()
        ring.shader = null

        halo.shader = shader
        halo.strokeWidth = dp(14).toFloat()
        halo.alpha = if (dark) 48 else 28
        canvas.save()
        canvas.rotate(-90f, cx, cy)
        canvas.drawArc(rect, 0f, 360f, false, halo)
        canvas.restore()
        halo.shader = null
    }

    private fun dp(value: Int): Float = value * resources.displayMetrics.density
}
