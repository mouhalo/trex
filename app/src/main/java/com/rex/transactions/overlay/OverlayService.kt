package com.rex.transactions.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.view.ContextThemeWrapper
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.rex.transactions.R
import com.rex.transactions.automation.models.CaptureState
import com.rex.transactions.capture.TransactionInfo
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import timber.log.Timber
import javax.inject.Inject

/**
 * Overlay service for floating widget control
 */
@AndroidEntryPoint
class OverlayService : Service() {
    
    @Inject
    lateinit var overlayManager: OverlayManager
    
    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var params: WindowManager.LayoutParams
    
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    // UI elements
    private lateinit var statusText: TextView
    private lateinit var periodText: TextView
    private lateinit var transactionCount: TextView
    private lateinit var linesReadCount: TextView
    private lateinit var lastReadInfo: TextView
    private lateinit var lastSavedInfo: TextView
    private lateinit var playPauseButton: ImageButton
    private lateinit var stopButton: ImageButton
    private lateinit var minimizeButton: ImageButton
    private lateinit var searchFilterText: TextView
    
    // Drag handling
    private var isDragging = false
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    
    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "overlay_service_channel"
        
        fun checkOverlayPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        }
        
        fun startService(context: Context, conditions: com.rex.transactions.domain.entities.CaptureConditions? = null) {
            val intent = Intent(context, OverlayService::class.java)
            if (conditions != null) {
                conditions.startDate?.let { intent.putExtra("START_DATE", it.toString()) }
                conditions.endDate?.let { intent.putExtra("END_DATE", it.toString()) }
                conditions.searchPhoneNumber?.let { intent.putExtra("SEARCH_PHONE", it) }
                conditions.searchRecipientName?.let { intent.putExtra("SEARCH_NAME", it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
        
        fun stopService(context: Context) {
            val intent = Intent(context, OverlayService::class.java)
            context.stopService(intent)
        }
    }
    
    override fun onCreate() {
        super.onCreate()
        Timber.d("OverlayService onCreate() - START")

        try {
            // Vérifier que l'injection Hilt a fonctionné
            if (!::overlayManager.isInitialized) {
                Timber.e("OverlayManager not injected by Hilt!")
                stopSelf()
                return
            }
            Timber.d("OverlayService - overlayManager injected successfully")

            Timber.d("OverlayService - setting up foreground service...")
            setupForegroundService()
            Timber.d("OverlayService - foreground service setup complete")

            Timber.d("OverlayService - setting up overlay...")
            setupOverlay()
            Timber.d("OverlayService - overlay setup complete")

            Timber.d("OverlayService - observing manager...")
            observeManager()
            Timber.d("OverlayService onCreate() - COMPLETE")
        } catch (e: Exception) {
            Timber.e(e, "Error during OverlayService initialization: ${e.message}")
            e.printStackTrace()
            stopSelf()
        }
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Timber.d("OverlayService started")
        
        // Lire les conditions de capture optionnelles (période + filtre recherche)
        val startDateStr = intent?.getStringExtra("START_DATE")
        val endDateStr = intent?.getStringExtra("END_DATE")
        val searchPhone = intent?.getStringExtra("SEARCH_PHONE")
        val searchName = intent?.getStringExtra("SEARCH_NAME")

        if (startDateStr != null || endDateStr != null || searchPhone != null || searchName != null) {
            try {
                val startDate = startDateStr?.let { java.time.LocalDate.parse(it) }
                val endDate = endDateStr?.let { java.time.LocalDate.parse(it) }
                val conditions = com.rex.transactions.domain.entities.CaptureConditions(
                    startDate, endDate, searchPhone, searchName
                )
                Timber.d("Conditions reçues : $conditions")
                overlayManager.setCaptureConditions(conditions)
            } catch (e: Exception) {
                Timber.e(e, "Erreur parse des conditions de capture")
            }
        }
        
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onDestroy() {
        super.onDestroy()
        Timber.d("OverlayService destroyed")
        serviceScope.cancel()
        removeOverlay()
        overlayManager.cleanup()
    }
    
    /**
     * Setup foreground service notification
     */
    private fun setupForegroundService() {
        createNotificationChannel()
        
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("TREX Capture Active")
            .setContentText("Tap to open app")
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
        
        // For Android 14+, we need to specify the service type
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Use dataSync as it doesn't require special permissions
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }
    
    /**
     * Create notification channel for Android O+
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Overlay Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when capture overlay is active"
                setShowBadge(false)
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    /**
     * Setup overlay window
     */
    private fun setupOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        
        // Inflate overlay layout with proper Material theme context
        val themedContext = ContextThemeWrapper(this, R.style.Theme_TREX)
        overlayView = LayoutInflater.from(themedContext).inflate(
            R.layout.overlay_widget,
            null
        )
        
        // Setup window params
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 100
        }
        
        // Add view to window
        windowManager.addView(overlayView, params)
        
        setupUI()
        setupTouchHandling()
    }
    
    /**
     * Observe Manager state changes
     */
    private fun observeManager() {
        serviceScope.launch {
            overlayManager.captureState.collect { state ->
                updateUI(state)
            }
        }
        
        serviceScope.launch {
            overlayManager.transactionCount.collect { count ->
                updateTransactionCount(count)
            }
        }
        
        serviceScope.launch {
            overlayManager.linesReadCount.collect { count ->
                updateLinesReadCount(count)
            }
        }
        
        serviceScope.launch {
            overlayManager.lastReadInfo.collect { info ->
                updateLastReadInfo(info)
            }
        }

        serviceScope.launch {
            overlayManager.lastSavedInfo.collect { info ->
                updateLastSavedInfo(info)
            }
        }

        serviceScope.launch {
            overlayManager.errorMessage.collect { error ->
                error?.let {
                    Timber.e("Overlay error: $it")
                    // Could show toast or update UI
                }
            }
        }
        
        serviceScope.launch {
            overlayManager.captureConditions.collect { conditions ->
                updatePeriodInfo(conditions)
            }
        }
        
        serviceScope.launch {
            overlayManager.targetedCaptureComplete.collect { finalCount ->
                Timber.d("Targeted capture complete -> closing overlay and opening app")
                
                // Show a confirmation Toast
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        applicationContext,
                        "Capture terminée ! $finalCount transactions sauvegardées.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
                
                // Launch TREX main activity
                val intent = Intent(applicationContext, com.rex.transactions.presentation.ui.main.MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                startActivity(intent)
                
                // Stop the overlay service
                stopSelf()
            }
        }
    }
    
    /**
     * Setup UI elements
     */
    private fun setupUI() {
        val status = overlayView.findViewById<TextView>(R.id.status_text)
        val period = overlayView.findViewById<TextView>(R.id.period_text)
        val count = overlayView.findViewById<TextView>(R.id.transaction_count)
        val linesCount = overlayView.findViewById<TextView>(R.id.lines_read_count)
        val lastRead = overlayView.findViewById<TextView>(R.id.last_read_info)
        val lastSaved = overlayView.findViewById<TextView>(R.id.last_saved_info)
        val playPause = overlayView.findViewById<ImageButton>(R.id.play_pause_button)
        val stop = overlayView.findViewById<ImageButton>(R.id.stop_button)
        val minimize = overlayView.findViewById<ImageButton>(R.id.minimize_button)
        val searchFilter = overlayView.findViewById<TextView>(R.id.search_filter_text)

        // Vérifier que tous les éléments UI existent
        if (status == null || period == null || count == null || linesCount == null || lastRead == null || lastSaved == null || playPause == null || stop == null || minimize == null || searchFilter == null) {
            Timber.e("Failed to find overlay UI elements")
            throw IllegalStateException("Overlay UI elements not found")
        }

        statusText = status
        periodText = period
        transactionCount = count
        linesReadCount = linesCount
        lastReadInfo = lastRead
        lastSavedInfo = lastSaved
        playPauseButton = playPause
        stopButton = stop
        minimizeButton = minimize
        searchFilterText = searchFilter

        // Set click listeners
        playPauseButton.setOnClickListener {
            overlayManager.toggleCapture()
        }

        stopButton.setOnClickListener {
            val currentState = overlayManager.captureState.value
            if (currentState == CaptureState.IDLE || currentState == CaptureState.ERROR) {
                Timber.d("Closing overlay widget")
                stopSelf()
            } else {
                overlayManager.stopCapture()
            }
        }

        minimizeButton.setOnClickListener {
            minimizeOverlay()
        }
    }
    
    /**
     * Setup touch handling for drag functionality
     */
    private fun setupTouchHandling() {
        overlayView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - initialTouchX).toInt()
                    val deltaY = (event.rawY - initialTouchY).toInt()
                    
                    if (kotlin.math.abs(deltaX) > 10 || kotlin.math.abs(deltaY) > 10) {
                        isDragging = true
                    }
                    
                    if (isDragging) {
                        params.x = initialX + deltaX
                        // Gravity.BOTTOM : params.y est la distance depuis le bas.
                        // Quand on glisse vers le bas (deltaY positif), la distance doit diminuer.
                        params.y = initialY - deltaY
                        windowManager.updateViewLayout(overlayView, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        overlayView.performClick()
                    }
                    true
                }
                else -> false
            }
        }
    }
    
    /**
     * Update UI based on capture state
     */
    private fun updateUI(state: CaptureState) {
        when (state) {
            CaptureState.IDLE -> {
                statusText.text = "Ready"
                playPauseButton.setImageResource(R.drawable.ic_play)
                playPauseButton.isEnabled = true
                stopButton.isEnabled = true
            }
            CaptureState.INITIALIZING -> {
                statusText.text = "Starting..."
                playPauseButton.isEnabled = false
                stopButton.isEnabled = false
            }
            CaptureState.CAPTURING -> {
                statusText.text = "Capturing"
                playPauseButton.setImageResource(R.drawable.ic_pause)
                playPauseButton.isEnabled = true
                stopButton.isEnabled = true
            }
            CaptureState.PAUSED -> {
                statusText.text = "Paused"
                playPauseButton.setImageResource(R.drawable.ic_play)
                playPauseButton.isEnabled = true
                stopButton.isEnabled = true
            }
            CaptureState.STOPPING -> {
                statusText.text = "Stopping..."
                playPauseButton.isEnabled = false
                stopButton.isEnabled = false
            }
            CaptureState.ERROR -> {
                statusText.text = "Error"
                playPauseButton.setImageResource(R.drawable.ic_play)
                playPauseButton.isEnabled = true
                stopButton.isEnabled = true
            }
        }
    }
    
    /**
     * Update transaction count text securely
     */
    private fun updateTransactionCount(count: Int) {
        if (!::transactionCount.isInitialized) return
        transactionCount.text = "Sauvegardées: $count"
    }
    
    /**
     * Update lines read count text securely
     */
    private fun updateLinesReadCount(count: Int) {
        if (!::linesReadCount.isInitialized) return
        linesReadCount.text = "Lignes lues: $count"
    }
    
    /**
     * Update last read transaction info
     */
    private fun updateLastReadInfo(info: TransactionInfo?) {
        if (!::lastReadInfo.isInitialized) return
        if (info != null) {
            val dateStr = if (info.date.isNotBlank()) " - ${info.date}" else ""
            lastReadInfo.text = "Lue: ${info.amount}F$dateStr"
            lastReadInfo.visibility = View.VISIBLE
        } else {
            lastReadInfo.visibility = View.GONE
        }
    }

    /**
     * Update last saved transaction info
     */
    private fun updateLastSavedInfo(info: TransactionInfo?) {
        if (!::lastSavedInfo.isInitialized) return
        if (info != null) {
            val dateStr = if (info.date.isNotBlank()) " - ${info.date}" else ""
            lastSavedInfo.text = "Sauvee: ${info.amount}F$dateStr"
            lastSavedInfo.visibility = View.VISIBLE
        } else {
            lastSavedInfo.visibility = View.GONE
        }
    }

    /**
     * Update period info text
     */
    private fun updatePeriodInfo(conditions: com.rex.transactions.domain.entities.CaptureConditions?) {
        if (!::periodText.isInitialized) return
        if (conditions != null && conditions.hasConditions) {
            // Période
            if (conditions.startDate != null || conditions.endDate != null) {
                val formatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yy")
                val startStr = conditions.startDate?.format(formatter) ?: "?"
                val endStr = conditions.endDate?.format(formatter) ?: "?"
                periodText.text = "Période : $startStr -> $endStr"
                periodText.visibility = View.VISIBLE
            } else {
                periodText.visibility = View.GONE
            }
            // Filtre recherche
            if (::searchFilterText.isInitialized && conditions.hasSearchFilter) {
                val filterLabel = if (!conditions.searchPhoneNumber.isNullOrBlank()) "Tel" else "Nom"
                searchFilterText.text = "Filtre $filterLabel : ${conditions.searchQuery}"
                searchFilterText.visibility = View.VISIBLE
            }
        } else {
            periodText.visibility = View.GONE
            if (::searchFilterText.isInitialized) {
                searchFilterText.visibility = View.GONE
            }
        }
    }

    /**
     * Minimize overlay to small icon
     */
    private fun minimizeOverlay() {
        // Implementation for minimizing to small bubble
        // Could switch to a different layout or hide certain views
        Timber.d("Minimize overlay")
    }
    
    /**
     * Remove overlay from window
     */
    private fun removeOverlay() {
        try {
            if (::overlayView.isInitialized && ::windowManager.isInitialized) {
                windowManager.removeView(overlayView)
            }
        } catch (e: Exception) {
            Timber.e(e, "Error removing overlay")
        }
    }
}
