package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.R
import com.example.SvitloApplication
import com.example.ui.ToeAddressActivity

/** Tells where the Ternopil schedule comes from and opens the official site to pick an address. */
@Composable
fun ToeAddressCard(queueId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = (context.applicationContext as SvitloApplication).repository
    var address by remember(queueId) { mutableStateOf(repository.officialToeAddress(queueId)) }
    LifecycleResumeEffect(queueId) {
        address = repository.officialToeAddress(queueId)
        onPauseOrDispose { }
    }
    val pickAddress = { context.startActivity(Intent(context, ToeAddressActivity::class.java)) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val saved = address
            Text(
                text = if (saved == null) {
                    stringResource(R.string.toe_banner_unofficial)
                } else {
                    stringResource(R.string.toe_banner_official, saved)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (saved == null) {
                Button(onClick = pickAddress) { Text(stringResource(R.string.toe_action_pick)) }
            } else {
                OutlinedButton(onClick = pickAddress) { Text(stringResource(R.string.toe_action_change)) }
            }
        }
    }
}
