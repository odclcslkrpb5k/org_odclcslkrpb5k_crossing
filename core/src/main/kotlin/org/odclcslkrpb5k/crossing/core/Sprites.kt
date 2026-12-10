package org.odclcslkrpb5k.crossing.core

/**
 * A picture as rows of characters, one per pixel, each looked up in [PALETTE] ('.' is clear). The
 * game's art is these grids and nothing else: original by construction, tiny, and checked by a test
 * (every row the same width, every character a color).
 */
class Sprite(val name: String, val rows: List<String>) {
    val width: Int = rows.firstOrNull()?.length ?: 0
    val height: Int = rows.size

    /** ARGB per pixel, row by row. */
    fun pixels(): IntArray =
        IntArray(width * height) { i -> PALETTE.getValue(rows[i / width][i % width]) }

    companion object {
        /** The colors, by character: soft and bright, for a six-year-old. */
        val PALETTE: Map<Char, Int> =
            mapOf(
                '.' to 0x00000000,
                'K' to 0xFF4527A0.toInt(), // outline, deep purple
                'W' to 0xFFFFFFFF.toInt(),
                'E' to 0xFF3E2723.toInt(), // eye
                'P' to 0xFFF06292.toInt(), // pink
                'V' to 0xFF9575CD.toInt(), // violet
                'Y' to 0xFFFDD835.toInt(), // gold
                'O' to 0xFFF57F17.toInt(), // star edge
                'C' to 0xFFF8BBD0.toInt(), // cheek
                'R' to 0xFFE53935.toInt(), // cart red
                'r' to 0xFFEF9A9A.toInt(), // cart panel
                'G' to 0xFF8D6E63.toInt(), // wheel
                'B' to 0xFF8D6E63.toInt(), // log bark
                'b' to 0xFF6D4C41.toInt(), // bark grain
                'T' to 0xFFD7B98E.toInt(), // log end
                'o' to 0xFFFFB74D.toInt(), // light orange
                'g' to 0xFF81C784.toInt(), // dragon green
                'S' to 0xFF64B5F6.toInt(), // sky-blue wing
                's' to 0xFF1976D2.toInt(), // wing edge
                'I' to 0xFFE1F5FE.toInt(), // ice
                'i' to 0xFF81D4FA.toInt(), // ice shadow
                'D' to 0xFF2E7D32.toInt(), // turtle shell
            )
    }
}

/** Every picture in the game. */
object Sprites {
    /** The character: a unicorn foal, side on, facing right. */
    val FOAL =
        Sprite(
            "foal",
            listOf(
                "..........Y.....",
                ".........YY.....",
                "...PPV..KWWK....",
                "..PPVVKKWWWWK...",
                "..PVV.KWWWEWWK..",
                ".PPV..KWWWWWWWK.",
                ".PV...KWWWWWCWK.",
                ".P....KWWWKKKK..",
                ".....KWWWWK.....",
                "....KWWWWWWK....",
                "...KWWWWWWWWK...",
                "..PKWWWWWWWWK...",
                ".PPKWWKKKKWWK...",
                "..P.KWK..KWK....",
                "....KWK..KWK....",
                "....KKK..KKK....",
            ),
        )

    /** A bunny, pink ears up. */
    val BUNNY =
        Sprite(
            "bunny",
            listOf(
                "......KK..KK....",
                ".....KCK.KCK....",
                ".....KCK.KCK....",
                ".....KCK.KCK....",
                ".....KWWKKWWK...",
                "....KWWWWWWWWK..",
                "....KWWWWWEWWK..",
                "....KWCWWWWWWPK.",
                ".....KWWWWWWWK..",
                "...KKWWWWWWWK...",
                "..KWWWWWWWWWWK..",
                ".KWWWWWWWWWWWK..",
                "KWWKWWWWWWWWWK..",
                ".KK.KWWKKKWWK...",
                "....KWK...KWK...",
                "....KKK...KKK...",
            ),
        )

    /** An orange kitten. */
    val KITTEN =
        Sprite(
            "kitten",
            listOf(
                "....K......K....",
                "...KoK....KoK...",
                "...KooKKKKooK...",
                "...KoooooooooK..",
                "..KooEooooEooK..",
                "..KoooooPoooooK.",
                "..KoCooooooCooK.",
                "...KoooooooooK..",
                "....KKoooooKK...",
                "...KoooOoOoooK..",
                "..KooOoOoOooooKK",
                "..KoooooooooooKo",
                "..KoooooooooooKo",
                "..KoKKoKKoKKoK.K",
                "..KoK.KoK.KoK...",
                "..KKK.KKK.KKK...",
            ),
        )

    /** A brown owl with big eyes. */
    val OWL =
        Sprite(
            "owl",
            listOf(
                "...K........K...",
                "...KGK....KGK...",
                "...KGGKKKKGGK...",
                "..KGGGGGGGGGGK..",
                "..KGWWKGGKWWGK..",
                "..KWWEWKKWEWWK..",
                "..KGWWKYYKWWGK..",
                "..KGGGGKYKGGGK..",
                ".KGGoooooooGGGK.",
                ".KGooooooooooGK.",
                ".KGoooGoGoooGGK.",
                ".KGooooooooooGK.",
                "..KGoooGoGoooK..",
                "...KGGGGGGGGK...",
                "....KYK..KYK....",
                "....KKK..KKK....",
            ),
        )

    /** A little green dragon with a blue wing. */
    val DRAGON =
        Sprite(
            "dragon",
            listOf(
                "........KK.KK...",
                ".......KgKKgK...",
                "......KggggggK..",
                "......KggEgggKK.",
                "......KgggggggYK",
                "..K..KggggggggK.",
                ".KsK.KggggKKKK..",
                "KsssKKgggK......",
                "KssssKggggK.....",
                ".KssKgggggggK...",
                "..KKgggYgYgggK..",
                "...KggYYYYggggKK",
                "...KgggYYgggggKg",
                "...KgKKgggKKgK.K",
                "...KgK.KgK.KgK..",
                "...KKK.KKK.KKK..",
            ),
        )

    /** A winged pony with a sky-blue wing. */
    val PEGASUS =
        Sprite(
            "pegasus",
            listOf(
                "................",
                "................",
                "...PPV..KWWK....",
                "..PPVVKKWWWWK...",
                "..PVV.KWWWEWWK..",
                ".PPV..KWWWWWWWK.",
                ".PV...KWWWWWCWK.",
                ".P....KWWWKKKK..",
                "...SSSKWWWK.....",
                "..SssssSWWWK....",
                ".SssssssSWWWK...",
                "..SssssSWWWWK...",
                ".PKSSSSWKKWWK...",
                "..P.KWK..KWK....",
                "....KWK..KWK....",
                "....KKK..KKK....",
            ),
        )

    /** A hay cart, two cells long, rolling right (drawn mirrored to roll left). */
    val CART =
        Sprite(
            "cart",
            listOf(
                "....YYYYYYYYYYYYYYYY....",
                "..YYYYYYYYYYYYYYYYYYYY..",
                ".RRRRRRRRRRRRRRRRRRRRRR.",
                ".RrrrrrrrrrrrrrrrrrrrrR.",
                ".RrrrrrrrrrrrrrrrrrrrrR.",
                ".RRRRRRRRRRRRRRRRRRRRRR.",
                "...KKK............KKK...",
                "..KGGGK..........KGGGK..",
                "..KGKGK..........KGKGK..",
                "..KGGGK..........KGGGK..",
                "...KKK............KKK...",
                "........................",
            ),
        )

    /** A floating log, four cells long. */
    val LOG =
        Sprite(
            "log",
            listOf(
                "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..",
                ".BBbBBBBBBbbBBBBBBBBBBBbBBBBBBBBBbbBBBBBBBBBBBT.",
                "TBBBBBBbBBBBBBBBBbBBBBBBBBBBbBBBBBBBBBBBbBBBBTTT",
                "TTBBBBBBBBBBBBbBBBBBBBBBbbBBBBBBBBBBBbBBBBBBBTbT",
                "TbBBBbbBBBBBBBBBBBBBbBBBBBBBBBBbBBBBBBBBBBBBBTTT",
                "TTBBBBBBBBBBbBBBBBBBBBBBBBBBBBBBBBBBBBbbBBBBBBT.",
                ".BBBBBBBBBBBBBBBbbBBBBBBBBBbBBBBBBBBBBBBBBBBBB..",
                "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..",
            ),
        )

    /** A star to collect. */
    val STAR =
        Sprite(
            "star",
            listOf(
                ".....OO.....",
                ".....YY.....",
                "....OYYO....",
                "OOOOYYYYOOOO",
                ".OYYYYYYYYO.",
                "..OYYYYYYO..",
                "...OYYYYO...",
                "..OYYYYYYO..",
                "..OYYOOYYO..",
                ".OYYO..OYYO.",
                ".OYO....OYO.",
                ".OO......OO.",
            ),
        )

    /** A hay truck, three cells long, driving right (drawn mirrored to drive left). */
    val TRUCK =
        Sprite(
            "truck",
            listOf(
                "............................KKKKK...",
                "....YYYYYYYYYYYYYYYYYY.....KSSSSWK..",
                "..YYYYYYYYYYYYYYYYYYYYYY...KSSSWWK..",
                ".SSSSSSSSSSSSSSSSSSSSSSSS.KSSSSSSSK.",
                ".SsssssssssssssssssssssSSKSSSSSSSSK.",
                ".SsssssssssssssssssssssSSKSSSSSSSSSK",
                ".SSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSSK",
                "...KKK............KKK........KKK....",
                "..KGGGK..........KGGGK......KGGGK...",
                "..KGKGK..........KGKGK......KGKGK...",
                "..KGGGK..........KGGGK......KGGGK...",
                "...KKK............KKK........KKK....",
            ),
        )

    /** A red sled with a rider in a pink hat, two cells long, sliding right. */
    val SLED =
        Sprite(
            "sled",
            listOf(
                "..............PPP.......",
                ".............PPPPP......",
                ".............KCCCK......",
                "..............VVV.......",
                "...........VVVVVVVV.....",
                "..RRRRRRRRRRRRRRRRRRRR..",
                ".RrrrrrrrrrrrrrrrrrrrrR.",
                ".RRRRRRRRRRRRRRRRRRRRRR.",
                "...K..............K.....",
                "KKKKKKKKKKKKKKKKKKKKKKK.",
                ".......................K",
                "........................",
            ),
        )

    /** A long wooden toboggan with two riders, three cells long, sliding right. */
    val TOBOGGAN =
        Sprite(
            "toboggan",
            listOf(
                "..........PPP..................PPP..",
                ".........PPPPP................SSSSS.",
                ".........KCCCK................KCCCK.",
                "..........VVV..................SSS..",
                ".......VVVVVVVV.............SSSSSSS.",
                "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.",
                ".BbBBBBBBBbBBBBBBBBBbBBBBBBBBBbBBBBB",
                ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.",
                "..K.........K.........K.........K...",
                "KKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKK..",
                "..................................K.",
                "....................................",
            ),
        )

    /** A floating slab of ice, four cells long (drawn shorter for shorter floes). */
    val FLOE =
        Sprite(
            "floe",
            listOf(
                "...IIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIII..",
                "..IIIWWIIIIIIIIIIIIIIWWIIIIIIIIIIIIIIIIIWWIIIII.",
                ".IIIIIWWIIIIIIIIIIIIIIIIIIIIIIIIIIWWIIIIIIIIIIII",
                "IIIIIIIIIIIIIIIWWIIIIIIIIIIIIIIIIIIWWIIIIIIIIIIi",
                "iIIIIIIIIIIIIIIIIIIIIIIIIIIIWWIIIIIIIIIIIIIIIIii",
                "iiIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIii.",
                ".iiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiii..",
                "..iiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiii...",
            ),
        )

    /** A crab scuttling sideways, one cell wide; a line of them is a road's mover on the beach. */
    val CRAB =
        Sprite(
            "crab",
            listOf(
                ".KK......KK.",
                "KRRK....KRRK",
                "KRK......KRK",
                ".KRK.KK.KRK.",
                "..KRRRRRRK..",
                ".KRWKRRKWRK.",
                ".KRKKRRKKRK.",
                "KRRRRRRRRRRK",
                ".KRRRRRRRRK.",
                "K.KRKRRKRK.K",
                "..K..KK..K..",
                "............",
            ),
        )

    /** A swimming turtle, one cell long, facing right; turtles swim in threes. */
    val TURTLE =
        Sprite(
            "turtle",
            listOf(
                "............",
                "....DDDD....",
                "..DDgDDgDD..",
                ".DgDDgDDgDgg",
                "DDDgDDgDDDgE",
                ".DgDDgDDgDgg",
                "..DDDDDDDD..",
                ".gg......gg.",
                "............",
                "............",
            ),
        )

    /** A turtle about to dive: only its shell above the water. */
    val TURTLE_SINKING =
        Sprite(
            "turtle_sinking",
            listOf(
                "............",
                "............",
                "............",
                "............",
                "....DDDD....",
                "..DDgDDgDD..",
                ".DDDDDDDDDD.",
                "ii.iiii.ii.i",
                "............",
                "............",
            ),
        )

    val ALL: List<Sprite> =
        listOf(
            FOAL,
            BUNNY,
            KITTEN,
            OWL,
            DRAGON,
            PEGASUS,
            CART,
            LOG,
            STAR,
            TRUCK,
            SLED,
            TOBOGGAN,
            FLOE,
            CRAB,
            TURTLE,
            TURTLE_SINKING,
        )
}
