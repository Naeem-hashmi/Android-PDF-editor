package com.naeemhashmi.pdfeditor.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.core.image.ImageFilters
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Runs the app's filters on the photos made by tools/filter-benchmark/bench.py so the Python
 * scorer can check the Kotlin port (`python3 bench.py --score-kotlin`). Skipped when the
 * benchmark has not been run.
 */
@RunWith(RobolectricTestRunner::class)
class FilterBenchmarkTest {

    @Test fun filterBenchmarkPhotos() {
        val root = File(System.getProperty("user.dir")).let { if (File(it, "tools").exists()) it else it.parentFile }
        val photos = File(root, "tools/filter-benchmark/out").listFiles { f -> f.name.endsWith("_photo.jpg") }.orEmpty()
        assumeTrue(photos.isNotEmpty())
        val out = File(root, "tools/filter-benchmark/out/kotlin").apply { mkdirs() }
        for (photo in photos) {
            val bitmap = BitmapFactory.decodeFile(photo.path)
            val tag = photo.name.removeSuffix("_photo.jpg")
            for (filter in ImageFilter.entries - ImageFilter.ORIGINAL) {
                val result = ImageFilters.apply(bitmap, filter)
                File(out, "${tag}_${filter.name}.png").outputStream().use { result.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            File(out, "${tag}_recommended.txt").writeText(ImageFilters.recommend(bitmap).name)
        }
    }
}
