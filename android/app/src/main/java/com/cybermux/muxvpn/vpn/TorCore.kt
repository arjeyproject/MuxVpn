package com.cybermux.muxvpn.vpn

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Built-in Tor core.
 *
 * Runs the REAL tor binary shipped by the tor-android AAR
 * (info.guardianproject:tor-android, BSD-3-Clause) as a child process — the
 * exact same exec-from-nativeLibraryDir pattern the app already uses for
 * libxray.so. Nothing is downloaded at runtime: the core is bundled in the APK.
 *
 *   SOCKS5 listener : 127.0.0.1:9050  (consumed by the Xray TOR outbound)
 *   Control port    : 127.0.0.1:9051  (SIGNAL NEWNYM = fresh circuit/exit IP)
 *
 * Bootstrap progress is parsed from tor's stdout ("Bootstrapped N%").
 */
object TorCore {

    sealed class TorCoreState {
        data object Idle : TorCoreState()
        data class Bootstrapping(val progress: Int) : TorCoreState()
        data object Ready : TorCoreState()
        data class Failed(val reason: String) : TorCoreState()
    }

    private val _state = MutableStateFlow<TorCoreState>(TorCoreState.Idle)
    val state: StateFlow<TorCoreState> = _state

    private var process: Process? = null
    private var readerJob: kotlinx.coroutines.Job? = null
    private var scope: CoroutineScope? = null
    private val recentLogs = ArrayDeque<String>()

    fun start(context: Context) {
        val current = _state.value
        if (current is TorCoreState.Bootstrapping || current is TorCoreState.Ready) return

        val appContext = context.applicationContext
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        _state.value = TorCoreState.Bootstrapping(0)
        scope!!.launch {
            try {
                val workDir = File(appContext.filesDir, "tor").apply { mkdirs() }
                val dataDir = File(workDir, "data").apply { mkdirs() }
                val torrc = File(workDir, "torrc")
                torrc.writeText(buildTorrc(dataDir.absolutePath))

                val torBinary = File(appContext.applicationInfo.nativeLibraryDir, "libtor.so")
                if (!torBinary.exists()) {
                    _state.value = TorCoreState.Failed("libtor.so is missing from nativeLibraryDir")
                    return@launch
                }

                recentLogs.clear()
                process = ProcessBuilder(
                    torBinary.absolutePath,
                    "--defaults-torrc", "/dev/null",
                    "-f", torrc.absolutePath
                ).redirectErrorStream(true).start()

                watchLogs(process!!)
                awaitBootstrap()
            } catch (t: Throwable) {
                _state.value = TorCoreState.Failed(t.message ?: "Tor failed to start")
            }
        }
    }

    fun stop() {
        runCatching { process?.destroy() }
        process = null
        readerJob?.cancel()
        readerJob = null
        scope?.cancel()
        scope = null
        _state.value = TorCoreState.Idle
    }

    /** Ask tor for a fresh circuit — used to rotate the exit IP between reconnects. */
    fun newCircuit() {
        runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", 9051), 2000)
                s.getOutputStream().apply {
                    write("AUTHENTICATE \r\n".toByteArray()); flush()
                    write("SIGNAL NEWNYM\r\n".toByteArray()); flush()
                    write("QUIT\r\n".toByteArray()); flush()
                }
                // drain the short control reply so the command is actually processed
                val br = BufferedReader(InputStreamReader(s.getInputStream()))
                repeat(3) { br.readLine() ?: return }
            }
        }
    }

    private fun buildTorrc(dataDir: String): String = """
        ClientOnly 1
        AvoidDiskWrites 1
        SocksPort 127.0.0.1:9050
        ControlPort 127.0.0.1:9051
        CookieAuthentication 0
        DataDirectory $dataDir
        Log notice stdout
        SafeLogging 1
    """.trimIndent()

    private fun watchLogs(proc: Process) {
        readerJob = scope!!.launch {
            try {
                val br = BufferedReader(InputStreamReader(proc.inputStream))
                while (true) {
                    val line = br.readLine() ?: break
                    synchronized(recentLogs) {
                        if (recentLogs.size >= 20) recentLogs.removeFirst()
                        recentLogs.addLast(line)
                    }
                    val pct = Regex("Bootstrapped (\\d+)%").find(line)?.groupValues?.get(1)?.toIntOrNull()
                    if (pct != null && _state.value is TorCoreState.Bootstrapping) {
                        _state.value = TorCoreState.Bootstrapping(pct)
                    }
                    if (line.contains("Bootstrapped 100%") && socksProbe()) {
                        _state.value = TorCoreState.Ready
                    }
                }
            } catch (_: Exception) {
                // stream closed (stop() or process death)
            }
            // Stream ended: if we never became Ready, surface the log tail as the failure reason
            if (_state.value is TorCoreState.Bootstrapping) {
                val tail = synchronized(recentLogs) { recentLogs.takeLast(3).joinToString(" | ") }
                _state.value = TorCoreState.Failed(tail.ifBlank { "tor exited unexpectedly" })
            }
        }
    }

    private suspend fun awaitBootstrap() {
        // Up to 150s for slow networks; the log watcher flips Ready/Failed meanwhile.
        repeat(300) {
            when (_state.value) {
                is TorCoreState.Ready -> return
                is TorCoreState.Failed -> return
                else -> delay(500)
            }
        }
        if (_state.value is TorCoreState.Bootstrapping) {
            val p = (_state.value as TorCoreState.Bootstrapping).progress
            _state.value = TorCoreState.Failed("Tor bootstrap timed out at $p%")
        }
    }

    private fun socksProbe(): Boolean = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress("127.0.0.1", 9050), 2000)
            true
        }
    }.getOrDefault(false)
}
