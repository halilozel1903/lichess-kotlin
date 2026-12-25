package io.github.halilozel1903.lichess.chess

import kotlin.math.abs
import kotlin.math.sign

/**
 * A chess position: the pieces, whose turn it is, and what is needed to know the legal moves. It never changes;
 * [play] returns the next one.
 *
 * ```kotlin
 * val position = Position.Initial.play("e2e4").play("e7e5")
 * position[Square.of("e5")!!]            // black pawn
 * position.legalMoves().size             // 29
 * position.play("g1f3").fen
 * ```
 *
 * The legal moves follow the rules of standard chess and Chess960. Positions of other variants can be read and shown.
 */
public class Position private constructor(
    private val board: Array<Piece?>,
    /** The side to move. */
    public val turn: Side,
    /** The squares of the rooks that may still castle. */
    private val castlingRooks: Set<Square>,
    /** The square that a pawn has just jumped over, or null. */
    public val enPassant: Square?,
    /** Moves by either side since the last capture or pawn move. */
    public val halfMoves: Int,
    /** The number of the move, starting at 1 and counted up after black's move. */
    public val fullMoves: Int,
) {
    /** The piece on [square], or null. */
    public operator fun get(square: Square): Piece? = board[square.index]

    /** Every piece with its square, from a1 to h8. */
    public val pieces: List<Pair<Square, Piece>>
        get() = board.indices.mapNotNull { index -> board[index]?.let { Square(index) to it } }

    /** Whether the side to move is in check. */
    public val isCheck: Boolean get() = checkedKing != null

    /** The square of the king that is in check, or null. */
    public val checkedKing: Square? get() = king(turn)?.takeIf { isAttacked(it, turn.opposite) }

    /** Whether the side to move has been mated. */
    public val isCheckmate: Boolean get() = isCheck && legalMoves().isEmpty()

    /** Whether the side to move has no move and is not in check. */
    public val isStalemate: Boolean get() = !isCheck && legalMoves().isEmpty()

    /** The position in FEN. */
    public val fen: String by lazy {
        buildString {
            for (rank in 7 downTo 0) {
                var empty = 0
                for (file in 0..7) {
                    val piece = board[rank * 8 + file]
                    if (piece == null) {
                        empty++
                    } else {
                        if (empty > 0) append(empty)
                        empty = 0
                        append(piece.fen)
                    }
                }
                if (empty > 0) append(empty)
                if (rank > 0) append('/')
            }
            append(if (turn == Side.White) " w " else " b ")
            append(castlingFen().ifEmpty { "-" })
            append(" ${enPassant ?: "-"} $halfMoves $fullMoves")
        }
    }

    /** Every legal move, or those of the piece on [from]. */
    public fun legalMoves(from: Square? = null): List<Move> {
        val origins = if (from != null) listOf(from) else pieces.map { it.first }
        return origins.filter { this[it]?.side == turn }
            .flatMap(::candidates)
            .filter { move -> after(move).let { next -> next.king(turn)?.let { next.isAttacked(it, turn.opposite) } != true } }
    }

    /** Whether [move] is legal here. */
    public fun isLegal(move: Move): Boolean = normalize(move) in legalMoves(move.from)

    /**
     * The position after [move].
     *
     * @throws IllegalArgumentException when there is no piece of the side to move on the first square. Anything else is
     * played as it is, so that the moves of other variants work too. Ask [isLegal] first when a person picked the move.
     */
    public fun play(move: Move): Position {
        require(this[move.from]?.side == turn) { "There is no ${turn.name.lowercase()} piece on ${move.from} in $fen" }
        return after(normalize(move))
    }

    /** The position after the move [uci], such as `e2e4`. */
    public fun play(uci: String): Position = play(requireNotNull(Move.of(uci)) { "\"$uci\" is not a move in UCI" })

    /**
     * The legal move that [san] means here, such as `Nf3`, `exd5`, `O-O` or `e8=Q+`, or null when there is none.
     */
    public fun findSan(san: String): Move? {
        val text = san.trimEnd('+', '#', '!', '?')
        if (text == "O-O" || text == "O-O-O") {
            val king = king(turn) ?: return null
            return legalMoves(king).find { isCastling(it) && (castlingRook(it)!!.file > king.file) == (text == "O-O") }
        }
        val match = SAN.matchEntire(text) ?: return null
        val (letter, file, rank, target, promotion) = match.destructured
        val role = if (letter.isEmpty()) Role.Pawn else Role.of(letter[0])
        val to = Square.of(target)
        val promoted = promotion.firstOrNull()?.let(Role::of)
        return legalMoves().singleOrNull { move ->
            move.to == to && this[move.from]?.role == role && move.promotion == promoted && !isCastling(move) &&
                (file.isEmpty() || move.from.file == file[0] - 'a') && (rank.isEmpty() || move.from.rank == rank[0] - '1')
        }
    }

    /** The legal [move] in the notation people read, such as `Nf3` or `Qxh7#`. */
    public fun san(move: Move): String {
        val played = normalize(move)
        val piece = requireNotNull(this[played.from]) { "There is no piece on ${played.from}" }
        val next = after(played)
        val check = if (next.isCheckmate) "#" else if (next.isCheck) "+" else ""
        if (isCastling(played)) return (if (castlingRook(played)!!.file > played.from.file) "O-O" else "O-O-O") + check
        val captures = this[played.to] != null || (piece.role == Role.Pawn && played.from.file != played.to.file)
        val origin = when {
            piece.role == Role.Pawn -> if (captures) "${'a' + played.from.file}" else ""
            else -> piece.role.letter.uppercase() + disambiguation(played, piece)
        }
        val promotion = played.promotion?.let { "=${it.letter.uppercase()}" }.orEmpty()
        return origin + (if (captures) "x" else "") + played.to + promotion + check
    }

    /** Castling can also be written as the king taking its own rook. Turns that into the king's move in standard chess. */
    internal fun normalize(move: Move): Move {
        if (this[move.from]?.role != Role.King || move.to !in castlingRooks || this[move.to]?.side != turn) return move
        return if (isStandardCastling(move.from, move.to)) Move(move.from, castledKing(move.from, move.to)) else move
    }

    private fun disambiguation(move: Move, piece: Piece): String {
        val others = legalMoves().filter { it.to == move.to && it.from != move.from && this[it.from] == piece }
        return when {
            others.isEmpty() -> ""
            others.none { it.from.file == move.from.file } -> "${'a' + move.from.file}"
            others.none { it.from.rank == move.from.rank } -> "${'1' + move.from.rank}"
            else -> move.from.toString()
        }
    }

    private fun after(move: Move): Position {
        val piece = board[move.from.index]!!
        val next = board.copyOf()
        val rook = castlingRook(move)
        var captured = next[move.to.index] != null
        next[move.from.index] = null
        if (rook != null) {
            val king = castledKing(move.from, rook)
            next[rook.index] = null
            next[king.index] = piece
            next[if (rook.file > move.from.file) king.index - 1 else king.index + 1] = board[rook.index]
            captured = false
        } else {
            if (piece.role == Role.Pawn && move.to == enPassant && move.from.file != move.to.file) {
                next[move.from.rank * 8 + move.to.file] = null
            }
            next[move.to.index] = move.promotion?.let { Piece(piece.side, it) } ?: piece
        }
        val jumped = piece.role == Role.Pawn && abs(move.to.rank - move.from.rank) == 2
        return Position(
            board = next,
            turn = turn.opposite,
            castlingRooks = castlingRooks.filterTo(mutableSetOf()) {
                it != move.from && it != move.to && !(piece.role == Role.King && board[it.index]?.side == piece.side)
            },
            enPassant = if (jumped) Square((move.from.index + move.to.index) / 2) else null,
            halfMoves = if (captured || piece.role == Role.Pawn) 0 else halfMoves + 1,
            fullMoves = if (turn == Side.Black) fullMoves + 1 else fullMoves,
        )
    }

    /** The moves of the piece on [from], without a look at whether the king is safe afterwards. */
    private fun candidates(from: Square): List<Move> {
        val piece = this[from] ?: return emptyList()
        return when (piece.role) {
            Role.Pawn -> pawnMoves(from, piece.side)
            Role.King -> targets(from, piece).map { Move(from, it) } + castlingMoves(from)
            else -> targets(from, piece).map { Move(from, it) }
        }
    }

    private fun targets(from: Square, piece: Piece): List<Square> {
        val slides = piece.role != Role.Knight && piece.role != Role.King
        return directions(piece.role).flatMap { (file, rank) ->
            buildList {
                var to = Square.of(from.file + file, from.rank + rank)
                while (to != null) {
                    if (this@Position[to]?.side == piece.side) break
                    add(to)
                    if (this@Position[to] != null || !slides) break
                    to = Square.of(to.file + file, to.rank + rank)
                }
            }
        }
    }

    private fun pawnMoves(from: Square, side: Side): List<Move> {
        val forward = if (side == Side.White) 1 else -1
        val start = if (side == Side.White) 1 else 6
        val targets = buildList {
            val one = Square.of(from.file, from.rank + forward)
            if (one != null && this@Position[one] == null) {
                add(one)
                val two = Square.of(from.file, from.rank + 2 * forward)
                if (from.rank == start && two != null && this@Position[two] == null) add(two)
            }
            for (file in listOf(from.file - 1, from.file + 1)) {
                val to = Square.of(file, from.rank + forward) ?: continue
                if (this@Position[to]?.side == side.opposite || to == enPassant) add(to)
            }
        }
        return targets.flatMap { to ->
            if (to.rank == 0 || to.rank == 7) Promotions.map { Move(from, to, it) } else listOf(Move(from, to))
        }
    }

    private fun castlingMoves(king: Square): List<Move> {
        val side = this[king]!!.side
        if (isAttacked(king, side.opposite)) return emptyList()
        return castlingRooks.filter { this[it]?.side == side && it.rank == king.rank }.mapNotNull { rook ->
            val kingTo = castledKing(king, rook)
            val rookTo = Square(if (rook.file > king.file) kingTo.index - 1 else kingTo.index + 1)
            val clear = (between(king, kingTo) + between(rook, rookTo)).all { it == king || it == rook || this[it] == null }
            // The rook leaves its square first, because in Chess960 it can be what shields the king.
            val without = board.copyOf().also { it[rook.index] = null; it[king.index] = null }
            val safe = between(king, kingTo).none { isAttacked(it, side.opposite, without) }
            if (clear && safe) Move(king, if (isStandardCastling(king, rook)) kingTo else rook) else null
        }
    }

    private fun isCastling(move: Move) = castlingRook(move) != null

    /** The rook of a castling move, or null for any other move. */
    private fun castlingRook(move: Move): Square? {
        val piece = this[move.from] ?: return null
        if (piece.role != Role.King || move.from.rank != move.to.rank) return null
        if (move.to in castlingRooks && this[move.to]?.side == piece.side) return move.to
        if (abs(move.to.file - move.from.file) != 2) return null
        val direction = (move.to.file - move.from.file).sign
        return castlingRooks.find { this[it]?.side == piece.side && (it.file - move.from.file).sign == direction }
    }

    private fun isAttacked(square: Square, by: Side, board: Array<Piece?> = this.board): Boolean {
        fun first(file: Int, rank: Int, steps: Int): Piece? {
            var to = square
            repeat(steps) {
                to = Square.of(to.file + file, to.rank + rank) ?: return null
                board[to.index]?.let { return it }
            }
            return null
        }
        val pawnRank = if (by == Side.White) -1 else 1
        return Straight.any { (file, rank) -> first(file, rank, 7).let { it?.side == by && (it.role == Role.Rook || it.role == Role.Queen) } } ||
            Diagonal.any { (file, rank) -> first(file, rank, 7).let { it?.side == by && (it.role == Role.Bishop || it.role == Role.Queen) } } ||
            Jumps.any { (file, rank) -> first(file, rank, 1) == Piece(by, Role.Knight) } ||
            (Straight + Diagonal).any { (file, rank) -> first(file, rank, 1) == Piece(by, Role.King) } ||
            listOf(-1, 1).any { file -> first(file, pawnRank, 1) == Piece(by, Role.Pawn) }
    }

    private fun king(side: Side): Square? =
        board.indexOfFirst { it?.role == Role.King && it.side == side }.takeIf { it >= 0 }?.let(::Square)

    private fun castlingFen(): String = Side.entries.joinToString("") { side ->
        val king = king(side)
        castlingRooks.filter { this[it]?.side == side }.sortedByDescending { it.file }.joinToString("") { rook ->
            val letter = when {
                king == null -> 'a' + rook.file
                rook != outermostRook(board, king, rook.file > king.file) -> 'a' + rook.file
                rook.file > king.file -> 'k'
                else -> 'q'
            }
            if (side == Side.White) letter.uppercase() else letter.toString()
        }
    }

    override fun equals(other: Any?): Boolean = other is Position && fen == other.fen

    override fun hashCode(): Int = fen.hashCode()

    override fun toString(): String = fen

    public companion object {
        /** The position a game of standard chess starts from. */
        public val Initial: Position = parse("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")

        private val SAN = Regex("([NBRQK]?)([a-h]?)([1-8]?)x?([a-h][1-8])=?([NBRQ]?)")
        private val Promotions = listOf(Role.Queen, Role.Knight, Role.Rook, Role.Bishop)
        private val Straight = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        private val Diagonal = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        private val Jumps = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)

        private fun directions(role: Role) = when (role) {
            Role.Rook -> Straight
            Role.Bishop -> Diagonal
            Role.Knight -> Jumps
            else -> Straight + Diagonal
        }

        /**
         * Reads a FEN. Only the pieces are required; the rest falls back to white to move and no castling. The pieces in
         * hand of a Crazyhouse position are ignored.
         *
         * @throws IllegalArgumentException when [fen] is not a position.
         */
        public fun parse(fen: String): Position {
            val fields = fen.trim().split(' ')
            val ranks = fields[0].substringBefore('[').split('/')
            require(ranks.size >= 8) { "\"$fen\" does not have eight ranks" }
            val board = arrayOfNulls<Piece>(64)
            ranks.take(8).forEachIndexed { row, text ->
                var file = 0
                for (letter in text) {
                    // Crazyhouse marks a promoted piece with ~.
                    if (letter == '~') continue
                    if (letter.isDigit()) {
                        file += letter.digitToInt()
                        continue
                    }
                    val role = Role.of(letter)
                    require(role != null && file < 8) { "\"$text\" is not a rank" }
                    board[(7 - row) * 8 + file++] = Piece(if (letter.isUpperCase()) Side.White else Side.Black, role)
                }
                require(file == 8) { "\"$text\" does not have eight files" }
            }
            return Position(
                board = board,
                turn = if (fields.getOrNull(1) == "b") Side.Black else Side.White,
                castlingRooks = fields.getOrNull(2).orEmpty().mapNotNullTo(mutableSetOf()) { castlingRook(board, it) },
                enPassant = fields.getOrNull(3)?.let(Square::of),
                halfMoves = fields.getOrNull(4)?.toIntOrNull() ?: 0,
                fullMoves = fields.getOrNull(5)?.toIntOrNull() ?: 1,
            )
        }

        /** `K` and `Q` mean the outermost rook on that side of the king, a file letter means the rook on that file. */
        private fun castlingRook(board: Array<Piece?>, letter: Char): Square? {
            val side = if (letter.isUpperCase()) Side.White else Side.Black
            val king = board.indexOf(Piece(side, Role.King)).takeIf { it >= 0 }?.let(::Square) ?: return null
            return when (letter.lowercaseChar()) {
                'k' -> outermostRook(board, king, right = true)
                'q' -> outermostRook(board, king, right = false)
                in 'a'..'h' -> Square.of(letter.lowercaseChar() - 'a', king.rank)
                else -> null
            }
        }

        private fun outermostRook(board: Array<Piece?>, king: Square, right: Boolean): Square? {
            val rook = Piece(board[king.index]!!.side, Role.Rook)
            val files = if (right) 7 downTo king.file + 1 else 0..<king.file
            return files.firstNotNullOfOrNull { file -> Square.of(file, king.rank)?.takeIf { board[it.index] == rook } }
        }

        /** Where the king lands: the g-file or the c-file. */
        private fun castledKing(king: Square, rook: Square) = Square(king.rank * 8 + if (rook.file > king.file) 6 else 2)

        private fun isStandardCastling(king: Square, rook: Square) = king.file == 4 && (rook.file == 0 || rook.file == 7)

        /** The squares from [a] to [b] on one rank, with both ends. */
        private fun between(a: Square, b: Square): List<Square> =
            (minOf(a.index, b.index)..maxOf(a.index, b.index)).map(::Square)
    }
}
