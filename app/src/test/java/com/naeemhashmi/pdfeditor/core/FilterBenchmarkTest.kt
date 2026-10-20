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

    /** The visual benchmark page (colour photos, wrinkles): `python3 visual_bench.py --score-kotlin`. */
    @Test fun filterVisualBenchmarkPhoto() {
        val root = File(System.getProperty("user.dir")).let { if (File(it, "tools").exists()) it else it.parentFile }
        val dir = File(root, "tools/filter-benchmark/out/visual")
        val photos = listOf("visual_photo.jpg", "crumpled_visual_photo.jpg").map { File(dir, it) }.filter { it.exists() }
        assumeTrue(photos.isNotEmpty())
        val out = File(dir, "kotlin").apply { mkdirs() }
        for (photo in photos) {
            val tag = photo.name.removeSuffix("visual_photo.jpg")
            val bitmap = BitmapFactory.decodeFile(photo.path)
            for (filter in ImageFilter.entries - ImageFilter.ORIGINAL) {
                val result = ImageFilters.apply(bitmap, filter)
                File(out, "${tag}visual_${filter.name}.png").outputStream().use { result.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            File(out, "${tag}visual_recommended.txt").writeText(ImageFilters.recommend(bitmap).name)
        }
    }

    /** The handwritten notebook pages: `python3 handwriting_bench.py --score-kotlin`. */
    @Test fun filterHandwritingPhotos() {
        val root = File(System.getProperty("user.dir")).let { if (File(it, "tools").exists()) it else it.parentFile }
        val dir = File(root, "tools/filter-benchmark/out/handwriting")
        val photos = listOf("photo.jpg", "crumpled_photo.jpg").map { File(dir, it) }.filter { it.exists() }
        assumeTrue(photos.isNotEmpty())
        val out = File(dir, "kotlin").apply { mkdirs() }
        for (photo in photos) {
            val tag = photo.name.removeSuffix("photo.jpg")
            val bitmap = BitmapFactory.decodeFile(photo.path)
            for (filter in ImageFilter.entries - ImageFilter.ORIGINAL) {
                val result = ImageFilters.apply(bitmap, filter)
                File(out, "${tag}${filter.name}.png").outputStream().use { result.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    /** Time per filter on a full-size (3000 px) page, written to out/visual/kotlin/timings.txt. */
    @Test fun filterTimings() {
        val root = File(System.getProperty("user.dir")).let { if (File(it, "tools").exists()) it else it.parentFile }
        val photo = File(root, "tools/filter-benchmark/out/visual/crumpled_visual_photo.jpg")
        assumeTrue(photo.exists())
        val src = BitmapFactory.decodeFile(photo.path)
        val big = Bitmap.createScaledBitmap(src, 2200, 3000 * 1, true)
        val lines = (ImageFilter.entries - ImageFilter.ORIGINAL).map { f ->
            ImageFilters.apply(big, f) // warm-up
            val t0 = System.nanoTime()
            ImageFilters.apply(big, f)
            "${f.name}: ${(System.nanoTime() - t0) / 1_000_000} ms"
        }
        val px = IntArray(big.width * big.height).also { big.getPixels(it, 0, big.width, 0, 0, big.width, big.height) }
        com.naeemhashmi.pdfeditor.core.image.PaperMap.of(px, big.width, big.height)
        val t1 = System.nanoTime()
        com.naeemhashmi.pdfeditor.core.image.PaperMap.of(px, big.width, big.height)
        val paperMs = (System.nanoTime() - t1) / 1_000_000
        File(photo.parentFile, "kotlin/timings.txt").writeText((lines + "PaperMap only: $paperMs ms").joinToString("\n"))
    }
}
