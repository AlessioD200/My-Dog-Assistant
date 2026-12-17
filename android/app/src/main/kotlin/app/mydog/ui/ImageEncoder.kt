package app.mydog.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Verkleint een foto tot max. 1280 px en maakt er een base64-JPEG van voor de AI-server. */
object ImageEncoder {
  private const val MAX_SIDE = 1280

  suspend fun toJpegBase64(context: Context, uri: Uri): String =
    withContext(Dispatchers.Default) {
      val source = ImageDecoder.createSource(context.contentResolver, uri)
      val bitmap =
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          val width = info.size.width
          val height = info.size.height
          val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(width, height))
          decoder.setTargetSize((width * scale).toInt(), (height * scale).toInt())
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
      val bytes =
        ByteArrayOutputStream().use { out ->
          bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
          out.toByteArray()
        }
      Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
