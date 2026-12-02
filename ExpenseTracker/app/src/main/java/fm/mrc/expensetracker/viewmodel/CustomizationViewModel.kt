package fm.mrc.expensetracker.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fm.mrc.expensetracker.domain.BackgroundPattern
import fm.mrc.expensetracker.domain.BackgroundStyle
import fm.mrc.expensetracker.domain.Customization
import fm.mrc.expensetracker.domain.StyledComponent
import fm.mrc.expensetracker.domain.customizationFromJson
import fm.mrc.expensetracker.domain.toJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val PREFS = "customization"
private const val KEY = "config"
private const val MAX_SIDE = 1280

/** Where picked background images are kept. Also excluded from cloud backup. */
fun backgroundFolder(context: Context) = File(context.filesDir, "backgrounds")

class CustomizationViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val folder = backgroundFolder(application)

    // Read at once, so the first frame already has the chosen theme and start screen.
    private val _state = MutableStateFlow(customizationFromJson(prefs.getString(KEY, null)))
    val state: StateFlow<Customization> = _state

    fun update(changed: Customization) {
        val before = images(_state.value)
        _state.value = changed
        prefs.edit().putString(KEY, changed.toJson()).apply()
        val unused = before - images(changed)
        unused.forEach { File(folder, it).delete() }
    }

    private fun images(config: Customization) =
        config.theme.components.values.mapNotNull { it.image }.toSet()

    /** Copies the picked image into the app, so it still shows after the picker's access ends. */
    fun pickImage(component: StyledComponent, uri: Uri, onFailed: () -> Unit) {
        viewModelScope.launch {
            val name = "${component.name}-${System.currentTimeMillis()}.jpg"
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    folder.mkdirs()
                    val bitmap = decode(uri)
                    File(folder, name).outputStream().use {
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it))
                    }
                }.onFailure { File(folder, name).delete() }.isSuccess
            }
            if (!saved) {
                onFailed()
                return@launch
            }
            val theme = _state.value.theme
            val style = theme.style(component).copy(
                background = BackgroundStyle.IMAGE,
                pattern = BackgroundPattern.PHOTO,
                image = name
            )
            update(_state.value.copy(theme = theme.with(component, style)))
        }
    }

    private fun decode(uri: Uri): Bitmap {
        val resolver = getApplication<Application>().contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Also turns photos the right way up.
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    decoder.setTargetSize(
                        maxOf(1, info.size.width * MAX_SIDE / longest),
                        maxOf(1, info.size.height * MAX_SIDE / longest)
                    )
                }
            }
        }
        // ponytail: Android 8.x ignores the photo's rotation tag; read EXIF if that matters.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options)!! }
    }
}
