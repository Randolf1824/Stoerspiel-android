// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.ViewModel
import de.rholab.stoerspiel.core.share.Addition
import de.rholab.stoerspiel.core.share.Frame
import de.rholab.stoerspiel.core.share.QrCollector
import de.rholab.stoerspiel.core.share.readFrame
import de.rholab.stoerspiel.data.importing.ImportSession
import de.rholab.stoerspiel.data.importing.ImportSource
import de.rholab.stoerspiel.ui.screens.scan.ScanAction
import de.rholab.stoerspiel.ui.screens.scan.ScanNotice
import de.rholab.stoerspiel.ui.screens.scan.ScanUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Collects the parts the camera sees. */
class ScanViewModel(private val session: ImportSession) : ViewModel() {
    private val mutableState = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = mutableState.asStateFlow()
    private var collector = QrCollector()

    /** Called from the camera thread, again and again for the code in sight. */
    @Synchronized
    fun onCode(text: String) {
        if (mutableState.value.done) return
        when (val frame = readFrame(text)) {
            Frame.NotATrainingCode -> notice(ScanNotice.NOT_A_CODE)
            Frame.Invalid -> notice(ScanNotice.BROKEN)
            is Frame.Part -> when (val added = collector.add(frame.part)) {
                is Addition.OtherSet -> notice(ScanNotice.OTHER_PLAN)
                is Addition.Duplicate -> Unit
                is Addition.Added -> {
                    collector = added.collector
                    mutableState.value = mutableState.value.copy(
                        total = collector.total,
                        received = mutableState.value.received + (frame.part.index - 1),
                        notice = null,
                        done = collector.complete,
                    )
                    if (collector.complete) session.offer(ImportSource.Qr(collector.total), collector.read())
                }
            }
        }
    }

    @Synchronized
    fun onAction(action: ScanAction) {
        if (action == ScanAction.Restart) {
            collector = QrCollector()
            mutableState.value = ScanUiState()
        }
    }

    private fun notice(notice: ScanNotice) {
        mutableState.value = mutableState.value.copy(notice = notice)
    }
}
