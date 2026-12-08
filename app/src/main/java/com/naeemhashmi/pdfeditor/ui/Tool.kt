@file:Suppress("DEPRECATION") // Rotate icons must not mirror in RTL: rotation direction is absolute.

package com.naeemhashmi.pdfeditor.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.BrandingWatermark
import androidx.compose.material.icons.automirrored.outlined.CallMerge
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolCategory(val title: String) {
    ORGANIZE("Organize"),
    OPTIMIZE("Optimize"),
    CONVERT_TO("Convert to PDF"),
    CONVERT_FROM("Convert from PDF"),
    EDIT("Edit & sign"),
    SECURITY("Security"),
}

/** What a tool takes as input; decides which shared files it accepts. */
enum class ToolInput { SINGLE_PDF, MULTIPLE_PDFS, TWO_PDFS, IMAGES, OFFICE, CAMERA }

enum class Tool(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val category: ToolCategory,
    val input: ToolInput = ToolInput.SINGLE_PDF,
) {
    ORGANIZE("Organize PDF", "Drag pages to reorder. Preview, rotate, delete, duplicate or add pages", Icons.Outlined.Dashboard, ToolCategory.ORGANIZE),
    MERGE("Merge PDF", "Combine several PDFs into one, in the order you choose", Icons.AutoMirrored.Outlined.CallMerge, ToolCategory.ORGANIZE, ToolInput.MULTIPLE_PDFS),
    SPLIT("Split PDF", "Split by page ranges, every few pages, or into single pages", Icons.Outlined.ContentCut, ToolCategory.ORGANIZE),
    REMOVE_PAGES("Remove pages", "Delete the pages you don't need", Icons.Outlined.DeleteSweep, ToolCategory.ORGANIZE),
    EXTRACT_PAGES("Extract pages", "Copy selected pages into a new PDF", Icons.Outlined.FileCopy, ToolCategory.ORGANIZE),
    COMPARE("Compare PDF", "See what changed between two versions", Icons.Outlined.Compare, ToolCategory.ORGANIZE, ToolInput.TWO_PDFS),

    COMPRESS("Compress PDF", "Make the file smaller while keeping it readable", Icons.Outlined.Compress, ToolCategory.OPTIMIZE),
    OCR_PDF("OCR PDF", "Make scanned PDFs searchable and readable by screen readers", Icons.Outlined.FindInPage, ToolCategory.OPTIMIZE),
    REPAIR("Repair PDF", "Recover pages from a damaged PDF", Icons.Outlined.Build, ToolCategory.OPTIMIZE),

    SCAN("Scan to PDF", "Camera scan with automatic edges and paper clean-up", Icons.Outlined.DocumentScanner, ToolCategory.CONVERT_TO, ToolInput.CAMERA),
    IMAGES_TO_PDF("Images to PDF", "Turn photos into one PDF, with optional clean-up filters", Icons.Outlined.AddPhotoAlternate, ToolCategory.CONVERT_TO, ToolInput.IMAGES),
    WORD_TO_PDF("Word to PDF", "Convert .docx documents", Icons.Outlined.Description, ToolCategory.CONVERT_TO, ToolInput.OFFICE),
    PPT_TO_PDF("PowerPoint to PDF", "Convert .pptx presentations", Icons.Outlined.Slideshow, ToolCategory.CONVERT_TO, ToolInput.OFFICE),
    EXCEL_TO_PDF("Excel to PDF", "Convert .xlsx spreadsheets", Icons.Outlined.TableChart, ToolCategory.CONVERT_TO, ToolInput.OFFICE),

    PDF_TO_TEXT("Recognize text (OCR)", "Recognize PDF text, read, edit, copy or export", Icons.AutoMirrored.Outlined.TextSnippet, ToolCategory.CONVERT_FROM),
    PDF_TO_WORD("PDF to Word", "Editable .docx. Reads scanned pages with OCR, English and Urdu", Icons.Outlined.Description, ToolCategory.CONVERT_FROM),
    PDF_TO_PPT("PDF to PowerPoint", "Slides with editable text, or exact page pictures", Icons.Outlined.Slideshow, ToolCategory.CONVERT_FROM),
    PDF_TO_EXCEL("PDF to Excel", "Rebuilds tables as spreadsheet cells", Icons.Outlined.GridOn, ToolCategory.CONVERT_FROM),
    PDF_TO_IMAGES("PDF to JPG", "Save every page as a JPG or PNG image", Icons.Outlined.Collections, ToolCategory.CONVERT_FROM),
    PDF_TO_PDFA("PDF to PDF/A", "Archive format for long-term storage", Icons.Outlined.Archive, ToolCategory.CONVERT_FROM),

    EDIT_PDF("Edit PDF", "Add text, images, shapes, drawings and highlights", Icons.Outlined.EditNote, ToolCategory.EDIT),
    SIGN("Sign PDF", "Draw or type your signature and place it", Icons.Outlined.Draw, ToolCategory.EDIT),
    FILL_FORM("Fill forms", "Fill in a PDF form field by field", Icons.AutoMirrored.Outlined.FactCheck, ToolCategory.EDIT),
    ROTATE("Rotate PDF", "Turn some or all pages", Icons.Outlined.RotateRight, ToolCategory.EDIT),
    PAGE_NUMBERS("Page numbers", "Add page numbers, including Urdu numbering", Icons.Outlined.FormatListNumbered, ToolCategory.EDIT),
    WATERMARK("Watermark", "Stamp text over every page, in English or Urdu", Icons.AutoMirrored.Outlined.BrandingWatermark, ToolCategory.EDIT),
    CROP("Crop PDF", "Trim page margins, or detect them automatically", Icons.Outlined.Crop, ToolCategory.EDIT),

    PROTECT("Protect PDF", "Lock with a password (AES-256)", Icons.Outlined.Lock, ToolCategory.SECURITY),
    UNLOCK("Unlock PDF", "Remove the password from a PDF you can open", Icons.Outlined.LockOpen, ToolCategory.SECURITY),
    REDACT("Redact PDF", "Permanently black out private information", Icons.Outlined.VisibilityOff, ToolCategory.SECURITY),
    METADATA("Document properties", "Edit or remove title, author and other hidden details", Icons.Outlined.Info, ToolCategory.SECURITY),
    ;

    companion object {
        /** Tools shown in a PDF's "More" menu (viewer, files). */
        val forPdf: List<Tool> get() = entries.filter { it.input == ToolInput.SINGLE_PDF || it.input == ToolInput.MULTIPLE_PDFS }
    }
}

/** Legacy OCR_PDF IDs remain routable, but discovery exposes one OCR workflow. */
internal val discoverableTools: List<Tool> get() = Tool.entries.filter { it != Tool.OCR_PDF }
