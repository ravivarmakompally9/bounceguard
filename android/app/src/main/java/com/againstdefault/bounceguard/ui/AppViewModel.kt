package com.againstdefault.bounceguard.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.againstdefault.bounceguard.alerts.FixState
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.engine.Snapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val repo: MoneyRepository,
    val fixState: FixState,
    val brain: com.againstdefault.bounceguard.brain.MoneyBrain,
    val answers: com.againstdefault.bounceguard.data.BillAnswers,
) : ViewModel() {
    val snapshot: StateFlow<Snapshot?> = repo.snapshot
    val demoMode: StateFlow<Boolean> = repo.demoMode
    val repository: MoneyRepository get() = repo

    fun enterDemo() = viewModelScope.launch { fixState.clear(); repo.enterDemo() }
    fun exitDemo() = viewModelScope.launch { repo.exitDemo(); fixState.clear(); repo.profileStore.clear() }
    /** Fast-forward exists to make the call ring, so it forgets earlier rehearsal calls and answers first. */
    fun fastForward() { fixState.clear(); repo.fastForward() }
}
