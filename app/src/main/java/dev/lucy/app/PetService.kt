package dev.lucy.app

import android.app.*
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.*
import android.view.*
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.sin

class PetService : Service() {
    private enum class Mode { WALK, IDLE, SLEEP, FALL, DRAG }

    private val handler = Handler(Looper.getMainLooper())
    private var pet: View? = null
    private var mode = Mode.FALL
    private var vx = 0f
    private var vy = 0f
    private var direction = 1
    private var ticks = 0
    private var next = 100

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("pet", "Mascota", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, Notification.Builder(this, "pet")
            .setContentTitle("Lucy está en pantalla")
            .setContentText("Tócala, lánzala o mantén pulsada para abrir la app")
            .setSmallIcon(android.R.drawable.ic_menu_view).build())

        val windows = getSystemService(WindowManager::class.java)
        val audio = getSystemService(AudioManager::class.java)
        val screen = resources.displayMetrics
        val w = (110 * screen.density).toInt()
        val h = w * 7 / 5
        val params = WindowManager.LayoutParams(w, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        params.gravity = Gravity.TOP or Gravity.START
        val view = lucyView(this)

        fun speak(line: String) = Toast.makeText(this, line, Toast.LENGTH_SHORT).show()

        var startX = 0; var startY = 0; var downX = 0f; var downY = 0f
        var lastX = 0f; var lastY = 0f; var downAt = 0L
        view.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    mode = Mode.DRAG
                    startX = params.x; startY = params.y
                    downX = e.rawX; downY = e.rawY; lastX = downX; lastY = downY
                    vx = 0f; vy = 0f; downAt = e.eventTime
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (e.rawX - downX).toInt()
                    params.y = startY + (e.rawY - downY).toInt()
                    vx = e.rawX - lastX; vy = e.rawY - lastY
                    lastX = e.rawX; lastY = e.rawY
                    windows.updateViewLayout(view, params)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mode = Mode.FALL
                    val still = abs(e.rawX - downX) < 20 && abs(e.rawY - downY) < 20
                    if (still && e.eventTime - downAt > 600) {
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } else if (still) {
                        // teletransporte
                        view.animate().scaleX(0f).setDuration(150).withEndAction {
                            params.x = (0..(screen.widthPixels - w)).random()
                            params.y = (0..(screen.heightPixels / 2)).random()
                            windows.updateViewLayout(view, params)
                            view.animate().scaleX(1f).setDuration(150).start()
                        }.start()
                        speak(listOf("Aquí estoy.", "¿Me buscabas?", "Te estaba mirando.").random())
                    }
                }
            }
            true
        }
        windows.addView(view, params)
        pet = view

        handler.post(object : Runnable {
            override fun run() {
                ticks++
                val floor = screen.heightPixels - h
                val right = screen.widthPixels - w
                view.rotation = 0f
                view.translationY = 0f
                when (mode) {
                    Mode.FALL -> {
                        vy += 2.5f
                        params.x += vx.toInt()
                        params.y += vy.toInt()
                        if (params.x <= 0 || params.x >= right) vx = -vx * 0.6f
                        if (params.y >= floor) {
                            params.y = floor
                            if (vy > 18) vy = -vy * 0.4f else { vy = 0f; vx = 0f; mode = Mode.WALK; next = ticks + 150 }
                        }
                    }
                    Mode.WALK -> {
                        params.x += 3 * direction
                        if (params.x >= right) direction = -1
                        if (params.x <= 0) direction = 1
                        view.translationY = -abs(sin(ticks / 3.0) * 8).toFloat()
                    }
                    Mode.IDLE -> if (audio.isMusicActive) {
                        view.rotation = (sin(ticks / 4.0) * 10).toFloat()
                    }
                    Mode.SLEEP -> view.rotation = 8f
                    Mode.DRAG -> {}
                }
                if (ticks > next && (mode == Mode.WALK || mode == Mode.IDLE || mode == Mode.SLEEP)) {
                    mode = if (audio.isMusicActive) Mode.IDLE else listOf(Mode.WALK, Mode.WALK, Mode.IDLE, Mode.SLEEP).random()
                    if ((0..5).random() == 0) { mode = Mode.FALL; vy = -35f; vx = 6f * direction }
                    if (mode == Mode.SLEEP) speak("Zzz...")
                    next = ticks + (100..250).random()
                }
                if (mode != Mode.DRAG) {
                    params.x = params.x.coerceIn(0, right.coerceAtLeast(0))
                    windows.updateViewLayout(view, params)
                }
                handler.postDelayed(this, 30)
            }
        })
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        pet?.let { getSystemService(WindowManager::class.java).removeView(it) }
        super.onDestroy()
    }
}
