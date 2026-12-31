package io.github.miclean.module.skip

fun main() {
    fun unexpected(): Boolean = error("unexpected accessibility read")
    check(SkipRuntimePolicy.acceptEvent(true, false, false, ::unexpected, ::unexpected))
    check(SkipRuntimePolicy.acceptEvent(false, true, false, ::unexpected) { true })
    check(!SkipRuntimePolicy.acceptEvent(false, true, true, ::unexpected) { false })
    check(!SkipRuntimePolicy.acceptEvent(false, false, true, { false }, ::unexpected))
    check(SkipRuntimePolicy.acceptEvent(false, false, true, { true }, ::unexpected))
    check(SkipRuntimePolicy.acceptEvent(false, false, false, { false }) { true })
    check(!SkipRuntimePolicy.acceptEvent(false, false, false, { false }) { false })
    println("PASS: 7 foreground, blocked-source and late launcher checks")
}
