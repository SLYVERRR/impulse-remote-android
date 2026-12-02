package com.slyver.impulseremote

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.slyver.impulseremote.model.ImpulseUiState
import com.slyver.impulseremote.network.ImpulseClient
import kotlinx.coroutines.flow.StateFlow

class ImpulseViewModel(app: Application) : AndroidViewModel(app) {
    val client = ImpulseClient(app)
    val uiState: StateFlow<ImpulseUiState> = client.state

    init {
        client.connect()
    }

    fun onResume() {
        val st = uiState.value
        if (!st.isOnline && st.linkStatus != com.slyver.impulseremote.model.LinkStatus.REFUSED) {
            client.connect()
        }
    }

    override fun onCleared() {
        client.disconnect()
        super.onCleared()
    }
}
