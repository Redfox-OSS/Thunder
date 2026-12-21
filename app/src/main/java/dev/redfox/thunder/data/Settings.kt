package dev.redfox.thunder.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("thunder")

/** How the raw current reading is scaled. Most phones report microamps; some (Samsung) report milliamps. */
enum class CurrentUnit { Auto, MicroAmps, MilliAmps }

/** Whether the raw current is positive while charging (Normal) or the other way round (Inverted). */
enum class Polarity { Auto, Normal, Inverted }

enum class TempUnit { Celsius, Fahrenheit, Kelvin }

/** What the persistent notification shows as its status bar icon. */
enum class StatusMetric { Level, Temperature, Current, Power, Off }

data class Settings(
    val unit: CurrentUnit = CurrentUnit.Auto,
    val polarity: Polarity = Polarity.Auto,
    /** Units and polarity Auto settled on, so the first readings after a restart are already right. */
    val detectedMicro: Boolean? = null,
    val detectedInverted: Boolean? = null,
    val dualCell: Boolean = false,
    /** 0 = use what the phone reports. */
    val designOverrideMah: Int = 0,
    val tempUnit: TempUnit = TempUnit.Celsius,
    val chargeAlarm: Boolean = true,
    val chargeTarget: Int = 80,
    val fullAlarm: Boolean = false,
    val lowAlarm: Boolean = false,
    val lowTarget: Int = 20,
    val tempAlarm: Boolean = true,
    val tempMax: Int = 42,
    val btLowAlarm: Boolean = false,
    val btLowTarget: Int = 20,
    val statusMetric: StatusMetric = StatusMetric.Current,
    val overlay: Boolean = false,
)

class SettingsStore(private val context: Context) {
    private object K {
        val unit = stringPreferencesKey("unit")
        val polarity = stringPreferencesKey("polarity")
        val detectedMicro = stringPreferencesKey("detected_micro")
        val detectedInverted = stringPreferencesKey("detected_inverted")
        val dualCell = booleanPreferencesKey("dual_cell")
        val design = intPreferencesKey("design_override")
        val tempUnit = stringPreferencesKey("temp_unit")
        val chargeAlarm = booleanPreferencesKey("charge_alarm")
        val chargeTarget = intPreferencesKey("charge_target")
        val fullAlarm = booleanPreferencesKey("full_alarm")
        val lowAlarm = booleanPreferencesKey("low_alarm")
        val lowTarget = intPreferencesKey("low_target")
        val tempAlarm = booleanPreferencesKey("temp_alarm")
        val tempMax = intPreferencesKey("temp_max")
        val btLowAlarm = booleanPreferencesKey("bt_low_alarm")
        val btLowTarget = intPreferencesKey("bt_low_target")
        val statusMetric = stringPreferencesKey("status_metric")
        val overlay = booleanPreferencesKey("overlay")
    }

    val settings: Flow<Settings> = context.store.data.map { it.toSettings() }

    private fun Preferences.toSettings(): Settings {
        val d = Settings()
        val p = this
        return Settings(
            unit = p.enum(K.unit, d.unit),
            polarity = p.enum(K.polarity, d.polarity),
            detectedMicro = p[K.detectedMicro]?.toBooleanStrictOrNull(),
            detectedInverted = p[K.detectedInverted]?.toBooleanStrictOrNull(),
            dualCell = p[K.dualCell] ?: d.dualCell,
            designOverrideMah = p[K.design] ?: d.designOverrideMah,
            tempUnit = p.enum(K.tempUnit, d.tempUnit),
            chargeAlarm = p[K.chargeAlarm] ?: d.chargeAlarm,
            chargeTarget = p[K.chargeTarget] ?: d.chargeTarget,
            fullAlarm = p[K.fullAlarm] ?: d.fullAlarm,
            lowAlarm = p[K.lowAlarm] ?: d.lowAlarm,
            lowTarget = p[K.lowTarget] ?: d.lowTarget,
            tempAlarm = p[K.tempAlarm] ?: d.tempAlarm,
            tempMax = p[K.tempMax] ?: d.tempMax,
            btLowAlarm = p[K.btLowAlarm] ?: d.btLowAlarm,
            btLowTarget = p[K.btLowTarget] ?: d.btLowTarget,
            statusMetric = p.enum(K.statusMetric, d.statusMetric),
            overlay = p[K.overlay] ?: d.overlay,
        )
    }

    private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E =
        this[key]?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    suspend fun update(change: (Settings) -> Settings) {
        context.store.edit { p ->
            val s = change(p.toSettings())
            p[K.unit] = s.unit.name
            p[K.polarity] = s.polarity.name
            s.detectedMicro?.let { p[K.detectedMicro] = it.toString() } ?: p.remove(K.detectedMicro)
            s.detectedInverted?.let { p[K.detectedInverted] = it.toString() } ?: p.remove(K.detectedInverted)
            p[K.dualCell] = s.dualCell
            p[K.design] = s.designOverrideMah
            p[K.tempUnit] = s.tempUnit.name
            p[K.chargeAlarm] = s.chargeAlarm
            p[K.chargeTarget] = s.chargeTarget
            p[K.fullAlarm] = s.fullAlarm
            p[K.lowAlarm] = s.lowAlarm
            p[K.lowTarget] = s.lowTarget
            p[K.tempAlarm] = s.tempAlarm
            p[K.tempMax] = s.tempMax
            p[K.btLowAlarm] = s.btLowAlarm
            p[K.btLowTarget] = s.btLowTarget
            p[K.statusMetric] = s.statusMetric.name
            p[K.overlay] = s.overlay
        }
    }
}
