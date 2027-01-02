package app.pauta.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.R
import app.pauta.domain.model.ThemeMode
import app.pauta.ui.components.PautaDetailHeader
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

/**
 * Tela de Preferências conforme prancha 11 (`Sistema/Claro/Escuro`, sugestões,
 * cadastro manual, backup e restauração).
 */
@Composable
fun PreferencesRoute(
    viewModel: PreferencesViewModel,
    onBack: () -> Unit,
    onAddCourse: () -> Unit,
    onOpenImport: () -> Unit,
    onCloseSemester: () -> Unit,
    onOpenBackup: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = PautaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .navigationBarsPadding(),
    ) {
        PautaDetailHeader(contextLabel = "pauta", onBack = onBack)
        Column(
            verticalArrangement = Arrangement.spacedBy(PautaDimens.Space24),
            modifier = Modifier
                .weight(1f)
                .clipToBounds()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                .padding(bottom = PautaDimens.Space32),
        ) {
            Text(
                text = "Preferências",
                style = PautaTextStyles.TitleDetail40.copy(color = colors.textPrimary),
            )

            // Aparência
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PautaDimens.Radius28))
                    .background(colors.surfaceElevated)
                    .padding(PautaDimens.Space24),
            ) {
                Text(
                    text = "Aparência",
                    style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space16))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val isSelected = state.preferences.themeMode == mode
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = PautaDimens.TouchTarget)
                                .clip(RoundedCornerShape(PautaDimens.Radius16))
                                .background(if (isSelected) colors.actionPrimary else colors.surfaceBackground)
                                .semantics { selected = isSelected }
                                .clickable(role = Role.RadioButton) { viewModel.setThemeMode(mode) },
                        ) {
                            Text(
                                text = mode.label,
                                style = PautaTextStyles.Label14.copy(
                                    color = if (isSelected) colors.actionOnPrimary else colors.textPrimary,
                                ),
                            )
                        }
                    }
                }
            }

            // Estudos
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PautaDimens.Radius28))
                    .background(colors.surfaceElevated)
                    .padding(PautaDimens.Space24),
            ) {
                Text(
                    text = "Estudos",
                    style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sugestões de estudo",
                            style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                        )
                        Text(
                            text = "Apenas quando relevantes.",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                    }
                    Switch(
                        checked = state.preferences.studySuggestionsEnabled,
                        onCheckedChange = viewModel::setStudySuggestionsEnabled,
                    )
                }
            }

            // Dados
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PautaDimens.Radius28))
                    .background(colors.surfaceElevated)
                    .padding(PautaDimens.Space24),
            ) {
                Text(
                    text = "Dados",
                    style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                PreferenceActionRow(
                    iconRes = R.drawable.ic_add,
                    title = "Cadastro manual",
                    subtitle = "Adicionar disciplinas",
                    onClick = onAddCourse,
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.borderSubtle),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                PreferenceActionRow(
                    iconRes = R.drawable.ic_courses,
                    title = "Importar documento",
                    subtitle = "Histórico ou atestado do SIGAA (PDF)",
                    onClick = onOpenImport,
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.borderSubtle),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                PreferenceActionRow(
                    iconRes = R.drawable.ic_history,
                    title = "Encerrar semestre",
                    subtitle = "Consolidar notas e abrir próximo período",
                    onClick = onCloseSemester,
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.borderSubtle),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                PreferenceActionRow(
                    iconRes = R.drawable.ic_backup,
                    title = "Backup e restauração",
                    subtitle = "Arquivos locais no dispositivo",
                    onClick = onOpenBackup,
                )
            }

            Text(
                text = "pauta · 2.0",
                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = PautaDimens.Space4),
            )
        }
    }
}

@Composable
private fun PreferenceActionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = PautaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(PautaDimens.Radius16))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = PautaDimens.Space4),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
            )
            Text(
                text = subtitle,
                style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(22.dp),
        )
    }
}
