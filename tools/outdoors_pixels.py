"""The 16x pictures of the things that came with 1.9, drawn dot by dot. Light comes from the top left, as on everything in the game.

Each is a list of rows and the colour of every letter; a dot stays empty."""

SPRITES = {
    # A leather boot with a woollen cuff, crossed laces and a steel blade.
    'skates': ([
        "..owoWowo.......",
        "..oWWWWWwo......",
        "..oHMMMxyo......",
        "..oHMmMyxo......",
        "..oHMmMxyo......",
        "..oHMmMyxo......",
        "..oHMmMxyo......",
        "..oHMmMyxoo.....",
        "..oHMMmMMxyoo...",
        "..oHMMMmmmMMMoo.",
        "..oHMMMMMMmHHMMo",
        "..oDmmmmmmmmmmDo",
        "..oSsssssssssssS",
        "...oPPo....oPPo.",
        ".oBBBBBBBBBBBBBo",
        "..ocbbbbbbbbbbo.",
    ], dict(o=0x2B1810, W=0xF2EBDD, w=0xC9BCA4, H=0xB8783F, M=0x8C512B, m=0x6E3D1E, D=0x4E2A14, x=0xF0E6CC, y=0x9C8A6A, s=0x3A2C26, S=0x1E1612, P=0x8E979F, B=0xF4F8FB, b=0x9AA6B2, c=0x66717C)),
    # Green enamel between two steel caps, the cup screwed on as a lid, a cream band round the middle.
    'thermos': ([
        "......oooo......",
        ".....oWCCdo.....",
        "....oWCCCcdo....",
        "....oCCCCcdo....",
        "....oddddddo....",
        ".....okKkko.....",
        "....oCCCCcdo....",
        "....oHwGGgdo....",
        "....oHwGGgdo....",
        "....oYYyyyuo....",
        "....oYrRRyuo....",
        "....oHwGGgdo....",
        "....oHGGGgdo....",
        "....oHGGggdo....",
        "....oCCCCcdo....",
        ".....oooooo.....",
    ], dict(o=0x1C221E, W=0xFFFFFF, C=0xC4CCD2, c=0x8C969E, d=0x525C64, k=0x3A4248, K=0x6A747C, H=0x8CC48A, w=0xB8E0B0, G=0x4E9458, g=0x387244, Y=0xFFF8E4, y=0xE6D8B0, u=0xB0A07A, R=0xC0483C, r=0xE07A6A)),
    # Rolled up and strapped, its end showing the red flannel inside.
    'sleeping_bag': ([
        "................",
        "................",
        "................",
        "....oooooooooooo",
        "..ooHHHtTHHHtTHo",
        ".oGGGoHtTHHHtTHo",
        "oGrrrgoGtTGGGtTo",
        "orGGGroGGtGGGGto",
        "orGrGrGoGtGGGGto",
        "orGGrrGotTGGGtTo",
        "oGrrrGgogtTgggtT",
        ".oGGGgogdtTddgtT",
        "..ooooddttdddttd",
        "....oooooooooooo",
        "................",
        "................",
    ], dict(o=0x1C2A14, H=0x8CC06A, G=0x5E9444, g=0x46743A, d=0x325628, t=0x7A5030, T=0xB08050, r=0xB8342C, P=0xEEDFC2)),
    # A copper arrow and tail on a pole, under it the cross of the winds.
    'weather_vane': ([
        "............oo..",
        "..o........oFFo.",
        ".oAo.......oFfo.",
        "oAaAo..o..oFfFFo",
        "ooAAoooOooooFFFo",
        "oAaAo..o..oFfFFo",
        ".oAo...o...oFFo.",
        "..o....o...oFFo.",
        "............oo..",
        "..oBooooooooBo..",
        "..oo...o...oo...",
        ".......o........",
        "......oIo.......",
        ".....oIIIo......",
        "....oIIIiio.....",
        "....oooooooo....",
    ], dict(o=0x24201E, A=0xD8864E, a=0xF0B080, F=0xC0703A, f=0x6FA090, B=0xD8A24E, O=0x8A847C, I=0x6A6460, i=0x4A4440)),
    # A scoop of strawberry on a scoop of vanilla, in a waffle cone.
    'ice_cream': ([
        "................",
        "......oooo......",
        ".....oPWPpo.....",
        "....oPWPPPpo....",
        "....oPPPpppo....",
        "...ooopppppoo...",
        "..oVVWoooooVVo..",
        "..oVWVVVVVVVvo..",
        ".oVVVVVVVVVvvvo.",
        ".ovVvoVvVVvvvvo.",
        "..oCvvCccvvcCo..",
        "..oCcvCccCvcCo..",
        "...oCCcCCcCCo...",
        "....ocCccCco....",
        ".....oCccCo.....",
        "......oooo......",
    ], dict(o=0x4A2A18, P=0xF4A0B4, W=0xFFFFFF, p=0xD8687E, V=0xF6EEDA, v=0xD8C8A4, C=0xE2AE66, c=0xB27A3A)),
    # A jar of cherry compote with ice floating in it.
    'iced_compote': ([
        "................",
        "....oooooooo....",
        "...oLWLLLLllo...",
        "...oddddddddo...",
        "..oGgggggggggo..",
        "..oGaaIIaaaago..",
        "..oGPIIiPPPpqo..",
        "..oGPiiiPPRRqo..",
        "..oGPPPPPRhrqo..",
        "..oGpRRPPPrrqo..",
        "..oGRhrPPpppqo..",
        "..oGrrpPIIppqo..",
        "..oGpppPIipqqo..",
        "..oGqpRRppqqqo..",
        "..oGqqrrqqqQqo..",
        "...oooooooooo...",
    ], dict(o=0x3A2230, L=0xC4CCD2, W=0xFFFFFF, l=0x8C969E, d=0x525C64, G=0xE8F6FC, g=0xA8C4D0, a=0xCFE6F0, I=0xF4FCFF, i=0xB8DCEE, P=0xF08AA6, p=0xD45A7E, q=0xA8385C, Q=0x86284A, R=0xC0202E, r=0x7A1020, h=0xFF9C9C)),
    # Green with dark stripes, red fins and a spiny fin on its back.
    'perch': ([
        "................",
        "................",
        "................",
        "......o.o.o.....",
        ".....oRoRoRo....",
        "...ooGbGGbGGboo.",
        "..oHGGbGGbGGbGoT",
        ".oHeHlbGGbGGbGTT",
        "oHHHlGbGGbGGbgoT",
        "omWWWWWWWWWWwwoT",
        ".oWWWWWWWWWWwo..",
        "..ooRRooooRRo...",
        "...oRo....oRo...",
        "................",
        "................",
        "................",
    ], dict(o=0x22301A, H=0xB8CC5C, G=0x8EAA3C, g=0x6E8A2C, b=0x3C5A22, e=0x101010, l=0x55702A, m=0x4A2A1A, W=0xEEE8C6, w=0xCCC49E, R=0xE8642E, T=0xD0582A)),
    # Long and mottled, with a fringe of fins and a whisker under its chin.
    'burbot': ([
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "..oooo...ooooo..",
        ".oMMMMooodDdDdo.",
        "oMeMMmMMmMMmMMoo",
        "omMMlMmMMmMMmMMo",
        "oWWWWWWWWWWWWMo.",
        ".ooWWWoodDdDdo..",
        "..koo...ooooo...",
        "..k.............",
        "................",
        "................",
    ], dict(o=0x241C12, M=0x8C7C46, m=0x5A4C2A, e=0x101010, l=0x6A5A34, W=0xD8CCA0, w=0xB0A47A, D=0x7A6A40, d=0x5A4C2C, k=0x5A4A30)),
}


# The parts of a fish that get browned and marked by the grill.
FLESH = set('HGgbMmlWw')


def cooked(rows, pal):
    """The same fish, cooked: browner all over, with the marks of the grill across it."""
    out = {}
    for c, v in pal.items():
        r, g, b = v >> 16 & 255, v >> 8 & 255, v & 255
        out[c] = (min(255, int(r * .72 + 52)) << 16) | (min(255, int(g * .6 + 26)) << 8) | int(b * .4 + 6)
    out['e'] = 0x2A1A10
    out['#'] = 0x5A2E12
    marked = [''.join('#' if c in FLESH and (x + y) % 5 == 0 and 0 < x < 14 else c for x, c in enumerate(row)) for y, row in enumerate(rows)]
    return marked, out
