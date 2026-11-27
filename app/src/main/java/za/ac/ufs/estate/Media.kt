package za.ac.ufs.estate

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder

/** Shows a picture from the website (works for JPG/PNG/WEBP and the SVG illustrations). */
@Composable
fun RemoteImage(path: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val ctx = LocalContext.current
    val loader = remember { ImageLoader.Builder(ctx).components { add(SvgDecoder.Factory()) }.crossfade(true).build() }
    AsyncImage(model = Session.absoluteUrl(path), imageLoader = loader, contentDescription = null, modifier = modifier, contentScale = contentScale)
}

class PickedImage(val bytes: ByteArray, val mime: String, val name: String)

/** Returns a function that opens the phone's photo picker; the chosen picture (max 5 MB) is passed to [onPicked]. */
@Composable
fun rememberImagePicker(onPicked: (PickedImage) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null) toast(ctx, "Could not read that picture.")
                else if (bytes.size > 5 * 1024 * 1024) toast(ctx, "The photo must be smaller than 5 MB.")
                else {
                    val mime = ctx.contentResolver.getType(uri) ?: "image/jpeg"
                    val ext = when {
                        mime.contains("png") -> "png"
                        mime.contains("webp") -> "webp"
                        else -> "jpg"
                    }
                    onPicked(PickedImage(bytes, mime, "photo.$ext"))
                }
            } catch (e: Exception) {
                toast(ctx, "Could not read that picture.")
            }
        }
    }
    return { launcher.launch("image/*") }
}
