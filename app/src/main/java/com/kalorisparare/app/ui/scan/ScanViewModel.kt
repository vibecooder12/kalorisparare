package com.kalorisparare.app.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.domain.normalizeBarcode
import com.kalorisparare.app.ui.food.Lookup
import com.kalorisparare.app.ui.food.lookUp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Looks up the barcode that the camera reads. The scanner has nothing to keep: a restored one scans again. */
class ScanViewModel(private val repository: Repository) : ViewModel() {
    private val _lookup = MutableStateFlow<Lookup>(Lookup.Idle)
    val lookup: StateFlow<Lookup> = _lookup

    /**
     * The camera has read a barcode. It reads the same one many times a second, so only the first is looked up,
     * and Open Food Facts is asked once for it. After a failure the user decides what happens next.
     */
    fun scanned(code: String) {
        if (_lookup.value == Lookup.Idle) lookUp(normalizeBarcode(code))
    }

    /** Asks once more for the barcode that could not be looked up. */
    fun retry() {
        (_lookup.value as? Lookup.Failed)?.let { lookUp(it.barcode) }
    }

    private fun lookUp(barcode: String) {
        _lookup.value = Lookup.Loading
        viewModelScope.launch { _lookup.value = repository.lookUp(barcode) }
    }
}
