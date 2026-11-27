package com.drmusic.player.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.drmusic.player.R
import com.drmusic.player.data.prefs.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class Profile(val name: String = "", val avatar: String = "")

fun avatarIndex(avatar: String): Int? = avatar.removePrefix("a:").takeIf { avatar.startsWith("a:") }?.toIntOrNull()

fun profilePhotoFile(context: Context) = File(context.filesDir, "profile_photo.jpg")

@HiltViewModel
class ProfileViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) : ViewModel() {
    val profile: StateFlow<Profile> = settings.settings.map { Profile(it.userName, it.avatar) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Profile())

    fun setAvatar(a: String) = viewModelScope.launch { settings.setAvatar(a) }
    fun setName(n: String) = viewModelScope.launch { settings.setUserName(n) }

    /** Copia la foto elegida, recortada al centro y reducida a 512 px, como foto de perfil. */
    fun setPhoto(uri: Uri) = viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching false
                val side = minOf(src.width, src.height)
                val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
                val scaled = if (side > 512) Bitmap.createScaledBitmap(square, 512, 512, true) else square
                profilePhotoFile(context).outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                true
            }.getOrDefault(false)
        }
        // Se guarda con la hora para que la imagen se refresque al cambiar la foto
        if (ok) settings.setAvatar("photo:" + System.currentTimeMillis())
    }
}

/** Imagen de perfil redonda: avatar dibujado, foto propia o la inicial del nombre. */
@Composable
fun ProfileAvatar(profile: Profile, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val idx = avatarIndex(profile.avatar)
    Box(modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
        when {
            idx != null -> Canvas(Modifier.fillMaxSize()) { drawAvatar(idx) }
            profile.avatar.startsWith("photo") -> AsyncImage(
                model = ImageRequest.Builder(context).data(profilePhotoFile(context))
                    .memoryCacheKey(profile.avatar).diskCacheKey(profile.avatar).build(),
                contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
            else -> Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = .25f)),
                contentAlignment = Alignment.Center,
            ) {
                val initial = profile.name.trim().firstOrNull()?.uppercaseChar()
                if (initial != null) Text(initial.toString(), fontWeight = FontWeight.Black, fontSize = (size.value * .42f).sp, color = MaterialTheme.colorScheme.primary)
                else Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size * .6f))
            }
        }
    }
}

/** Grilla de los 11 avatares + botón para usar una foto de la galería. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvatarGrid(selected: String, onPick: (String) -> Unit, onPhoto: (Uri) -> Unit, itemSize: Dp = 64.dp) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(onPhoto) }
    val ring = MaterialTheme.colorScheme.primary
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AVATAR_NAMES.indices.forEach { i ->
            val key = "a:$i"
            Canvas(
                Modifier.size(itemSize).clip(CircleShape)
                    .then(if (selected == key) Modifier.border(3.dp, ring, CircleShape) else Modifier)
                    .clickable { onPick(key) },
            ) { drawAvatar(i) }
        }
    }
    Spacer(Modifier.height(12.dp))
    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
        Icon(Icons.Rounded.Image, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.profile_use_photo))
    }
}

/** Hoja para cambiar la imagen de perfil (desde la pantalla principal o Ajustes). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvatarPickerSheet(onDismiss: () -> Unit, vm: ProfileViewModel = hiltViewModel()) {
    val profile by vm.profile.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Text(stringResource(R.string.profile_picture), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            AvatarGrid(profile.avatar, onPick = { vm.setAvatar(it); onDismiss() }, onPhoto = { vm.setPhoto(it); onDismiss() })
        }
    }
}

/** Primera vez: nombre + imagen de perfil. Se puede saltear. */
@Composable
fun ProfileSetupDialog(onDone: () -> Unit, vm: ProfileViewModel = hiltViewModel()) {
    var name by remember { mutableStateOf("") }
    val profile by vm.profile.collectAsStateWithLifecycle()
    var avatar by remember { mutableStateOf("a:0") }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.name_prompt_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ProfileAvatar(Profile(name, if (profile.avatar.startsWith("photo")) profile.avatar else avatar), 88.dp)
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.name_prompt_body), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(30) }, singleLine = true,
                    label = { Text(stringResource(R.string.name_prompt_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.profile_choose), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                AvatarGrid(
                    selected = if (profile.avatar.startsWith("photo")) profile.avatar else avatar,
                    onPick = { avatar = it; if (profile.avatar.startsWith("photo")) vm.setAvatar(it) },
                    onPhoto = { vm.setPhoto(it) },
                    itemSize = 48.dp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    if (!profile.avatar.startsWith("photo")) vm.setAvatar(avatar)
                    vm.setName(name) // también marca que ya no hay que preguntar
                    onDone()
                }
            }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = { vm.setName(""); onDone() }) { Text(stringResource(R.string.name_prompt_skip)) }
        },
    )
}

