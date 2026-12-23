package com.mitra.assistant.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mitra.assistant.data.PendingConfirmation
import com.mitra.assistant.ui.theme.MitraColors

@Composable
fun SafetyConfirmationDialog(
    confirmation: PendingConfirmation,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDeny,
        containerColor = MitraColors.SurfaceElevated,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = "Safety confirmation",
                tint = MitraColors.Amber
            )
        },
        title = {
            Text(
                text = confirmation.title,
                color = MitraColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    text = confirmation.description,
                    color = MitraColors.TextPrimary,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Mitra always asks before performing sensitive actions.",
                    color = MitraColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onApprove,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MitraColors.Amber,
                    contentColor = Color.Black
                )
            ) {
                Text(confirmation.actionLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDeny) {
                Text("Cancel", color = MitraColors.TextPrimary)
            }
        }
    )
}
