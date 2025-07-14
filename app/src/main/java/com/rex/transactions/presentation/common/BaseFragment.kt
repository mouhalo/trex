package com.rex.transactions.presentation.common

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewbinding.ViewBinding
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Base Fragment with common functionalities
 */
abstract class BaseFragment<VB : ViewBinding, VM : BaseViewModel> : Fragment() {
    
    protected abstract val binding: VB
    protected abstract val viewModel: VM
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupUI()
        observeCommonStates()
        observeStates()
    }
    
    protected open fun setupUI() {
        // Override in child fragments
    }
    
    protected open fun observeStates() {
        // Override in child fragments
    }
    
    private fun observeCommonStates() {
        // Observe loading state
        viewModel.isLoading.observe { isLoading ->
            handleLoadingState(isLoading)
        }
        
        // Observe error state
        viewModel.error.observe { error ->
            error?.let { 
                showError(it)
                // L'erreur sera automatiquement clearée lors du prochain appel launchWithErrorHandling
            }
        }
    }
    
    protected open fun handleLoadingState(isLoading: Boolean) {
        // Override in child fragments to handle loading UI
    }
    
    protected open fun showError(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }
    
    protected fun showMessage(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT).show()
    }
    
    /**
     * Extension function to observe Flow with proper lifecycle awareness
     */
    protected fun <T> Flow<T>.observe(action: (T) -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                collect(action)
            }
        }
    }
}
