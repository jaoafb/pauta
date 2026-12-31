package app.pauta.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.pauta.ui.motion.LocalPautaMotionPolicy
import app.pauta.ui.motion.PautaHapticKind
import app.pauta.ui.motion.PautaMotionMath
import app.pauta.ui.motion.PautaMotionTokens
import app.pauta.ui.motion.pautaMotionClock
import app.pauta.ui.motion.rememberPautaHaptics
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

/**
 * Campo de formulário conforme prancha 08/13 e **Cena 20A · Orientar** (`180 ms`, `[0.2, 0, 0, 1]`):
 * - Mensagem de erro surge `5 dp` abaixo da origem com fade.
 * - Borda anima suavemente para `feedbackError`.
 * - Valor digitado é integralmente preservado.
 * - Háptico `Error` dispara uma única vez na entrada em erro.
 */
@Composable
fun PautaTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    errorMessage: String? = null,
    supportingText: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = PautaTheme.colors
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    val haptic = rememberPautaHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val hasError = !errorMessage.isNullOrBlank()

    val targetBorderColor = when {
        hasError -> colors.feedbackError
        focused -> colors.actionAccent
        else -> colors.borderControl
    }
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(
            durationMillis = policyState.value.effectiveDuration(PautaMotionTokens.S20_INVALID_GRADE_MS),
            easing = PautaMotionTokens.EmphasizedDecelerate,
        ),
        label = "pauta.field.border",
    )
    val borderWidth = if (focused || hasError) 2.dp else 1.2.dp

    var errorProgress by remember { mutableFloatStateOf(if (hasError) 1f else 0f) }
    LaunchedEffect(hasError, errorMessage) {
        if (hasError) {
            haptic(PautaHapticKind.Error)
            if (policyState.value.reduced) {
                errorProgress = 1f
            } else {
                pautaMotionClock(PautaMotionTokens.S20_INVALID_GRADE_MS, { policyState.value }) { t ->
                    errorProgress = PautaMotionMath.trackProgress(
                        t,
                        0,
                        PautaMotionTokens.S20_INVALID_GRADE_MS,
                        PautaMotionTokens.EmphasizedDecelerate,
                    )
                }
            }
        } else {
            errorProgress = 0f
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                if (hasError) error(errorMessage!!)
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = PautaDimens.FieldHeight)
                .clip(RoundedCornerShape(PautaDimens.Radius18))
                .background(colors.surfaceElevated)
                .border(BorderStroke(borderWidth, borderColor), RoundedCornerShape(PautaDimens.Radius18))
                .padding(horizontal = PautaDimens.Space16, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = PautaTextStyles.Caption13.copy(
                    color = if (hasError) colors.feedbackError else colors.textSecondary,
                ),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = PautaTextStyles.Body16.copy(
                                color = colors.textSecondary.copy(alpha = 0.7f),
                            ),
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        enabled = enabled,
                        singleLine = singleLine,
                        interactionSource = interactionSource,
                        textStyle = PautaTextStyles.Body16.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.actionAccent),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = keyboardType,
                            imeAction = imeAction,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { onImeAction() },
                            onNext = { onImeAction() },
                            onGo = { onImeAction() },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (trailing != null) {
                    trailing()
                }
            }
        }
        val helper = errorMessage ?: supportingText
        if (!helper.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = helper,
                style = PautaTextStyles.Caption13.copy(
                    color = if (hasError) colors.feedbackError else colors.textSecondary,
                ),
                modifier = Modifier
                    .padding(horizontal = PautaDimens.Space8)
                    .graphicsLayer {
                        if (hasError) {
                            alpha = errorProgress
                            translationY = PautaMotionMath.lerp(
                                PautaMotionTokens.ErrorMessageShiftY.toPx(),
                                0f,
                                errorProgress,
                            )
                        }
                    },
            )
        }
    }
}
