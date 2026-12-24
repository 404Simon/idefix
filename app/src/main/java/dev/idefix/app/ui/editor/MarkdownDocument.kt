package dev.idefix.app.ui.editor

import androidx.compose.runtime.Immutable
import com.mikepenz.markdown.model.State
import com.mikepenz.markdown.model.parseMarkdown
import dev.idefix.app.util.Frontmatter
import dev.idefix.app.util.FrontmatterParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class MarkdownDocument(
    val content: String,
    val frontmatter: Frontmatter?,
    val markdown: State,
) {
    companion object {
        suspend fun parse(content: String): MarkdownDocument = withContext(Dispatchers.Default) {
            val frontmatter = FrontmatterParser.parse(content)
            MarkdownDocument(
                content = content,
                frontmatter = frontmatter,
                markdown = parseMarkdown(frontmatter?.body ?: content),
            )
        }
    }
}
