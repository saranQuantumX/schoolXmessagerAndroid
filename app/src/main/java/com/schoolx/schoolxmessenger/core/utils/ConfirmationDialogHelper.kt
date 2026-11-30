package com.schoolx.schoolxmessenger.core.utils

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color

/**
 * Global Enterprise Confirmation Dialog Standard (1:1 Parity with iOS ConfirmationHelper):
 * Every Post, Send, Create, Submit, Update, Cancel, or Delete action across all modules
 * MUST prompt the user ("Are you sure you want to ...?") before executing the mutation.
 */
object ConfirmationDialogHelper {

    fun confirmAction(
        context: Context,
        title: String,
        message: String,
        confirmText: String = "Confirm",
        cancelText: String = "Cancel",
        isDestructive: Boolean = false,
        onConfirm: () -> Unit
    ) {
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(confirmText) { _, _ ->
                onConfirm()
            }
            .setNegativeButton(cancelText, null)
            .create()

        dialog.setOnShowListener {
            if (isDestructive) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(Color.parseColor("#DC2626"))
            }
        }
        dialog.show()
    }
}

