package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.ToeAddress
import com.example.data.remote.ToeAddressBook
import com.example.ui.ToeAddressActivity

/** Saved addresses of the official Ternopiloblenergo site: tap to switch, or add up to three. */
@Composable
fun ToeAddressCard(
    book: ToeAddressBook,
    queueId: String,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pickAddress = { context.startActivity(Intent(context, ToeAddressActivity::class.java)) }
    var removing by remember { mutableStateOf<ToeAddress?>(null) }
    // The user can also tap a queue number, which leaves the saved address
    val shown = book.active?.takeIf { it.queueId == queueId }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (book.items.isEmpty()) {
                Text(stringResource(R.string.toe_banner_unofficial), style = MaterialTheme.typography.bodySmall)
                Button(onClick = pickAddress) { Text(stringResource(R.string.toe_action_pick)) }
                return@Column
            }
            Text(
                stringResource(R.string.toe_list_title, book.items.size, ToeAddressBook.MAX_ADDRESSES),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = if (shown != null) {
                    stringResource(R.string.toe_list_hint)
                } else {
                    stringResource(R.string.toe_other_queue, queueId)
                },
                style = MaterialTheme.typography.bodySmall
            )
            book.items.forEach { item ->
                AddressRow(
                    item = item,
                    selected = item == shown,
                    onSelect = { onSelect(item.address) },
                    onRemove = { removing = item }
                )
            }
            if (!book.isFull) {
                OutlinedButton(onClick = pickAddress) { Text(stringResource(R.string.toe_action_add)) }
            }
        }
    }

    removing?.let { item ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.toe_remove_question)) },
            text = { Text(item.shortName) },
            confirmButton = {
                TextButton(onClick = { removing = null; onRemove(item.address) }) {
                    Text(stringResource(R.string.toe_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) { Text(stringResource(android.R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun AddressRow(item: ToeAddress, selected: Boolean, onSelect: () -> Unit, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                .padding(vertical = 8.dp)
        ) {
            RadioButton(selected = selected, onClick = null)
            Column {
                Text(item.shortName, style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.toe_address_queue, item.queueId),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.toe_action_remove, item.shortName))
        }
    }
}
