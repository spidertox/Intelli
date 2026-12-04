package ai.intelli.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** The user-message marker counts the context blocks Intelli added to a sent prompt (a plain search, no regex). */
class ContextBlocksTest {

    @Test
    fun countsWholeExpansionTagsOnly() {
        assertEquals(0, countContextBlocks("just a prompt"))
        assertEquals(1, countContextBlocks("<intelli-expansion command=\"\">ctx</intelli-expansion>\nhi"))
        assertEquals(2, countContextBlocks("<intelli-expansion>a</intelli-expansion><intelli-expansion>b</intelli-expansion>"))
        // a longer tag name is another tag (as the old `\b` pattern had it); the closing tag is not counted
        assertEquals(0, countContextBlocks("<intelli-expansions>x</intelli-expansions>"))
        // at the very end, and before a non-word character
        assertEquals(1, countContextBlocks("text <intelli-expansion"))
        assertEquals(1, countContextBlocks("<intelli-expansion-v2>"))
    }
}
