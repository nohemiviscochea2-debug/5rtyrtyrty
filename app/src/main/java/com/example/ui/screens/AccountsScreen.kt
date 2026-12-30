package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AccountEntity
import com.example.data.model.OfflineUuidGenerator
import com.example.ui.components.AccountAvatar
import com.example.ui.components.KubeCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.TextSecondary

@Composable
fun AccountsScreen(
    accounts: List<AccountEntity>,
    activeAccountId: Long,
    onSelectAccount: (Long) -> Unit,
    onCreateAccount: (String, String?) -> String?,
    onUpdateAccount: (AccountEntity, String, String?) -> String?,
    onDuplicateAccount: (AccountEntity) -> Unit,
    onDeleteAccount: (AccountEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AccountEntity?>(null) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = stringResource(R.string.nav_accounts),
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = "Cuentas locales offline · UUID v3 determinista compatible con Java",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            if (accounts.isEmpty()) {
                item {
                    KubeCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(stringResource(R.string.empty_accounts_title), style = MaterialTheme.typography.titleLarge)
                            Text(
                                stringResource(R.string.empty_accounts_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(accounts, key = { it.id }) { acc ->
                    val isActive = acc.id == activeAccountId
                    KubeCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = if (isActive) EmeraldPrimary.copy(alpha = 0.7f) else ObsidianBorder
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AccountAvatar(avatarUri = acc.avatarUri, size = 48.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = acc.username,
                                            style = MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isActive) {
                                            StatusBadge(
                                                label = stringResource(R.string.active_badge),
                                                accent = EmeraldPrimary,
                                                container = EmeraldContainer
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    StatusBadge(
                                        label = stringResource(R.string.offline_badge),
                                        accent = CyanSecondary,
                                        container = CyanContainer
                                    )
                                }
                                IconButton(
                                    onClick = { onSelectAccount(acc.id) },
                                    modifier = Modifier.testTag("select_account_${acc.id}")
                                ) {
                                    Icon(
                                        if (isActive) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = "Activar cuenta",
                                        tint = if (isActive) EmeraldPrimary else TextSecondary
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "UUID: ${acc.uuidOffline}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { clipboard.setText(AnnotatedString(acc.uuidOffline)) }) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = "Copiar UUID",
                                        modifier = Modifier.size(18.dp),
                                        tint = TextSecondary
                                    )
                                }
                                IconButton(onClick = { onDuplicateAccount(acc) }) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.action_duplicate),
                                        modifier = Modifier.size(18.dp),
                                        tint = TextSecondary
                                    )
                                }
                                IconButton(onClick = { editing = acc }) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.action_edit),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { onDeleteAccount(acc) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            containerColor = EmeraldPrimary,
            contentColor = OnEmerald,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("create_account_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Crear cuenta local")
        }
    }

    if (showCreate) {
        AccountFormDialog(
            title = "Nueva cuenta local",
            initialUsername = "",
            initialAvatarUri = null,
            onDismiss = { showCreate = false },
            onSave = { name, uri ->
                val err = onCreateAccount(name, uri)
                if (err == null) showCreate = false
                err
            }
        )
    }

    editing?.let { acc ->
        AccountFormDialog(
            title = "Editar cuenta local",
            initialUsername = acc.username,
            initialAvatarUri = acc.avatarUri,
            onDismiss = { editing = null },
            onSave = { name, uri ->
                val err = onUpdateAccount(acc, name, uri)
                if (err == null) editing = null
                err
            }
        )
    }
}

@Composable
private fun AccountFormDialog(
    title: String,
    initialUsername: String,
    initialAvatarUri: String?,
    onDismiss: () -> Unit,
    onSave: (String, String?) -> String?
) {
    var username by remember { mutableStateOf(initialUsername) }
    var avatarUri by remember { mutableStateOf(initialAvatarUri) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Android Photo Picker (cero permisos de almacenamiento)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) avatarUri = uri.toString()
    }

    val previewUuid = remember(username) {
        val clean = username.trim()
        if (OfflineUuidGenerator.isValidUsername(clean)) OfflineUuidGenerator.generate(clean)
        else "—"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text(title, style = MaterialTheme.typography.headlineMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccountAvatar(avatarUri = avatarUri, size = 56.dp)
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_pick_skin))
                    }
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it
                        errorMsg = null
                    },
                    label = { Text("Usuario (3–16 caracteres)") },
                    isError = errorMsg != null,
                    supportingText = {
                        Text(errorMsg ?: "Solo letras, números y guion bajo (_).")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_username_input")
                )

                Text(
                    text = "UUID v3 offline:\n$previewUuid",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { errorMsg = onSave(username, avatarUri) },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmerald),
                modifier = Modifier.testTag("save_account_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
