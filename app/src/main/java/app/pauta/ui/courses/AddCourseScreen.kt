package app.pauta.ui.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.ui.components.PautaDetailHeader
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaTextField
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

/**
 * Cadastro manual curto conforme prancha 13 (`Nova disciplina`).
 */
@Composable
fun AddCourseRoute(
    viewModel: AddCourseViewModel,
    onBack: () -> Unit,
    onCourseCreated: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = PautaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .imePadding()
            .navigationBarsPadding(),
    ) {
        PautaDetailHeader(contextLabel = "Cadastro manual", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .clipToBounds()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
        ) {
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            Text(
                text = "Nova disciplina",
                style = PautaTextStyles.TitleDetail40.copy(color = colors.textPrimary),
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            Text(
                text = "Só o essencial para começar.",
                style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            PautaTextField(
                label = "Nome da disciplina",
                value = state.name,
                onValueChange = viewModel::onNameChange,
                placeholder = "Ex.: Direito Civil II",
                errorMessage = state.nameError,
                imeAction = ImeAction.Next,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            PautaTextField(
                label = "Semestre",
                value = state.termCode,
                onValueChange = viewModel::onTermCodeChange,
                placeholder = "Ex.: 2027.1",
                errorMessage = state.termError,
                imeAction = ImeAction.Next,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            PautaTextField(
                label = "Carga horária em horas (opcional)",
                value = state.workloadRaw,
                onValueChange = viewModel::onWorkloadChange,
                placeholder = "Ex.: 60",
                errorMessage = state.workloadError,
                supportingText = "Usada para calcular o limite de faltas (25% da carga horária).",
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
                onImeAction = { viewModel.save(onCourseCreated) },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            Text(
                text = "Horários, professor e avaliações podem ser adicionados depois.",
                style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
            )
            state.generalError?.let { msg ->
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Text(
                    text = msg,
                    style = PautaTextStyles.Label14.copy(color = colors.feedbackError),
                )
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
        }
        PautaPrimaryButton(
            text = "Adicionar disciplina",
            onClick = { viewModel.save(onCourseCreated) },
            isLoading = state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                .padding(vertical = PautaDimens.Space16),
        )
    }
}
