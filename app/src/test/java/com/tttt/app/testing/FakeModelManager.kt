package com.tttt.app.testing

import com.tttt.app.data.model.ModelManager
import com.tttt.app.data.model.ModelState
import kotlinx.coroutines.flow.MutableStateFlow

class FakeModelManager(initialState: ModelState = ModelState.Missing) : ModelManager {
    override val state = MutableStateFlow(initialState)
    var downloadsStarted = 0
        private set

    override fun startDownload() {
        downloadsStarted++
    }
}
