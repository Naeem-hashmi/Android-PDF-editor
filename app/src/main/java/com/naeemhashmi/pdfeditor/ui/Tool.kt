@file:Suppress("DEPRECATION") // Rotate icons must not mirror in RTL: rotation direction is absolute.

package com.naeemhashmi.pdfeditor.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.automirrored.outlined.BrandingWatermark
import androidx.compose.material.icons.automirrored.outlined.CallMerge
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolCategory(val title: String) {
    ORGANIZE("Organize"),
    OPTIMIZE("Optimize"),
    CONVERT_TO("Convert to PDF"),
    CONVERT_FROM("Convert from PDF"),
    EDIT("Edit"),
    SECURITY("Security"),
}

/** What a tool takes as input; decides which files from "Share to" / "Open with" it accepts. */
enum class ToolInput { SINGLE_PDF, MULTIPLE_PDFS, IMAGES }

enum class Tool(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val category: ToolCategory,
    val input: ToolInput = ToolInput.SINGLE_PDF,
) {
    ORGANIZE("Organize PDF", "Drag pages to reorder. Rotate, delete, duplicate or add pages", Icons.Outlined.Dashboard, ToolCategory.ORGANIZE),
    MERGE("Merge PDF", "Combine several PDFs into one, in the order you choose", Icons.AutoMirrored.Outlined.CallMerge, ToolCategory.ORGANIZE, ToolInput.MULTIPLE_PDFS),
    SPLIT("Split PDF", "Split by page ranges, every few pages, or into single pages", Icons.Outlined.ContentCut, ToolCategory.ORGANIZE),
    REMOVE_PAGES("Remove pages", "Delete the pages you don't need", Icons.Outlined.DeleteSweep, ToolCategory.ORGANIZE),
    EXTRACT_PAGES("Extract pages", "Copy selected pages into a new PDF", Icons.Outlined.FileCopy, ToolCategory.ORGANIZE),
    COMPRESS("Compress PDF", "Make the file smaller while keeping it readable", Icons.Outlined.Compress, ToolCategory.OPTIMIZE),
    IMAGES_TO_PDF("Images to PDF", "Turn photos and scans into one PDF", Icons.Outlined.AddPhotoAlternate, ToolCategory.CONVERT_TO, ToolInput.IMAGES),
    PDF_TO_WORD("PDF to Word", "Editable .docx. Reads scanned pages with OCR, English and Urdu", Icons.Outlined.Description, ToolCategory.CONVERT_FROM),
    PDF_TO_PPT("PDF to PowerPoint", "One slide per page, looking exactly like the PDF", Icons.Outlined.Slideshow, ToolCategory.CONVERT_FROM),
    PDF_TO_TEXT("PDF to Text", "Plain text or Markdown. OCR for scanned pages, English and Urdu", Icons.AutoMirrored.Outlined.TextSnippet, ToolCategory.CONVERT_FROM),
    PDF_TO_IMAGES("PDF to JPG", "Save every page as a JPG or PNG image", Icons.Outlined.Collections, ToolCategory.CONVERT_FROM),
    ROTATE("Rotate PDF", "Turn some or all pages", Icons.Outlined.RotateRight, ToolCategory.EDIT),
    PAGE_NUMBERS("Page numbers", "Add page numbers in the position and style you like", Icons.Outlined.FormatListNumbered, ToolCategory.EDIT),
    WATERMARK("Watermark", "Stamp text over every page", Icons.AutoMirrored.Outlined.BrandingWatermark, ToolCategory.EDIT),
    PROTECT("Protect PDF", "Lock with a password (AES-256)", Icons.Outlined.Lock, ToolCategory.SECURITY),
    UNLOCK("Unlock PDF", "Remove the password from a PDF you can open", Icons.Outlined.LockOpen, ToolCategory.SECURITY),
}
