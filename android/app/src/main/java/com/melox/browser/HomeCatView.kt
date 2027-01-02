package com.melox.browser

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class HomeCatView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val dp = resources.displayMetrics.density

    private val furPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFDF8")
        style = Paint.Style.FILL
    }
    private val bellyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFF")
        style = Paint.Style.FILL
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9C8B7A")
        style = Paint.Style.STROKE
        strokeWidth = 1.45f * dp
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val tabbyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FDBA74")
        style = Paint.Style.FILL
    }
    private val tabbyStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * dp
        strokeCap = Paint.Cap.ROUND
        alpha = 185
    }
    private val innerEarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FBCFE8")
        style = Paint.Style.FILL
    }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1C1917")
        style = Paint.Style.FILL
    }
    private val eyeShinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val eyeHappyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#292524")
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * dp
        strokeCap = Paint.Cap.ROUND
    }
    private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 251, 113, 133)
        style = Paint.Style.FILL
    }
    private val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F472B6")
        style = Paint.Style.FILL
    }
    private val pawBeanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FDA4AF")
        style = Paint.Style.FILL
    }
    private val whiskerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A8A29E")
        style = Paint.Style.STROKE
        strokeWidth = 1.0f * dp
        strokeCap = Paint.Cap.ROUND
    }
    private val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#57534E")
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * dp
        strokeCap = Paint.Cap.ROUND
    }
    private val collarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#10B981")
        style = Paint.Style.STROKE
        strokeWidth = 4.0f * dp
        strokeCap = Paint.Cap.ROUND
    }
    private val bellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FBBF24")
        style = Paint.Style.FILL
    }
    private val bellRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D97706")
        style = Paint.Style.STROKE
        strokeWidth = 0.9f * dp
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(115, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val bubbleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EE111B16")
        style = Paint.Style.FILL
    }
    private val bubbleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B010B981")
        style = Paint.Style.STROKE
        strokeWidth = 1.3f * dp
    }
    private val bubbleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#ECFDF5")
        textSize = 11.5f * dp
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    private val tailFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFDF8")
        style = Paint.Style.STROKE
        strokeWidth = 7.4f * dp
        strokeCap = Paint.Cap.ROUND
    }
    private val tailTipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FDBA74")
        style = Paint.Style.STROKE
        strokeWidth = 7.4f * dp
        strokeCap = Paint.Cap.ROUND
    }
    private val tailOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9C8B7A")
        style = Paint.Style.STROKE
        strokeWidth = 9.8f * dp
        strokeCap = Paint.Cap.ROUND
    }
    private val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FB7185")
        style = Paint.Style.FILL
    }

    private val tailPath = Path()
    private val tailTipPath = Path()
    private val earPath = Path()
    private val headPath = Path()
    private val bodyPath = Path()
    private val nosePath = Path()
    private val mouthPath = Path()
    private val heartPath = Path()
    private val bubbleRect = RectF()
    private val tempRect = RectF()

    private var elapsedSec = 0f
    private var replayGreetAt = -10f
    private var greetText = "Hello! ~"
    private var animator: ValueAnimator? = null
    private var lastFrameMs = 0L
    private var meowPlayer: MediaPlayer? = null
    private var playedIntroMeow = false
    var shouldPlaySound: () -> Boolean = { true }
    var isMusicPlaying: () -> Boolean = { false }
    var logoViewProvider: () -> View? = { null }
    var activeSourceViewProvider: () -> View? = { null }
    var activeSourceResId: Int = 0
    private var lastCatX = 0f
    private var lastCatY = 0f
    private val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13f * dp
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    init {
        isClickable = true
        furPaint.shader = LinearGradient(
            0f, -52f * dp, 0f, 4f * dp,
            Color.parseColor("#FFFDF9"),
            Color.parseColor("#F3E8D8"),
            Shader.TileMode.CLAMP
        )
    }

    private fun playCatMeow() {
        try {
            if (!shouldPlaySound()) return
            meowPlayer?.let {
                try {
                    if (it.isPlaying) it.stop()
                    it.release()
                } catch (_: Throwable) {}
            }
            meowPlayer = MediaPlayer.create(
                context,
                R.raw.cat_meow,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
                0
            )?.apply {
                setVolume(0.9f, 0.9f)
                setOnCompletionListener { mp ->
                    try { mp.release() } catch (_: Throwable) {}
                    if (meowPlayer === mp) meowPlayer = null
                }
                start()
            }
        } catch (_: Throwable) {}
    }

    fun startAnimation() {
        elapsedSec = 0f
        replayGreetAt = -10f
        playedIntroMeow = false
        greetText = "Meow! ~"
        lastFrameMs = System.currentTimeMillis()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val now = System.currentTimeMillis()
                val dt = ((now - lastFrameMs).coerceIn(0L, 64L)) / 1000f
                lastFrameMs = now
                elapsedSec += dt
                invalidate()
            }
            start()
        }
    }

    fun stopAnimation() {
        animator?.cancel()
        animator = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnimation()
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        try {
            meowPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
            meowPlayer = null
        } catch (_: Throwable) {}
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val dx = abs(event.x - lastCatX)
            val dy = event.y - (lastCatY - 22f * dp)
            if (dx < 32f * dp && abs(dy) < 34f * dp && elapsedSec >= 3.2f) {
                replayGreetAt = elapsedSec
                greetText = if (greetText == "Hello! ~") "Meow! ♥" else "Hello! ~"
                playCatMeow()
                return true
            }
        }
        return false
    }

    private fun resolveSeat(view: View?, topOffsetDp: Float = 2f): Pair<Float, Float>? {
        if (view == null || view.width <= 0 || view.height <= 0 || view.visibility != View.VISIBLE) return null
        val container = parent as? View ?: return null
        var x = view.x + view.width * 0.5f
        var y = view.y + topOffsetDp * dp
        var p = view.parent
        while (p is View && p !== container) {
            x += p.x - p.scrollX
            y += p.y - p.scrollY
            p = p.parent
        }
        if (p !== container) return null
        return x to y
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, size: Float, alpha: Int) {
        heartPaint.alpha = alpha.coerceIn(0, 255)
        heartPath.reset()
        heartPath.moveTo(cx, cy + size * 0.4f)
        heartPath.cubicTo(cx - size, cy - size * 0.25f, cx - size * 0.55f, cy - size * 1.05f, cx, cy - size * 0.45f)
        heartPath.cubicTo(cx + size * 0.55f, cy - size * 1.05f, cx + size, cy - size * 0.25f, cx, cy + size * 0.4f)
        heartPath.close()
        canvas.drawPath(heartPath, heartPaint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val container = parent as? View
        val logoView = logoViewProvider() ?: container?.findViewById(R.id.homeMeloxLogo)
        val srcView = (if (activeSourceResId != 0) container?.findViewById(activeSourceResId) else null)
            ?: activeSourceViewProvider()
        val logoSeat = resolveSeat(logoView, 2f)
        val centerX = logoSeat?.first ?: (w * 0.5f)
        val seatY = logoSeat?.second ?: (h * 0.25f)
        val srcSeat = if (isMusicPlaying()) resolveSeat(srcView, 7f) else null
        val t = elapsedSec

        val walkEnd = 0.9f
        val waveEnd = 2.8f
        val hopEnd = 3.4f

        var catX = centerX
        var catY = seatY
        var groundY = seatY
        var isSitting = false
        var isHappy = false
        var waveAmt = 0f
        var walkPhase = 0f
        var bubbleAlpha = 0f
        var bubbleScale = 0f
        var hopLift = 0f
        val dancing = isMusicPlaying() && t >= walkEnd

        when {
            t < walkEnd -> {
                val p = (t / walkEnd).coerceIn(0f, 1f)
                val eased = 1f - (1f - p) * (1f - p)
                catX = (-34f * dp) + (centerX + 34f * dp) * eased
                walkPhase = t * 11f
                hopLift = abs(sin(walkPhase)) * 5.2f * dp
                catY = seatY - hopLift
            }
            t < waveEnd && !dancing -> {
                val wt = t - walkEnd
                if (!playedIntroMeow) {
                    playedIntroMeow = true
                    greetText = "Hello! ~"
                    playCatMeow()
                }
                catX = centerX
                catY = seatY
                isHappy = true
                waveAmt = sin(wt * 9.5f)
                bubbleAlpha = when {
                    wt < 0.28f -> wt / 0.28f
                    wt > (waveEnd - walkEnd - 0.35f) -> ((waveEnd - walkEnd - wt) / 0.35f).coerceIn(0f, 1f)
                    else -> 1f
                }
                bubbleScale = if (wt < 0.28f) {
                    val u = wt / 0.28f
                    u * (1f + 0.16f * (1f - u))
                } else 1f
            }
            t < hopEnd && !dancing -> {
                val hp = ((t - waveEnd) / (hopEnd - waveEnd)).coerceIn(0f, 1f)
                catX = centerX
                hopLift = sin(hp * PI.toFloat()) * 16f * dp
                catY = seatY - hopLift
                isSitting = hp > 0.55f
            }
            else -> {
                isSitting = true
                if (dancing) {
                    isHappy = true
                    val beat = t * 7.8f
                    if (srcSeat != null) {
                        val cycle = (t - walkEnd).coerceAtLeast(0f) % 8.0f
                        val sx = srcSeat.first
                        val sy = srcSeat.second
                        when {
                            cycle < 0.6f -> {
                                // Hop from Melox logo -> active source icon
                                val hp = cycle / 0.6f
                                val ep = hp * hp * (3f - 2f * hp)
                                catX = centerX + (sx - centerX) * ep
                                groundY = seatY + (sy - seatY) * ep
                                hopLift = sin(hp * PI.toFloat()) * 36f * dp
                                catY = groundY - hopLift
                            }
                            cycle < 4.0f -> {
                                // Dance right on top of active source icon!
                                catX = sx + sin(beat * 0.5f) * 5.0f * dp
                                groundY = sy
                                hopLift = abs(sin(beat)) * 6.5f * dp
                                catY = groundY - hopLift
                            }
                            cycle < 4.6f -> {
                                // Hop back from source icon -> Melox logo
                                val hp = (cycle - 4.0f) / 0.6f
                                val ep = hp * hp * (3f - 2f * hp)
                                catX = sx + (centerX - sx) * ep
                                groundY = sy + (seatY - sy) * ep
                                hopLift = sin(hp * PI.toFloat()) * 36f * dp
                                catY = groundY - hopLift
                            }
                            else -> {
                                // Dance right on top of Melox logo!
                                catX = centerX + sin(beat * 0.5f) * 5.5f * dp
                                groundY = seatY
                                hopLift = abs(sin(beat)) * 6.5f * dp
                                catY = groundY - hopLift
                            }
                        }
                    } else {
                        catX = centerX + sin(beat * 0.5f) * 5.5f * dp
                        groundY = seatY
                        hopLift = abs(sin(beat)) * 6.5f * dp
                        catY = groundY - hopLift
                    }
                } else {
                    catX = centerX
                    groundY = seatY
                    val idleT = t - hopEnd
                    catY = seatY + sin(idleT * 2.2f) * 0.6f * dp
                }

                val tapDt = t - replayGreetAt
                if (tapDt in 0f..1.85f) {
                    isHappy = true
                    waveAmt = sin(tapDt * 11f)
                    if (tapDt < 0.35f) {
                        hopLift += abs(sin(tapDt * 8f)) * 7f * dp
                        catY -= abs(sin(tapDt * 8f)) * 7f * dp
                    }
                    bubbleAlpha = when {
                        tapDt < 0.22f -> tapDt / 0.22f
                        tapDt > 1.45f -> ((1.85f - tapDt) / 0.4f).coerceIn(0f, 1f)
                        else -> 1f
                    }
                    bubbleScale = if (tapDt < 0.22f) (tapDt / 0.22f) * 1.08f else 1f
                }
            }
        }

        lastCatX = catX
        lastCatY = catY

        val blinkCycle = t % 3.5f
        val isBlinking = !dancing && (blinkCycle in 3.22f..3.38f)
        val tailSway = sin(t * (if (dancing) 9.5f else if (t < walkEnd) 8.5f else 2.5f)) * (if (dancing) 13f else 10f) * dp

        // Ground contact shadow right on top of whichever icon she's on
        val shadowScale = (1f - (hopLift / (38f * dp))).coerceIn(0.45f, 1f)
        shadowPaint.alpha = (105f * shadowScale).toInt()
        tempRect.set(
            catX - 18f * dp * shadowScale,
            groundY - 2f * dp,
            catX + 18f * dp * shadowScale,
            groundY + 3.5f * dp
        )
        canvas.drawOval(tempRect, shadowPaint)

        canvas.save()
        canvas.translate(catX, catY)
        if (dancing) {
            canvas.rotate(sin(t * 3.9f) * 7.5f)
        }

        // Fluffy tail with ginger tip
        tailPath.reset()
        tailPath.moveTo(10f * dp, -10f * dp)
        tailPath.cubicTo(
            26f * dp, -11f * dp,
            29f * dp + tailSway * 0.55f, -29f * dp,
            21f * dp + tailSway, -36f * dp
        )
        canvas.drawPath(tailPath, tailOutlinePaint)
        canvas.drawPath(tailPath, tailFillPaint)

        tailTipPath.reset()
        tailTipPath.moveTo(23.5f * dp + tailSway * 0.72f, -31.5f * dp)
        tailTipPath.lineTo(21f * dp + tailSway, -36f * dp)
        canvas.drawPath(tailTipPath, tailTipPaint)

        // Chubby pear-shaped plush body
        bodyPath.reset()
        bodyPath.moveTo(-12f * dp, -21f * dp)
        bodyPath.cubicTo(-19f * dp, -11f * dp, -18f * dp, 0f, 0f, 0.5f * dp)
        bodyPath.cubicTo(18f * dp, 0f, 19f * dp, -11f * dp, 12f * dp, -21f * dp)
        bodyPath.close()
        canvas.drawPath(bodyPath, furPaint)
        canvas.drawPath(bodyPath, outlinePaint)

        // Soft white belly patch
        tempRect.set(-8.5f * dp, -15f * dp, 8.5f * dp, -1f * dp)
        canvas.drawOval(tempRect, bellyPaint)

        // Paws
        if (isSitting && !dancing) {
            tempRect.set(-11.5f * dp, -5.5f * dp, -2.5f * dp, 2.8f * dp)
            canvas.drawRoundRect(tempRect, 4.2f * dp, 4.2f * dp, furPaint)
            canvas.drawRoundRect(tempRect, 4.2f * dp, 4.2f * dp, outlinePaint)

            tempRect.set(2.5f * dp, -5.5f * dp, 11.5f * dp, 2.8f * dp)
            canvas.drawRoundRect(tempRect, 4.2f * dp, 4.2f * dp, furPaint)
            canvas.drawRoundRect(tempRect, 4.2f * dp, 4.2f * dp, outlinePaint)
        } else if (dancing) {
            val lp = sin(t * 7.8f) * 4.5f * dp
            val rp = -lp
            tempRect.set(-12f * dp, -7f * dp + lp, -3f * dp, 1.5f * dp + lp)
            canvas.drawRoundRect(tempRect, 4.2f * dp, 4.2f * dp, furPaint)
            canvas.drawRoundRect(tempRect, 4.2f * dp, 4.2f * dp, outlinePaint)
            tempRect.set(3f * dp, -7f * dp + rp, 12f * dp, 1.5f * dp + rp)
            canvas.drawRoundRect(tempRect, 4.2f * dp, 4.2f * dp, furPaint)
            canvas.drawRoundRect(tempRect, 4.2f * dp, 4.2f * dp, outlinePaint)
        } else {
            val ls = sin(walkPhase) * 4f * dp
            val rs = -ls
            tempRect.set(-10.5f * dp + ls, -5.5f * dp, -2.5f * dp + ls, 2f * dp)
            canvas.drawRoundRect(tempRect, 4f * dp, 4f * dp, furPaint)
            canvas.drawRoundRect(tempRect, 4f * dp, 4f * dp, outlinePaint)
            if (waveAmt == 0f) {
                tempRect.set(2.5f * dp + rs, -5.5f * dp, 10.5f * dp + rs, 2f * dp)
                canvas.drawRoundRect(tempRect, 4f * dp, 4f * dp, furPaint)
                canvas.drawRoundRect(tempRect, 4f * dp, 4f * dp, outlinePaint)
            }
        }

        // Emerald collar + gold bell with ring line
        canvas.drawLine(-10.5f * dp, -21f * dp, 10.5f * dp, -21f * dp, collarPaint)
        canvas.drawCircle(0f, -18.5f * dp, 3.2f * dp, bellPaint)
        canvas.drawCircle(0f, -18.5f * dp, 3.2f * dp, bellRingPaint)
        canvas.drawLine(-2.2f * dp, -18.5f * dp, 2.2f * dp, -18.5f * dp, bellRingPaint)

        // Head slightly bobs when greeting
        val headY = -34f * dp + (if (isHappy) sin(t * 9f) * 0.9f * dp else 0f)
        val earTwitch = if ((t % 4.6f) in 4.25f..4.45f) 2.6f * dp else 0f

        // Left plush ear with apricot tip + pink inner
        earPath.reset()
        earPath.moveTo(-15.5f * dp, headY - 3f * dp)
        earPath.quadTo(-19f * dp - earTwitch * 0.4f, headY - 21f * dp + earTwitch, -3f * dp, headY - 12.5f * dp)
        earPath.close()
        canvas.drawPath(earPath, furPaint)
        canvas.drawPath(earPath, outlinePaint)

        earPath.reset()
        earPath.moveTo(-13.5f * dp, headY - 6.5f * dp)
        earPath.quadTo(-15.8f * dp - earTwitch * 0.3f, headY - 16.5f * dp + earTwitch * 0.8f, -6.5f * dp, headY - 11.2f * dp)
        earPath.close()
        canvas.drawPath(earPath, innerEarPaint)

        // Right plush ear with apricot patch + pink inner
        earPath.reset()
        earPath.moveTo(15.5f * dp, headY - 3f * dp)
        earPath.quadTo(19f * dp, headY - 21f * dp, 3f * dp, headY - 12.5f * dp)
        earPath.close()
        canvas.drawPath(earPath, tabbyPaint)
        canvas.drawPath(earPath, outlinePaint)

        earPath.reset()
        earPath.moveTo(13.5f * dp, headY - 6.5f * dp)
        earPath.quadTo(15.8f * dp, headY - 16.5f * dp, 6.5f * dp, headY - 11.2f * dp)
        earPath.close()
        canvas.drawPath(earPath, innerEarPaint)

        // Squishy fluffy cheek-tuft head shape
        headPath.reset()
        headPath.moveTo(0f, headY - 14.5f * dp)
        headPath.cubicTo(14f * dp, headY - 14.5f * dp, 19.5f * dp, headY - 6f * dp, 19f * dp, headY + 3f * dp)
        headPath.cubicTo(18.5f * dp, headY + 12f * dp, 9.5f * dp, headY + 14.2f * dp, 0f, headY + 14.2f * dp)
        headPath.cubicTo(-9.5f * dp, headY + 14.2f * dp, -18.5f * dp, headY + 12f * dp, -19f * dp, headY + 3f * dp)
        headPath.cubicTo(-19.5f * dp, headY - 6f * dp, -14f * dp, headY - 14.5f * dp, 0f, headY - 14.5f * dp)
        headPath.close()
        canvas.drawPath(headPath, furPaint)
        canvas.drawPath(headPath, outlinePaint)

        // Cute ginger tabby forehead stripes
        canvas.drawLine(-4.5f * dp, headY - 12.5f * dp, -3.5f * dp, headY - 8.5f * dp, tabbyStrokePaint)
        canvas.drawLine(0f, headY - 13.5f * dp, 0f, headY - 8.0f * dp, tabbyStrokePaint)
        canvas.drawLine(4.5f * dp, headY - 12.5f * dp, 3.5f * dp, headY - 8.5f * dp, tabbyStrokePaint)

        // Rosy blush cheeks
        tempRect.set(-14.5f * dp, headY + 1.8f * dp, -7.2f * dp, headY + 7.2f * dp)
        canvas.drawOval(tempRect, blushPaint)
        tempRect.set(7.2f * dp, headY + 1.8f * dp, 14.5f * dp, headY + 7.2f * dp)
        canvas.drawOval(tempRect, blushPaint)

        // Expressive kawaii eyes
        if (isHappy) {
            // Happy curved ^ ^ arcs
            mouthPath.reset()
            mouthPath.moveTo(-10.5f * dp, headY + 0.5f * dp)
            mouthPath.quadTo(-7.2f * dp, headY - 4.8f * dp, -3.8f * dp, headY + 0.5f * dp)
            canvas.drawPath(mouthPath, eyeHappyPaint)

            mouthPath.reset()
            mouthPath.moveTo(3.8f * dp, headY + 0.5f * dp)
            mouthPath.quadTo(7.2f * dp, headY - 4.8f * dp, 10.5f * dp, headY + 0.5f * dp)
            canvas.drawPath(mouthPath, eyeHappyPaint)
        } else if (isBlinking) {
            canvas.drawLine(-10f * dp, headY - 0.5f * dp, -4f * dp, headY - 0.5f * dp, eyeHappyPaint)
            canvas.drawLine(4f * dp, headY - 0.5f * dp, 10f * dp, headY - 0.5f * dp, eyeHappyPaint)
        } else {
            canvas.drawCircle(-7.2f * dp, headY - 0.8f * dp, 3.6f * dp, eyePaint)
            canvas.drawCircle(7.2f * dp, headY - 0.8f * dp, 3.6f * dp, eyePaint)
            // Primary sparkle
            canvas.drawCircle(-8.2f * dp, headY - 2.0f * dp, 1.3f * dp, eyeShinePaint)
            canvas.drawCircle(6.2f * dp, headY - 2.0f * dp, 1.3f * dp, eyeShinePaint)
            // Secondary tiny rim shine
            canvas.drawCircle(-6.1f * dp, headY + 0.7f * dp, 0.7f * dp, eyeShinePaint)
            canvas.drawCircle(8.3f * dp, headY + 0.7f * dp, 0.7f * dp, eyeShinePaint)
        }

        // Tiny pink nose
        nosePath.reset()
        nosePath.moveTo(-2.1f * dp, headY + 2.5f * dp)
        nosePath.lineTo(2.1f * dp, headY + 2.5f * dp)
        nosePath.lineTo(0f, headY + 4.9f * dp)
        nosePath.close()
        canvas.drawPath(nosePath, nosePaint)

        // Cute cat "w" smile
        mouthPath.reset()
        mouthPath.moveTo(-3.8f * dp, headY + 6.2f * dp)
        mouthPath.quadTo(-1.9f * dp, headY + 8.1f * dp, 0f, headY + 4.9f * dp)
        mouthPath.quadTo(1.9f * dp, headY + 8.1f * dp, 3.8f * dp, headY + 6.2f * dp)
        canvas.drawPath(mouthPath, mouthPaint)

        // Delicate whiskers
        canvas.drawLine(-14.5f * dp, headY + 1.8f * dp, -23f * dp, headY + 0.2f * dp, whiskerPaint)
        canvas.drawLine(-14.5f * dp, headY + 4.5f * dp, -22.5f * dp, headY + 5.6f * dp, whiskerPaint)
        canvas.drawLine(14.5f * dp, headY + 1.8f * dp, 23f * dp, headY + 0.2f * dp, whiskerPaint)
        canvas.drawLine(14.5f * dp, headY + 4.5f * dp, 22.5f * dp, headY + 5.6f * dp, whiskerPaint)

        // Waving right paw with pink toe beans
        if (waveAmt != 0f) {
            canvas.save()
            canvas.translate(15.5f * dp, -17f * dp)
            canvas.rotate(-36f + waveAmt * 26f)
            tempRect.set(-4.6f * dp, -15f * dp, 4.6f * dp, 2f * dp)
            canvas.drawRoundRect(tempRect, 4.6f * dp, 4.6f * dp, furPaint)
            canvas.drawRoundRect(tempRect, 4.6f * dp, 4.6f * dp, outlinePaint)
            // Toe beans
            canvas.drawCircle(0f, -9.5f * dp, 1.8f * dp, pawBeanPaint)
            canvas.drawCircle(-2.2f * dp, -12.3f * dp, 0.9f * dp, pawBeanPaint)
            canvas.drawCircle(0f, -13.0f * dp, 0.9f * dp, pawBeanPaint)
            canvas.drawCircle(2.2f * dp, -12.3f * dp, 0.9f * dp, pawBeanPaint)
            canvas.restore()
        }

        // Floating musical notes while dancing
        if (dancing) {
            val n1p = (t * 0.72f) % 1f
            val n2p = ((t * 0.72f) + 0.5f) % 1f
            notePaint.color = Color.parseColor("#10B981")
            notePaint.alpha = (sin(n1p * PI.toFloat()) * 255f).toInt().coerceIn(0, 255)
            canvas.drawText("♪", -28f * dp - sin(n1p * 5f) * 4f * dp, headY - 4f * dp - n1p * 26f * dp, notePaint)
            notePaint.color = Color.parseColor("#FF6B1A")
            notePaint.alpha = (sin(n2p * PI.toFloat()) * 255f).toInt().coerceIn(0, 255)
            canvas.drawText("♫", 29f * dp + sin(n2p * 5f) * 4f * dp, headY - 4f * dp - n2p * 26f * dp, notePaint)
        }

        // Speech bubble + floating heart
        if (bubbleAlpha > 0.01f) {
            val alphaInt = (bubbleAlpha * 255f).toInt().coerceIn(0, 255)
            bubbleBgPaint.alpha = (bubbleAlpha * 238f).toInt().coerceIn(0, 255)
            bubbleStrokePaint.alpha = (bubbleAlpha * 185f).toInt().coerceIn(0, 255)
            bubbleTextPaint.alpha = alphaInt

            drawHeart(canvas, -28f * dp, headY - 12f * dp - sin(t * 5f) * 3f * dp, 5.2f * dp, alphaInt)

            canvas.save()
            val bx = 42f * dp
            val by = headY - 13f * dp
            canvas.translate(bx, by)
            canvas.scale(bubbleScale, bubbleScale)
            val bw = 66f * dp
            val bh = 26f * dp
            bubbleRect.set(-bw * 0.5f, -bh * 0.5f, bw * 0.5f, bh * 0.5f)
            canvas.drawRoundRect(bubbleRect, 13f * dp, 13f * dp, bubbleBgPaint)
            canvas.drawRoundRect(bubbleRect, 13f * dp, 13f * dp, bubbleStrokePaint)
            val textY = -(bubbleTextPaint.descent() + bubbleTextPaint.ascent()) * 0.5f
            canvas.drawText(greetText, 0f, textY, bubbleTextPaint)
            canvas.restore()
        }

        canvas.restore()
    }
}
