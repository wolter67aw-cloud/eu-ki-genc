package eu.kigenc.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import eu.kigenc.app.ai.MistralClient
import eu.kigenc.app.data.ChatStore
import eu.kigenc.app.data.ErrorLog
import eu.kigenc.app.data.SettingsRepository
import eu.kigenc.app.ui.components.TtsController
import eu.kigenc.app.update.UpdateManager
import eu.kigenc.app.update.UpdateWorker
import kotlinx.coroutines.launch

/** Application-Klasse – hält die app-weiten Dienste (einfacher Service-Locator). */
class KiApp : Application() {

    lateinit var settings: SettingsRepository
        private set
    lateinit var chatStore: ChatStore
        private set
    lateinit var updates: UpdateManager
        private set
    /** Projekte (Anweisungen + Wissen) für den Chat. */
    val projects: eu.kigenc.app.data.ProjectStore by lazy { eu.kigenc.app.data.ProjectStore(this) }
    /** Gedächtnis: Fakten über den Nutzer für alle Chats. */
    val memory: eu.kigenc.app.data.MemoryStore by lazy { eu.kigenc.app.data.MemoryStore(this) }
    /** Hintergrund für das Dazulernen (läuft weiter, auch wenn der Chat geschlossen wird). */
    val memoryScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    val mistral = MistralClient()
    val tts: TtsController by lazy { TtsController(this) }
    /** Musik beim Start: Nr. 1 der Charts als Hörprobe. */
    val music: eu.kigenc.app.data.ChartMusic by lazy { eu.kigenc.app.data.ChartMusic(this) }

    override fun onCreate() {
        super.onCreate()
        ErrorLog.init(this)
        eu.kigenc.app.i18n.I18n.init(this)
        // KI-GenC Plus: gespeichertes Ticket laden und im Hintergrund erneuern (tut nichts, solange kein Plus-Server eingetragen ist)
        eu.kigenc.app.plus.Plus.init(this)
        settings = SettingsRepository(this)
        eu.kigenc.app.plus.Plus.refreshInBackground()
        // Runway wurde entfernt – einen früher eingetragenen Runway-Schlüssel nicht länger aufbewahren
        memoryScope.launch { runCatching { settings.removeRunwayKey() } }
        chatStore = ChatStore(this)
        updates = UpdateManager(this)

        val channel = NotificationChannel(
            CHANNEL_UPDATES,
            getString(R.string.channel_updates),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = getString(R.string.channel_updates_desc) }
        val reminders = NotificationChannel(
            CHANNEL_REMINDERS, "Erinnerungen", NotificationManager.IMPORTANCE_HIGH
        ).apply { description = "Erinnerungen an Aufgaben und Termine." }
        getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(channel, reminders))

        UpdateWorker.schedule(this)
        eu.kigenc.app.update.MaintenanceWorker.schedule(this)
    }

    companion object {
        const val CHANNEL_UPDATES = "updates"
        const val CHANNEL_REMINDERS = "reminders"
    }
}

val Context.app: KiApp get() = applicationContext as KiApp
