package com.naeemhashmi.pdfeditor.ui

/** Friendly, step-by-step help for one tool. */
data class ToolHelp(val intro: String, val steps: List<String>, val tip: String? = null)

/** A few words for the compact tool grid; the full description is read by TalkBack. */
val Tool.shortDescription: String
    get() = when (this) {
        Tool.ORGANIZE -> "Reorder, rotate, add pages"
        Tool.MERGE -> "Join PDFs into one"
        Tool.SPLIT -> "Cut into smaller PDFs"
        Tool.REMOVE_PAGES -> "Delete unwanted pages"
        Tool.EXTRACT_PAGES -> "Copy pages to a new PDF"
        Tool.COMPARE -> "Spot what changed"
        Tool.COMPRESS -> "Make the file smaller"
        Tool.OCR_PDF -> "Make scans searchable"
        Tool.REPAIR -> "Fix a damaged PDF"
        Tool.SCAN -> "Camera to clean PDF"
        Tool.IMAGES_TO_PDF -> "Photos to one PDF"
        Tool.WORD_TO_PDF -> ".docx to PDF"
        Tool.PPT_TO_PDF -> ".pptx to PDF"
        Tool.EXCEL_TO_PDF -> ".xlsx to PDF"
        Tool.PDF_TO_TEXT -> "Read, fix and copy text"
        Tool.PDF_TO_WORD -> "Editable Word file"
        Tool.PDF_TO_PPT -> "Slides from pages"
        Tool.PDF_TO_EXCEL -> "Tables to a sheet"
        Tool.PDF_TO_IMAGES -> "Pages as pictures"
        Tool.PDF_TO_PDFA -> "Archive-safe PDF"
        Tool.EDIT_PDF -> "Text, shapes, drawing"
        Tool.SIGN -> "Add your signature"
        Tool.FILL_FORM -> "Type into form fields"
        Tool.ROTATE -> "Turn pages"
        Tool.PAGE_NUMBERS -> "Number every page"
        Tool.WATERMARK -> "Stamp text on pages"
        Tool.CROP -> "Trim the margins"
        Tool.PROTECT -> "Lock with a password"
        Tool.UNLOCK -> "Remove a password"
        Tool.REDACT -> "Black out private info"
        Tool.METADATA -> "Title, author, details"
    }

private const val SAVED = "Your new file is saved in Documents/Pagewell, and you can open or share it from the Tasks tab."

val Tool.help: ToolHelp
    get() = when (this) {
        Tool.ORGANIZE -> ToolHelp(
            "Arrange your PDF exactly the way you like it, page by page.",
            listOf(
                "Choose the PDF you want to arrange.",
                "Tap any page to open it full size. Swipe, or use Previous and Next, to go through the pages. There you can rotate, crop, filter, copy or delete each page.",
                "Touch and hold a page until the phone vibrates, then drag it to its new place.",
                "Tick the box on a page to select it (or Select all at the top), then use the buttons at the bottom for all selected pages together.",
                "Tap + to add scanned pages, photos, pages from another PDF, or a blank page.",
                "Tap Save PDF when everything looks right. $SAVED",
            ),
            "Filters work on PDF pages too: a scanned PDF can be cleaned to white paper and crisp text. With TalkBack, open the actions menu on a page to move it earlier, later, to the start or the end.",
        )
        Tool.MERGE -> ToolHelp(
            "Bring several PDFs together into one neat file.",
            listOf(
                "Choose two or more PDFs (you can add more later with +).",
                "Tap a file to preview its pages.",
                "Touch and hold a file until the phone vibrates, then drag it, or use the up and down arrows, to set the order.",
                "Tap Merge. $SAVED",
            ),
        )
        Tool.SPLIT -> ToolHelp(
            "Divide one PDF into smaller files.",
            listOf(
                "Choose the PDF.",
                "Pick how to split: by page ranges (for example 1-3, 4-6), every few pages, or every single page.",
                "Tap Split PDF. Each part is saved as its own file in Documents/Pagewell/Split.",
            ),
        )
        Tool.REMOVE_PAGES -> ToolHelp(
            "Take out the pages you don't need.",
            listOf(
                "Choose the PDF.",
                "Tick the box on each page you want to remove. Tap a page to see it full size.",
                "Tap a page any time to check it full size.",
                "Tap Remove. $SAVED",
            ),
        )
        Tool.EXTRACT_PAGES -> ToolHelp(
            "Copy just the pages you want into a new PDF.",
            listOf(
                "Choose the PDF and select the pages you want to keep.",
                "Choose One PDF, or a separate PDF for each page.",
                "Tap Extract. $SAVED",
            ),
        )
        Tool.COMPARE -> ToolHelp(
            "See exactly what changed between two versions of a document.",
            listOf(
                "Choose the original PDF, then the changed version.",
                "Tap Compare.",
                "Open the report: each page is shown side by side with changes marked in red, followed by the words that were removed and added.",
            ),
        )
        Tool.COMPRESS -> ToolHelp(
            "Make a PDF smaller so it's easy to email or upload to the university portal.",
            listOf(
                "Choose the PDF.",
                "Pick a level: Recommended is right for most files; Extreme for the smallest size.",
                "Tap Compress PDF. You'll see how much smaller it became.",
            ),
            "Scanned and photo-heavy PDFs shrink the most.",
        )
        Tool.OCR_PDF -> ToolHelp(
            "Turn a scanned PDF into one you can search, copy from, and listen to with TalkBack.",
            listOf(
                "Choose the scanned PDF.",
                "Pick the document language: English, Urdu, or both.",
                "Tap Make searchable. The pages look exactly the same, with invisible text added underneath.",
            ),
        )
        Tool.REPAIR -> ToolHelp(
            "Try to rescue a PDF that won't open properly.",
            listOf("Choose the damaged PDF.", "Tap Repair PDF. Every page that can be read is saved into a fresh, healthy file."),
        )
        Tool.SCAN -> ToolHelp(
            "Turn paper into a clean PDF with your camera.",
            listOf(
                "Hold the phone above the page. A green outline shows when the page is found, and TalkBack says \"Page found\".",
                "Tap the big round button for each page, then tap Done. Turn on Auto capture at the top if you would like the photo taken for you. The gallery button beside the shutter adds photos you already have.",
                "Each page opens with the filter that suits it best (marked Recommended). Tap another filter to change just that page, or Use for all pages. Clean color, Bright color, Clean grey, Grey paper, Bold text and Black & white all flatten wrinkles and shadows.",
                "Swipe or use Previous and Next to check every page. Crop, rotate or retake any page you are not happy with.",
                "Tap Save, give your scan a name and keep PDF (or choose Images). To make the text searchable later, use the OCR PDF tool.",
            ),
            "Black & white gives the sharpest print. Need more pages later? Tap + at the top, or open the PDF and tap + Add pages › Scan.",
        )
        Tool.IMAGES_TO_PDF -> ToolHelp(
            "Put photos together into a single PDF.",
            listOf(
                "Choose your photos.",
                "Tap a photo to see it full size.",
                "Touch and hold a photo until the phone vibrates, then drag it, or use the arrows, to set the page order.",
                "Open Page settings to choose the page size, margins and a clean-up look.",
                "Tap Create PDF. $SAVED",
            ),
        )
        Tool.WORD_TO_PDF, Tool.PPT_TO_PDF, Tool.EXCEL_TO_PDF -> ToolHelp(
            "Turn an Office document into a PDF.",
            listOf(
                "Choose the file (.docx, .pptx or .xlsx).",
                "Tap Convert to PDF. $SAVED",
            ),
            "Old .doc, .ppt and .xls files need to be saved in the newer format first.",
        )
        Tool.PDF_TO_TEXT -> ToolHelp(
            "Read the text of any PDF, page by page, and fix it if needed.",
            listOf(
                "Choose the PDF and the document language.",
                "Tap Start reading. The first pages appear in a moment while the rest are prepared.",
                "Use Previous and Next to move between pages. Words the scanner wasn't sure about are highlighted.",
                "Switch to Edit to correct anything, then copy, share, or save as text, Word or Markdown.",
            ),
        )
        Tool.PDF_TO_WORD -> ToolHelp(
            "Get an editable Word document from a PDF.",
            listOf(
                "Choose the PDF and the document language (for scanned pages).",
                "Tap Convert to Word. Headings, paragraphs and Urdu text direction are kept.",
            ),
        )
        Tool.PDF_TO_PPT -> ToolHelp(
            "Make PowerPoint slides from PDF pages.",
            listOf(
                "Choose the PDF.",
                "Pick Editable text to get text boxes you can change, or Exact pictures for a perfect copy of each page.",
                "Tap Convert to PowerPoint. $SAVED",
            ),
        )
        Tool.PDF_TO_EXCEL -> ToolHelp(
            "Move tables from a PDF into a spreadsheet.",
            listOf("Choose the PDF.", "Tap Convert to Excel. Each page becomes a sheet; check the cells once in Excel."),
        )
        Tool.PDF_TO_IMAGES -> ToolHelp(
            "Save each page as a picture.",
            listOf("Choose the PDF.", "Pick JPG or PNG and the quality.", "Tap Convert to images. $SAVED"),
        )
        Tool.PDF_TO_PDFA -> ToolHelp(
            "Create an archive-friendly PDF for long-term keeping.",
            listOf("Choose the PDF.", "Pick Keep text (recommended) or Strict.", "Tap Convert to PDF/A."),
        )
        Tool.EDIT_PDF -> ToolHelp(
            "Write, draw and highlight on your PDF.",
            listOf(
                "Choose the PDF and go to the page you want.",
                "Pick a tool at the top: Pen, Highlight, Text, Box, Oval, Line or Arrow, and a colour.",
                "Draw on the page, or tap where text should go.",
                "Choose Move to select something and drag it, or use the arrow and size buttons below the page.",
                "Undo and Redo are at the top. Tap Save PDF when done. $SAVED",
            ),
            "Everything can also be added with the buttons under the page, without drawing.",
        )
        Tool.SIGN -> ToolHelp(
            "Sign documents beautifully in seconds.",
            listOf(
                "Choose the PDF and go to the page that needs your signature.",
                "Tap Signature: draw it, type your name, or reuse a saved one.",
                "Drag it into place, or use the arrows, and make it bigger or smaller.",
                "Tap Save signed PDF. $SAVED",
            ),
        )
        Tool.FILL_FORM -> ToolHelp(
            "Fill in a PDF form comfortably, one field at a time.",
            listOf(
                "Choose the form.",
                "Type into each field, tick the boxes and choose options.",
                "Turn on Flatten if the answers shouldn't be changed later.",
                "Tap Save filled form.",
            ),
        )
        Tool.ROTATE -> ToolHelp(
            "Turn pages the right way up.",
            listOf("Choose the PDF.", "Select the pages to turn, or select none to turn all of them.", "Tap Rotate left or right, then Save."),
        )
        Tool.PAGE_NUMBERS -> ToolHelp(
            "Number your pages, in English or Urdu style.",
            listOf("Choose the PDF.", "Pick the position, style and first number.", "Tap Add page numbers."),
        )
        Tool.WATERMARK -> ToolHelp(
            "Stamp a word or phrase across your pages.",
            listOf("Choose the PDF.", "Type the watermark in English or Urdu.", "Pick the position, colour, size and how see-through it is.", "Tap Add watermark."),
        )
        Tool.CROP -> ToolHelp(
            "Trim extra white space around pages.",
            listOf("Choose the PDF.", "Tap Detect margins automatically, or adjust the four sliders.", "Choose all pages or just this one, then tap Crop."),
        )
        Tool.PROTECT -> ToolHelp(
            "Keep a private document safe with a password.",
            listOf("Choose the PDF.", "Enter a password twice.", "Tap Protect PDF."),
            "Please remember the password: it can't be recovered.",
        )
        Tool.UNLOCK -> ToolHelp(
            "Remove the password from a PDF you're allowed to open.",
            listOf("Choose the PDF.", "Enter its current password.", "Tap Unlock PDF."),
        )
        Tool.REDACT -> ToolHelp(
            "Hide private details, such as phone numbers or CNIC numbers, permanently.",
            listOf(
                "Choose the PDF.",
                "Type the text to hide and tap search; every match is marked. Or drag boxes over areas on the page.",
                "Tap Redact. The hidden parts are gone for good.",
            ),
        )
        Tool.METADATA -> ToolHelp(
            "See and change the hidden details of a PDF, like title and author.",
            listOf("Choose the PDF.", "Edit the details, or turn on Remove all properties before sharing.", "Tap Save."),
        )
    }
