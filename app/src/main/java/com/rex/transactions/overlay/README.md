## Overlay Architecture

### Why no OverlayViewModel?

The OverlayService uses OverlayManager instead of a ViewModel because:

1. **Services cannot inject @HiltViewModel** - Android's architecture components don't support ViewModels in Services
2. **Different lifecycle** - Services have their own lifecycle, separate from UI components
3. **OverlayManager serves the same purpose** - It manages state and business logic for the overlay

### Current Architecture:

```
OverlayService (Service)
    ↓ injects
OverlayManager (Singleton)
    ↓ uses
CaptureManager (Singleton)
    ↓ uses
[OpenAI, Repository, etc.]
```

### If you need a ViewModel for UI:

If you later need to show overlay state in an Activity/Fragment:

```kotlin
@HiltViewModel
class OverlayUIViewModel @Inject constructor(
    private val overlayManager: OverlayManager  // Reuse the same manager
) : ViewModel() {
    val captureState = overlayManager.captureState
    val transactionCount = overlayManager.transactionCount
    
    fun toggleCapture() = overlayManager.toggleCapture()
    fun stopCapture() = overlayManager.stopCapture()
}
```

This way, the Service and UI components can share state through the OverlayManager.
