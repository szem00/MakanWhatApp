package com.budgetapp.voiceexpense.ui.update

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.budgetapp.voiceexpense.R
import com.budgetapp.voiceexpense.update.Download
import com.budgetapp.voiceexpense.update.UpdateState
import com.budgetapp.voiceexpense.update.Updater

/** What Settings says about updates. [updater] is null in builds that can't update themselves. */
@Composable
fun UpdateSection(version: String, updater: Updater?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.app_updates), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.app_version, version), style = MaterialTheme.typography.bodyMedium)
        if (updater == null) {
            Detail(stringResource(R.string.update_debug_build))
            return@Column
        }
        val state by updater.state.collectAsStateWithLifecycle()
        when (val current = state) {
            is UpdateState.Found -> UpdateCard(current, updater::update)
            else -> {
                statusText(current)?.let { Detail(it) }
                OutlinedButton(
                    onClick = updater::check,
                    enabled = current != UpdateState.Checking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.check_for_updates))
                }
            }
        }
    }
}

@Composable
private fun statusText(state: UpdateState): String? = when (state) {
    UpdateState.Checking -> stringResource(R.string.update_checking)
    UpdateState.UpToDate -> stringResource(R.string.update_none)
    UpdateState.CheckFailed -> stringResource(R.string.update_check_failed)
    UpdateState.NotChecked, is UpdateState.Found -> null
}

/** Offers a new version, then follows it through downloading and installing. */
@Composable
fun UpdateCard(found: UpdateState.Found, onUpdate: () -> Unit, modifier: Modifier = Modifier) {
    val download = found.download
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.update_available, found.release.version),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = when (download) {
                        Download.NotStarted -> stringResource(
                            R.string.update_size,
                            Formatter.formatShortFileSize(LocalContext.current, found.release.sizeBytes),
                        )
                        is Download.Running -> stringResource(R.string.update_downloading, download.percent)
                        Download.Failed -> stringResource(R.string.update_download_failed)
                        Download.Done -> stringResource(R.string.update_downloaded)
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                if (download is Download.Running) {
                    LinearProgressIndicator(
                        progress = { download.percent / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
            if (download !is Download.Running) {
                Button(onClick = onUpdate) {
                    Text(
                        stringResource(
                            when (download) {
                                Download.Done -> R.string.update_install
                                Download.Failed -> R.string.try_again
                                else -> R.string.update_now
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun Detail(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
