package io.github.razinhan.glosscue

// Made by tools/style-to-kotlin.mjs from app/core/style.js. Change it there, not here.

val COLORS = listOf(
    Tone("white", "White", 0xFFFFFFFF),
    Tone("yellow", "Yellow", 0xFFFFE169),
    Tone("orange", "Orange", 0xFFFFB266),
    Tone("coral", "Coral", 0xFFFF9D94),
    Tone("pink", "Pink", 0xFFFFB3D6),
    Tone("lavender", "Lavender", 0xFFD0BCFF),
    Tone("sky", "Sky", 0xFF93D7FF),
    Tone("mint", "Mint", 0xFF9AF0C0),
    Tone("black", "Black", 0xFF14141C))

val BACKS = listOf(
    Tone("black", "Black", 0xFF000000),
    Tone("white", "White", 0xFFFFFFFF),
    Tone("navy", "Navy", 0xFF17204D),
    Tone("plum", "Plum", 0xFF43184F),
    Tone("wine", "Wine", 0xFF541024),
    Tone("forest", "Forest", 0xFF0E3A29))

val FONTS = listOf(
    Letters("clean", "Clean", 1f),
    Letters("rounded", "Rounded", 1f),
    Letters("modern", "Modern", 0.95f),
    Letters("book", "Book", 1f),
    Letters("narrow", "Narrow", 1.08f),
    Letters("hand", "Handwriting", 1.16f),
    Letters("typewriter", "Typewriter", 1f))

val OUTLINES = listOf(
    Outline("none", "None", 0f),
    Outline("thin", "Thin", 0.12f),
    Outline("thick", "Thick", 0.24f))

val OPACITIES = listOf(0, 25, 50, 75, 100)

val SIZES = listOf(
    Size("Tiny", 0.72f),
    Size("Small", 0.86f),
    Size("Medium", 1f),
    Size("Large", 1.18f),
    Size("Huge", 1.4f))

val LOOKS = listOf(
    Ready("Classic", LineLook("white", "clean", "none", "black", 75), LineLook("yellow", "clean", "none", "black", 75)),
    Ready("Clear", LineLook("white", "clean", "thick", "black", 0), LineLook("yellow", "clean", "thick", "black", 0)),
    Ready("Playful", LineLook("white", "rounded", "thick", "black", 0), LineLook("pink", "rounded", "thick", "black", 0)),
    Ready("Cinema", LineLook("white", "book", "thin", "black", 0), LineLook("yellow", "book", "thin", "black", 0)),
    Ready("Strong", LineLook("white", "modern", "none", "black", 100), LineLook("yellow", "modern", "none", "black", 100)),
    Ready("Note", LineLook("black", "hand", "none", "white", 75), LineLook("black", "hand", "none", "white", 75)),
    Ready("Night sky", LineLook("sky", "rounded", "none", "navy", 75), LineLook("lavender", "rounded", "none", "navy", 75)),
    Ready("Berry", LineLook("pink", "modern", "none", "wine", 75), LineLook("white", "modern", "none", "wine", 75)),
    Ready("Script", LineLook("white", "typewriter", "none", "black", 50), LineLook("mint", "typewriter", "none", "black", 50)))

val MODES = listOf(
    "auto" to "Same as device",
    "day" to "Day",
    "night" to "Night")

val THEMES = listOf(
    Theme("glosscue", "Glosscue",
        day = Paint(0xFFF6F3EC, 0xFFFFFEFB, 0xFFFFFEFB, 0xFFE3DDD0, 0xFF1D2433, 0xFF5C6070, 0xFFE6E0D4, 0xFF868592, 0xFF2B3A67, 0xFFFFFFFF),
        night = Paint(0xFF13161E, 0xFF191D27, 0xFF20242F, 0xFF2F3442, 0xFFF3EFE6, 0xFFB9B7BD, 0xFF2F3442, 0xFF6A6E80, 0xFFF3DFC8, 0xFF1D2433)),
    Theme("pink", "Pink",
        day = Paint(0xFFFAF0F3, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFE9D4DB, 0xFF24161B, 0xFF69545C, 0xFFEADBE0, 0xFF987E87, 0xFF9D1E60, 0xFFFFFFFF),
        night = Paint(0xFF1D1316, 0xFF271B1F, 0xFF302327, 0xFF413036, 0xFFF7F1F3, 0xFFC4B4B9, 0xFF403036, 0xFF836972, 0xFFFFB0CE, 0xFF240E17)),
    Theme("cherry", "Cherry",
        day = Paint(0xFFFCF0EF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFEDD4D3, 0xFF261515, 0xFF6C5452, 0xFFEDDBDA, 0xFF9C7D7C, 0xFFAB0525, 0xFFFFFFFF),
        night = Paint(0xFF1E1212, 0xFF281B1A, 0xFF322222, 0xFF43302F, 0xFFF8F0F0, 0xFFC7B4B3, 0xFF42302F, 0xFF876967, 0xFFFEB5B1, 0xFF270D0D)),
    Theme("peach", "Peach",
        day = Paint(0xFFFAF1EB, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFE9D7CC, 0xFF24180F, 0xFF69574B, 0xFFEADDD5, 0xFF978172, 0xFF8B4501, 0xFFFFFFFF),
        night = Paint(0xFF1D140E, 0xFF261C16, 0xFF30241D, 0xFF403229, 0xFFF6F1EE, 0xFFC4B6AD, 0xFF3F322A, 0xFF826D5E, 0xFFFEB98A, 0xFF241104)),
    Theme("mint", "Mint",
        day = Paint(0xFFEDF5EF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFCFE0D4, 0xFF111E15, 0xFF4E6053, 0xFFD7E3DA, 0xFF768D7D, 0xFF016D3C, 0xFFFFFFFF),
        night = Paint(0xFF101912, 0xFF17221B, 0xFF1E2A22, 0xFF2B3930, 0xFFEFF4F0, 0xFFAFBDB3, 0xFF2C3930, 0xFF627869, 0xFF8AE1AA, 0xFF051B0E)),
    Theme("sky", "Sky",
        day = Paint(0xFFEDF4FB, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFCFDCEB, 0xFF121C26, 0xFF4E5C6B, 0xFFD7E1EB, 0xFF77889B, 0xFF025DA1, 0xFFFFFFFF),
        night = Paint(0xFF10171E, 0xFF182028, 0xFF1F2831, 0xFF2B3742, 0xFFEFF3F7, 0xFFB0BAC6, 0xFF2C3741, 0xFF627486, 0xFFA3CFFE, 0xFF071727)),
    Theme("lavender", "Lavender",
        day = Paint(0xFFF4F1FA, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFDDD7E9, 0xFF1C1825, 0xFF5D576A, 0xFFE1DDEA, 0xFF898299, 0xFF6B3BAA, 0xFFFFFFFF),
        night = Paint(0xFF17141D, 0xFF201D27, 0xFF282530, 0xFF373241, 0xFFF3F1F7, 0xFFBBB6C4, 0xFF373340, 0xFF746D83, 0xFFD4BDFF, 0xFF191125)),
    Theme("mono", "Mono",
        day = Paint(0xFFF3F3F3, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFDBDBDB, 0xFF1B1B1B, 0xFF5B5B5B, 0xFFDFDFDF, 0xFF868686, 0xFF2E2E2E, 0xFFFFFFFF),
        night = Paint(0xFF161616, 0xFF1F1F1F, 0xFF272727, 0xFF353535, 0xFFF2F2F2, 0xFFB9B9B9, 0xFF353535, 0xFF717171, 0xFFFFFFFF, 0xFF161616)))
