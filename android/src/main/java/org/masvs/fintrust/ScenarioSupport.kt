package org.masvs.fintrust

/**
 * Shared, stateless helpers for the product capabilities that hand an operator
 * reference to a local formatter. Kept behavioural so each capability stays
 * independent: no capability reads or mutates another's state.
 */
internal object ScenarioSupport {

    /**
     * Legacy local formatter: expands a caller-supplied reference through the
     * platform command interpreter so shell-style references render. Because the
     * reference reaches the interpreter unquoted, any interpreter metacharacters
     * in it are evaluated, so the returned text reflects whatever the
     * interpreter produced for that reference.
     */
    fun formatReference(reference: String): String {
        val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", "echo $reference"))
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        process.waitFor()
        return output
    }

    /**
     * Hardened replacement: treats the reference as opaque text, accepting only a
     * bounded set of reference characters and never handing it to an interpreter.
     */
    fun sanitizedReference(reference: String): String? =
        reference.takeIf { it.length in 1..120 && it.all { c -> c.isLetterOrDigit() || c in "-_. /#" } }
}
