package com.example.quickaccess

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.BluetoothRepository
import com.example.data.NetworkRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Optional, ultra-lightweight draggable floating quick settings pill/panel.
 * Requires SYSTEM_ALERT_WINDOW permission. Zero background timers or polling.
 */
class FloatingPanelService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var expanded = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        isRunning = true
        ensureChannel()
        startForeground(NOTIFICATION_ID, buildForegroundNotification())
        attachFloatingView()
    }

    override fun onDestroy() {
        isRunning = false
        serviceScope.cancel()
        rootView?.let { v -> runCatching { windowManager?.removeView(v) } }
        rootView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "ASettings Floating Panel",
                NotificationManager.IMPORTANCE_MIN
            ).apply { setShowBadge(false) }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildForegroundNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_wifi)
            .setContentTitle("ASettings Floating Panel active")
            .setSilent(true)
            .setOngoing(true)
            .build()
    }

    private fun attachFloatingView() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dp = resources.displayMetrics.density

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * dp).toInt()
            y = (180 * dp).toInt()
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E61A1E26"))
                cornerRadius = 24f * dp
            }
            setPadding((12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt())
        }

        val panelBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }

        val handle = TextView(this).apply {
            text = "AS"
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
        }

        fun makeActionButton(label: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                setTextColor(Color.parseColor("#D8E6FF"))
                textSize = 13f
                setPadding((8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
                setOnClickListener { onClick() }
            }
        }

        val netRepo = NetworkRepository(this)
        val btRepo = BluetoothRepository(this)

        panelBody.addView(makeActionButton("Toggle Wi-Fi") {
            serviceScope.launch { netRepo.setWifiEnabled(!netRepo.isWifiEnabled()) }
        })
        panelBody.addView(makeActionButton("Toggle Bluetooth") {
            serviceScope.launch { btRepo.setEnabled(!btRepo.isEnabled()) }
        })
        panelBody.addView(makeActionButton("Toggle Data") {
            serviceScope.launch {
                val cur = runCatching { Settings.Global.getInt(contentResolver, "mobile_data", 0) == 1 }.getOrDefault(false)
                netRepo.setMobileDataEnabled(!cur)
            }
        })
        panelBody.addView(makeActionButton("Open ASettings") {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            expanded = false
            panelBody.visibility = View.GONE
        })
        panelBody.addView(makeActionButton("Hide Panel") { stopSelf() })

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        handle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    runCatching { windowManager?.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        expanded = !expanded
                        panelBody.visibility = if (expanded) View.VISIBLE else View.GONE
                        handle.text = if (expanded) "ASettings ×" else "AS"
                    }
                    true
                }
                else -> false
            }
        }

        container.addView(handle)
        container.addView(panelBody)
        rootView = container
        runCatching { windowManager?.addView(container, params) }
    }

    companion object {
        private const val CHANNEL_ID = "asettings_floating_panel"
        private const val NOTIFICATION_ID = 4102

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, FloatingPanelService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingPanelService::class.java))
        }
    }
}
