package app.pauta.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.pauta.R
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

/**
 * Sheet modal reutilizável (alça + botão fechar 48 dp + scroll e imePadding
 * para o teclado nunca cobrir ações de formulário).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PautaModalSheet(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = PautaTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceBackground,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = PautaDimens.Radius32, topEnd = PautaDimens.Radius32),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = colors.borderControl.copy(alpha = 0.6f))
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                .padding(bottom = PautaDimens.Space24),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = PautaTextStyles.TitleSection28.copy(color = colors.textPrimary),
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                    }
                }
                PautaIconButton(
                    iconRes = R.drawable.ic_close,
                    contentDescription = "Fechar",
                    onClick = onDismiss,
                )
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            content()
        }
    }
}

@Composable
fun PautaConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirmar",
    dismissLabel: String = "Cancelar",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = colors.surfaceBackground,
            shape = RoundedCornerShape(PautaDimens.Radius28),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(PautaDimens.Space24)) {
                Text(
                    text = title,
                    style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Text(
                    text = message,
                    style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space24))
                PautaPrimaryButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    containerColor = if (isDestructive) colors.feedbackError else colors.actionPrimary,
                    contentColor = if (isDestructive) colors.surfaceBackground else colors.actionOnPrimary,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
                PautaTextButton(
                    text = dismissLabel,
                    onClick = onDismiss,
                    color = colors.textPrimary,
                    fullWidth = true,
                )
            }
        }
    }
}

@Composable
fun PautaSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        Snackbar(
            snackbarData = data,
            containerColor = colors.navBackground,
            contentColor = colors.navContent,
            actionColor = colors.navSelection,
            shape = RoundedCornerShape(PautaDimens.Radius20),
            modifier = Modifier
                .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                .padding(bottom = PautaDimens.Space8),
        )
    }
}
