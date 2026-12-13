package com.xcluice.studio.mystudioapp

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateOvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : Activity() {

    private companion object {
        const val PREFS_NAME = "abbas_game_prefs"
        const val KEY_BEST_SCORE = "best_score"
        const val KEY_SOUND_ENABLED = "sound_enabled"

        const val COLOR_BG_TOP = 0xFF0E1013.toInt()
        const val COLOR_BG_BOTTOM = 0xFF171A1F.toInt()
        const val COLOR_SURFACE = 0xFF1E2229.toInt()
        const val COLOR_SURFACE_STROKE = 0xFF2E343E.toInt()
        const val COLOR_INK_PRIMARY = 0xFFF4F5F7.toInt()
        const val COLOR_INK_SECONDARY = 0xFF9AA2B1.toInt()
        const val COLOR_ACCENT_WARM = 0xFFD97757.toInt()
        const val COLOR_ACCENT_SLATE = 0xFF5C6B73.toInt()
        const val COLOR_DANGER = 0xFFC85A53.toInt()
    }

    private lateinit var rootLayout: FrameLayout
    private lateinit var gameView: AbbasArenaView
    private lateinit var hudContainer: LinearLayout
    private lateinit var scoreText: TextView
    private lateinit var bestText: TextView
    private lateinit var pauseButton: DrawnIconButton
    private lateinit var soundButton: DrawnIconButton
    private lateinit var overlayCard: LinearLayout
    private lateinit var overlayTitle: TextView
    private lateinit var overlaySubtitle: TextView
    private lateinit var overlayStatText: TextView
    private lateinit var primaryActionButton: FrameLayout
    private lateinit var primaryActionLabel: TextView
    private lateinit var brandBadgeView: AbbasBrandBadgeView

    private var bestScore: Int = 0
    private var soundEnabled: Boolean = true
    private val audioHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window.statusBarColor = COLOR_BG_TOP
        window.navigationBarColor = COLOR_BG_BOTTOM
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        bestScore = prefs.getInt(KEY_BEST_SCORE, 0)
        soundEnabled = prefs.getBoolean(KEY_SOUND_ENABLED, true)

        rootLayout = FrameLayout(this).apply {
            setBackgroundColor(COLOR_BG_TOP)
        }

        gameView = AbbasArenaView(this, object : GameCallback {
            override fun onScoreChanged(score: Int) {
                runOnUiThread {
                    scoreText.text = score.toString()
                    animateTextPulse(scoreText)
                    if (score > bestScore) {
                        bestScore = score
                        bestText.text = "BEST $bestScore"
                        prefs.edit().putInt(KEY_BEST_SCORE, bestScore).apply()
                    }
                    if (soundEnabled) {
                        playToneAsync(880.0, 55, 0.16)
                    }
                }
            }

            override fun onGameOver(finalScore: Int, isNewBest: Boolean) {
                runOnUiThread {
                    if (soundEnabled) {
                        playToneAsync(210.0, 170, 0.22)
                    }
                    showOverlay(
                        title = "RUN ENDED",
                        subtitle = if (isNewBest && finalScore > 0) {
                            "NEW RECORD SET FOR ABBAS"
                        } else {
                            "STAY IN THE SAFE LANES AND COLLECT CORES"
                        },
                        statLine = "SCORE $finalScore   |   BEST $bestScore",
                        actionText = "PLAY AGAIN"
                    )
                }
            }

            override fun onPauseStateChanged(paused: Boolean) {
                runOnUiThread {
                    pauseButton.iconType = if (paused) {
                        DrawnIconButton.IconType.PLAY
                    } else {
                        DrawnIconButton.IconType.PAUSE
                    }
                    pauseButton.invalidate()
                    if (paused && overlayCard.visibility != View.VISIBLE) {
                        showOverlay(
                            title = "PAUSED",
                            subtitle = "ABBAS IS HOLDING POSITION",
                            statLine = "SCORE ${gameView.currentScore}   |   BEST $bestScore",
                            actionText = "RESUME"
                        )
                    } else if (!paused && overlayCard.visibility == View.VISIBLE) {
                        hideOverlay()
                    }
                }
            }
        })
        rootLayout.addView(
            gameView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        buildHud()
        buildOverlay()

        setContentView(rootLayout)
        applySystemBarInsets()
        showOverlay(
            title = "ABBAS",
            subtitle = "DRAG OR TAP TO GUIDE ABBAS THROUGH MOVING GATES",
            statLine = "BEST SCORE  $bestScore",
            actionText = "START GAME"
        )
    }

    private fun applySystemBarInsets() {
        rootLayout.setOnApplyWindowInsetsListener { _, insets ->
            val topInset = max(insets.systemWindowInsetTop, dp(12))
            val bottomInset = max(insets.systemWindowInsetBottom, dp(16))
            hudContainer.setPadding(dp(18), topInset + dp(8), dp(18), dp(8))
            overlayCard.setPadding(dp(24), dp(24), dp(24), dp(24) + (bottomInset / 3))
            insets
        }
        rootLayout.requestApplyInsets()
        val fallbackTop = max(getStatusBarHeightFallback(), dp(12))
        hudContainer.setPadding(dp(18), fallbackTop + dp(8), dp(18), dp(8))
    }

    private fun getStatusBarHeightFallback(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else dp(24)
    }

    private fun buildHud() {
        hudContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(28), dp(18), dp(8))
        }

        val scoreColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val labelView = TextView(this).apply {
            text = "ABBAS"
            textSize = 11f
            letterSpacing = 0.18f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(COLOR_ACCENT_WARM)
        }

        scoreText = TextView(this).apply {
            text = "0"
            textSize = 30f
            typeface = Typeface.create("sans-serif-light", Typeface.BOLD)
            setTextColor(COLOR_INK_PRIMARY)
        }

        bestText = TextView(this).apply {
            text = "BEST $bestScore"
            textSize = 12f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setTextColor(COLOR_INK_SECONDARY)
        }

        scoreColumn.addView(labelView)
        scoreColumn.addView(scoreText)
        scoreColumn.addView(bestText)

        soundButton = DrawnIconButton(
            context = this,
            initialIcon = if (soundEnabled) DrawnIconButton.IconType.SOUND_ON else DrawnIconButton.IconType.SOUND_OFF
        ).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                rightMargin = dp(10)
            }
            setOnClickListener {
                soundEnabled = !soundEnabled
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_SOUND_ENABLED, soundEnabled)
                    .apply()
                iconType = if (soundEnabled) {
                    DrawnIconButton.IconType.SOUND_ON
                } else {
                    DrawnIconButton.IconType.SOUND_OFF
                }
                invalidate()
                animateIconClick(this)
            }
        }

        pauseButton = DrawnIconButton(
            context = this,
            initialIcon = DrawnIconButton.IconType.PAUSE
        ).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener {
                animateIconClick(this)
                gameView.togglePause()
            }
        }

        hudContainer.addView(scoreColumn)
        hudContainer.addView(soundButton)
        hudContainer.addView(pauseButton)

        rootLayout.addView(
            hudContainer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        )
    }

    private fun buildOverlay() {
        overlayCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = createCardDrawable(COLOR_SURFACE, COLOR_SURFACE_STROKE, dp(24).toFloat())
            elevation = dp(12).toFloat()
            setPadding(dp(24), dp(24), dp(24), dp(24))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }

        brandBadgeView = AbbasBrandBadgeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(72)).apply {
                bottomMargin = dp(14)
            }
        }

        overlayTitle = TextView(this).apply {
            text = "ABBAS"
            textSize = 26f
            letterSpacing = 0.14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(COLOR_INK_PRIMARY)
            gravity = Gravity.CENTER
        }

        overlaySubtitle = TextView(this).apply {
            text = ""
            textSize = 13f
            lineSpacingMultiplier = 1.35f
            setTextColor(COLOR_INK_SECONDARY)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }

        overlayStatText = TextView(this).apply {
            text = ""
            textSize = 12f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(COLOR_ACCENT_WARM)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
                bottomMargin = dp(20)
            }
        }

        primaryActionButton = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(50)
            )
            background = createCardDrawable(COLOR_ACCENT_WARM, COLOR_ACCENT_WARM, dp(16).toFloat())
            setOnClickListener {
                animateIconClick(this)
                val currentAction = primaryActionLabel.text.toString()
                if (currentAction == "RESUME") {
                    gameView.resumeGame()
                } else {
                    gameView.startNewGame()
                }
            }
        }

        primaryActionLabel = TextView(this).apply {
            text = "START GAME"
            textSize = 14f
            letterSpacing = 0.12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(COLOR_BG_TOP)
            gravity = Gravity.CENTER
        }
        primaryActionButton.addView(
            primaryActionLabel,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        overlayCard.addView(brandBadgeView)
        overlayCard.addView(overlayTitle)
        overlayCard.addView(overlaySubtitle)
        overlayCard.addView(overlayStatText)
        overlayCard.addView(primaryActionButton)

        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            leftMargin = dp(26)
            rightMargin = dp(26)
        }
        rootLayout.addView(overlayCard, params)
    }

    private fun showOverlay(title: String, subtitle: String, statLine: String, actionText: String) {
        overlayTitle.text = title
        overlaySubtitle.text = subtitle
        overlayStatText.text = statLine
        primaryActionLabel.text = actionText

        if (overlayCard.visibility != View.VISIBLE) {
            overlayCard.visibility = View.VISIBLE
            overlayCard.alpha = 0f
            overlayCard.scaleX = 0.92f
            overlayCard.scaleY = 0.92f
            overlayCard.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(DecelerateOvershootInterpolator(1.1f))
                .start()
        }
        brandBadgeView.startSpin()
    }

    private fun hideOverlay() {
        brandBadgeView.stopSpin()
        overlayCard.animate()
            .alpha(0f)
            .scaleX(0.95f)
            .scaleY(0.95f)
            .setDuration(160L)
            .withEndAction {
                overlayCard.visibility = View.GONE
            }
            .start()
    }

    private fun animateTextPulse(target: View) {
        ValueAnimator.ofFloat(1f, 1.14f, 1f).apply {
            duration = 190L
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                target.scaleX = v
                target.scaleY = v
            }
            start()
        }
    }

    private fun animateIconClick(target: View) {
        target.animate()
            .scaleX(0.9f)
            .scaleY(0.9f)
            .setDuration(75L)
            .withEndAction {
                target.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(120L)
                    .start()
            }
            .start()
    }

    private fun createCardDrawable(fillColor: Int, strokeColor: Int, radius: Float): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            setColor(fillColor)
            setStroke(dp(1), strokeColor)
            cornerRadius = radius
        }
    }

    private fun playToneAsync(freqHz: Double, durationMs: Int, volume: Double) {
        audioHandler.post {
            try {
                val sampleRate = 22050
                val count = max(1, (sampleRate * durationMs) / 1000)
                val samples = ShortArray(count)
                for (i in 0 until count) {
                    val envelope = sin(PI * i.toDouble() / count.toDouble())
                    val wave = sin(2.0 * PI * freqHz * i.toDouble() / sampleRate.toDouble())
                    samples[i] = (wave * envelope * volume * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                audioHandler.postDelayed({
                    try {
                        track.stop()
                        track.release()
                    } catch (_: Throwable) {
                    }
                }, (durationMs + 40).toLong())
            } catch (_: Throwable) {
            }
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onPause() {
        super.onPause()
        if (gameView.isRunningActive()) {
            gameView.pauseGame()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        gameView.releaseLoop()
    }

    private interface GameCallback {
        fun onScoreChanged(score: Int)
        fun onGameOver(finalScore: Int, isNewBest: Boolean)
        fun onPauseStateChanged(paused: Boolean)
    }

    private class DrawnIconButton(
        context: Context,
        initialIcon: IconType
    ) : View(context) {

        enum class IconType {
            PLAY, PAUSE, SOUND_ON, SOUND_OFF
        }

        var iconType: IconType = initialIcon
        private val density = resources.displayMetrics.density
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_SURFACE
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_SURFACE_STROKE
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
        }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_PRIMARY
            style = Paint.Style.FILL
            strokeWidth = 2.2f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val rect = RectF()
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val r = 13f * density
            rect.set(1f, 1f, width - 1f, height - 1f)
            canvas.drawRoundRect(rect, r, r, bgPaint)
            canvas.drawRoundRect(rect, r, r, borderPaint)

            val cx = width / 2f
            val cy = height / 2f
            val s = 7f * density

            when (iconType) {
                IconType.PLAY -> {
                    iconPaint.style = Paint.Style.FILL
                    path.reset()
                    path.moveTo(cx - s * 0.65f, cy - s)
                    path.lineTo(cx + s * 0.95f, cy)
                    path.lineTo(cx - s * 0.65f, cy + s)
                    path.close()
                    canvas.drawPath(path, iconPaint)
                }

                IconType.PAUSE -> {
                    iconPaint.style = Paint.Style.FILL
                    val barW = 3.2f * density
                    val gap = 2.6f * density
                    canvas.drawRoundRect(
                        cx - gap - barW,
                        cy - s * 0.9f,
                        cx - gap,
                        cy + s * 0.9f,
                        1.4f * density,
                        1.4f * density,
                        iconPaint
                    )
                    canvas.drawRoundRect(
                        cx + gap,
                        cy - s * 0.9f,
                        cx + gap + barW,
                        cy + s * 0.9f,
                        1.4f * density,
                        1.4f * density,
                        iconPaint
                    )
                }

                IconType.SOUND_ON -> {
                    iconPaint.style = Paint.Style.FILL
                    path.reset()
                    path.moveTo(cx - s * 0.95f, cy - s * 0.38f)
                    path.lineTo(cx - s * 0.35f, cy - s * 0.38f)
                    path.lineTo(cx + s * 0.25f, cy - s * 0.92f)
                    path.lineTo(cx + s * 0.25f, cy + s * 0.92f)
                    path.lineTo(cx - s * 0.35f, cy + s * 0.38f)
                    path.lineTo(cx - s * 0.95f, cy + s * 0.38f)
                    path.close()
                    canvas.drawPath(path, iconPaint)

                    iconPaint.style = Paint.Style.STROKE
                    canvas.drawArc(
                        RectF(cx - s * 0.1f, cy - s * 0.52f, cx + s * 0.72f, cy + s * 0.52f),
                        -45f,
                        90f,
                        false,
                        iconPaint
                    )
                    canvas.drawArc(
                        RectF(cx - s * 0.25f, cy - s * 0.88f, cx + s * 1.05f, cy + s * 0.88f),
                        -45f,
                        90f,
                        false,
                        iconPaint
                    )
                }

                IconType.SOUND_OFF -> {
                    iconPaint.style = Paint.Style.FILL
                    path.reset()
                    path.moveTo(cx - s * 0.95f, cy - s * 0.38f)
                    path.lineTo(cx - s * 0.35f, cy - s * 0.38f)
                    path.lineTo(cx + s * 0.25f, cy - s * 0.92f)
                    path.lineTo(cx + s * 0.25f, cy + s * 0.92f)
                    path.lineTo(cx - s * 0.35f, cy + s * 0.38f)
                    path.lineTo(cx - s * 0.95f, cy + s * 0.38f)
                    path.close()
                    canvas.drawPath(path, iconPaint)

                    iconPaint.style = Paint.Style.STROKE
                    iconPaint.color = COLOR_DANGER
                    canvas.drawLine(
                        cx + s * 0.45f,
                        cy - s * 0.55f,
                        cx + s * 1.05f,
                        cy + s * 0.55f,
                        iconPaint
                    )
                    canvas.drawLine(
                        cx + s * 1.05f,
                        cy - s * 0.55f,
                        cx + s * 0.45f,
                        cy + s * 0.55f,
                        iconPaint
                    )
                    iconPaint.color = COLOR_INK_PRIMARY
                }
            }
        }
    }

    private class AbbasBrandBadgeView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private var angleDeg = 0f
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ACCENT_WARM
            style = Paint.Style.STROKE
            strokeWidth = 3f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_PRIMARY
            style = Paint.Style.FILL
        }
        private val rect = RectF()
        private var animator: ValueAnimator? = null

        fun startSpin() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 3200L
                repeatCount = ValueAnimator.INFINITE
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener {
                    angleDeg = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stopSpin() {
            animator?.cancel()
            animator = null
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = min(width, height) * 0.4f

            canvas.save()
            canvas.rotate(angleDeg, cx, cy)
            rect.set(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawArc(rect, 0f, 250f, false, ringPaint)
            canvas.restore()

            canvas.drawCircle(cx, cy, radius * 0.42f, innerPaint)
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            stopSpin()
        }
    }

    private class AbbasArenaView(
        context: Context,
        private val callback: GameCallback
    ) : View(context) {

        private data class GateObstacle(
            var y: Float,
            var gapCenterX: Float,
            var gapHalfWidth: Float,
            var barHeight: Float,
            var driftSpeedX: Float,
            var passed: Boolean = false
        )

        private data class EnergySpark(
            var x: Float,
            var y: Float,
            var radius: Float,
            var phase: Float,
            var collected: Boolean = false
        )

        private data class TrailNode(
            var x: Float,
            var y: Float,
            var alpha: Float
        )

        private enum class Mode {
            MENU, PLAYING, PAUSED, GAME_OVER
        }

        private val density = resources.displayMetrics.density
        private var mode = Mode.MENU
        var currentScore: Int = 0
            private set
        private var bestRecordedInRun: Int = 0

        private var abbasX = 0f
        private var abbasY = 0f
        private var targetX = 0f
        private var abbasRadius = 15f * density
        private var pulsePhase = 0f

        private val gates = ArrayList<GateObstacle>()
        private val sparks = ArrayList<EnergySpark>()
        private val trail = ArrayList<TrailNode>()
        private var spawnTimer = 0f
        private var elapsedTime = 0f
        private var lastFrameNanos = 0L
        private var frameAnimator: ValueAnimator? = null

        private val bgPaint = Paint()
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x12FFFFFF
            strokeWidth = 1f * density
        }
        private val gatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_DANGER
            style = Paint.Style.FILL
        }
        private val sparkOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x38D97757
            style = Paint.Style.FILL
        }
        private val sparkCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ACCENT_WARM
            style = Paint.Style.FILL
        }
        private val abbasHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x2AD97757
            style = Paint.Style.FILL
        }
        private val abbasBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_PRIMARY
            style = Paint.Style.FILL
        }
        private val abbasCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ACCENT_WARM
            style = Paint.Style.FILL
        }
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val rectHelper = RectF()

        init {
            startFrameLoop()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            bgPaint.shader = LinearGradient(
                0f,
                0f,
                0f,
                max(1f, h.toFloat()),
                COLOR_BG_TOP,
                COLOR_BG_BOTTOM,
                Shader.TileMode.CLAMP
            )
            if (abbasX == 0f && abbasY == 0f && w > 0 && h > 0) {
                abbasX = w * 0.5f
                abbasY = h * 0.74f
                targetX = abbasX
            }
        }

        fun isRunningActive(): Boolean = mode == Mode.PLAYING

        fun startNewGame() {
            if (width <= 0 || height <= 0) return
            currentScore = 0
            bestRecordedInRun = 0
            elapsedTime = 0f
            spawnTimer = 0.25f
            abbasX = width * 0.5f
            abbasY = height * 0.74f
            targetX = abbasX
            gates.clear()
            sparks.clear()
            trail.clear()
            mode = Mode.PLAYING
            callback.onScoreChanged(0)
            callback.onPauseStateChanged(false)
            spawnGateRow()
        }

        fun pauseGame() {
            if (mode == Mode.PLAYING) {
                mode = Mode.PAUSED
                callback.onPauseStateChanged(true)
            }
        }

        fun resumeGame() {
            if (mode == Mode.PAUSED) {
                mode = Mode.PLAYING
                lastFrameNanos = 0L
                callback.onPauseStateChanged(false)
            }
        }

        fun togglePause() {
            when (mode) {
                Mode.PLAYING -> pauseGame()
                Mode.PAUSED -> resumeGame()
                else -> Unit
            }
        }

        fun releaseLoop() {
            frameAnimator?.cancel()
            frameAnimator = null
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (mode != Mode.PLAYING) {
                return super.onTouchEvent(event)
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val margin = abbasRadius + 18f * density
                    targetX = event.x.coerceIn(margin, max(margin, width - margin))
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun startFrameLoop() {
            frameAnimator?.cancel()
            frameAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1000L
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener {
                    val now = System.nanoTime()
                    if (lastFrameNanos == 0L) {
                        lastFrameNanos = now
                    }
                    val dt = ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastFrameNanos = now
                    step(dt)
                    invalidate()
                }
                start()
            }
        }

        private fun step(dt: Float) {
            pulsePhase += dt * 4.5f
            if (mode != Mode.PLAYING || width <= 0 || height <= 0) {
                return
            }

            elapsedTime += dt
            val speedMultiplier = 1f + min(elapsedTime * 0.032f, 1.45f)
            val descentSpeed = 230f * density * speedMultiplier

            val followRate = min(1f, dt * 16f)
            abbasX += (targetX - abbasX) * followRate

            trail.add(TrailNode(x = abbasX, y = abbasY, alpha = 0.34f))
            val trailIter = trail.iterator()
            while (trailIter.hasNext()) {
                val node = trailIter.next()
                node.y += descentSpeed * 0.45f * dt
                node.alpha -= dt * 1.15f
                if (node.alpha <= 0.02f) {
                    trailIter.remove()
                }
            }

            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                spawnGateRow()
                spawnTimer = max(0.72f, 1.28f / speedMultiplier)
            }

            val margin = abbasRadius + 14f * density
            val gateIter = gates.iterator()
            while (gateIter.hasNext()) {
                val gate = gateIter.next()
                gate.y += descentSpeed * dt
                gate.gapCenterX += gate.driftSpeedX * dt

                val minGapX = margin + gate.gapHalfWidth
                val maxGapX = max(minGapX, width - margin - gate.gapHalfWidth)
                if (gate.gapCenterX < minGapX) {
                    gate.gapCenterX = minGapX
                    gate.driftSpeedX = abs(gate.driftSpeedX)
                } else if (gate.gapCenterX > maxGapX) {
                    gate.gapCenterX = maxGapX
                    gate.driftSpeedX = -abs(gate.driftSpeedX)
                }

                if (!gate.passed && gate.y - gate.barHeight * 0.5f > abbasY) {
                    gate.passed = true
                    currentScore += 1
                    callback.onScoreChanged(currentScore)
                }

                val top = gate.y - gate.barHeight * 0.5f
                val bottom = gate.y + gate.barHeight * 0.5f
                val gapLeft = gate.gapCenterX - gate.gapHalfWidth
                val gapRight = gate.gapCenterX + gate.gapHalfWidth

                if (abbasY + abbasRadius > top && abbasY - abbasRadius < bottom) {
                    val hitsLeftBar = (abbasX - abbasRadius) < gapLeft
                    val hitsRightBar = (abbasX + abbasRadius) > gapRight
                    if (hitsLeftBar || hitsRightBar) {
                        triggerGameOver()
                        return
                    }
                }

                if (gate.y - gate.barHeight > height + 40f * density) {
                    gateIter.remove()
                }
            }

            val sparkIter = sparks.iterator()
            while (sparkIter.hasNext()) {
                val spark = sparkIter.next()
                spark.y += descentSpeed * dt
                spark.phase += dt * 5f

                if (!spark.collected) {
                    val dist = hypot(spark.x - abbasX, spark.y - abbasY)
                    if (dist <= spark.radius + abbasRadius + 6f * density) {
                        spark.collected = true
                        currentScore += 2
                        callback.onScoreChanged(currentScore)
                        sparkIter.remove()
                        continue
                    }
                }

                if (spark.y - spark.radius > height + 40f * density) {
                    sparkIter.remove()
                }
            }
        }

        private fun spawnGateRow() {
            val w = width.toFloat()
            val gapHalfWidth = max(44f * density, 66f * density - elapsedTime * 0.45f * density)
            val edgePad = gapHalfWidth + 24f * density
            val centerX = if (w > edgePad * 2f) {
                Random.nextFloat() * (w - edgePad * 2f) + edgePad
            } else {
                w * 0.5f
            }
            val driftMagnitude = min(95f * density, (24f + elapsedTime * 1.4f) * density)
            val driftSpeedX = if (Random.nextBoolean()) driftMagnitude else -driftMagnitude
            val startY = -28f * density

            gates.add(
                GateObstacle(
                    y = startY,
                    gapCenterX = centerX,
                    gapHalfWidth = gapHalfWidth,
                    barHeight = 14f * density,
                    driftSpeedX = driftSpeedX,
                    passed = false
                )
            )

            if (Random.nextFloat() < 0.72f) {
                sparks.add(
                    EnergySpark(
                        x = centerX,
                        y = startY - 58f * density,
                        radius = 8.5f * density,
                        phase = Random.nextFloat() * 6.28f,
                        collected = false
                    )
                )
            }
        }

        private fun triggerGameOver() {
            if (mode == Mode.GAME_OVER) return
            mode = Mode.GAME_OVER
            val isNewBest = currentScore > bestRecordedInRun
            if (isNewBest) {
                bestRecordedInRun = currentScore
            }
            callback.onGameOver(currentScore, isNewBest)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            val laneSpacing = 56f * density
            var x = laneSpacing
            while (x < width) {
                canvas.drawLine(x, 0f, x, height.toFloat(), gridPaint)
                x += laneSpacing
            }

            for (node in trail) {
                val alphaByte = (node.alpha * 255f).toInt().coerceIn(0, 255)
                trailPaint.color = (alphaByte shl 24) or (COLOR_ACCENT_WARM and 0x00FFFFFF)
                canvas.drawCircle(node.x, node.y, abbasRadius * 0.65f, trailPaint)
            }

            val barCorner = 7f * density
            for (gate in gates) {
                val top = gate.y - gate.barHeight * 0.5f
                val bottom = gate.y + gate.barHeight * 0.5f
                val gapLeft = gate.gapCenterX - gate.gapHalfWidth
                val gapRight = gate.gapCenterX + gate.gapHalfWidth

                if (gapLeft > 0f) {
                    rectHelper.set(-barCorner, top, gapLeft, bottom)
                    canvas.drawRoundRect(rectHelper, barCorner, barCorner, gatePaint)
                }
                if (gapRight < width) {
                    rectHelper.set(gapRight, top, width.toFloat() + barCorner, bottom)
                    canvas.drawRoundRect(rectHelper, barCorner, barCorner, gatePaint)
                }
            }

            for (spark in sparks) {
                if (spark.collected) continue
                val scale = 1f + 0.14f * sin(spark.phase)
                canvas.drawCircle(spark.x, spark.y, spark.radius * 1.55f * scale, sparkOuterPaint)
                canvas.drawCircle(spark.x, spark.y, spark.radius * scale, sparkCorePaint)
            }

            val haloScale = 1f + 0.12f * sin(pulsePhase)
            canvas.drawCircle(abbasX, abbasY, abbasRadius * 1.55f * haloScale, abbasHaloPaint)
            canvas.drawCircle(abbasX, abbasY, abbasRadius, abbasBodyPaint)
            canvas.drawCircle(abbasX, abbasY, abbasRadius * 0.42f, abbasCorePaint)
        }
    }
}