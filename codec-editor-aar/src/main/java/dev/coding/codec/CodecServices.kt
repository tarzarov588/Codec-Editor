package dev.coding.codec

import android.content.Context
import android.net.Uri
import android.graphics.Color
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Codec-editor Services
 *
 * Version: 3.0.19.11-library
 * Namespace: dev.coding.codec
 *
 * Services:
 * - Syntax
 * - Autocomplete
 * - Diagnostics
 * - Formatting
 * - Language registry
 * - Search and replace
 * - File operations
 * - Document recovery
 * - Plugin management
 * - Language Server Protocol
 */
object CodecServices {

    const val VERSION = "3.0.19.11-library"

    // =========================================================
    // COMMON MODELS
    // =========================================================

    enum class Severity {
        ERROR,
        WARNING,
        INFORMATION,
        HINT
    }

    data class Diagnostic(
        val line: Int,
        val column: Int,
        val message: String,
        val severity: Severity,
        val source: String = "Codec-editor"
    )

    data class Completion(
        val label: String,
        val insertText: String = label,
        val detail: String = "",
        val priority: Int = 0
    )

    data class TextRange(
        val start: Int,
        val end: Int
    )

    data class SearchResult(
        val range: TextRange,
        val matchedText: String
    )

    data class LanguageDefinition(
        val id: String,
        val displayName: String,
        val extensions: Set<String>,
        val keywords: Set<String>,
        val lineComment: String? = null,
        val blockCommentStart: String? = null,
        val blockCommentEnd: String? = null
    )

    // =========================================================
    // EXECUTION
    // =========================================================

    private val executor: ExecutorService =
        Executors.newCachedThreadPool()

    fun <T> executeAsync(
        operation: () -> T
    ): CompletableFuture<T> {
        return CompletableFuture.supplyAsync(
            operation,
            executor
        )
    }

    // =========================================================
    // LANGUAGE REGISTRY
    // =========================================================

    object LanguageService {

        private val languages =
            mutableMapOf<String, LanguageDefinition>()

        init {
            registerDefaults()
        }

        private fun registerDefaults() {

            val common = mapOf(
                "kotlin" to setOf(
                    "fun", "val", "var", "class",
                    "object", "interface", "return",
                    "if", "else", "when", "for",
                    "while", "do", "try", "catch",
                    "finally", "throw", "import",
                    "package", "public", "private",
                    "protected", "internal", "override",
                    "suspend", "data", "enum", "sealed",
                    "open", "abstract", "true", "false",
                    "null", "this", "super"
                ),

                "java" to setOf(
                    "class", "interface", "enum",
                    "public", "private", "protected",
                    "static", "final", "void", "int",
                    "long", "float", "double", "boolean",
                    "char", "return", "new", "this",
                    "super", "if", "else", "switch",
                    "case", "for", "while", "try",
                    "catch", "throw", "throws", "import",
                    "package", "extends", "implements"
                ),

                "python" to setOf(
                    "def", "class", "return", "if",
                    "elif", "else", "for", "while",
                    "break", "continue", "pass",
                    "import", "from", "as", "try",
                    "except", "finally", "raise",
                    "with", "lambda", "yield",
                    "global", "nonlocal", "True",
                    "False", "None"
                ),

                "javascript" to setOf(
                    "const", "let", "var", "function",
                    "return", "class", "extends", "new",
                    "this", "if", "else", "switch",
                    "case", "for", "while", "do",
                    "try", "catch", "finally", "throw",
                    "import", "export", "default",
                    "async", "await", "true", "false",
                    "null", "undefined"
                ),

                "c" to setOf(
                    "int", "char", "float", "double",
                    "void", "long", "short", "unsigned",
                    "signed", "const", "static", "extern",
                    "return", "if", "else", "switch",
                    "case", "for", "while", "do",
                    "break", "continue", "struct",
                    "typedef", "enum", "sizeof"
                ),

                "rust" to setOf(
                    "fn", "let", "mut", "pub", "struct",
                    "enum", "impl", "trait", "use",
                    "mod", "match", "if", "else",
                    "loop", "while", "for", "in",
                    "return", "self", "Self", "async",
                    "await", "move", "const", "static"
                ),

                "go" to setOf(
                    "package", "import", "func", "var",
                    "const", "type", "struct", "interface",
                    "return", "if", "else", "switch",
                    "case", "for", "range", "go",
                    "defer", "select", "chan", "map"
                )
            )

            val extensions = mapOf(
                "kotlin" to setOf("kt", "kts"),
                "java" to setOf("java"),
                "python" to setOf("py", "pyw"),
                "javascript" to setOf("js", "mjs", "cjs"),
                "typescript" to setOf("ts", "tsx"),
                "c" to setOf("c", "h"),
                "cpp" to setOf("cpp", "cc", "cxx", "hpp", "hh"),
                "rust" to setOf("rs"),
                "go" to setOf("go"),
                "html" to setOf("html", "htm"),
                "css" to setOf("css"),
                "json" to setOf("json"),
                "xml" to setOf("xml"),
                "sql" to setOf("sql"),
                "ruby" to setOf("rb"),
                "php" to setOf("php"),
                "swift" to setOf("swift"),
                "dart" to setOf("dart")
            )

            val comments = mapOf(
                "kotlin" to "//",
                "java" to "//",
                "javascript" to "//",
                "typescript" to "//",
                "c" to "//",
                "cpp" to "//",
                "rust" to "//",
                "go" to "//",
                "python" to "#",
                "ruby" to "#",
                "sql" to "--",
                "php" to "//"
            )

            val ids = extensions.keys

            for (id in ids) {
                languages[id] = LanguageDefinition(
                    id = id,
                    displayName = id.replaceFirstChar {
                        it.uppercase()
                    },
                    extensions = extensions[id] ?: emptySet(),
                    keywords = common[id] ?: emptySet(),
                    lineComment = comments[id]
                )
            }
        }

        @Synchronized
        fun register(language: LanguageDefinition) {
            require(language.id.isNotBlank())
            languages[language.id.lowercase()] =
                language.copy(id = language.id.lowercase())
        }

        @Synchronized
        fun unregister(id: String): Boolean {
            return languages.remove(id.lowercase()) != null
        }

        @Synchronized
        fun get(id: String): LanguageDefinition? {
            return languages[id.lowercase()]
        }

        @Synchronized
        fun getAll(): List<LanguageDefinition> {
            return languages.values.toList()
        }

        @Synchronized
        fun detectFromFileName(fileName: String): LanguageDefinition? {
            val extension = fileName
                .substringAfterLast('.', "")
                .lowercase()

            return languages.values.firstOrNull {
                extension in it.extensions
            }
        }
    }

    // =========================================================
    // SYNTAX HIGHLIGHTING
    // =========================================================

    object SyntaxService {

        data class Theme(
            val keyword: Int = Color.rgb(150, 70, 190),
            val string: Int = Color.rgb(40, 140, 80),
            val number: Int = Color.rgb(210, 110, 40),
            val comment: Int = Color.GRAY,
            val operator: Int = Color.rgb(190, 70, 70),
            val identifier: Int = Color.rgb(35, 35, 35)
        )

        private val themes = mutableMapOf<String, Theme>()

        fun setTheme(
            language: String,
            theme: Theme
        ) {
            themes[language.lowercase()] = theme
        }

        fun getTheme(language: String): Theme {
            return themes[language.lowercase()] ?: Theme()
        }

        fun highlight(
            source: String,
            language: String
        ): SpannableString {

            val result = SpannableString(source)

            val definition =
                LanguageService.get(language)

            val theme = getTheme(language)

            fun apply(
                regex: Regex,
                color: Int
            ) {
                regex.findAll(source).forEach { match ->
                    result.setSpan(
                        ForegroundColorSpan(color),
                        match.range.first,
                        match.range.last + 1,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }

            // Strings
            apply(
                Regex(
                    "\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'"
                ),
                theme.string
            )

            // Numbers
            apply(
                Regex(
                    "\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b"
                ),
                theme.number
            )

            // Keywords
            if (definition != null &&
                definition.keywords.isNotEmpty()
            ) {
                val keywords = definition.keywords
                    .joinToString("|") {
                        Regex.escape(it)
                    }

                apply(
                    Regex("\\b($keywords)\\b"),
                    theme.keyword
                )
            }

            // Line comments
            val commentPrefix = definition?.lineComment

            if (!commentPrefix.isNullOrEmpty()) {
                apply(
                    Regex(
                        "${Regex.escape(commentPrefix)}[^\\n]*"
                    ),
                    theme.comment
                )
            }

            // Block comments
            val blockStart = definition?.blockCommentStart
            val blockEnd = definition?.blockCommentEnd

            if (!blockStart.isNullOrEmpty() &&
                !blockEnd.isNullOrEmpty()
            ) {
                apply(
                    Regex(
                        "${Regex.escape(blockStart)}[\\s\\S]*?${Regex.escape(blockEnd)}"
                    ),
                    theme.comment
                )
            }

            // Operators
            apply(
                Regex("[+\\-*/%=<>!&|^~]+"),
                theme.operator
            )

            return result
        }
    }

    // =========================================================
    // AUTOCOMPLETE
    // =========================================================

    object AutocompleteService {

        fun interface Provider {
            fun complete(
                source: String,
                prefix: String,
                cursor: Int
            ): List<Completion>
        }

        private val providers =
            mutableListOf<Provider>()

        @Synchronized
        fun registerProvider(provider: Provider) {
            providers.add(provider)
        }

        @Synchronized
        fun unregisterProvider(provider: Provider) {
            providers.remove(provider)
        }

        fun getCompletions(
            source: String,
            language: String,
            cursor: Int
        ): List<Completion> {

            if (cursor !in 0..source.length) {
                return emptyList()
            }

            val prefix = source
                .substring(0, cursor)
                .takeLastWhile {
                    it.isLetterOrDigit() || it == '_'
                }

            if (prefix.isEmpty()) {
                return emptyList()
            }

            val results = mutableListOf<Completion>()

            val definition =
                LanguageService.get(language)

            definition?.keywords?.forEach { keyword ->
                if (keyword.startsWith(
                        prefix,
                        ignoreCase = true
                    )
                ) {
                    results.add(
                        Completion(
                            label = keyword,
                            priority = 10
                        )
                    )
                }
            }

            providers.forEach { provider ->
                results.addAll(
                    provider.complete(
                        source,
                        prefix,
                        cursor
                    )
                )
            }

            return results
                .distinctBy { it.insertText }
                .sortedByDescending { it.priority }
        }
    }

    // =========================================================
    // DIAGNOSTICS
    // =========================================================

    object DiagnosticService {

        fun interface Analyzer {
            fun analyze(source: String): List<Diagnostic>
        }

        private val analyzers =
            mutableListOf<Analyzer>()

        @Synchronized
        fun registerAnalyzer(analyzer: Analyzer) {
            analyzers.add(analyzer)
        }

        @Synchronized
        fun unregisterAnalyzer(analyzer: Analyzer) {
            analyzers.remove(analyzer)
        }

        fun analyze(source: String): List<Diagnostic> {
            val results = mutableListOf<Diagnostic>()

            analyzers.forEach { analyzer ->
                results.addAll(analyzer.analyze(source))
            }

            return results.sortedWith(
                compareBy<Diagnostic> {
                    it.line
                }.thenBy {
                    it.column
                }
            )
        }

        fun validateBrackets(
            source: String
        ): List<Diagnostic> {

            val results = mutableListOf<Diagnostic>()
            val stack = ArrayDeque<Pair<Char, Int>>()

            var inString: Char? = null
            var inLineComment = false
            var escaped = false

            var line = 1
            var column = 1

            for (character in source) {

                if (character == '\n') {
                    line++
                    column = 1
                    inLineComment = false
                    escaped = false
                    continue
                }

                if (inLineComment) {
                    column++
                    continue
                }

                if (inString != null) {
                    if (escaped) {
                        escaped = false
                    } else if (character == '\\') {
                        escaped = true
                    } else if (character == inString) {
                        inString = null
                    }

                    column++
                    continue
                }

                when (character) {
                    '"', '\'' -> inString = character

                    '(' , '[', '{' -> {
                        stack.addLast(character to line)
                    }

                    ')', ']', '}' -> {
                        val expected = when (character) {
                            ')' -> '('
                            ']' -> '['
                            else -> '{'
                        }

                        if (stack.isEmpty()) {
                            results.add(
                                Diagnostic(
                                    line,
                                    column,
                                    "Unexpected closing bracket: $character",
                                    Severity.ERROR
                                )
                            )
                        } else {
                            val opening = stack.removeLast()

                            if (opening.first != expected) {
                                results.add(
                                    Diagnostic(
                                        line,
                                        column,
                                        "Mismatched bracket: $character",
                                        Severity.ERROR
                                    )
                                )
                            }
                        }
                    }
                }

                column++
            }

            stack.forEach { opening ->
                results.add(
                    Diagnostic(
                        opening.second,
                        1,
                        "Unclosed bracket: ${opening.first}",
                        Severity.ERROR
                    )
                )
            }

            return results
        }
    }

    // =========================================================
    // FORMATTING
    // =========================================================

    object FormattingService {

        fun interface Formatter {
            fun format(source: String): String
        }

        private val formatters =
            mutableMapOf<String, Formatter>()

        @Synchronized
        fun register(
            language: String,
            formatter: Formatter
        ) {
            formatters[language.lowercase()] = formatter
        }

        @Synchronized
        fun unregister(language: String) {
            formatters.remove(language.lowercase())
        }

        fun format(
            source: String,
            language: String
        ): String {

            val formatter =
                formatters[language.lowercase()]
                ?: throw UnsupportedOperationException(
                    "No formatter registered for $language."
                )

            return formatter.format(source)
        }

        fun normalizeLineEndings(
            source: String,
            lineEnding: String = "\n"
        ): String {
            return source
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .replace("\n", lineEnding)
        }

        fun removeTrailingWhitespace(
            source: String
        ): String {
            return source
                .lines()
                .joinToString("\n") {
                    it.trimEnd()
                }
        }
    }

    // =========================================================
    // SEARCH
    // =========================================================

    object SearchService {

        fun findAll(
            source: String,
            query: String,
            ignoreCase: Boolean = true
        ): List<SearchResult> {

            if (query.isEmpty()) return emptyList()

            val options = if (ignoreCase) {
                setOf(RegexOption.IGNORE_CASE)
            } else {
                emptySet()
            }

            return Regex(
                Regex.escape(query),
                options
            ).findAll(source).map {
                SearchResult(
                    TextRange(
                        it.range.first,
                        it.range.last + 1
                    ),
                    it.value
                )
            }.toList()
        }

        fun findRegex(
            source: String,
            pattern: String,
            ignoreCase: Boolean = false
        ): List<SearchResult> {

            val options = if (ignoreCase) {
                setOf(RegexOption.IGNORE_CASE)
            } else {
                emptySet()
            }

            val regex = Regex(pattern, options)

            return regex.findAll(source).map {
                SearchResult(
                    TextRange(
                        it.range.first,
                        it.range.last + 1
                    ),
                    it.value
                )
            }.toList()
        }

        fun replaceAll(
            source: String,
            query: String,
            replacement: String,
            ignoreCase: Boolean = true
        ): String {

            if (query.isEmpty()) return source

            val options = if (ignoreCase) {
                setOf(RegexOption.IGNORE_CASE)
            } else {
                emptySet()
            }

            return Regex(
                Regex.escape(query),
                options
            ).replace(source) {
                replacement
            }
        }
    }

    // =========================================================
    // FILE SERVICE
    // =========================================================

    object FileService {

        data class Document(
            val content: String,
            val charset: String = "UTF-8",
            val uri: Uri
        )

        fun read(
            context: Context,
            uri: Uri,
            charset: Charset = Charsets.UTF_8
        ): Document {

            val content = context.contentResolver
                .openInputStream(uri)
                ?.bufferedReader(charset)
                ?.use {
                    it.readText()
                }
                ?: throw IllegalStateException(
                    "Unable to open document: $uri"
                )

            return Document(
                content = content,
                charset = charset.name(),
                uri = uri
            )
        }

        fun write(
            context: Context,
            uri: Uri,
            content: String,
            charset: Charset = Charsets.UTF_8
        ) {
            val stream = context.contentResolver
                .openOutputStream(uri, "wt")
                ?: throw IllegalStateException(
                    "Unable to write document: $uri"
                )

            stream.bufferedWriter(charset).use {
                it.write(content)
                it.flush()
            }
        }

        fun readAsync(
            context: Context,
            uri: Uri
        ): CompletableFuture<Document> {
            return executeAsync {
                read(context, uri)
            }
        }

        fun writeAsync(
            context: Context,
            uri: Uri,
            content: String
        ): CompletableFuture<Unit> {
            return executeAsync {
                write(context, uri, content)
            }
        }
    }

    // =========================================================
    // DOCUMENT RECOVERY
    // =========================================================

    object RecoveryService {

        private const val PREFERENCES =
            "codec_editor_recovery"

        fun save(
            context: Context,
            documentId: String,
            content: String
        ) {
            require(documentId.isNotBlank())

            context.getSharedPreferences(
                PREFERENCES,
                Context.MODE_PRIVATE
            ).edit()
                .putString(documentId, content)
                .apply()
        }

        fun restore(
            context: Context,
            documentId: String
        ): String? {

            return context.getSharedPreferences(
                PREFERENCES,
                Context.MODE_PRIVATE
            ).getString(documentId, null)
        }

        fun delete(
            context: Context,
            documentId: String
        ) {
            context.getSharedPreferences(
                PREFERENCES,
                Context.MODE_PRIVATE
            ).edit()
                .remove(documentId)
                .apply()
        }

        fun clear(context: Context) {
            context.getSharedPreferences(
                PREFERENCES,
                Context.MODE_PRIVATE
            ).edit()
                .clear()
                .apply()
        }
    }

    // =========================================================
    // PLUGIN SERVICE
    // =========================================================

    object PluginService {

        interface Plugin {
            val id: String
            val version: String

            fun onEnable(context: Context)

            fun onDisable()
        }

        private val plugins =
            mutableMapOf<String, Plugin>()

        @Synchronized
        fun register(
            plugin: Plugin,
            context: Context
        ) {
            require(plugin.id.isNotBlank())

            require(!plugins.containsKey(plugin.id)) {
                "Plugin already registered: ${plugin.id}"
            }

            plugin.onEnable(context)

            plugins[plugin.id] = plugin
        }

        @Synchronized
        fun unregister(id: String): Boolean {
            val plugin = plugins.remove(id) ?: return false

            plugin.onDisable()

            return true
        }

        @Synchronized
        fun get(id: String): Plugin? {
            return plugins[id]
        }

        @Synchronized
        fun getAll(): List<Plugin> {
            return plugins.values.toList()
        }

        @Synchronized
        fun disableAll() {
            plugins.values.toList().forEach {
                try {
                    it.onDisable()
                } catch (_: Exception) {
                    // Continue disabling remaining plugins.
                }
            }

            plugins.clear()
        }
    }

    // =========================================================
    // LANGUAGE SERVER PROTOCOL
    // =========================================================

    object LspService {

        interface Transport {
            fun read(): String?
            fun write(message: String)
            fun close()
        }

        class StreamTransport(
            input: InputStream,
            output: OutputStream
        ) : Transport {

            private val reader =
                BufferedInputStream(input)

            private val writer =
                BufferedOutputStream(output)

            private val writeLock = Any()

            override fun write(message: String) {
                val body = message.toByteArray(Charsets.UTF_8)

                val header = (
                    "Content-Length: ${body.size}\r\n" +
                    "\r\n"
                ).toByteArray(Charsets.US_ASCII)

                synchronized(writeLock) {
                    writer.write(header)
                    writer.write(body)
                    writer.flush()
                }
            }

            override fun read(): String? {

                var contentLength = -1

                while (true) {
                    val line = readHeaderLine() ?: return null

                    if (line.isEmpty()) break

                    val separator = line.indexOf(':')

                    if (separator > 0) {
                        val name = line.substring(
                            0,
                            separator
                        ).trim()

                        val value = line.substring(
                            separator + 1
                        ).trim()

                        if (name.equals(
                                "Content-Length",
                                ignoreCase = true
                            )
                        ) {
                            contentLength = value.toIntOrNull() ?: -1
                        }
                    }
                }

                if (contentLength < 0) {
                    throw IllegalStateException(
                        "Invalid LSP Content-Length."
                    )
                }

                val body = ByteArray(contentLength)

                var offset = 0

                while (offset < contentLength) {
                    val count = reader.read(
                        body,
                        offset,
                        contentLength - offset
                    )

                    if (count < 0) {
                        throw IllegalStateException(
                            "Unexpected end of LSP stream."
                        )
                    }

                    offset += count
                }

                return String(body, Charsets.UTF_8)
            }

            private fun readHeaderLine(): String? {
                val bytes = ArrayList<Byte>()

                while (true) {
                    val value = reader.read()

                    if (value < 0) {
                        return if (bytes.isEmpty()) {
                            null
                        } else {
                            String(
                                bytes.toByteArray(),
                                Charsets.US_ASCII
                            )
                        }
                    }

                    if (value == '\n'.code) {
                        if (bytes.isNotEmpty() &&
                            bytes.last() == '\r'.code.toByte()
                        ) {
                            bytes.removeAt(bytes.lastIndex)
                        }

                        return String(
                            bytes.toByteArray(),
                            Charsets.US_ASCII
                        )
                    }

                    bytes.add(value.toByte())
                }
            }

            override fun close() {
                try {
                    reader.close()
                } finally {
                    writer.close()
                }
            }
        }

        class Client(
            private val transport: Transport
        ) {

            private val requestIds = AtomicInteger(1)

            private val pending =
                java.util.concurrent.ConcurrentHashMap<
                    Int,
                    CompletableFuture<JSONObject>
                >()

            @Volatile
            private var running = true

            private val readerExecutor =
                Executors.newSingleThreadExecutor()

            init {
                readerExecutor.execute {
                    readMessages()
                }
            }

            private fun readMessages() {
                try {
                    while (running) {
                        val raw = transport.read() ?: break

                        val message = JSONObject(raw)

                        if (!message.has("id")) {
                            continue
                        }

                        val id = message.optInt("id", -1)

                        val future = pending.remove(id)
                            ?: continue

                        if (message.has("error")) {
                            future.completeExceptionally(
                                IllegalStateException(
                                    message.getJSONObject("error")
                                        .optString("message")
                                )
                            )
                        } else {
                            future.complete(
                                message.optJSONObject("result")
                                    ?: JSONObject()
                            )
                        }
                    }
                } catch (exception: Exception) {
                    pending.values.forEach {
                        it.completeExceptionally(exception)
                    }

                    pending.clear()
                }
            }

            fun request(
                method: String,
                params: JSONObject = JSONObject()
            ): CompletableFuture<JSONObject> {

                check(running) {
                    "LSP client is closed."
                }

                val id = requestIds.getAndIncrement()

                val future = CompletableFuture<JSONObject>()

                pending[id] = future

                val message = JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", id)
                    .put("method", method)
                    .put("params", params)

                try {
                    transport.write(message.toString())
                } catch (exception: Exception) {
                    pending.remove(id)

                    future.completeExceptionally(exception)
                }

                return future
            }

            fun notify(
                method: String,
                params: JSONObject = JSONObject()
            ) {
                check(running) {
                    "LSP client is closed."
                }

                val message = JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("method", method)
                    .put("params", params)

                transport.write(message.toString())
            }

            fun initialize(
                rootUri: String? = null
            ): CompletableFuture<JSONObject> {

                val params = JSONObject()
                    .put(
                        "processId",
                        android.os.Process.myPid()
                    )
                    .put(
                        "clientInfo",
                        JSONObject()
                            .put("name", "Codec-editor")
                            .put("version", VERSION)
                    )
                    .put(
                        "capabilities",
                        JSONObject()
                    )

                if (rootUri != null) {
                    params.put("rootUri", rootUri)
                }

                return request(
                    "initialize",
                    params
                ).thenApply { result ->
                    notify("initialized")
                    result
                }
            }

            fun didOpen(
                uri: String,
                languageId: String,
                text: String,
                version: Int = 1
            ) {
                notify(
                    "textDocument/didOpen",
                    JSONObject()
                        .put(
                            "textDocument",
                            JSONObject()
                                .put("uri", uri)
                                .put("languageId", languageId)
                                .put("version", version)
                                .put("text", text)
                        )
                )
            }

            fun didChange(
                uri: String,
                version: Int,
                text: String
            ) {
                notify(
                    "textDocument/didChange",
                    JSONObject()
                        .put(
                            "textDocument",
                            JSONObject()
                                .put("uri", uri)
                                .put("version", version)
                        )
                        .put(
                            "contentChanges",
                            JSONArray().put(
                                JSONObject().put("text", text)
                            )
                        )
                )
            }

            fun completion(
                uri: String,
                line: Int,
                character: Int
            ): CompletableFuture<JSONObject> {

                return request(
                    "textDocument/completion",
                    JSONObject()
                        .put(
                            "textDocument",
                            JSONObject().put("uri", uri)
                        )
                        .put(
                            "position",
                            JSONObject()
                                .put("line", line)
                                .put("character", character)
                        )
                )
            }

            fun hover(
                uri: String,
                line: Int,
                character: Int
            ): CompletableFuture<JSONObject> {

                return request(
                    "textDocument/hover",
                    JSONObject()
                        .put(
                            "textDocument",
                            JSONObject().put("uri", uri)
                        )
                        .put(
                            "position",
                            JSONObject()
                                .put("line", line)
                                .put("character", character)
                        )
                )
            }

            fun shutdown(): CompletableFuture<JSONObject> {
                return request("shutdown")
            }

            fun close() {
                if (!running) return

                running = false

                pending.values.forEach {
                    it.cancel(true)
                }

                pending.clear()

                try {
                    transport.close()
                } finally {
                    readerExecutor.shutdownNow()
                }
            }
        }
    }

    // =========================================================
    // SERVICE SHUTDOWN
    // =========================================================

    fun shutdown() {
        PluginService.disableAll()
        executor.shutdown()
    }
}
