package com.inam.workspace.photo_analyzer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.MethodChannel.MethodCallHandler
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.ByteArrayOutputStream

/** PhotoAnalyzerPlugin */
class PhotoAnalyzerPlugin : FlutterPlugin, MethodCallHandler {

    private lateinit var context: Context
    private lateinit var channel: MethodChannel

    // Detector options (FAST). Enable tracking if you later want stable IDs across bursts.
    private val realTimeOpts = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
        //.enableTracking()
        .build()

    private val firebaseFaceDetector = FaceDetection.getClient(realTimeOpts)

    override fun onAttachedToEngine(flutterPluginBinding: FlutterPlugin.FlutterPluginBinding) {
        context = flutterPluginBinding.applicationContext
        channel = MethodChannel(flutterPluginBinding.binaryMessenger, "photo_analyzer")
        channel.setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        if (call.method == "detectFaces") {
            val imageBytes = call.argument<ByteArray>("image")
            if (imageBytes == null) {
                result.error("ARGS", "image bytes missing", null)
                return
            }

            val file = listToFile(context, imageBytes)
            if (file == null) {
                result.error("IO", "Failed to write temp file", null)
                return
            }

            // Decode + apply EXIF orientation synchronously so coordinates align
            val bitmap = try {
                generateBitmap(file.absoluteFile)
            } catch (e: Exception) {
                result.error("DECODE", "Failed to decode/rotate image: ${e.message}", null)
                return
            }

            // Build InputImage with rotation=0 since we already rotated the bitmap upright
            val inputImage = InputImage.fromBitmap(bitmap, 0)

            facesDetection(inputImage) { faces ->
                if (faces.isEmpty()) {
                    result.success("empty")
                    return@facesDetection
                }

                // Sort faces as they appear left → right on the (upright) bitmap
                val ordered = faces.sortedLeftToRight()

                // Return List<ByteArray> in left→right order; index = position + 1
                val responseList = ordered.map { face ->
                    val subjectImage = cropToBBox(bitmap, face.boundingBox)
                    toByteArray(subjectImage)
                }

                result.success(responseList)
            }
        } else {
            result.notImplemented()
        }
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel.setMethodCallHandler(null)
    }

    /** Helper: sort faces by X (left), then Y (top) */
    private fun List<Face>.sortedLeftToRight(): List<Face> =
        this.sortedWith(compareBy<Face> { it.boundingBox.left }.thenBy { it.boundingBox.top })

    /** Convert bitmap to PNG byte array */
    private fun toByteArray(bitmap: Bitmap): ByteArray {
        val bos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bos)
        return bos.toByteArray()
    }

    /** Run detection; on failure return empty list to callback */
    private fun facesDetection(image: InputImage, callback: (List<Face>) -> Unit) {
        firebaseFaceDetector.process(image)
            .addOnSuccessListener { faces -> callback(faces) }
            .addOnFailureListener { _ -> callback(emptyList()) }
    }

    /** Safe crop with padding */
    private fun cropToBBox(image: Bitmap, bbox: Rect): Bitmap {
        val padding = 50

        val cropX = (bbox.left - padding).coerceAtLeast(0)
        val cropY = (bbox.top - padding).coerceAtLeast(0)

        val cropWidth = (bbox.width() + 2 * padding).coerceAtMost(image.width - cropX)
        val cropHeight = (bbox.height() + 2 * padding).coerceAtMost(image.height - cropY)

        val safeW = cropWidth.coerceAtLeast(1)
        val safeH = cropHeight.coerceAtLeast(1)

        return Bitmap.createBitmap(image, cropX, cropY, safeW, safeH)
    }

    /** Decode and apply EXIF orientation synchronously */
    private fun generateBitmap(photoFile: File): Bitmap {
        val original = BitmapFactory.decodeFile(photoFile.path)
            ?: throw IllegalArgumentException("Failed to decode image")

        val exif = try { ExifInterface(photoFile.path) } catch (_: IOException) { null }
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_UNDEFINED
        ) ?: ExifInterface.ORIENTATION_UNDEFINED

        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90  -> rotateBitmap(original, 90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> rotateBitmap(original, 180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> rotateBitmap(original, 270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> flipBitmap(original, horizontal = true)
            ExifInterface.ORIENTATION_FLIP_VERTICAL   -> flipBitmap(original, horizontal = false)
            else -> original
        }
    }

    private fun rotateBitmap(original: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { preRotate(degrees) }
        return Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)
    }

    private fun flipBitmap(original: Bitmap, horizontal: Boolean): Bitmap {
        val m = Matrix().apply {
            if (horizontal) preScale(-1f, 1f) else preScale(1f, -1f)
        }
        return Bitmap.createBitmap(original, 0, 0, original.width, original.height, m, true)
    }

    /** Persist the incoming bytes as a temp file for decoding/EXIF */
    private fun listToFile(context: Context, uint8List: ByteArray): File? {
        val file = File(context.cacheDir, "image.png")
        return try {
            FileOutputStream(file).use { it.write(uint8List) }
            file
        } catch (e: IOException) {
            e.printStackTrace()
            null
        }
    }
}
