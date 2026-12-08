package com.chessvision.ai.domain.chess

import kotlinx.serialization.Serializable

/**
 * Represents a square on an 8x8 chessboard.
 * file: 0..7 ('a'..'h')
 * rank: 0..7 ('1'..'8')
 */
@Serializable
data class Square(
    val file: Int,
    val rank: Int
) {
    init {
        require(file in 0..7) { "Invalid file: $file" }
        require(rank in 0..7) { "Invalid rank: $rank" }
    }

    val index: Int get() = rank * 8 + file

    val fileChar: Char get() = ('a' + file)
    val rankChar: Char get() = ('1' + rank)
    val name: String get() = "$fileChar$rankChar"

    val isLightSquare: Boolean get() = (file + rank) % 2 != 0

    val isCenter: Boolean get() = file in 3..4 && rank in 3..4
    val isExtendedCenter: Boolean get() = file in 2..5 && rank in 2..5

    fun offset(df: Int, dr: Int): Square? {
        val nf = file + df
        val nr = rank + dr
        return if (nf in 0..7 && nr in 0..7) Square(nf, nr) else null
    }

    override fun toString(): String = name

    companion object {
        val ALL: List<Square> = buildList(64) {
            for (r in 0..7) {
                for (f in 0..7) {
                    add(Square(f, r))
                }
            }
        }

        fun fromName(name: String): Square? {
            if (name.length != 2) return null
            val f = name[0].lowercaseChar() - 'a'
            val r = name[1] - '1'
            return if (f in 0..7 && r in 0..7) Square(f, r) else null
        }

        fun fromIndex(index: Int): Square {
            require(index in 0..63) { "Invalid index: $index" }
            return Square(index % 8, index / 8)
        }
    }
}
