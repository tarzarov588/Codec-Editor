package dev.coding.codec

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Editable
import android.text.TextWatcher
import android.text.method.TextKeyListener
import android.util.AttributeSet
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import java.util.ArrayDeque

/**
 * Codec-editor
 *
 * Universal Android Code Editor.
 *
 * Version: 3.0.19.11-library
 * Namespace: dev.coding.codec
 * Organization: Corporação Abecáz
 *
 * Main editor component.
 */
class CodecEditor @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    companion object {
        const val VERSION = "3.0.19.11-library"

        const val LANGUAGE_PLAIN_TEXT = "plaintext"
        const val LANGUAGE_KOTLIN = "kotlin"
        const val LANGUAGE_JAVA = "java"
        const val LANGUAGE_C = "c"
        const val LANGUAGE_CPP = "cpp"
        const val LANGUAGE_PYTHON = "python"
        const val LANGUAGE_JAVASCRIPT = "javascript"
        const val LANGUAGE_TYPESCRIPT = "typescript"
        const val LANGUAGE_HTML = "html"
        const val LANGUAGE_CSS = "css"
        const val LANGUAGE_JSON = "json"
        const val LANGUAGE_XML = "xml"
        const val LANGUAGE_SQL = "sql"
        const val LANGUAGE_RUBY = "ruby"
        const val LANGUAGE_GO = "go"
        const val LANGUAGE_RUST = "rust"
        const val LANGUAGE_PHP = "php"
        const val LANGUAGE_SWIFT = "swift"
        const val LANGUAGE_DART = "dart"
    }

    private val density = resources.displayMetrics.density

    private val gutterWidth = (56 * density).toInt()

    private val editorInput: CodeInput

    private val lineNumberView: LineNumberView

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()

    private val maximumHistorySize = 200

    private var suppressHistory = false
    private var suppressAutoClose = false

    private var readOnly = false
    private var lineNumbersEnabled = true
    private var currentLineHighlightEnabled = true
    private var autoIndentEnabled = true
    private var autoClosingEnabled = true
    private var wordWrapEnabled = false

    private var currentLanguage = LANGUAGE_PLAIN_TEXT

    private var editorBackground = Color.WHITE
    private var editorForeground = Color.rgb(35, 35, 35)
    private var gutterForeground = Color.GRAY
    private var currentLineColor = 0x1833B864

    private var editorFontSize = 14f
    private var editorTypeface = Typeface.MONOSPACE

    private val commentPrefixes = mutableMapOf(
        LANGUAGE_KOTLIN to "//",
        LANGUAGE_JAVA to "//",
        LANGUAGE_C to "//",
        LANGUAGE_CPP to "//",
        LANGUAGE_JAVASCRIPT to "//",
        LANGUAGE_TYPESCRIPT to "//",
        LANGUAGE_GO to "//",
        LANGUAGE_RUST to "//",
        LANGUAGE_SWIFT to "//",
        LANGUAGE_DART to "//",
        LANGUAGE_PYTHON to "#",
        LANGUAGE_RUBY to "#",
        LANGUAGE_PHP to "//",
        LANGUAGE_SQL to "--",
        LANGUAGE_HTML to "<!--",
        LANGUAGE_XML to "<!--",
        LANGUAGE_CSS to "/*"
    )

    private val gutterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gutterForeground
        textSize = 12f * density
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.RIGHT
    }

    private val gutterBackgroundPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5F5F5.toInt()
            style = Paint.Style.FILL
        }

    private val gutterSeparatorPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE0E0E0.toInt()
            strokeWidth = density
        }

    private val currentLinePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = currentLineColor
            style = Paint.Style.FILL
        }

    init {
        clipChildren = true
        clipToPadding = true

        editorInput = CodeInput(
            context,
            attrs,
            defStyleAttr
        )

        lineNumberView = LineNumberView(context)

        editorInput.setPadding(
            (12 * density).toInt(),
            (12 * density).toInt(),
            (12 * density).toInt(),
            (12 * density).toInt()
        )

        editorInput.typeface = editorTypeface
        editorInput.textSize = editorFontSize
        editorInput.setTextColor(editorForeground)
        editorInput.setBackgroundColor(editorBackground)

        editorInput.gravity = Gravity.TOP or Gravity.START

        editorInput.inputType =
            android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS

        editorInput.imeOptions =
            EditorInfo.IME_FLAG_NO_EXTRACT_UI

        editorInput.setSingleLine(false)
        editorInput.setHorizontallyScrolling(true)

        editorInput.isVerticalScrollBarEnabled = true
        editorInput.isHorizontalScrollBarEnabled = true

        editorInput.addTextChangedListener(
            object : TextWatcher {

                private var previousText = ""

                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int
                ) {
                    previousText = s?.toString() ?: ""
                }

                override fun onTextChanged(
                    s: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int
                ) {
                    if (!suppressHistory) {
                        recordHistory(previousText)
                    }

                    lineNumberView.invalidate()
                    editorInput.invalidate()
                }

                override fun afterTextChanged(
                    editable: Editable?
                ) {
                    lineNumberView.invalidate()
                }
            }
        )

        editorInput.setOnScrollChangeListener {
                _, _, _, _, _ ->
            lineNumberView.invalidate()
        }

        addView(
            editorInput,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            ).apply {
                leftMargin = gutterWidth
            }
        )

        addView(
            lineNumberView,
            LayoutParams(
                gutterWidth,
                LayoutParams.MATCH_PARENT
            ).apply {
                gravity = Gravity.START
            }
        )

        undoStack.addLast("")

        updateWordWrap()
    }

    // ---------------------------------------------------------
    // INTERNAL EDITOR
    // ---------------------------------------------------------

    private inner class CodeInput(
        context: Context,
        attrs: AttributeSet?,
        defStyleAttr: Int
    ) : EditText(context, attrs, defStyleAttr) {

        override fun onDraw(canvas: Canvas) {
            val textLayout = layout

            if (currentLineHighlightEnabled && textLayout != null) {
                val cursor = selectionStart

                if (cursor >= 0) {
                    val line = textLayout.getLineForOffset(cursor)

                    val top = textLayout.getLineTop(line).toFloat()
                    val bottom = textLayout.getLineBottom(line).toFloat()

                    canvas.drawRect(
                        0f,
                        top,
                        width.toFloat(),
                        bottom,
                        currentLinePaint
                    )
                }
            }

            super.onDraw(canvas)
        }

        override fun onKeyDown(
            keyCode: Int,
            event: KeyEvent?
        ): Boolean {

            if (readOnly) {
                return true
            }

            if (
                keyCode == KeyEvent.KEYCODE_ENTER &&
                autoIndentEnabled
            ) {
                insertIndentedNewLine()
                return true
            }

            if (
                keyCode == KeyEvent.KEYCODE_TAB &&
                event?.action == KeyEvent.ACTION_DOWN
            ) {
                insertText("    ")
                return true
            }

            return super.onKeyDown(keyCode, event)
        }

        override fun onTextChanged(
            text: CharSequence?,
            start: Int,
            lengthBefore: Int,
            lengthAfter: Int
        ) {
            super.onTextChanged(
                text,
                start,
                lengthBefore,
                lengthAfter
            )

            if (
                !autoClosingEnabled ||
                readOnly ||
                suppressAutoClose ||
                lengthAfter != 1 ||
                lengthBefore != 0
            ) {
                return
            }

            val source = text?.toString() ?: return

            if (start >= source.length) return

            val closing = when (source[start]) {
                '(' -> ")"
                '[' -> "]"
                '{' -> "}"
                '"' -> "\""
                '\'' -> "'"
                else -> null
            } ?: return

            suppressAutoClose = true

            try {
                val position = start + 1

                this.text?.insert(position, closing)

                setSelection(position)
            } finally {
                suppressAutoClose = false
            }
        }
    }

    // ---------------------------------------------------------
    // LINE NUMBERS
    // ---------------------------------------------------------

    private inner class LineNumberView(
        context: Context
    ) : View(context) {

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            canvas.drawRect(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                gutterBackgroundPaint
            )

            canvas.drawLine(
                width - density,
                0f,
                width - density,
                height.toFloat(),
                gutterSeparatorPaint
            )

            if (!lineNumbersEnabled) return

            val textLayout = editorInput.layout ?: return

            val firstLine = textLayout.getLineForVertical(
                editorInput.scrollY.coerceAtLeast(0)
            )

            val lastLine = textLayout.getLineForVertical(
                (editorInput.scrollY + editorInput.height)
                    .coerceAtLeast(0)
            )

            val cursor = editorInput.selectionStart

            val currentLine = if (cursor >= 0) {
                textLayout.getLineForOffset(cursor)
            } else {
                -1
            }

            for (line in firstLine..lastLine) {
                if (line >= textLayout.lineCount) break

                val baseline =
                    textLayout.getLineBaseline(line).toFloat() -
                        editorInput.scrollY

                gutterPaint.color =
                    if (line == currentLine) {
                        editorForeground
                    } else {
                        gutterForeground
                    }

                canvas.drawText(
                    (line + 1).toString(),
                    width - (10 * density),
                    baseline,
                    gutterPaint
                )
            }
        }
    }

    // ---------------------------------------------------------
    // HISTORY
    // ---------------------------------------------------------

    private fun recordHistory(previousText: String) {
        if (suppressHistory) return

        if (undoStack.peekLast() == previousText) return

        undoStack.addLast(previousText)

        while (undoStack.size > maximumHistorySize) {
            undoStack.removeFirst()
        }

        redoStack.clear()
    }

    private fun replaceDocument(
        content: String,
        clearHistory: Boolean
    ) {
        suppressHistory = true

        try {
            editorInput.setText(content)
            editorInput.setSelection(content.length)
        } finally {
            suppressHistory = false
        }

        if (clearHistory) {
            undoStack.clear()
            redoStack.clear()
            undoStack.addLast(content)
        }

        lineNumberView.invalidate()
        editorInput.invalidate()
    }

    fun undo(): Boolean {
        if (undoStack.size <= 1) return false

        val current = getEditorText()

        redoStack.addLast(current)

        undoStack.removeLast()

        val previous = undoStack.peekLast() ?: ""

        replaceDocument(previous, false)

        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false

        val next = redoStack.removeLast()

        undoStack.addLast(getEditorText())

        replaceDocument(next, false)

        return true
    }

    fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
        undoStack.addLast(getEditorText())
    }

    // ---------------------------------------------------------
    // DOCUMENT API
    // ---------------------------------------------------------

    fun getEditorText(): String {
        return editorInput.text?.toString() ?: ""
    }

    fun setEditorText(content: String) {
        replaceDocument(content, true)
    }

    fun clearEditor() {
        setEditorText("")
    }

    fun insertText(content: String) {
        if (readOnly) return

        val start = editorInput.selectionStart.coerceAtLeast(0)
        val end = editorInput.selectionEnd.coerceAtLeast(start)

        editorInput.text?.replace(start, end, content)

        val newPosition = start + content.length

        editorInput.setSelection(
            newPosition.coerceAtMost(editorInput.text?.length ?: 0)
        )
    }

    fun appendText(content: String) {
        if (readOnly) return

        val length = editorInput.text?.length ?: 0

        editorInput.text?.insert(length, content)

        editorInput.setSelection(
            editorInput.text?.length ?: 0
        )
    }

    fun getTextView(): EditText {
        return editorInput
    }

    fun getEditorVersion(): String {
        return VERSION
    }

    // ---------------------------------------------------------
    // READ ONLY
    // ---------------------------------------------------------

    fun setReadOnly(enabled: Boolean) {
        readOnly = enabled

        if (enabled) {
            editorInput.keyListener = null
            editorInput.isCursorVisible = false
        } else {
            editorInput.keyListener = TextKeyListener.getInstance()
            editorInput.isCursorVisible = true
        }

        editorInput.isFocusable = true
        editorInput.isFocusableInTouchMode = true
    }

    fun isReadOnly(): Boolean {
        return readOnly
    }

    // ---------------------------------------------------------
    // AUTO INDENTATION
    // ---------------------------------------------------------

    private fun insertIndentedNewLine() {
        val source = getEditorText()

        val cursor = editorInput.selectionStart.coerceAtLeast(0)

        val lineStart = source.lastIndexOf('\n', cursor - 1) + 1

        val currentLine = source.substring(lineStart, cursor)

        val indentation = currentLine.takeWhile {
            it == ' ' || it == '\t'
        }

        val trimmed = currentLine.trimEnd()

        val extraIndent =
            if (
                trimmed.endsWith("{") ||
                trimmed.endsWith("[") ||
                trimmed.endsWith("(") ||
                trimmed.endsWith(":")
            ) {
                "    "
            } else {
                ""
            }

        insertText("\n$indentation$extraIndent")
    }

    fun setAutoIndentEnabled(enabled: Boolean) {
        autoIndentEnabled = enabled
    }

    fun isAutoIndentEnabled(): Boolean {
        return autoIndentEnabled
    }

    // ---------------------------------------------------------
    // AUTOMATIC CLOSING
    // ---------------------------------------------------------

    fun setAutoClosingEnabled(enabled: Boolean) {
        autoClosingEnabled = enabled
    }

    fun isAutoClosingEnabled(): Boolean {
        return autoClosingEnabled
    }

    // ---------------------------------------------------------
    // LANGUAGE
    // ---------------------------------------------------------

    fun setLanguage(language: String) {
        currentLanguage = language.lowercase()
    }

    fun getLanguage(): String {
        return currentLanguage
    }

    fun registerCommentPrefix(
        language: String,
        prefix: String
    ) {
        require(language.isNotBlank()) {
            "Language cannot be empty."
        }

        require(prefix.isNotEmpty()) {
            "Comment prefix cannot be empty."
        }

        commentPrefixes[language.lowercase()] = prefix
    }

    fun getCommentPrefix(language: String): String? {
        return commentPrefixes[language.lowercase()]
    }

    // ---------------------------------------------------------
    // COMMENTS
    // ---------------------------------------------------------

    fun toggleLineComment(): Boolean {
        if (readOnly) return false

        val prefix = commentPrefixes[currentLanguage] ?: return false

        val source = getEditorText()

        val selectionStart = editorInput.selectionStart.coerceAtLeast(0)
        val selectionEnd = editorInput.selectionEnd.coerceAtLeast(selectionStart)

        val start = source.lastIndexOf('\n', selectionStart - 1) + 1

        val endIndex = source.indexOf('\n', selectionEnd)

        val end = if (endIndex < 0) {
            source.length
        } else {
            endIndex
        }

        val selectedLines = source.substring(start, end)
            .split('\n')

        val allCommented = selectedLines
            .filter { it.isNotBlank() }
            .all { it.trimStart().startsWith(prefix) }

        val replacement = selectedLines.map { line ->
            if (line.isBlank()) {
                line
            } else if (allCommented) {
                val leadingSpaces = line.takeWhile {
                    it == ' ' || it == '\t'
                }

                val remaining = line.substring(leadingSpaces.length)

                leadingSpaces + remaining
                    .removePrefix(prefix)
                    .removePrefix(" ")
            } else {
                val leadingSpaces = line.takeWhile {
                    it == ' ' || it == '\t'
                }

                leadingSpaces + prefix + " " +
                    line.substring(leadingSpaces.length)
            }
        }.joinToString("\n")

        val originalCursor = selectionStart

        editorInput.text?.replace(start, end, replacement)

        editorInput.setSelection(
            (originalCursor + replacement.length -
                (end - start)).coerceIn(
                0,
                editorInput.text?.length ?: 0
            )
        )

        return true
    }

    // ---------------------------------------------------------
    // SEARCH
    // ---------------------------------------------------------

    fun findAll(
        query: String,
        ignoreCase: Boolean = true
    ): List<Int> {
        if (query.isEmpty()) return emptyList()

        val options = if (ignoreCase) {
            setOf(RegexOption.IGNORE_CASE)
        } else {
            emptySet()
        }

        return Regex(
            Regex.escape(query),
            options
        ).findAll(getEditorText())
            .map { it.range.first }
            .toList()
    }

    fun findNext(
        query: String,
        ignoreCase: Boolean = true
    ): Int {
        if (query.isEmpty()) return -1

        val source = getEditorText()

        val cursor = editorInput.selectionEnd.coerceAtLeast(0)

        var index = source.indexOf(
            query,
            cursor,
            ignoreCase
        )

        if (index < 0) {
            index = source.indexOf(
                query,
                0,
                ignoreCase
            )
        }

        if (index >= 0) {
            editorInput.requestFocus()
            editorInput.setSelection(
                index,
                index + query.length
            )
        }

        return index
    }

    fun replaceCurrent(
        replacement: String
    ): Boolean {
        if (readOnly) return false

        val start = editorInput.selectionStart
        val end = editorInput.selectionEnd

        if (start < 0 || end <= start) return false

        editorInput.text?.replace(start, end, replacement)

        editorInput.setSelection(start + replacement.length)

        return true
    }

    fun replaceAll(
        search: String,
        replacement: String,
        ignoreCase: Boolean = true
    ): Int {
        if (readOnly || search.isEmpty()) return 0

        val options = if (ignoreCase) {
            setOf(RegexOption.IGNORE_CASE)
        } else {
            emptySet()
        }

        val regex = Regex(
            Regex.escape(search),
            options
        )

        val source = getEditorText()

        val count = regex.findAll(source).count()

        if (count > 0) {
            setEditorText(
                regex.replace(source) {
                    replacement
                }
            )
        }

        return count
    }

    // ---------------------------------------------------------
    // SELECTION
    // ---------------------------------------------------------

    fun selectAllCode() {
        editorInput.selectAll()
    }

    fun getSelectionText(): String {
        val start = editorInput.selectionStart
        val end = editorInput.selectionEnd

        if (start < 0 || end <= start) return ""

        return getEditorText().substring(start, end)
    }

    fun setCursorPosition(position: Int) {
        val length = editorInput.text?.length ?: 0

        editorInput.setSelection(
            position.coerceIn(0, length)
        )
    }

    fun getCursorPosition(): Int {
        return editorInput.selectionStart
    }

    // ---------------------------------------------------------
    // LINE INFORMATION
    // ---------------------------------------------------------

    fun getLineCountValue(): Int {
        return editorInput.lineCount
    }

    fun getCurrentLine(): Int {
        val cursor = editorInput.selectionStart.coerceAtLeast(0)

        return getEditorText()
            .take(cursor)
            .count { it == '\n' } + 1
    }

    fun getCurrentColumn(): Int {
        val cursor = editorInput.selectionStart.coerceAtLeast(0)

        val source = getEditorText()

        val lineStart = source.lastIndexOf('\n', cursor - 1) + 1

        return cursor - lineStart + 1
    }

    fun getLineText(lineNumber: Int): String? {
        if (lineNumber < 1) return null

        return getEditorText()
            .split('\n')
            .getOrNull(lineNumber - 1)
    }

    fun goToLine(lineNumber: Int): Boolean {
        if (lineNumber < 1) return false

        val lines = getEditorText().split('\n')

        if (lineNumber > lines.size) return false

        var position = 0

        for (index in 0 until lineNumber - 1) {
            position += lines[index].length + 1
        }

        editorInput.requestFocus()
        editorInput.setSelection(position)

        val textLayout = editorInput.layout

        if (textLayout != null) {
            val line = textLayout.getLineForOffset(position)

            editorInput.scrollTo(
                0,
                textLayout.getLineTop(line)
            )
        }

        return true
    }

    // ---------------------------------------------------------
    // LINE NUMBERS
    // ---------------------------------------------------------

    fun setLineNumbersEnabled(enabled: Boolean) {
        lineNumbersEnabled = enabled

        lineNumberView.visibility =
            if (enabled) View.VISIBLE else View.GONE

        lineNumberView.invalidate()
    }

    fun areLineNumbersEnabled(): Boolean {
        return lineNumbersEnabled
    }

    // ---------------------------------------------------------
    // CURRENT LINE
    // ---------------------------------------------------------

    fun setCurrentLineHighlightEnabled(enabled: Boolean) {
        currentLineHighlightEnabled = enabled
        editorInput.invalidate()
    }

    fun isCurrentLineHighlightEnabled(): Boolean {
        return currentLineHighlightEnabled
    }

    // ---------------------------------------------------------
    // WORD WRAP
    // ---------------------------------------------------------

    private fun updateWordWrap() {
        editorInput.setHorizontallyScrolling(!wordWrapEnabled)
    }

    fun setWordWrapEnabled(enabled: Boolean) {
        wordWrapEnabled = enabled
        updateWordWrap()
    }

    fun isWordWrapEnabled(): Boolean {
        return wordWrapEnabled
    }

    // ---------------------------------------------------------
    // FONT
    // ---------------------------------------------------------

    fun setEditorFontSize(sizeSp: Float) {
        require(sizeSp in 6f..72f) {
            "Font size must be between 6sp and 72sp."
        }

        editorFontSize = sizeSp
        editorInput.textSize = sizeSp
        lineNumberView.invalidate()
    }

    fun getEditorFontSize(): Float {
        return editorFontSize
    }

    fun setEditorTypeface(typeface: Typeface) {
        editorTypeface = typeface
        editorInput.typeface = typeface
        lineNumberView.invalidate()
    }

    fun getEditorTypeface(): Typeface {
        return editorTypeface
    }

    // ---------------------------------------------------------
    // THEME
    // ---------------------------------------------------------

    fun setEditorTheme(
        background: Int,
        foreground: Int,
        gutter: Int
    ) {
        editorBackground = background
        editorForeground = foreground
        gutterForeground = gutter

        editorInput.setBackgroundColor(background)
        editorInput.setTextColor(foreground)

        gutterPaint.color = gutter
        lineNumberView.invalidate()

        invalidate()
    }

    fun setCurrentLineColor(color: Int) {
        currentLineColor = color
        currentLinePaint.color = color
        editorInput.invalidate()
    }

    fun getEditorBackgroundColor(): Int {
        return editorBackground
    }

    fun getEditorForegroundColor(): Int {
        return editorForeground
    }

    // ---------------------------------------------------------
    // SCROLLING
    // ---------------------------------------------------------

    fun scrollToLine(lineNumber: Int): Boolean {
        return goToLine(lineNumber)
    }

    fun scrollToPosition(
        horizontal: Int,
        vertical: Int
    ) {
        editorInput.scrollTo(
            horizontal.coerceAtLeast(0),
            vertical.coerceAtLeast(0)
        )

        lineNumberView.invalidate()
    }

    // ---------------------------------------------------------
    // INPUT ACCESS
    // ---------------------------------------------------------

    fun requestEditorFocus(): Boolean {
        return editorInput.requestFocus()
    }

    fun hasEditorFocus(): Boolean {
        return editorInput.hasFocus()
    }

    fun setEditorEnabled(enabled: Boolean) {
        editorInput.isEnabled = enabled
    }

    // ---------------------------------------------------------
    // CLEANUP
    // ---------------------------------------------------------

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
    }
}
