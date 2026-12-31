package app.pauta.ui.preferences

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.R
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.PautaDetailHeader
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaSecondaryButton
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.motion.PautaReadingTrack
import app.pauta.ui.motion.PautaSuccessCheck
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme
import java.time.LocalDate

/**
 * Backup e restauração local via SAF (pranchas 11, 12, 14, 16 e 18).
 */
@Composable
fun BackupRoute(
    viewModel: PreferencesViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = PautaTheme.colors

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.inspectBackup(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .navigationBarsPadding(),
    ) {
        PautaDetailHeader(contextLabel = "Preferências", onBack = onBack)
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
                text = "Backup e\nrestauração",
                style = PautaTextStyles.TitleDetail40.copy(color = colors.textPrimary),
            )
            Text(
                text = "Seus dados ficam exclusivamente neste dispositivo.",
                style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
            )

            when (val backup = state.backupState) {
                BackupOperationState.Working -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PautaDimens.Radius28))
                            .background(colors.surfaceElevated)
                            .padding(PautaDimens.Space32),
                    ) {
                        // Cena 18A · Percurso (1100 ms cíclico, trecho 34%, sem simular porcentagem)
                        PautaReadingTrack(active = true)
                        Spacer(modifier = Modifier.height(PautaDimens.Space16))
                        Text(
                            text = "Processando backup local…",
                            style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                        )
                    }
                }

                is BackupOperationState.ReadyToRestore -> {
                    var createSafety by remember(backup.prepared.token) { mutableStateOf(true) }
                    val preview = backup.prepared.preview
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PautaDimens.Radius28))
                            .background(colors.surfaceElevated)
                            .padding(PautaDimens.Space24),
                    ) {
                        Text(
                            text = "Confira a cópia selecionada",
                            style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space12))
                        Text(
                            text = preview.fileName,
                            style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                        )
                        Text(
                            text = PautaFormatters.formatBackupTimestamp(preview.createdAt),
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                        Text(
                            text = "${preview.termCount} semestre(s) · ${preview.courseCount} disciplina(s) · ${preview.eventCount} evento(s)",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space16))
                        Text(
                            text = "Seus dados atuais serão substituídos.",
                            style = PautaTextStyles.Label14.copy(color = colors.feedbackError),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space12))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Checkbox(checked = createSafety, onCheckedChange = { createSafety = it })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Criar backup dos dados atuais",
                                    style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
                                )
                                Text(
                                    text = "Recomendado para recuperar os dados se necessário.",
                                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(PautaDimens.Space24))
                        PautaPrimaryButton(
                            text = "Restaurar dados",
                            onClick = { viewModel.confirmRestore(backup.prepared.token, createSafety) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space8))
                        PautaTextButton(
                            text = "Cancelar",
                            onClick = { viewModel.cancelPendingRestore(backup.prepared.token) },
                            color = colors.textPrimary,
                            fullWidth = true,
                        )
                    }
                }

                is BackupOperationState.ExportSuccess -> {
                    StatusCard(
                        iconRes = R.drawable.ic_check_circle,
                        animateSuccess = true,
                        title = "Backup salvo",
                        message = backup.message,
                        tint = colors.actionAccent,
                        actionLabel = "Concluir",
                        onAction = viewModel::clearBackupMessage,
                    )
                }

                is BackupOperationState.RestoreSuccess -> {
                    StatusCard(
                        iconRes = R.drawable.ic_check_circle,
                        animateSuccess = true,
                        title = "Dados restaurados",
                        message = backup.message,
                        tint = colors.actionAccent,
                        actionLabel = "Voltar às preferências",
                        onAction = {
                            viewModel.clearBackupMessage()
                            onBack()
                        },
                    )
                }

                is BackupOperationState.Failure -> {
                    StatusCard(
                        iconRes = R.drawable.ic_error,
                        title = "Não foi possível concluir",
                        message = backup.message,
                        tint = colors.feedbackError,
                        actionLabel = "Tentar novamente",
                        onAction = viewModel::clearBackupMessage,
                    )
                }

                BackupOperationState.Idle -> {
                    val lastBackupText = state.preferences.lastBackupAt?.let {
                        PautaFormatters.formatBackupTimestamp(it)
                    } ?: "Ainda não há um backup criado."

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PautaDimens.Radius28))
                            .background(colors.surfaceElevated)
                            .padding(PautaDimens.Space24),
                    ) {
                        Text(
                            text = "Último backup",
                            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = lastBackupText,
                            style = PautaTextStyles.Body16.copy(color = colors.textPrimary),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PautaDimens.Radius28))
                            .background(colors.surfaceElevated)
                            .padding(PautaDimens.Space24),
                    ) {
                        Text(
                            text = "Criar cópia",
                            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space8))
                        Text(
                            text = "Salve disciplinas, notas, faltas, avaliações e preferências em um arquivo JSON versionado.",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space16))
                        PautaPrimaryButton(
                            text = "Criar backup",
                            onClick = {
                                val suggested = "pauta-backup-${LocalDate.now()}.json"
                                createBackupLauncher.launch(suggested)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PautaDimens.Radius28))
                            .background(colors.surfaceElevated)
                            .padding(PautaDimens.Space24),
                    ) {
                        Text(
                            text = "Restaurar",
                            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space8))
                        Text(
                            text = "Selecione uma cópia existente. Você poderá conferir o conteúdo antes de substituir os dados.",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space16))
                        PautaSecondaryButton(
                            text = "Selecionar arquivo de backup",
                            onClick = {
                                openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    iconRes: Int,
    title: String,
    message: String,
    tint: androidx.compose.ui.graphics.Color,
    actionLabel: String,
    onAction: () -> Unit,
    animateSuccess: Boolean = false,
) {
    val colors = PautaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius28))
            .background(colors.surfaceElevated)
            .padding(PautaDimens.Space24),
    ) {
        if (animateSuccess) {
            // Cena 19A · Traço (260 ms revelação esquerda → direita + háptico Confirm único)
            PautaSuccessCheck(tint = tint, size = 32.dp, playKey = title)
        } else {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Text(
            text = title,
            style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        Text(
            text = message,
            style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space24))
        PautaPrimaryButton(
            text = actionLabel,
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
