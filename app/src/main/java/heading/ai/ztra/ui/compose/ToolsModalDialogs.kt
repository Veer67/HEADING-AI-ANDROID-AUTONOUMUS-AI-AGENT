package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.util.MathEvaluator
import heading.ai.ztra.util.PdfInspectResult

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalculatorDialog(
    onSendResultToChat: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var expression by remember { mutableStateOf("") }
    var evaluatedText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = {
            Text(
                text = "Local Math Calculator",
                color = HeadingColors.CyanBright,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calculator_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = expression,
                    onValueChange = {
                        expression = it
                        errorText = null
                    },
                    label = { Text("Expression (e.g. (14+6)*2.5)", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_expression_input")
                )

                val quickKeys = listOf("7", "8", "9", "/", "4", "5", "6", "*", "1", "2", "3", "-", "0", ".", "(", ")", "+", "^", "sqrt(")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickKeys.forEach { key ->
                        OutlinedButton(
                            onClick = { expression += key },
                            border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                        ) {
                            Text(key, color = HeadingColors.TextPrimary, fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            expression = ""
                            evaluatedText = null
                            errorText = null
                        },
                        border = BorderStroke(1.dp, HeadingColors.NeonRed),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                    ) {
                        Text("C", color = HeadingColors.NeonRed, fontSize = 12.sp)
                    }
                }

                if (evaluatedText != null) {
                    Surface(
                        color = HeadingColors.DeepNavy,
                        border = BorderStroke(1.dp, HeadingColors.NeonGreen),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "= $evaluatedText",
                            color = HeadingColors.NeonGreen,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(10.dp)
                                .testTag("calc_result_text")
                        )
                    }
                }
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        color = HeadingColors.NeonRed,
                        fontSize = 12.sp,
                        modifier = Modifier.testTag("calc_error_text")
                    )
                }

                Button(
                    onClick = {
                        MathEvaluator.evaluate(expression)
                            .onSuccess { res ->
                                evaluatedText = res
                                errorText = null
                            }
                            .onFailure { err ->
                                evaluatedText = null
                                errorText = err.message ?: "Invalid math expression"
                            }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("calc_evaluate_btn")
                ) {
                    Text("Evaluate", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            if (evaluatedText != null) {
                TextButton(
                    onClick = {
                        onSendResultToChat("Explain or extend calculation: $expression = $evaluatedText")
                        onDismiss()
                    }
                ) {
                    Text("Ask in Chat", color = HeadingColors.CyanBright)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("calc_close_btn")) {
                Text("Close", color = HeadingColors.TextMuted)
            }
        }
    )
}

@Composable
fun PdfInspectorDialog(
    pdfResult: PdfInspectResult,
    onSummarizeInChat: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = {
            Text(
                text = "PDF Inspector",
                color = HeadingColors.CyanBright,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pdf_inspector_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = pdfResult.displayName,
                    color = HeadingColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    color = HeadingColors.DeepNavy,
                    border = BorderStroke(1.dp, if (pdfResult.pageCount > 0) HeadingColors.BorderCyanBright else HeadingColors.TelemetryGold),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${pdfResult.previewSummary}\nDimension: ${pdfResult.firstPageDimension} • Size: ${pdfResult.sizeKb} KB",
                        color = HeadingColors.TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSummarizeInChat("Review PDF '${pdfResult.displayName}' (${pdfResult.pageCount} pages, ${pdfResult.sizeKb} KB): ")
                    onDismiss()
                },
                modifier = Modifier.testTag("pdf_send_to_chat_btn")
            ) {
                Text("Attach to Chat", color = HeadingColors.CyanGlow)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("pdf_close_btn")) {
                Text("Close", color = HeadingColors.TextMuted)
            }
        }
    )
}
