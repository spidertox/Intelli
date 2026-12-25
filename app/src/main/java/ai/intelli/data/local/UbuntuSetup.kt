package ai.intelli.data.local

import ai.intelli.data.local.chroot.ChrootSetup
import ai.intelli.i18n.L
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/** REA and Android development share apt, Java and Node. Reserve the environment before dispatch. */
internal object UbuntuSetup {
    private val gate = Mutex()

    fun launchOnce(scope: CoroutineScope, busy: () -> Unit, block: suspend () -> Unit): Job? {
        if (!gate.tryLock()) {
            busy()
            return null
        }
        return scope.launch { block() }.also { job ->
            job.invokeOnCompletion { gate.unlock() }
        }
    }

    fun checkTarget(path: String?) {
        check(path == ChrootSetup.install()?.path) { L.settings.setup.runtimeChanged }
    }
}
