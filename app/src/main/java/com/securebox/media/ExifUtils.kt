package com.securebox.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.securebox.logging.LogManager
import java.io.ByteArrayOutputStream
import java.io.OutputStream

private const val TAG = "ExifUtils"

/**
 * Data class representing an EXIF tag with its value
 */
data class ExifTag(
    val name: String,
    val displayName: String,
    val value: String,
    val category: ExifCategory,
    val isSensitive: Boolean = false
)

/**
 * Categories for EXIF tags
 */
enum class ExifCategory(val displayName: String) {
    DEVICE("Device & Serial Numbers"),
    GPS("GPS & Location"),
    DATE("Date & Time"),
    CAMERA("Camera Settings"),
    IMAGE("Image Properties"),
    OWNER("Owner & Copyright"),
    SOFTWARE("Software & Processing"),
    THUMBNAIL("Thumbnail Data"),
    OTHER("Other Metadata")
}

/**
 * Utility object for reading and modifying EXIF metadata
 * Comprehensive forensic-grade metadata handling
 */
object ExifUtils {

    /**
     * ALL forensically relevant EXIF tags organized by category
     */
    private val FORENSIC_TAGS = listOf(
        // === DEVICE IDENTIFIERS (HIGHLY SENSITIVE) ===
        Triple(ExifInterface.TAG_BODY_SERIAL_NUMBER, "Body Serial Number", ExifCategory.DEVICE),
        Triple(ExifInterface.TAG_LENS_SERIAL_NUMBER, "Lens Serial Number", ExifCategory.DEVICE),
        Triple(ExifInterface.TAG_CAMERA_OWNER_NAME, "Camera Owner Name", ExifCategory.DEVICE),
        Triple(ExifInterface.TAG_IMAGE_UNIQUE_ID, "Image Unique ID", ExifCategory.DEVICE),
        Triple(ExifInterface.TAG_MAKE, "Device Manufacturer", ExifCategory.DEVICE),
        Triple(ExifInterface.TAG_MODEL, "Device Model", ExifCategory.DEVICE),
        Triple(ExifInterface.TAG_LENS_MAKE, "Lens Manufacturer", ExifCategory.DEVICE),
        Triple(ExifInterface.TAG_LENS_MODEL, "Lens Model", ExifCategory.DEVICE),
        Triple(ExifInterface.TAG_LENS_SPECIFICATION, "Lens Specification", ExifCategory.DEVICE),

        // === GPS & LOCATION (HIGHLY SENSITIVE) ===
        Triple(ExifInterface.TAG_GPS_LATITUDE, "GPS Latitude", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_LATITUDE_REF, "Latitude Reference", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_LONGITUDE, "GPS Longitude", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_LONGITUDE_REF, "Longitude Reference", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_ALTITUDE, "GPS Altitude", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_ALTITUDE_REF, "Altitude Reference", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_TIMESTAMP, "GPS Timestamp", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_DATESTAMP, "GPS Datestamp", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_PROCESSING_METHOD, "GPS Method", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_AREA_INFORMATION, "GPS Area Info", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_SPEED, "GPS Speed", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_SPEED_REF, "Speed Reference", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_TRACK, "GPS Track", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_TRACK_REF, "Track Reference", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_IMG_DIRECTION, "Image Direction", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_IMG_DIRECTION_REF, "Direction Reference", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_DEST_LATITUDE, "Destination Latitude", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_DEST_LATITUDE_REF, "Dest Latitude Ref", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_DEST_LONGITUDE, "Destination Longitude", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_DEST_LONGITUDE_REF, "Dest Longitude Ref", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_MAP_DATUM, "GPS Map Datum", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_DOP, "GPS DOP (Precision)", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_SATELLITES, "GPS Satellites", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_STATUS, "GPS Status", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_MEASURE_MODE, "GPS Measure Mode", ExifCategory.GPS),
        Triple(ExifInterface.TAG_GPS_VERSION_ID, "GPS Version", ExifCategory.GPS),

        // === DATE & TIME (SENSITIVE) ===
        Triple(ExifInterface.TAG_DATETIME, "Date/Time Modified", ExifCategory.DATE),
        Triple(ExifInterface.TAG_DATETIME_ORIGINAL, "Date/Time Original", ExifCategory.DATE),
        Triple(ExifInterface.TAG_DATETIME_DIGITIZED, "Date/Time Digitized", ExifCategory.DATE),
        Triple(ExifInterface.TAG_SUBSEC_TIME, "Subsecond Time", ExifCategory.DATE),
        Triple(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, "Subsec Original", ExifCategory.DATE),
        Triple(ExifInterface.TAG_SUBSEC_TIME_DIGITIZED, "Subsec Digitized", ExifCategory.DATE),
        Triple(ExifInterface.TAG_OFFSET_TIME, "Timezone Offset", ExifCategory.DATE),
        Triple(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "Timezone Original", ExifCategory.DATE),
        Triple(ExifInterface.TAG_OFFSET_TIME_DIGITIZED, "Timezone Digitized", ExifCategory.DATE),

        // === CAMERA SETTINGS ===
        Triple(ExifInterface.TAG_FOCAL_LENGTH, "Focal Length", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, "Focal Length (35mm)", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_F_NUMBER, "Aperture (f-number)", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_APERTURE_VALUE, "Aperture Value", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_MAX_APERTURE_VALUE, "Max Aperture", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_EXPOSURE_TIME, "Exposure Time", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SHUTTER_SPEED_VALUE, "Shutter Speed", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_ISO_SPEED, "ISO Speed", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_ISO_SPEED_RATINGS, "ISO Speed Ratings", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "Photographic Sensitivity", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, "Exposure Bias", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_EXPOSURE_PROGRAM, "Exposure Program", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_EXPOSURE_MODE, "Exposure Mode", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_FLASH, "Flash", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_FLASH_ENERGY, "Flash Energy", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_WHITE_BALANCE, "White Balance", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_METERING_MODE, "Metering Mode", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_LIGHT_SOURCE, "Light Source", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SCENE_TYPE, "Scene Type", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SCENE_CAPTURE_TYPE, "Scene Capture Type", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SUBJECT_DISTANCE, "Subject Distance", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SUBJECT_DISTANCE_RANGE, "Subject Distance Range", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SUBJECT_AREA, "Subject Area", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SUBJECT_LOCATION, "Subject Location", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_DIGITAL_ZOOM_RATIO, "Digital Zoom", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_CONTRAST, "Contrast", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SATURATION, "Saturation", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SHARPNESS, "Sharpness", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_BRIGHTNESS_VALUE, "Brightness", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_GAIN_CONTROL, "Gain Control", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_SENSING_METHOD, "Sensing Method", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_FILE_SOURCE, "File Source", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_CUSTOM_RENDERED, "Custom Rendered", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_FOCAL_PLANE_X_RESOLUTION, "Focal Plane X Res", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_FOCAL_PLANE_Y_RESOLUTION, "Focal Plane Y Res", ExifCategory.CAMERA),
        Triple(ExifInterface.TAG_FOCAL_PLANE_RESOLUTION_UNIT, "Focal Plane Res Unit", ExifCategory.CAMERA),

        // === IMAGE PROPERTIES ===
        Triple(ExifInterface.TAG_IMAGE_WIDTH, "Image Width", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_IMAGE_LENGTH, "Image Height", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_PIXEL_X_DIMENSION, "Pixel Width", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_PIXEL_Y_DIMENSION, "Pixel Height", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_ORIENTATION, "Orientation", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_X_RESOLUTION, "X Resolution", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_Y_RESOLUTION, "Y Resolution", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_RESOLUTION_UNIT, "Resolution Unit", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_BITS_PER_SAMPLE, "Bits Per Sample", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_COMPRESSION, "Compression", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_PHOTOMETRIC_INTERPRETATION, "Photometric Interpretation", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_SAMPLES_PER_PIXEL, "Samples Per Pixel", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_PLANAR_CONFIGURATION, "Planar Configuration", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_Y_CB_CR_SUB_SAMPLING, "YCbCr Subsampling", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_Y_CB_CR_POSITIONING, "YCbCr Positioning", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_COLOR_SPACE, "Color Space", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_COMPONENTS_CONFIGURATION, "Components Config", ExifCategory.IMAGE),
        Triple(ExifInterface.TAG_COMPRESSED_BITS_PER_PIXEL, "Compressed BPP", ExifCategory.IMAGE),

        // === OWNER & COPYRIGHT (SENSITIVE) ===
        Triple(ExifInterface.TAG_ARTIST, "Artist/Creator", ExifCategory.OWNER),
        Triple(ExifInterface.TAG_COPYRIGHT, "Copyright", ExifCategory.OWNER),
        Triple(ExifInterface.TAG_IMAGE_DESCRIPTION, "Image Description", ExifCategory.OWNER),
        Triple(ExifInterface.TAG_USER_COMMENT, "User Comment", ExifCategory.OWNER),
        Triple(ExifInterface.TAG_MAKER_NOTE, "Maker Note", ExifCategory.OWNER),
        Triple(ExifInterface.TAG_RELATED_SOUND_FILE, "Related Sound File", ExifCategory.OWNER),

        // === SOFTWARE & PROCESSING ===
        Triple(ExifInterface.TAG_SOFTWARE, "Software", ExifCategory.SOFTWARE),
        Triple(ExifInterface.TAG_EXIF_VERSION, "EXIF Version", ExifCategory.SOFTWARE),
        Triple(ExifInterface.TAG_FLASHPIX_VERSION, "FlashPix Version", ExifCategory.SOFTWARE),
        Triple(ExifInterface.TAG_INTEROPERABILITY_INDEX, "Interoperability Index", ExifCategory.SOFTWARE),
        Triple(ExifInterface.TAG_DEVICE_SETTING_DESCRIPTION, "Device Settings", ExifCategory.SOFTWARE),
        Triple(ExifInterface.TAG_SPATIAL_FREQUENCY_RESPONSE, "Spatial Freq Response", ExifCategory.SOFTWARE),
        Triple(ExifInterface.TAG_SPECTRAL_SENSITIVITY, "Spectral Sensitivity", ExifCategory.SOFTWARE),
        Triple(ExifInterface.TAG_OECF, "OECF", ExifCategory.SOFTWARE),

        // === THUMBNAIL DATA ===
        Triple(ExifInterface.TAG_THUMBNAIL_IMAGE_WIDTH, "Thumbnail Width", ExifCategory.THUMBNAIL),
        Triple(ExifInterface.TAG_THUMBNAIL_IMAGE_LENGTH, "Thumbnail Height", ExifCategory.THUMBNAIL),
        Triple(ExifInterface.TAG_JPEG_INTERCHANGE_FORMAT, "Thumbnail Offset", ExifCategory.THUMBNAIL),
        Triple(ExifInterface.TAG_JPEG_INTERCHANGE_FORMAT_LENGTH, "Thumbnail Length", ExifCategory.THUMBNAIL),

        // === OTHER ===
        Triple(ExifInterface.TAG_NEW_SUBFILE_TYPE, "Subfile Type", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_SUBFILE_TYPE, "Old Subfile Type", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_TRANSFER_FUNCTION, "Transfer Function", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_WHITE_POINT, "White Point", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_PRIMARY_CHROMATICITIES, "Primary Chromaticities", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_Y_CB_CR_COEFFICIENTS, "YCbCr Coefficients", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_REFERENCE_BLACK_WHITE, "Reference Black/White", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_ROWS_PER_STRIP, "Rows Per Strip", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_STRIP_BYTE_COUNTS, "Strip Byte Counts", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_STRIP_OFFSETS, "Strip Offsets", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_DNG_VERSION, "DNG Version", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_DEFAULT_CROP_SIZE, "Default Crop Size", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_ORF_THUMBNAIL_IMAGE, "ORF Thumbnail", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_ORF_PREVIEW_IMAGE_START, "ORF Preview Start", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_ORF_PREVIEW_IMAGE_LENGTH, "ORF Preview Length", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_ORF_ASPECT_FRAME, "ORF Aspect Frame", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_RW2_SENSOR_BOTTOM_BORDER, "RW2 Sensor Bottom", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_RW2_SENSOR_LEFT_BORDER, "RW2 Sensor Left", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_RW2_SENSOR_RIGHT_BORDER, "RW2 Sensor Right", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_RW2_SENSOR_TOP_BORDER, "RW2 Sensor Top", ExifCategory.OTHER),
        Triple(ExifInterface.TAG_RW2_ISO, "RW2 ISO", ExifCategory.OTHER)
    )

    /**
     * Tags that are privacy-sensitive and should be highlighted
     */
    private val SENSITIVE_TAGS = setOf(
        // Device identifiers
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_LENS_SERIAL_NUMBER,
        ExifInterface.TAG_CAMERA_OWNER_NAME,
        ExifInterface.TAG_IMAGE_UNIQUE_ID,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        // All GPS tags
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_TRACK,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_DEST_LATITUDE,
        ExifInterface.TAG_GPS_DEST_LONGITUDE,
        // Date/Time
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        // Owner info
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_MAKER_NOTE,
        // Software
        ExifInterface.TAG_SOFTWARE
    )

    /**
     * Read all EXIF tags from an image URI - comprehensive forensic scan
     */
    fun readExifData(context: Context, uri: Uri): List<ExifTag> {
        LogManager.d(TAG, "Reading EXIF data (forensic mode) from: $uri")
        val tags = mutableListOf<ExifTag>()

        try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val exif = ExifInterface(inputStream)

                for ((tagName, displayName, category) in FORENSIC_TAGS) {
                    val value = exif.getAttribute(tagName)
                    if (!value.isNullOrBlank()) {
                        tags.add(
                            ExifTag(
                                name = tagName,
                                displayName = displayName,
                                value = formatExifValue(tagName, value, exif),
                                category = category,
                                isSensitive = tagName in SENSITIVE_TAGS
                            )
                        )
                    }
                }

                // Check for thumbnail
                if (exif.hasThumbnail()) {
                    tags.add(
                        ExifTag(
                            name = "THUMBNAIL_PRESENT",
                            displayName = "Embedded Thumbnail",
                            value = "Present (contains original metadata!)",
                            category = ExifCategory.THUMBNAIL,
                            isSensitive = true
                        )
                    )
                }
            }
            LogManager.i(TAG, "Forensic scan found ${tags.size} EXIF tags")
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to read EXIF data", e)
        }

        return tags.sortedWith(compareBy({ it.category.ordinal }, { !it.isSensitive }))
    }

    /**
     * Check if image has GPS data
     */
    fun hasGpsData(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val exif = ExifInterface(inputStream)
                exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE) != null
            } ?: false
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to check GPS data", e)
            false
        }
    }

    /**
     * Check if image has sensitive metadata
     */
    fun hasSensitiveData(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val exif = ExifInterface(inputStream)
                SENSITIVE_TAGS.any { tag ->
                    !exif.getAttribute(tag).isNullOrBlank()
                } || exif.hasThumbnail()
            } ?: false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Get formatted GPS coordinates if available
     */
    fun getGpsCoordinates(context: Context, uri: Uri): Pair<Double, Double>? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val exif = ExifInterface(inputStream)
                val latLong = FloatArray(2)
                @Suppress("DEPRECATION")
                if (exif.getLatLong(latLong)) {
                    Pair(latLong[0].toDouble(), latLong[1].toDouble())
                } else null
            }
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to get GPS coordinates", e)
            null
        }
    }

    /**
     * FORENSIC-GRADE METADATA STRIPPING
     *
     * This method completely removes ALL metadata by:
     * 1. Decoding the image to raw pixel data
     * 2. Re-encoding to a new file (destroys all metadata)
     * 3. No EXIF, XMP, IPTC, ICC profiles, thumbnails, or maker notes survive
     *
     * This is the ONLY way to guarantee metadata cannot be recovered.
     */
    fun stripAllMetadataForensic(
        context: Context,
        inputUri: Uri,
        outputStream: OutputStream,
        quality: Int = 95
    ): Boolean {
        LogManager.i(TAG, "FORENSIC STRIP: Removing ALL metadata by re-encoding")

        return try {
            // Decode the image to raw bitmap (strips all metadata)
            val bitmap = context.contentResolver.openInputStream(inputUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return false

            // Re-encode to new file - this creates a clean image with NO metadata
            val result = bitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream)

            // Clean up
            bitmap.recycle()

            if (result) {
                LogManager.i(TAG, "FORENSIC STRIP: Successfully created clean image")
            } else {
                LogManager.e(TAG, "FORENSIC STRIP: Failed to compress bitmap")
            }

            result
        } catch (e: Exception) {
            LogManager.e(TAG, "FORENSIC STRIP: Failed", e)
            false
        }
    }

    /**
     * Strip metadata and return as PNG (lossless, no quality loss)
     */
    fun stripAllMetadataForensicPng(
        context: Context,
        inputUri: Uri,
        outputStream: OutputStream
    ): Boolean {
        LogManager.i(TAG, "FORENSIC STRIP (PNG): Removing ALL metadata by re-encoding")

        return try {
            val bitmap = context.contentResolver.openInputStream(inputUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return false

            val result = bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
            bitmap.recycle()

            if (result) {
                LogManager.i(TAG, "FORENSIC STRIP (PNG): Successfully created clean image")
            }

            result
        } catch (e: Exception) {
            LogManager.e(TAG, "FORENSIC STRIP (PNG): Failed", e)
            false
        }
    }

    /**
     * Legacy method - kept for compatibility but uses forensic method internally
     */
    fun stripAllMetadata(
        context: Context,
        inputUri: Uri,
        outputStream: OutputStream
    ): Boolean {
        return stripAllMetadataForensic(context, inputUri, outputStream, 95)
    }

    /**
     * Strip only GPS/location metadata (keeps other data)
     * Note: For true privacy, use stripAllMetadataForensic instead
     */
    fun stripGpsMetadata(
        context: Context,
        inputUri: Uri,
        outputStream: OutputStream
    ): Boolean {
        LogManager.i(TAG, "Stripping GPS metadata from image")

        return try {
            val tempFile = java.io.File.createTempFile("exif_strip_gps_", ".jpg", context.cacheDir)

            context.contentResolver.openInputStream(inputUri)?.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            val exif = ExifInterface(tempFile.absolutePath)

            // Remove ALL GPS-related tags
            val gpsTags = listOf(
                ExifInterface.TAG_GPS_LATITUDE,
                ExifInterface.TAG_GPS_LATITUDE_REF,
                ExifInterface.TAG_GPS_LONGITUDE,
                ExifInterface.TAG_GPS_LONGITUDE_REF,
                ExifInterface.TAG_GPS_ALTITUDE,
                ExifInterface.TAG_GPS_ALTITUDE_REF,
                ExifInterface.TAG_GPS_TIMESTAMP,
                ExifInterface.TAG_GPS_DATESTAMP,
                ExifInterface.TAG_GPS_PROCESSING_METHOD,
                ExifInterface.TAG_GPS_AREA_INFORMATION,
                ExifInterface.TAG_GPS_SPEED,
                ExifInterface.TAG_GPS_SPEED_REF,
                ExifInterface.TAG_GPS_TRACK,
                ExifInterface.TAG_GPS_TRACK_REF,
                ExifInterface.TAG_GPS_IMG_DIRECTION,
                ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
                ExifInterface.TAG_GPS_DEST_LATITUDE,
                ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
                ExifInterface.TAG_GPS_DEST_LONGITUDE,
                ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
                ExifInterface.TAG_GPS_MAP_DATUM,
                ExifInterface.TAG_GPS_DOP,
                ExifInterface.TAG_GPS_SATELLITES,
                ExifInterface.TAG_GPS_STATUS,
                ExifInterface.TAG_GPS_MEASURE_MODE,
                ExifInterface.TAG_GPS_VERSION_ID
            )

            for (tag in gpsTags) {
                exif.setAttribute(tag, null)
            }

            exif.saveAttributes()

            tempFile.inputStream().use { input ->
                input.copyTo(outputStream)
            }

            tempFile.delete()

            LogManager.i(TAG, "Successfully stripped GPS metadata")
            true
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to strip GPS metadata", e)
            false
        }
    }

    /**
     * Get count of sensitive tags found
     */
    fun countSensitiveTags(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val exif = ExifInterface(inputStream)
                var count = SENSITIVE_TAGS.count { tag ->
                    !exif.getAttribute(tag).isNullOrBlank()
                }
                if (exif.hasThumbnail()) count++
                count
            } ?: 0
        } catch (e: Exception) {
            0
        }
    }

    /**
     * Format EXIF value for display
     */
    private fun formatExifValue(tagName: String, value: String, exif: ExifInterface): String {
        return when (tagName) {
            ExifInterface.TAG_ORIENTATION -> formatOrientation(value)
            ExifInterface.TAG_FLASH -> formatFlash(value)
            ExifInterface.TAG_WHITE_BALANCE -> formatWhiteBalance(value)
            ExifInterface.TAG_METERING_MODE -> formatMeteringMode(value)
            ExifInterface.TAG_EXPOSURE_TIME -> formatExposureTime(value)
            ExifInterface.TAG_FOCAL_LENGTH -> formatFocalLength(value)
            ExifInterface.TAG_F_NUMBER -> formatFNumber(value)
            ExifInterface.TAG_EXPOSURE_PROGRAM -> formatExposureProgram(value)
            ExifInterface.TAG_EXPOSURE_MODE -> formatExposureMode(value)
            ExifInterface.TAG_SCENE_CAPTURE_TYPE -> formatSceneCaptureType(value)
            ExifInterface.TAG_LIGHT_SOURCE -> formatLightSource(value)
            ExifInterface.TAG_COLOR_SPACE -> formatColorSpace(value)
            ExifInterface.TAG_GPS_ALTITUDE_REF -> if (value == "0") "Above Sea Level" else "Below Sea Level"
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LONGITUDE -> formatGpsCoordinate(value, exif, tagName)
            ExifInterface.TAG_MAKER_NOTE -> "[Binary Data - ${value.length} bytes]"
            else -> value
        }
    }

    private fun formatOrientation(value: String): String {
        return when (value.toIntOrNull()) {
            ExifInterface.ORIENTATION_NORMAL -> "Normal (1)"
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "Flip Horizontal (2)"
            ExifInterface.ORIENTATION_ROTATE_180 -> "Rotate 180° (3)"
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> "Flip Vertical (4)"
            ExifInterface.ORIENTATION_TRANSPOSE -> "Transpose (5)"
            ExifInterface.ORIENTATION_ROTATE_90 -> "Rotate 90° CW (6)"
            ExifInterface.ORIENTATION_TRANSVERSE -> "Transverse (7)"
            ExifInterface.ORIENTATION_ROTATE_270 -> "Rotate 270° CW (8)"
            else -> value
        }
    }

    private fun formatFlash(value: String): String {
        val flashValue = value.toIntOrNull() ?: return value
        val fired = if (flashValue and 0x1 == 1) "Fired" else "Did not fire"
        val mode = when ((flashValue shr 3) and 0x3) {
            1 -> ", Forced on"
            2 -> ", Forced off"
            3 -> ", Auto"
            else -> ""
        }
        return "$fired$mode"
    }

    private fun formatWhiteBalance(value: String): String {
        return when (value.toIntOrNull()) {
            ExifInterface.WHITE_BALANCE_AUTO.toInt() -> "Auto"
            ExifInterface.WHITE_BALANCE_MANUAL.toInt() -> "Manual"
            else -> value
        }
    }

    private fun formatMeteringMode(value: String): String {
        return when (value.toIntOrNull()) {
            0 -> "Unknown"
            1 -> "Average"
            2 -> "Center-weighted"
            3 -> "Spot"
            4 -> "Multi-spot"
            5 -> "Pattern (Matrix)"
            6 -> "Partial"
            255 -> "Other"
            else -> value
        }
    }

    private fun formatExposureProgram(value: String): String {
        return when (value.toIntOrNull()) {
            0 -> "Not defined"
            1 -> "Manual"
            2 -> "Program (Auto)"
            3 -> "Aperture Priority"
            4 -> "Shutter Priority"
            5 -> "Creative (Slow)"
            6 -> "Action (Fast)"
            7 -> "Portrait"
            8 -> "Landscape"
            else -> value
        }
    }

    private fun formatExposureMode(value: String): String {
        return when (value.toIntOrNull()) {
            0 -> "Auto"
            1 -> "Manual"
            2 -> "Auto Bracket"
            else -> value
        }
    }

    private fun formatSceneCaptureType(value: String): String {
        return when (value.toIntOrNull()) {
            0 -> "Standard"
            1 -> "Landscape"
            2 -> "Portrait"
            3 -> "Night Scene"
            else -> value
        }
    }

    private fun formatLightSource(value: String): String {
        return when (value.toIntOrNull()) {
            0 -> "Unknown"
            1 -> "Daylight"
            2 -> "Fluorescent"
            3 -> "Tungsten"
            4 -> "Flash"
            9 -> "Fine Weather"
            10 -> "Cloudy"
            11 -> "Shade"
            12 -> "Daylight Fluorescent"
            13 -> "Day White Fluorescent"
            14 -> "Cool White Fluorescent"
            15 -> "White Fluorescent"
            17 -> "Standard Light A"
            18 -> "Standard Light B"
            19 -> "Standard Light C"
            20 -> "D55"
            21 -> "D65"
            22 -> "D75"
            23 -> "D50"
            24 -> "ISO Studio Tungsten"
            255 -> "Other"
            else -> value
        }
    }

    private fun formatColorSpace(value: String): String {
        return when (value.toIntOrNull()) {
            1 -> "sRGB"
            65535 -> "Uncalibrated"
            else -> value
        }
    }

    private fun formatExposureTime(value: String): String {
        val parts = value.split("/")
        if (parts.size == 2) {
            val numerator = parts[0].toDoubleOrNull() ?: return value
            val denominator = parts[1].toDoubleOrNull() ?: return value
            if (denominator != 0.0) {
                val seconds = numerator / denominator
                return if (seconds < 1) {
                    "1/${(1 / seconds).toInt()}s"
                } else {
                    "${seconds}s"
                }
            }
        }
        return value
    }

    private fun formatFocalLength(value: String): String {
        val parts = value.split("/")
        if (parts.size == 2) {
            val numerator = parts[0].toDoubleOrNull() ?: return value
            val denominator = parts[1].toDoubleOrNull() ?: return value
            if (denominator != 0.0) {
                return "${(numerator / denominator).toInt()}mm"
            }
        }
        return value
    }

    private fun formatFNumber(value: String): String {
        val parts = value.split("/")
        if (parts.size == 2) {
            val numerator = parts[0].toDoubleOrNull() ?: return value
            val denominator = parts[1].toDoubleOrNull() ?: return value
            if (denominator != 0.0) {
                return "f/%.1f".format(numerator / denominator)
            }
        }
        return "f/$value"
    }

    private fun formatGpsCoordinate(value: String, exif: ExifInterface, tagName: String): String {
        // Try to get formatted coordinate
        try {
            val latLong = FloatArray(2)
            @Suppress("DEPRECATION")
            if (exif.getLatLong(latLong)) {
                return if (tagName == ExifInterface.TAG_GPS_LATITUDE) {
                    "%.6f°".format(latLong[0])
                } else {
                    "%.6f°".format(latLong[1])
                }
            }
        } catch (e: Exception) {
            // Fall through to raw value
        }
        return value
    }
}
