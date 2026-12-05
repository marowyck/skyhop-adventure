package com.skyhop.adventure.game.engine

/** Tipos de bloco fixo do mapa. */
enum class Tile { EMPTY, GROUND, BRICK, ONEWAY, SPIKE, SPRING, GOAL }

enum class LevelTheme { MEADOW, CAVE, CASTLE }

data class Cell(val col: Int, val row: Int)

data class MoverSpec(val col: Int, val row: Int, val vertical: Boolean)

/**
 * Fase carregada de um arquivo de texto em assets/levels.
 *
 * Cabeçalho `chave=valor`, uma linha `---` e depois o mapa:
 * `#` chão, `=` tijolo, `-` plataforma atravessável, `^` espinho, `S` mola, `F` chegada,
 * `P` início, `o` moeda, `H` vida extra, `C` checkpoint, `E` inimigo terrestre,
 * `V` inimigo voador, `M` plataforma móvel horizontal, `U` plataforma móvel vertical,
 * `X` bloco que desmorona, `.` vazio.
 */
class Level(
    val id: Int,
    val name: String,
    val theme: LevelTheme,
    val timeLimit: Int,
    val enemySpeed: Float,
    val width: Int,
    val height: Int,
    private val tiles: Array<Tile>,
    val start: Cell,
    val coins: List<Cell>,
    val hearts: List<Cell>,
    val checkpoints: List<Cell>,
    val walkers: List<Cell>,
    val flyers: List<Cell>,
    val movers: List<MoverSpec>,
    val crumblers: List<Cell>,
) {
    /** Fora das laterais conta como parede; acima e abaixo do mapa é vazio. */
    fun tileAt(col: Int, row: Int): Tile {
        if (col < 0 || col >= width) return Tile.BRICK
        if (row < 0 || row >= height) return Tile.EMPTY
        return tiles[row * width + col]
    }

    fun isSolid(col: Int, row: Int): Boolean {
        val tile = tileAt(col, row)
        return tile == Tile.GROUND || tile == Tile.BRICK || tile == Tile.SPRING
    }

    companion object {
        fun parse(id: Int, text: String): Level {
            val lines = text.replace("\r", "").split("\n")
            val separator = lines.indexOf("---")
            require(separator >= 0) { "Fase $id sem o separador ---" }

            val header = lines.take(separator)
                .filter { '=' in it }
                .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
            val rows = lines.drop(separator + 1).dropLastWhile { it.isBlank() }
            require(rows.isNotEmpty()) { "Fase $id sem mapa" }

            val width = rows.maxOf { it.length }
            val height = rows.size
            val tiles = Array(width * height) { Tile.EMPTY }
            var start: Cell? = null
            val coins = mutableListOf<Cell>()
            val hearts = mutableListOf<Cell>()
            val checkpoints = mutableListOf<Cell>()
            val walkers = mutableListOf<Cell>()
            val flyers = mutableListOf<Cell>()
            val movers = mutableListOf<MoverSpec>()
            val crumblers = mutableListOf<Cell>()

            rows.forEachIndexed { row, line ->
                line.forEachIndexed { col, symbol ->
                    val cell = Cell(col, row)
                    when (symbol) {
                        '#' -> tiles[row * width + col] = Tile.GROUND
                        '=' -> tiles[row * width + col] = Tile.BRICK
                        '-' -> tiles[row * width + col] = Tile.ONEWAY
                        '^' -> tiles[row * width + col] = Tile.SPIKE
                        'S' -> tiles[row * width + col] = Tile.SPRING
                        'F' -> tiles[row * width + col] = Tile.GOAL
                        'P' -> start = cell
                        'o' -> coins += cell
                        'H' -> hearts += cell
                        'C' -> checkpoints += cell
                        'E' -> walkers += cell
                        'V' -> flyers += cell
                        'M' -> movers += MoverSpec(col, row, vertical = false)
                        'U' -> movers += MoverSpec(col, row, vertical = true)
                        'X' -> crumblers += cell
                        '.', ' ' -> Unit
                        else -> error("Fase $id: símbolo desconhecido '$symbol'")
                    }
                }
            }

            return Level(
                id = id,
                name = header["nome"] ?: "Fase $id",
                theme = LevelTheme.valueOf(header["tema"] ?: "MEADOW"),
                timeLimit = header["tempo"]?.toInt() ?: 180,
                enemySpeed = header["inimigos"]?.toFloat() ?: 1.6f,
                width = width,
                height = height,
                tiles = tiles,
                start = requireNotNull(start) { "Fase $id sem ponto de início (P)" },
                coins = coins,
                hearts = hearts,
                checkpoints = checkpoints.sortedBy { it.col },
                walkers = walkers,
                flyers = flyers,
                movers = movers,
                crumblers = crumblers,
            )
        }
    }
}
