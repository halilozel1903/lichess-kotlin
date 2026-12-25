package io.github.halilozel1903.lichess.chess

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** White or black. */
@Serializable
public enum class Side {
    @SerialName("white")
    White,

    @SerialName("black")
    Black,
    ;

    /** The other side. */
    public val opposite: Side get() = if (this == White) Black else White
}

/** The kind of a [Piece]. [letter] is its lowercase letter in FEN and UCI, such as `n` for a knight. */
public enum class Role(public val letter: Char) {
    Pawn('p'),
    Knight('n'),
    Bishop('b'),
    Rook('r'),
    Queen('q'),
    King('k'),
    ;

    internal companion object {
        fun of(letter: Char): Role? = entries.find { it.letter == letter.lowercaseChar() }
    }
}

/** A piece on the board. */
public data class Piece(val side: Side, val role: Role) {
    /** The letter in FEN, uppercase for white. */
    public val fen: Char get() = if (side == Side.White) role.letter.uppercaseChar() else role.letter
}

/** One of the 64 squares. */
@JvmInline
public value class Square(
    /** 0 for a1, 1 for b1, up to 63 for h8. */
    public val index: Int,
) {
    init {
        require(index in 0..63) { "A square index is 0 to 63, was $index" }
    }

    /** 0 for the a-file, 7 for the h-file. */
    public val file: Int get() = index and 7

    /** 0 for the first rank, 7 for the eighth. */
    public val rank: Int get() = index shr 3

    /** Whether it is one of the light squares, like h1. */
    public val isLight: Boolean get() = (file + rank) % 2 == 1

    /** The name, such as `e4`. */
    override fun toString(): String = "${'a' + file}${'1' + rank}"

    public companion object {
        /** The square with this name, such as `e4`, or null when there is no such square. */
        public fun of(name: String): Square? = if (name.length == 2) of(name[0] - 'a', name[1] - '1') else null

        internal fun of(file: Int, rank: Int): Square? =
            if (file in 0..7 && rank in 0..7) Square(rank * 8 + file) else null
    }
}

/** A move from one square to another. Castling is written as the king's move, such as e1 to g1. */
public data class Move(val from: Square, val to: Square, val promotion: Role? = null) {
    /** The move in UCI, such as `e2e4` or `a7a8q`. */
    public val uci: String get() = "$from$to${promotion?.letter ?: ""}"

    override fun toString(): String = uci

    public companion object {
        /** Reads a move in UCI, or returns null when [uci] isn't one. */
        public fun of(uci: String): Move? {
            if (uci.length !in 4..5) return null
            val from = Square.of(uci.substring(0, 2)) ?: return null
            val to = Square.of(uci.substring(2, 4)) ?: return null
            val promotion = uci.getOrNull(4)?.let { Role.of(it) ?: return null }
            return Move(from, to, promotion)
        }
    }
}
