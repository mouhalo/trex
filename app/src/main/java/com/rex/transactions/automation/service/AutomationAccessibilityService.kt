package com.rex.transactions.automation.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Accessibility service for UI automation
 * This replaces UiAutomator2 for production use
 */
class AutomationAccessibilityService : AccessibilityService() {
    
    companion object {
        private var instance: AutomationAccessibilityService? = null
        
        fun getInstance(): AutomationAccessibilityService? = instance
        
        // Events channel for communication
        val eventChannel = Channel<AccessibilityEvent>(Channel.BUFFERED)
    }
    
    private val _isServiceEnabled = MutableStateFlow(false)
    val isServiceEnabled: StateFlow<Boolean> = _isServiceEnabled
    
    override fun onCreate() {
        super.onCreate()
        instance = this
        _isServiceEnabled.value = true
        logDebug("AutomationAccessibilityService created")
    }
    
    override fun onServiceConnected() {
        try {
            super.onServiceConnected()
            
            val info = AccessibilityServiceInfo().apply {
                // Configure service
                eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                            AccessibilityEvent.TYPE_VIEW_SCROLLED
                
                // Monitor all packages for now, can be restricted later
                // packageNames = null means monitor all packages
                
                feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
                
                flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                } else {
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                }
                
                notificationTimeout = 100
            }
            
            serviceInfo = info
            logDebug("AutomationAccessibilityService connected")
        } catch (e: Exception) {
            logError("Error in onServiceConnected: ${e.message}")
        }
    }
    
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            event?.let {
                logVerbose("Accessibility event: ${event.eventType} from ${event.packageName}")
                
                // Send event to channel for processing
                eventChannel.trySend(it)
                
                // Process based on event type
                when (event.eventType) {
                    AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                        handleWindowStateChanged(event)
                    }
                    AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                        handleWindowContentChanged(event)
                    }
                    AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                        handleViewScrolled(event)
                    }
                }
            }
        } catch (e: Exception) {
            logError("Error in onAccessibilityEvent: ${e.message}")
        }
    }
    
    override fun onInterrupt() {
        logDebug("AutomationAccessibilityService interrupted")
    }
    
    override fun onDestroy() {
        try {
            super.onDestroy()
            instance = null
            _isServiceEnabled.value = false
            logDebug("AutomationAccessibilityService destroyed")
        } catch (e: Exception) {
            logError("Error in onDestroy: ${e.message}")
        }
    }
    
    /**
     * Handle window state changes
     */
    private fun handleWindowStateChanged(event: AccessibilityEvent) {
        try {
            val packageName = event.packageName?.toString() ?: return
            val className = event.className?.toString() ?: return
            
            logDebug("Window changed: $packageName - $className")
        } catch (e: Exception) {
            logError("Error in handleWindowStateChanged: ${e.message}")
        }
    }
    
    /**
     * Handle content changes
     */
    private fun handleWindowContentChanged(event: AccessibilityEvent) {
        // Content changed, might need to re-scan for transactions
    }
    
    /**
     * Handle scroll events
     */
    private fun handleViewScrolled(event: AccessibilityEvent) {
        // Track scrolling for pagination
    }
    
    /**
     * Find elements by resource ID
     */
    fun findElementsById(resourceId: String): List<AccessibilityNodeInfo> {
        return try {
            val rootNode = rootInActiveWindow ?: return emptyList()
            findNodesById(rootNode, resourceId)
        } catch (e: Exception) {
            logError("Error in findElementsById: ${e.message}")
            emptyList()
        }
    }
    
    /**
     * Find elements by text
     */
    fun findElementsByText(text: String): List<AccessibilityNodeInfo> {
        return try {
            val rootNode = rootInActiveWindow ?: return emptyList()
            rootNode.findAccessibilityNodeInfosByText(text) ?: emptyList()
        } catch (e: Exception) {
            logError("Error in findElementsByText: ${e.message}")
            emptyList()
        }
    }
    
    /**
     * Perform click on node
     */
    fun performClick(node: AccessibilityNodeInfo): Boolean {
        return try {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (e: Exception) {
            logError("Error in performClick: ${e.message}")
            false
        }
    }
    
    /**
     * Perform scroll
     */
    fun performScroll(forward: Boolean = true): Boolean {
        return try {
            val rootNode = rootInActiveWindow ?: return false
            val scrollableNode = findScrollableNode(rootNode) ?: return false
            
            if (forward) {
                scrollableNode.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            } else {
                scrollableNode.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
            }
        } catch (e: Exception) {
            logError("Error in performScroll: ${e.message}")
            false
        }
    }
    
    /**
     * Get text from node
     */
    fun getNodeText(node: AccessibilityNodeInfo): String {
        return try {
            node.text?.toString() ?: ""
        } catch (e: Exception) {
            logError("Error in getNodeText: ${e.message}")
            ""
        }
    }
    
    /**
     * Check if can scroll more
     */
    fun canScrollMore(forward: Boolean = true): Boolean {
        return try {
            val rootNode = rootInActiveWindow ?: return false
            val scrollableNode = findScrollableNode(rootNode) ?: return false
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                if (forward) {
                    scrollableNode.actionList?.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD) ?: false
                } else {
                    scrollableNode.actionList?.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD) ?: false
                }
            } else {
                // For older API levels, assume we can scroll if the node is scrollable
                scrollableNode.isScrollable
            }
        } catch (e: Exception) {
            logError("Error in canScrollMore: ${e.message}")
            false
        }
    }
    
    /**
     * Find elements by class name
     */
    fun findElementsByClassName(className: String): List<AccessibilityNodeInfo> {
        return try {
            val rootNode = rootInActiveWindow ?: return emptyList()
            findNodesByClassName(rootNode, className)
        } catch (e: Exception) {
            logError("Error in findElementsByClassName: ${e.message}")
            emptyList()
        }
    }

    /**
     * Recursively find nodes by class name
     */
    private fun findNodesByClassName(node: AccessibilityNodeInfo, className: String): List<AccessibilityNodeInfo> {
        val results = mutableListOf<AccessibilityNodeInfo>()
        try {
            if (node.className?.toString() == className) {
                results.add(node)
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    results.addAll(findNodesByClassName(child, className))
                }
            }
        } catch (e: Exception) {
            logError("Error in findNodesByClassName: ${e.message}")
        }
        return results
    }

    /**
     * Set text on a node using ACTION_SET_TEXT
     */
    fun setNodeText(node: AccessibilityNodeInfo, text: String): Boolean {
        return try {
            val arguments = android.os.Bundle()
            arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
        } catch (e: Exception) {
            logError("Error in setNodeText: ${e.message}")
            false
        }
    }

    /**
     * Recursively find nodes by ID
     */
    private fun findNodesById(node: AccessibilityNodeInfo, resourceId: String): List<AccessibilityNodeInfo> {
        val results = mutableListOf<AccessibilityNodeInfo>()
        
        try {
            // Check current node
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
                if (node.viewIdResourceName == resourceId) {
                    results.add(node)
                }
            }
            
            // Check children
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    results.addAll(findNodesById(child, resourceId))
                }
            }
        } catch (e: Exception) {
            logError("Error in findNodesById: ${e.message}")
        }
        
        return results
    }
    
    /**
     * Find first scrollable node
     */
    private fun findScrollableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        try {
            if (node.isScrollable) {
                return node
            }
            
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    val scrollable = findScrollableNode(child)
                    if (scrollable != null) {
                        return scrollable
                    }
                }
            }
        } catch (e: Exception) {
            logError("Error in findScrollableNode: ${e.message}")
        }
        
        return null
    }
    
    // Logging methods that don't use Timber to avoid crashes
    private fun logDebug(message: String) {
        android.util.Log.d("AutomationService", message)
    }
    
    private fun logVerbose(message: String) {
        android.util.Log.v("AutomationService", message)
    }
    
    private fun logError(message: String) {
        android.util.Log.e("AutomationService", message)
    }
}
