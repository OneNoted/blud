typedef struct { uint32_t from, to; uint8_t kind; } CellRange;

static const CellRange cell_ranges[] = {
    {0x300,0x36f,0}, {0x483,0x489,0}, {0x591,0x5bd,0}, {0x5bf,0x5bf,0}, {0x5c1,0x5c2,0}, {0x5c4,0x5c5,0},
    {0x5c7,0x5c9,0}, {0x610,0x61a,0}, {0x64b,0x65f,0}, {0x670,0x670,0}, {0x6d6,0x6dc,0}, {0x6df,0x6e4,0},
    {0x6e7,0x6e8,0}, {0x6ea,0x6ed,0}, {0x711,0x711,0}, {0x730,0x74a,0}, {0x7a6,0x7b0,0}, {0x7eb,0x7f3,0},
    {0x7fd,0x7fd,0}, {0x816,0x819,0}, {0x81b,0x823,0}, {0x825,0x827,0}, {0x829,0x82d,0}, {0x859,0x85b,0},
    {0x897,0x89f,0}, {0x8ca,0x8e1,0}, {0x8e3,0x903,0}, {0x93a,0x93c,0}, {0x93e,0x94f,0}, {0x951,0x957,0},
    {0x962,0x963,0}, {0x981,0x983,0}, {0x9bc,0x9bc,0}, {0x9be,0x9c4,0}, {0x9c7,0x9c8,0}, {0x9cb,0x9cd,0},
    {0x9d7,0x9d7,0}, {0x9e2,0x9e3,0}, {0x9fe,0x9fe,0}, {0xa01,0xa03,0}, {0xa3c,0xa3c,0}, {0xa3e,0xa42,0},
    {0xa47,0xa48,0}, {0xa4b,0xa4d,0}, {0xa51,0xa51,0}, {0xa70,0xa71,0}, {0xa75,0xa75,0}, {0xa81,0xa83,0},
    {0xabc,0xabc,0}, {0xabe,0xac5,0}, {0xac7,0xac9,0}, {0xacb,0xacd,0}, {0xae2,0xae3,0}, {0xafa,0xaff,0},
    {0xb01,0xb03,0}, {0xb3c,0xb3c,0}, {0xb3e,0xb44,0}, {0xb47,0xb48,0}, {0xb4b,0xb4d,0}, {0xb53,0xb57,0},
    {0xb62,0xb63,0}, {0xb82,0xb82,0}, {0xbbe,0xbc2,0}, {0xbc6,0xbc8,0}, {0xbca,0xbcd,0}, {0xbd7,0xbd7,0},
    {0xc00,0xc04,0}, {0xc3c,0xc3c,0}, {0xc3e,0xc44,0}, {0xc46,0xc48,0}, {0xc4a,0xc4d,0}, {0xc55,0xc56,0},
    {0xc62,0xc63,0}, {0xc81,0xc83,0}, {0xcbc,0xcbc,0}, {0xcbe,0xcc4,0}, {0xcc6,0xcc8,0}, {0xcca,0xccd,0},
    {0xcd5,0xcd6,0}, {0xce2,0xce3,0}, {0xcf3,0xcf3,0}, {0xd00,0xd03,0}, {0xd3b,0xd3c,0}, {0xd3e,0xd44,0},
    {0xd46,0xd48,0}, {0xd4a,0xd4d,0}, {0xd57,0xd57,0}, {0xd62,0xd63,0}, {0xd81,0xd83,0}, {0xdca,0xdca,0},
    {0xdcf,0xdd4,0}, {0xdd6,0xdd6,0}, {0xdd8,0xddf,0}, {0xdf2,0xdf3,0}, {0xe31,0xe31,0}, {0xe33,0xe3a,0},
    {0xe47,0xe4e,0}, {0xeb1,0xeb1,0}, {0xeb3,0xebc,0}, {0xec8,0xece,0}, {0xf18,0xf19,0}, {0xf35,0xf35,0},
    {0xf37,0xf37,0}, {0xf39,0xf39,0}, {0xf3e,0xf3f,0}, {0xf71,0xf84,0}, {0xf86,0xf87,0}, {0xf8d,0xf97,0},
    {0xf99,0xfbc,0}, {0xfc6,0xfc6,0}, {0x102d,0x1037,0}, {0x1039,0x103e,0}, {0x1056,0x1059,0}, {0x105e,0x1060,0},
    {0x1071,0x1074,0}, {0x1082,0x1082,0}, {0x1084,0x1086,0}, {0x108d,0x108d,0}, {0x109d,0x109d,0}, {0x1100,0x115f,2},
    {0x135d,0x135f,0}, {0x1712,0x1715,0}, {0x1732,0x1734,0}, {0x1752,0x1753,0}, {0x1772,0x1773,0}, {0x17b4,0x17d3,0},
    {0x17dd,0x17dd,0}, {0x180b,0x180d,0}, {0x180f,0x180f,0}, {0x1885,0x1886,0}, {0x18a9,0x18a9,0}, {0x1920,0x192b,0},
    {0x1930,0x193b,0}, {0x1a17,0x1a1b,0}, {0x1a55,0x1a5e,0}, {0x1a60,0x1a60,0}, {0x1a62,0x1a62,0}, {0x1a65,0x1a7c,0},
    {0x1a7f,0x1a7f,0}, {0x1ab0,0x1af0,0}, {0x1b00,0x1b04,0}, {0x1b34,0x1b44,0}, {0x1b6b,0x1b73,0}, {0x1b80,0x1b82,0},
    {0x1ba1,0x1bad,0}, {0x1be6,0x1bf3,0}, {0x1c24,0x1c37,0}, {0x1cd0,0x1cd2,0}, {0x1cd4,0x1ce8,0}, {0x1ced,0x1ced,0},
    {0x1cf4,0x1cf4,0}, {0x1cf7,0x1cf9,0}, {0x1dc0,0x1dff,0}, {0x200c,0x200d,0}, {0x20d0,0x20f0,0}, {0x231a,0x231b,2},
    {0x2329,0x232a,2}, {0x23e9,0x23ec,2}, {0x23f0,0x23f0,2}, {0x23f3,0x23f3,2}, {0x25fd,0x25fe,2}, {0x2614,0x2615,2},
    {0x2630,0x2637,2}, {0x2648,0x2653,2}, {0x267f,0x267f,2}, {0x268a,0x268f,2}, {0x2693,0x2693,2}, {0x26a1,0x26a1,2},
    {0x26aa,0x26ab,2}, {0x26bd,0x26be,2}, {0x26c4,0x26c5,2}, {0x26ce,0x26ce,2}, {0x26d4,0x26d4,2}, {0x26ea,0x26ea,2},
    {0x26f2,0x26f3,2}, {0x26f5,0x26f5,2}, {0x26fa,0x26fa,2}, {0x26fd,0x26fd,2}, {0x2705,0x2705,2}, {0x270a,0x270b,2},
    {0x2728,0x2728,2}, {0x274c,0x274c,2}, {0x274e,0x274e,2}, {0x2753,0x2755,2}, {0x2757,0x2757,2}, {0x2795,0x2797,2},
    {0x27b0,0x27b0,2}, {0x27bf,0x27bf,2}, {0x2b1b,0x2b1c,2}, {0x2b50,0x2b50,2}, {0x2b55,0x2b55,2}, {0x2cef,0x2cf1,0},
    {0x2d7f,0x2d7f,0}, {0x2de0,0x2dff,0}, {0x2e80,0x2e99,2}, {0x2e9b,0x2ef3,2}, {0x2f00,0x2fd5,2}, {0x2ff0,0x3029,2},
    {0x302a,0x302f,0}, {0x3030,0x303e,2}, {0x3041,0x3096,2}, {0x3099,0x309a,0}, {0x309b,0x30ff,2}, {0x3105,0x312f,2},
    {0x3131,0x318e,2}, {0x3190,0x31e5,2}, {0x31ef,0x321e,2}, {0x3220,0x3247,2}, {0x3250,0xa48c,2}, {0xa490,0xa4c6,2},
    {0xa66f,0xa672,0}, {0xa674,0xa67d,0}, {0xa69e,0xa69f,0}, {0xa6f0,0xa6f1,0}, {0xa802,0xa802,0}, {0xa806,0xa806,0},
    {0xa80b,0xa80b,0}, {0xa823,0xa827,0}, {0xa82c,0xa82c,0}, {0xa880,0xa881,0}, {0xa8b4,0xa8c5,0}, {0xa8e0,0xa8f1,0},
    {0xa8ff,0xa8ff,0}, {0xa926,0xa92d,0}, {0xa947,0xa953,0}, {0xa960,0xa97c,2}, {0xa980,0xa983,0}, {0xa9b3,0xa9c0,0},
    {0xa9e5,0xa9e5,0}, {0xaa29,0xaa36,0}, {0xaa43,0xaa43,0}, {0xaa4c,0xaa4d,0}, {0xaa7c,0xaa7c,0}, {0xaab0,0xaab0,0},
    {0xaab2,0xaab4,0}, {0xaab7,0xaab8,0}, {0xaabe,0xaabf,0}, {0xaac1,0xaac1,0}, {0xaaeb,0xaaef,0}, {0xaaf5,0xaaf6,0},
    {0xabe3,0xabea,0}, {0xabec,0xabed,0}, {0xac00,0xd7a3,2}, {0xf900,0xfaff,2}, {0xfb1e,0xfb1e,0}, {0xfe00,0xfe0f,0},
    {0xfe10,0xfe19,2}, {0xfe20,0xfe2f,0}, {0xfe30,0xfe52,2}, {0xfe54,0xfe66,2}, {0xfe68,0xfe6b,2}, {0xff01,0xff60,2},
    {0xff9e,0xff9f,0}, {0xffe0,0xffe6,2}, {0x101fd,0x101fd,0}, {0x102e0,0x102e0,0}, {0x10376,0x1037a,0},
    {0x10a01,0x10a03,0}, {0x10a05,0x10a06,0}, {0x10a0c,0x10a0f,0}, {0x10a38,0x10a3a,0}, {0x10a3f,0x10a3f,0},
    {0x10ae5,0x10ae6,0}, {0x10d24,0x10d27,0}, {0x10d69,0x10d6d,0}, {0x10eab,0x10eac,0}, {0x10ecb,0x10ecf,0},
    {0x10ef0,0x10eff,0}, {0x10f46,0x10f50,0}, {0x10f82,0x10f85,0}, {0x11000,0x11002,0}, {0x11038,0x11046,0},
    {0x11070,0x11070,0}, {0x11073,0x11074,0}, {0x1107f,0x11082,0}, {0x110b0,0x110ba,0}, {0x110c2,0x110c2,0},
    {0x11100,0x11102,0}, {0x11127,0x11134,0}, {0x11145,0x11146,0}, {0x11173,0x11173,0}, {0x11180,0x11182,0},
    {0x111b3,0x111c0,0}, {0x111c9,0x111cc,0}, {0x111ce,0x111cf,0}, {0x1122c,0x11237,0}, {0x1123e,0x1123e,0},
    {0x11241,0x11241,0}, {0x112df,0x112ea,0}, {0x11300,0x11303,0}, {0x1133b,0x1133c,0}, {0x1133e,0x11344,0},
    {0x11347,0x11348,0}, {0x1134b,0x1134d,0}, {0x11357,0x11357,0}, {0x11362,0x11363,0}, {0x11366,0x1136c,0},
    {0x11370,0x11374,0}, {0x113b8,0x113c0,0}, {0x113c2,0x113c2,0}, {0x113c5,0x113c5,0}, {0x113c7,0x113ca,0},
    {0x113cc,0x113d0,0}, {0x113d2,0x113d2,0}, {0x113e1,0x113e2,0}, {0x11435,0x11446,0}, {0x1145e,0x1145e,0},
    {0x114b0,0x114c3,0}, {0x115af,0x115b5,0}, {0x115b8,0x115c0,0}, {0x115dc,0x115dd,0}, {0x11630,0x11640,0},
    {0x116ab,0x116b7,0}, {0x1171d,0x1171f,0}, {0x11722,0x1172b,0}, {0x1182c,0x1183a,0}, {0x11930,0x11935,0},
    {0x11937,0x11938,0}, {0x1193b,0x1193e,0}, {0x11940,0x11940,0}, {0x11942,0x11943,0}, {0x119d1,0x119d7,0},
    {0x119da,0x119e0,0}, {0x119e4,0x119e4,0}, {0x11a01,0x11a0a,0}, {0x11a33,0x11a39,0}, {0x11a3b,0x11a3e,0},
    {0x11a47,0x11a47,0}, {0x11a51,0x11a5b,0}, {0x11a8a,0x11a99,0}, {0x11b60,0x11b67,0}, {0x11c2f,0x11c36,0},
    {0x11c38,0x11c3f,0}, {0x11c92,0x11ca7,0}, {0x11ca9,0x11cb6,0}, {0x11d31,0x11d36,0}, {0x11d3a,0x11d3a,0},
    {0x11d3c,0x11d3d,0}, {0x11d3f,0x11d45,0}, {0x11d47,0x11d47,0}, {0x11d8a,0x11d8e,0}, {0x11d90,0x11d91,0},
    {0x11d93,0x11d97,0}, {0x11df0,0x11df0,0}, {0x11ef3,0x11ef6,0}, {0x11f00,0x11f01,0}, {0x11f03,0x11f03,0},
    {0x11f34,0x11f3a,0}, {0x11f3e,0x11f42,0}, {0x11f5a,0x11f5a,0}, {0x13440,0x13440,0}, {0x13447,0x13455,0},
    {0x1611e,0x1612f,0}, {0x16af0,0x16af4,0}, {0x16b30,0x16b36,0}, {0x16f4f,0x16f4f,0}, {0x16f51,0x16f87,0},
    {0x16f8f,0x16f92,0}, {0x16fe0,0x16fe3,2}, {0x16fe4,0x16fe4,0}, {0x16ff0,0x16ff1,0}, {0x16ff2,0x16ff6,2},
    {0x17000,0x18cda,2}, {0x18cff,0x18d20,2}, {0x18d80,0x18df2,2}, {0x18e00,0x19191,2}, {0x191a0,0x191d2,2},
    {0x1aff0,0x1aff3,2}, {0x1aff5,0x1affb,2}, {0x1affd,0x1affe,2}, {0x1b000,0x1b128,2}, {0x1b132,0x1b132,2},
    {0x1b150,0x1b152,2}, {0x1b155,0x1b155,2}, {0x1b164,0x1b168,2}, {0x1b170,0x1b2fb,2}, {0x1bc9d,0x1bc9e,0},
    {0x1cf00,0x1cf2d,0}, {0x1cf30,0x1cf46,0}, {0x1d127,0x1d128,0}, {0x1d165,0x1d169,0}, {0x1d16d,0x1d172,0},
    {0x1d17b,0x1d182,0}, {0x1d185,0x1d18b,0}, {0x1d1aa,0x1d1ad,0}, {0x1d242,0x1d244,0}, {0x1d250,0x1d252,0},
    {0x1d25b,0x1d25c,0}, {0x1d25f,0x1d25f,0}, {0x1d280,0x1d281,0}, {0x1d300,0x1d356,2}, {0x1d360,0x1d376,2},
    {0x1da00,0x1da36,0}, {0x1da3b,0x1da6c,0}, {0x1da75,0x1da75,0}, {0x1da84,0x1da84,0}, {0x1da9b,0x1da9f,0},
    {0x1daa1,0x1daaf,0}, {0x1e000,0x1e006,0}, {0x1e008,0x1e018,0}, {0x1e01b,0x1e021,0}, {0x1e023,0x1e024,0},
    {0x1e026,0x1e02a,0}, {0x1e08f,0x1e08f,0}, {0x1e130,0x1e136,0}, {0x1e2ae,0x1e2ae,0}, {0x1e2ec,0x1e2ef,0},
    {0x1e4ec,0x1e4ef,0}, {0x1e5ee,0x1e5ef,0}, {0x1e6e3,0x1e6e3,0}, {0x1e6e6,0x1e6e6,0}, {0x1e6ee,0x1e6ef,0},
    {0x1e6f5,0x1e6f5,0}, {0x1e8d0,0x1e8d6,0}, {0x1e944,0x1e94a,0}, {0x1f004,0x1f004,2}, {0x1f0cf,0x1f0cf,2},
    {0x1f18e,0x1f18e,2}, {0x1f191,0x1f19a,2}, {0x1f1ae,0x1f1ae,2}, {0x1f1e6,0x1f202,2}, {0x1f210,0x1f23b,2},
    {0x1f240,0x1f248,2}, {0x1f250,0x1f251,2}, {0x1f260,0x1f265,2}, {0x1f300,0x1f320,2}, {0x1f32d,0x1f335,2},
    {0x1f337,0x1f37c,2}, {0x1f37e,0x1f393,2}, {0x1f3a0,0x1f3ca,2}, {0x1f3cf,0x1f3d3,2}, {0x1f3e0,0x1f3f0,2},
    {0x1f3f4,0x1f3f4,2}, {0x1f3f8,0x1f3fa,2}, {0x1f3fb,0x1f3ff,0}, {0x1f400,0x1f43e,2}, {0x1f440,0x1f440,2},
    {0x1f442,0x1f4fc,2}, {0x1f4ff,0x1f53d,2}, {0x1f54b,0x1f54e,2}, {0x1f550,0x1f567,2}, {0x1f57a,0x1f57a,2},
    {0x1f595,0x1f596,2}, {0x1f5a4,0x1f5a4,2}, {0x1f5fb,0x1f64f,2}, {0x1f680,0x1f6c5,2}, {0x1f6cc,0x1f6cc,2},
    {0x1f6d0,0x1f6d2,2}, {0x1f6d5,0x1f6d9,2}, {0x1f6dc,0x1f6df,2}, {0x1f6eb,0x1f6ec,2}, {0x1f6f4,0x1f6fc,2},
    {0x1f7da,0x1f7da,2}, {0x1f7e0,0x1f7eb,2}, {0x1f7f0,0x1f7f0,2}, {0x1f90c,0x1f93a,2}, {0x1f93c,0x1f945,2},
    {0x1f947,0x1f9ff,2}, {0x1fa70,0x1fa7c,2}, {0x1fa80,0x1fac6,2}, {0x1fac8,0x1fac8,2}, {0x1facc,0x1fadd,2},
    {0x1fadf,0x1faeb,2}, {0x1faef,0x1fafa,2}, {0x20000,0x2fffd,2}, {0x30000,0x3fffd,2}, {0xe0020,0xe007f,0},
    {0xe0100,0xe01ef,0},
};

static uint32_t cell_kind(uint32_t cp) {
    if (cp < 0x300u) return 1u;
    uint32_t lo = 0u, hi = (uint32_t)(sizeof(cell_ranges) / sizeof(cell_ranges[0]));
    while (lo < hi) {
        uint32_t mid = (lo + hi) / 2u;
        if (cp > cell_ranges[mid].to) lo = mid + 1u;
        else if (cp < cell_ranges[mid].from) hi = mid;
        else return cell_ranges[mid].kind;
    }
    return 1u;
}

typedef struct {
    uint32_t at, end, cp, cells, slot;
    bool     emoji, plain, bound;
} Cluster;

static uint32_t scalar_len(uint8_t b) { return b < 0x80u ? 1u : (b < 0xE0u ? 2u : (b < 0xF0u ? 3u : 4u)); }

static bool is_flag(uint32_t cp) { return cp >= 0x1F1E6u && cp <= 0x1F1FFu; }

static bool is_jamo(uint32_t cp) { return cp >= 0x1100u && cp <= 0x11FFu; }

static bool is_virama(uint32_t cp) {
    return cp == 0x94Du || cp == 0x9CDu || cp == 0xACDu || cp == 0xB4Du || cp == 0xC4Du || cp == 0xD4Du;
}

static bool is_emoji(uint32_t cp) {
    if (cell_kind(cp) != 2u) return false;
    if (cp >= 0x1F000u && cp < 0x20000u) return true;
    return cp >= 0x231Au && cp <= 0x2B55u && !(cp >= 0x2329u && cp <= 0x232Au) && !(cp >= 0x2630u && cp <= 0x2637u) &&
           !(cp >= 0x268Au && cp <= 0x268Fu);
}

static bool is_bound(uint32_t cp) {
    return (cp >= 0x590u && cp < 0x1100u) || (cp >= 0x1200u && cp < 0x1D00u) || (cp >= 0xA800u && cp < 0xA960u) ||
           (cp >= 0xA980u && cp < 0xAC00u) || (cp >= 0xFB1Du && cp < 0xFE00u) || (cp >= 0xFE70u && cp < 0xFF00u);
}

static bool runs_left(uint32_t cp) { return (cp >= 0x590u && cp < 0x900u) || (cp >= 0xFB1Du && cp < 0xFE00u) || (cp >= 0xFE70u && cp < 0xFF00u); }

static Cluster next_cluster(const uint8_t *s, uint32_t len, uint32_t at) {
    uint32_t cp = ui_utf8_scalar_at(s, len, at);
    uint32_t kind = cell_kind(cp);
    Cluster c = { .at = at, .cp = cp, .cells = kind, .emoji = is_emoji(cp), .bound = is_bound(cp) };
    if (cp < 0x20u || cp == 0x7Fu) c.cells = 0u;
    uint32_t i = at + scalar_len(s[at]);
    uint32_t last = cp;
    bool paired = false;
    while (i < len) {
        uint32_t n = ui_utf8_scalar_at(s, len, i);
        bool joins = cell_kind(n) == 0u || (last == 0x200Du && n >= 0x2000u) || (is_flag(cp) && is_flag(n) && !paired) ||
                     (is_jamo(last) && is_jamo(n) && n >= 0x1160u) || (is_virama(last) && is_bound(n));
        if (!joins) break;
        if (is_flag(n)) paired = true;
        if (n == 0xFE0Fu) { c.cells = 2u; c.emoji = true; }
        if (n == 0xFE0Eu) { c.plain = true; c.emoji = false; }
        if (n == 0x20E3u) c.emoji = true;
        if (n >= 0x1F3FBu && n <= 0x1F3FFu && c.cells == 1u) { c.cells = 2u; c.emoji = true; }
        last = n;
        i += scalar_len(s[i]);
    }
    c.end = i < len ? i : len;
    return c;
}

uint32_t ui_text_cells(const uint8_t *s, uint32_t len) {
    uint32_t cells = 0u;
    for (uint32_t i = 0u; i < len;) {
        Cluster c = next_cluster(s, len, i);
        cells += c.cells;
        i = c.end;
    }
    return cells;
}

static uint32_t find_spare(UiText *t, uint32_t px_q4, uint32_t cp, uint32_t kind) {
    SpareSpot *spot = &t->spare_spots[((cp * 4u + kind) * 0x9E3779B1u) >> (32u - SPARE_BITS)];
    if (spot->cp == cp && spot->kind == kind + 1u) return spot->slot;
    uint32_t slot = 0u;
    for (uint32_t i = 0u; kind == SPARE_WIDE && i < t->spare_n && !slot; i++) {
        if (t->spare_kind[i] != kind) continue;
        SizedFont *f = get_sized(t, SPARE_SLOT + i, px_q4);
        if (f && FT_Get_Char_Index(f->ft, cp)) slot = SPARE_SLOT + i;
    }
    FcPattern *pat = slot ? NULL : FcPatternCreate();
    if (pat) {
        FcCharSet *has = FcCharSetCreate();
        FcCharSetAddChar(has, cp);
        FcPatternAddCharSet(pat, FC_CHARSET, has);
        FcCharSetDestroy(has);
        FcPatternAddString(pat, FC_FAMILY, (const FcChar8 *)(kind == SPARE_EMOJI ? "emoji" : (kind == SPARE_SCRIPT ? "sans-serif" : "monospace")));
        if (kind == SPARE_EMOJI) FcPatternAddBool(pat, FC_COLOR, FcTrue);
        FcConfigSubstitute(NULL, pat, FcMatchPattern);
        FcDefaultSubstitute(pat);
        FcResult res = FcResultNoMatch;
        FcPattern *m = FcFontMatch(NULL, pat, &res);
        FcChar8 *file = NULL;
        FcCharSet *got = NULL;
        if (m && FcPatternGetString(m, FC_FILE, 0, &file) == FcResultMatch && file &&
            FcPatternGetCharSet(m, FC_CHARSET, 0, &got) == FcResultMatch && FcCharSetHasChar(got, cp)) {
            int index = 0;
            if (FcPatternGetInteger(m, FC_INDEX, 0, &index) != FcResultMatch) index = 0;
            for (uint32_t i = 0u; i < t->spare_n && !slot; i++) {
                if (t->spares[i].index == index && strcmp(t->spares[i].path, (const char *)file) == 0) slot = SPARE_SLOT + i;
            }
            if (!slot && t->spare_n < SPARE_FACES) {
                FaceFile *into = &t->spares[t->spare_n];
                snprintf(into->path, sizeof(into->path), "%s", (const char *)file);
                into->index = index;
                into->set = true;
                t->spare_kind[t->spare_n] = (uint8_t)kind;
                slot = SPARE_SLOT + t->spare_n++;
            }
        }
        if (m) FcPatternDestroy(m);
        FcPatternDestroy(pat);
    }
    *spot = (SpareSpot){ .cp = cp, .kind = (uint8_t)(kind + 1u), .slot = (uint16_t)slot };
    return slot;
}

static float cell_of(SizedFont *f) {
    if (f->cell_known) return f->cell_px;
    f->cell_known = true;
    float wide[3] = { 0.0f, 0.0f, 0.0f };
    const char probe[3] = { '0', 'i', 'M' };
    for (uint32_t i = 0u; i < 3u; i++) wide[i] = (float)hb_font_get_glyph_h_advance(f->hb, FT_Get_Char_Index(f->ft, (FT_ULong)probe[i])) / 64.0f;
    f->cell_px = fabsf(wide[0] - wide[1]) < 0.02f && fabsf(wide[0] - wide[2]) < 0.02f ? wide[0] : 0.0f;
    return f->cell_px;
}

static bool needs_spare(SizedFont *f, const uint8_t *s, uint32_t len, const hb_glyph_info_t *info, const hb_glyph_position_t *pos, uint32_t n) {
    uint32_t high = 0u;
    while (high < len && s[high] < 0x80u) high++;
    if (high == len) return false;
    float cell = cell_of(f);
    for (uint32_t i = 0u; i < n; i++) {
        if (info[i].codepoint == 0u) return true;
        if (cell > 0.0f && s[info[i].cluster] >= 0x80u && (float)pos[i].x_advance / 64.0f > cell * 1.5f) return true;
    }
    for (uint32_t i = high; i + 2u < len; i++) {
        if (s[i] == 0xEFu && s[i + 1u] == 0xB8u && s[i + 2u] == 0x8Fu) return true;
    }
    return false;
}

static uint32_t slot_for(UiText *t, SizedFont *f, const uint8_t *s, uint32_t len, const Cluster *c) {
    uint32_t px_q4 = f->key & 0xFFFFu;
    if (c->emoji) {
        uint32_t cp = c->cp == 0x200Du || c->cp == 0xFE0Fu ? 0x2764u : c->cp;
        uint32_t slot = find_spare(t, px_q4, cp, SPARE_EMOJI);
        if (slot) return slot;
    }
    float cell = cell_of(f);
    bool own = true;
    for (uint32_t i = c->at; i < c->end; i += scalar_len(s[i])) {
        uint32_t cp = ui_utf8_scalar_at(s, len, i);
        if (cp >= 0x200Bu && cp <= 0x200Fu) continue;
        if (cp >= 0xFE00u && cp <= 0xFE0Fu) continue;
        uint32_t gid = FT_Get_Char_Index(f->ft, cp);
        if (!gid) own = false;
        else if (i == c->at && cell > 0.0f && (float)hb_font_get_glyph_h_advance(f->hb, gid) / 64.0f > cell * ((float)c->cells + 0.5f)) own = false;
    }
    if (own) return 0u;
    uint32_t slot = find_spare(t, px_q4, c->cp, c->bound ? SPARE_SCRIPT : (c->cells == 2u ? SPARE_WIDE : SPARE_NARROW));
    if (slot) return slot;
    slot = find_spare(t, px_q4, c->cp, SPARE_EMOJI);
    return slot ? slot : 0u;
}

static uint32_t shape_piece(UiText *t, SizedFont *f, const uint8_t *s, uint32_t len, uint32_t from, uint32_t to, uint32_t slot, uint32_t n, float shrink) {
    hb_buffer_clear_contents(t->buf);
    hb_buffer_add_utf8(t->buf, (const char *)s, (int)len, from, (int)(to - from));
    hb_buffer_guess_segment_properties(t->buf);
    hb_shape(f->hb, t->buf, NULL, 0);
    unsigned int count = 0;
    const hb_glyph_info_t *info = hb_buffer_get_glyph_infos(t->buf, &count);
    const hb_glyph_position_t *pos = hb_buffer_get_glyph_positions(t->buf, &count);
    for (uint32_t i = 0u; i < count && n < SHAPE_CAP; i++) {
        t->shaped[n++] = (Shaped){
            .gid = info[i].codepoint, .cluster = info[i].cluster,
            .adv = (float)pos[i].x_advance / 64.0f * shrink,
            .dx = (float)pos[i].x_offset / 64.0f * shrink, .dy = (float)pos[i].y_offset / 64.0f * shrink,
            .slot = (uint16_t)slot, .px_q4 = (uint16_t)(f->key & 0xFFFFu),
        };
    }
    return n;
}

static void settle(Shaped *g, uint32_t n, const uint8_t *s, float room, bool bound) {
    float took = 0.0f;
    uint32_t gaps = 0u;
    for (uint32_t i = 0u; i < n; i++) {
        took += g[i].adv;
        if (s[g[i].cluster] == ' ') gaps++;
    }
    if (!n || !(room > 0.0f)) return;
    float spare = room - took;
    if (bound && gaps && spare > 0.0f) {
        float each = fminf(spare / (float)gaps, room * 0.04f);
        for (uint32_t i = 0u; i < n; i++) if (s[g[i].cluster] == ' ') { g[i].adv += each; spare -= each; }
    }
    for (uint32_t i = 0u; !bound && i < n; i++) g[i].dx += spare * 0.5f;
    g[n - 1u].adv += spare;
}

static float shrink_to(float took, float room) { return room > 0.0f && took > room * 1.04f ? room / took : 1.0f; }

static uint32_t shape_spare(UiText *t, SizedFont *own, const uint8_t *s, uint32_t len, uint32_t from, uint32_t to, uint32_t slot, float room, bool bound, uint32_t n) {
    uint32_t px_q4 = own->key & 0xFFFFu;
    SizedFont *f = get_sized(t, slot, px_q4);
    if (!f) return n;
    float strike = f->strike_px > 0.0f ? (float)px_q4 * 0.25f * 0.94f / f->strike_px : 1.0f;
    uint32_t end = shape_piece(t, f, s, len, from, to, slot, n, strike);
    float took = 0.0f;
    for (uint32_t i = n; i < end; i++) took += t->shaped[i].adv;
    float shrink = shrink_to(took, room);
    if (shrink < 1.0f) {
        uint32_t less = (uint32_t)((float)px_q4 * shrink);
        f = get_sized(t, slot, less < 16u ? 16u : less);
        if (!f) return n;
        strike = f->strike_px > 0.0f ? (float)(f->key & 0xFFFFu) * 0.25f * 0.94f / f->strike_px : 1.0f;
        end = shape_piece(t, f, s, len, from, to, slot, n, strike);
    }
    settle(&t->shaped[n], end - n, s, room, bound);
    return end;
}

static uint32_t shape_mixed(UiText *t, SizedFont *f, const uint8_t *s, uint32_t len) {
    float cell = cell_of(f);
    uint32_t n = 0u;
    for (uint32_t i = 0u; i < len;) {
        Cluster c = next_cluster(s, len, i);
        c.slot = slot_for(t, f, s, len, &c);
        uint32_t end = c.end, cells = c.cells;
        bool left = runs_left(c.cp);
        while (end < len && (c.slot == 0u || c.bound)) {
            Cluster d = next_cluster(s, len, end);
            if (c.slot == 0u ? slot_for(t, f, s, len, &d) != 0u : !d.bound || slot_for(t, f, s, len, &d) != c.slot) {
                if (!left || (d.cp != ' ' && d.cp != ',' && d.cp != '-')) break;
                Cluster e = d.end < len ? next_cluster(s, len, d.end) : d;
                if (!runs_left(e.cp)) break;
            }
            cells += d.cells;
            end = d.end;
        }
        if (c.slot == 0u) n = shape_piece(t, f, s, len, i, end, 0u, n, 1.0f);
        else n = shape_spare(t, f, s, len, i, end, c.slot, cell * (float)cells, c.bound, n);
        i = end;
    }
    return n;
}

static float shade_for(float linear) {
    const float ground = 0.06f, ground_lin = 0.004865f;
    float l = ground_lin + linear * (1.0f - ground_lin);
    float s = l <= 0.0031308f ? l * 12.92f : 1.055f * powf(l, 1.0f / 2.4f) - 0.055f;
    float a = (s - ground) / (1.0f - ground);
    return a < 0.0f ? 0.0f : (a > 1.0f ? 1.0f : a);
}

static bool bake_planes(UiText *t, SizedFont *f, uint32_t gid) {
    Planes *p = &t->planes;
    if (p->gid == gid && p->key == f->key && p->px) return p->w > 0u;
    p->gid = gid; p->key = f->key; p->w = p->h = 0u;
    if (!p->px) p->px = malloc((size_t)4u * PLANE_SIDE * PLANE_SIDE);
    if (!p->px) return false;
    if (FT_Load_Glyph(f->ft, gid, FT_LOAD_DEFAULT | FT_LOAD_COLOR) != 0) return false;
    if (f->ft->glyph->format != FT_GLYPH_FORMAT_BITMAP && FT_Render_Glyph(f->ft->glyph, FT_RENDER_MODE_NORMAL) != 0) return false;
    const FT_Bitmap *bm = &f->ft->glyph->bitmap;
    if (!bm->buffer || !bm->width || !bm->rows || (bm->pixel_mode != FT_PIXEL_MODE_BGRA && bm->pixel_mode != FT_PIXEL_MODE_GRAY)) return false;
    float r = f->strike_px > 0.0f ? (float)(f->key & 0xFFFFu) * 0.25f * 0.94f / f->strike_px : 1.0f;
    uint32_t w = (uint32_t)ceilf((float)bm->width * r - 0.01f), h = (uint32_t)ceilf((float)bm->rows * r - 0.01f);
    if (!w || !h || w > PLANE_SIDE || h > PLANE_SIDE) return false;
    size_t stride = bm->pitch >= 0 ? (size_t)bm->pitch : (size_t)(-(ptrdiff_t)bm->pitch);
    float back = 1.0f / r;
    for (uint32_t y = 0u; y < h; y++) {
        float y0 = (float)y * back, y1 = fminf(y0 + back, (float)bm->rows);
        for (uint32_t x = 0u; x < w; x++) {
            float x0 = (float)x * back, x1 = fminf(x0 + back, (float)bm->width);
            float sum[4] = { 0.0f, 0.0f, 0.0f, 0.0f };
            for (uint32_t v = (uint32_t)y0; (float)v < y1; v++) {
                size_t row = (size_t)(bm->pitch >= 0 ? v : bm->rows - 1u - v) * stride;
                float wy = fminf((float)v + 1.0f, y1) - fmaxf((float)v, y0);
                for (uint32_t u = (uint32_t)x0; (float)u < x1; u++) {
                    float part = wy * (fminf((float)u + 1.0f, x1) - fmaxf((float)u, x0));
                    if (bm->pixel_mode == FT_PIXEL_MODE_GRAY) {
                        sum[3] += part * (float)bm->buffer[row + u] / 255.0f;
                        continue;
                    }
                    const uint8_t *q = bm->buffer + row + (size_t)u * 4u;
                    if (!q[3]) continue;
                    float a = (float)q[3] / 255.0f;
                    for (uint32_t k = 0u; k < 3u; k++) {
                        float full = fminf((float)q[2u - k] / a, 255.0f);
                        sum[k] += part * a * srgb_to_lin((uint8_t)(full + 0.5f));
                    }
                    sum[3] += part * a;
                }
            }
            float area = back * back;
            size_t at = (size_t)y * w + x;
            p->px[at] = (uint8_t)(fminf(sum[3] / area, 1.0f) * 255.0f + 0.5f);
            for (uint32_t k = 0u; k < 3u; k++) p->px[(size_t)(k + 1u) * w * h + at] = (uint8_t)(shade_for(sum[k] / area) * 255.0f + 0.5f);
        }
    }
    p->w = w; p->h = h;
    p->bx = (int16_t)roundf((float)f->ft->glyph->bitmap_left * r);
    p->by = (int16_t)roundf((float)f->ft->glyph->bitmap_top * r);
    return true;
}
