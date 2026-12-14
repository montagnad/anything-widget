package com.montagnad.anythingwidget.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Sinal em processo para os widgets recarregarem a configuração (JSON + binding).
 *
 * As sessões do Glance ficam vivas por dezenas de segundos e um updateAll() só
 * manda o evento UpdateGlanceState; o provideGlance não roda de novo enquanto a
 * sessão existe. Este StateFlow é lido na composição: quando muda, o widget relê
 * o bundle e o perfil vinculado — vale para ↻, push via adb, WorkManager e editor.
 */
object ConfigEvents {
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision

    fun bump() {
        _revision.value = _revision.value + 1
    }
}
