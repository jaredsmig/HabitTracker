package com.breakingbadhabits.core

/**
 * The count in a quest's name, like the 23 in "23 push-ups", so it can go up by one without
 * retyping the name. Only a name with exactly one number has a count: in "3 sets of 20" it's
 * unclear which one to change, so none is offered. Only the name changes; nothing else is kept.
 */
object NameCount {
    private val number = Regex("\\d+")

    /** The one number in [name], or null when there is none, more than one, or it's too long. */
    fun of(name: String): Int? {
        val hits = number.findAll(name).toList()
        if (hits.size != 1) return null
        return hits.single().value.takeIf { it.length <= 6 }?.toInt()
    }

    /**
     * [name] with its count moved by [delta], or null when there's no count or it would drop
     * below 1. Everything around the number stays as typed.
     */
    fun bump(name: String, delta: Int): String? {
        val now = of(name) ?: return null
        val next = now + delta
        if (next < 1) return null
        val hit = number.find(name)!!
        return name.replaceRange(hit.range, next.toString())
    }
}
