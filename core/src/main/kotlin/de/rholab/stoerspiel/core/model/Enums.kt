// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

/** A value with a language neutral ID in files (SPEC 4.3). The declaration order is the order in files. */
interface FileEnum {
    val id: String
}

enum class DocumentKind(override val id: String) : FileEnum {
    EXERCISE("exercise"),
    PLAN("plan"),
    BUNDLE("bundle"),
    SCHEDULE("schedule"),
    HISTORY("history"),
}

enum class Category(override val id: String) : FileEnum {
    WARMUP("warmup"),
    FOOTWORK("footwork"),
    TECHNIQUE("technique"),
    SERVE_RETURN("serve_return"),
}

enum class PlayStyle(override val id: String) : FileEnum {
    ATTACKER("attacker"),
    DEFENDER("defender"),
    DISRUPTOR("disruptor"),
    ALLROUNDER("allrounder"),
}

enum class Rubber(override val id: String) : FileEnum {
    INVERTED("inverted"),
    SHORT_PIPS("short_pips"),
    MEDIUM_PIPS("medium_pips"),
    LONG_PIPS("long_pips"),
    ANTI("anti"),
}

enum class Hand(override val id: String) : FileEnum {
    FH("fh"),
    BH("bh"),
}

enum class Stroke(override val id: String) : FileEnum {
    SERVE("serve"),
    COUNTER("counter"),
    FLIP("flip"),
    BLOCK("block"),
    TOPSPIN("topspin"),
    PUSH("push"),
    DEFENSE("defense"),
}

enum class Spin(override val id: String) : FileEnum {
    TOP("top"),
    BACK("back"),
    SIDE("side"),
}

enum class Weekday(override val id: String) : FileEnum {
    MON("mon"),
    TUE("tue"),
    WED("wed"),
    THU("thu"),
    FRI("fri"),
    SAT("sat"),
    SUN("sun"),
}

enum class Language(override val id: String) : FileEnum {
    DE("de"),
    EN("en"),
}
