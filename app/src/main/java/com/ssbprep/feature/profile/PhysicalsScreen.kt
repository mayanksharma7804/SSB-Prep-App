package com.ssbprep.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ssbprep.core.data.auth.AuthRepository
import com.ssbprep.core.data.user.UserRepository
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.AppTextField
import com.ssbprep.core.designsystem.component.InfoBanner
import com.ssbprep.core.designsystem.component.LoadingState
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.ENTRY_TYPES
import com.ssbprep.core.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

val EDUCATION_LEVELS = listOf("10th", "12th", "Diploma", "Graduation", "Post-graduation")
val EDUCATION_STATUS = listOf("Pursuing", "Completed")

data class PhysicalsForm(
    val loaded: Boolean = false,
    val entryType: String? = null,
    val height: String = "",
    val weight: String = "",
    val education: String? = null,
    val educationStatus: String? = null,
    val attempts: String = "",
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null,
) {
    val heightCm: Int? get() = height.toIntOrNull()
    val weightKg: Int? get() = weight.toIntOrNull()
    val heightError: String? get() = rangeError(height, 120..230, "Enter height in cm (120–230)")
    val weightError: String? get() = rangeError(weight, 30..200, "Enter weight in kg (30–200)")
    val attemptsError: String? get() = rangeError(attempts, 0..30, "Enter 0–30")
    val valid: Boolean get() = heightError == null && weightError == null && attemptsError == null

    /** BMI, when both height and weight are valid. */
    val bmi: Double? get() {
        val h = heightCm?.takeIf { it in 120..230 } ?: return null
        val w = weightKg?.takeIf { it in 30..200 } ?: return null
        return w / ((h / 100.0) * (h / 100.0))
    }
}

@HiltViewModel
class PhysicalsViewModel @Inject constructor(private val users: UserRepository, private val auth: AuthRepository) : ViewModel() {
    private val _form = MutableStateFlow(PhysicalsForm())
    val form: StateFlow<PhysicalsForm> = _form
    private var base = UserProfile()

    init {
        viewModelScope.launch {
            base = users.profile().first() ?: UserProfile(name = auth.currentUser?.name.orEmpty())
            _form.value = PhysicalsForm(
                loaded = true,
                entryType = base.entryType,
                height = base.heightCm?.toString().orEmpty(),
                weight = base.weightKg?.toString().orEmpty(),
                education = base.education,
                educationStatus = base.educationStatus,
                attempts = base.ssbAttempts?.toString().orEmpty(),
            )
        }
    }

    private fun edit(block: PhysicalsForm.() -> PhysicalsForm) = _form.update { it.block().copy(saved = false, error = null) }
    fun setEntry(v: String) = edit { copy(entryType = v) }
    fun setHeight(v: String) = edit { copy(height = v.filter(Char::isDigit).take(3)) }
    fun setWeight(v: String) = edit { copy(weight = v.filter(Char::isDigit).take(3)) }
    fun setEducation(v: String) = edit { copy(education = v) }
    fun setEducationStatus(v: String) = edit { copy(educationStatus = v) }
    fun setAttempts(v: String) = edit { copy(attempts = v.filter(Char::isDigit).take(2)) }

    fun save() {
        val f = _form.value
        if (!f.valid) return
        _form.update { it.copy(saving = true) }
        viewModelScope.launch {
            val updated = base.copy(
                entryType = f.entryType,
                heightCm = f.heightCm,
                weightKg = f.weightKg,
                education = f.education,
                educationStatus = f.educationStatus,
                ssbAttempts = f.attempts.toIntOrNull(),
            )
            runCatching { users.updateProfile(updated) }
                .onSuccess { base = updated; _form.update { it.copy(saving = false, saved = true) } }
                .onFailure { _form.update { it.copy(saving = false, error = "Couldn't save. Check your connection and try again.") } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhysicalsScreen(onBack: () -> Unit, vm: PhysicalsViewModel = hiltViewModel()) {
    val f by vm.form.collectAsStateWithLifecycle()
    LaunchedEffect(f.saved) { if (f.saved) onBack() }

    AppScaffold(title = "Physicals & education", onBack = onBack) { padding ->
        if (!f.loaded) {
            LoadingState(Modifier.padding(padding))
            return@AppScaffold
        }
        Column(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                "Used to personalise your preparation. Only you can see this.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Entry")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                ENTRY_TYPES.forEach { e -> FilterChip(f.entryType == e, { vm.setEntry(e) }, label = { Text(e) }) }
            }

            SectionHeader("Physicals")
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                AppTextField(f.height, vm::setHeight, label = "Height (cm)", keyboardType = KeyboardType.Number, error = f.heightError, modifier = Modifier.weight(1f))
                AppTextField(f.weight, vm::setWeight, label = "Weight (kg)", keyboardType = KeyboardType.Number, error = f.weightError, modifier = Modifier.weight(1f))
            }
            f.bmi?.let { bmi ->
                AppCard {
                    Text("BMI ${"%.1f".format(java.util.Locale.ENGLISH, bmi)} · ${bmiLabel(bmi)}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Healthy range is about 18.5–24.9. At the medical board your weight is checked against the official height–age–weight chart for your entry, so confirm it there.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val h = f.heightCm ?: 0
                    Text(
                        "For your height, 18.5–24.9 BMI ≈ ${(18.5 * h * h / 10000.0).roundToInt()}–${(24.9 * h * h / 10000.0).roundToInt()} kg.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            SectionHeader("Education")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                EDUCATION_LEVELS.forEach { e -> FilterChip(f.education == e, { vm.setEducation(e) }, label = { Text(e) }) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                EDUCATION_STATUS.forEach { e -> FilterChip(f.educationStatus == e, { vm.setEducationStatus(e) }, label = { Text(e) }) }
            }

            SectionHeader("SSB attempts")
            AppTextField(
                f.attempts, vm::setAttempts, label = "Previous SSB attempts", keyboardType = KeyboardType.Number, error = f.attemptsError,
                supportingText = "0 if this is your first SSB.", imeAction = androidx.compose.ui.text.input.ImeAction.Done,
            )

            f.error?.let { InfoBanner(it, tone = TagTone.Warning) }
            Spacer(Modifier.height(Spacing.xs))
            PrimaryButton("Save", onClick = vm::save, loading = f.saving, enabled = f.valid)
            Spacer(Modifier.height(Spacing.lg))
        }
    }
}

/** null when [text] is empty or a number inside [range]; otherwise [message]. */
internal fun rangeError(text: String, range: IntRange, message: String): String? {
    if (text.isEmpty()) return null
    val n = text.toIntOrNull() ?: return message
    return if (n in range) null else message
}

private fun bmiLabel(bmi: Double) = when {
    bmi < 18.5 -> "underweight"
    bmi < 25 -> "healthy"
    bmi < 30 -> "overweight"
    else -> "obese"
}
