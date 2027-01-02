"""The hall behind the /joinmessage dialogs: ink wallpaper in a brass frame, a nameplate, symbols for the buttons.

    PYTHONPATH=<mysterria-skills>/plugins/custom-gui/skills/custom-gui/scripts python tools/gui/joinmessage.py <preview folder> [background.png]
        add --install to write the font and its pictures into ../mysterria-resources/pack (never commits)

A dialog clips its body to the content, so the board is taller than any window and hangs in the first text line.
The foot hangs in the label of a last, tiny button, which its ornament covers: only a button can add room below the buttons.
JoinMessageArt.java holds the same characters and sizes."""
import json
import os
import sys

from PIL import Image, ImageFilter

from guikit import font, jar_image

RESOURCES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..', 'mysterria-resources', 'pack', 'assets')


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


BRASS = [rgb(c) for c in ('#1a1208', '#3f2c10', '#6b4d1c', '#96732c', '#c09a48', '#e8cf8a')]
INK = [rgb(c) for c in ('#050408', '#0c0a12', '#14111c', '#1d1928', '#2c2740', '#443d5e')]
WALL, MOTIF = rgb('#262138'), rgb('#302a46')
CREAM, VALUE, YES, NO = rgb('#f4eeda'), rgb('#7EC8E3'), rgb('#80FF80'), rgb('#FF8080')
WHITE, GRAY, YELLOW = rgb('#ffffff'), rgb('#aaaaaa'), rgb('#ffff55')

W, TILE, BAND = 340, 168, 30
# half-drop damask, 24 x 28, so six of them fill a tile without a seam
DAMASK = [
    '............',
    '.....##.....',
    '....####....',
    '.....##.....',
    '..#..##..#..',
    '.##.####.##.',
    '#..#.##.#..#',
    '##.#.##.#.##',
    '.###.##.###.',
    '...##..##...',
    '..#.####.#..',
    '.....##.....',
    '....#..#....',
    '.....##.....',
]
RAMPS = {'brass': (BRASS[5], BRASS[4], BRASS[3]), 'steel': (rgb('#eef4f8'), rgb('#a9b8c6'), rgb('#61707f')),
         'violet': (rgb('#ecd0ff'), rgb('#b98af0'), rgb('#7448b8')), 'dark': (rgb('#8d8aa8'), rgb('#5b5778'), rgb('#3a3652')),
         'blue': (rgb('#d6f2ff'), rgb('#7EC8E3'), rgb('#3f86a6')), 'green': (rgb('#d6ffd6'), rgb('#80FF80'), rgb('#3fa84a')),
         'red': (rgb('#ffd0c8'), rgb('#FF8080'), rgb('#b04444')), 'paper': (rgb('#fdf3d6'), rgb('#e3c48c'), rgb('#9a7040'))}
SYMBOLS = {
    'bell': ('brass', ['.....+.....', '....+#-....', '...+##-....', '...+###-...', '..+####-...', '..+####--..', '..+####--..', '.+#####--..', '+########--', '-----------', '....+#-....']),
    'echo': ('brass', ['+....+....-', '.+..+#-..-.', '.+..+#-..-.', '+..+###-..-', '+..+###-..-', '+..+###-..-', '+.+####--.-', '+.-------.-', '.+..+#-..-.', '.+.......-.', '+.........-']),
    'chimes': ('steel', ['###########', '-----------', '.+...+...+.', '.#-..#-..#-', '.#-..#-..#-', '.#-..#-..#-', '.#-..#-..#-', '.#-..#-....', '.#-..#-....', '.#-........', '.--........']),
    'amethyst': ('violet', ['.....+.....', '....+#-....', '....+#-....', '.+..+#-....', '+#-.+##-.+.', '+#-.+##-+#-', '+#-+###-+#-', '.+#+###-#-.', '.+#####-#-.', '..+####--..', '...-----...']),
    'raven': ('dark', ['...........', '.++........', '+###.......', '#####-.....', '..####+++..', '..+######+.', '..+#######+', '...#####---', '....###-...', '....-.-....', '...--.--...']),
    'bats': ('dark', ['...........', '.....+.+...', '++...+#+..+', '+#+..###.+#', '+##++###+##', '+##########', '+#-##.#.##-', '+-.-####.--', '-...-##-..-', '.....-.....', '...........']),
    'thunder': ('brass', ['.....+++#..', '....+##-...', '...+##-....', '..+##-.....', '.+#####-...', '.----##-...', '....+#-....', '....+#-....', '...+#-.....', '...+-......', '...-.......']),
    'horn': ('paper', ['.........+-', '........+#-', '.++....+##-', '+##-..+###-', '+#######.#-', '+#######.#-', '.-######.#-', '..--..+###-', '.......-##-', '........-#-', '.........--']),
    'note': ('blue', ['....++++++.', '....+####-.', '....+----#.', '....+-...#-', '....+-...#-', '....+-...#-', '.++.+-.++#-', '+##++-+###-', '+###--+###-', '.---...---.', '...........']),
    'quill': ('paper', ['.........++', '.......++#-', '.....++##-.', '....+#+#-..', '...+#+##-..', '...+#+#-...', '..+#+#-....', '..+##-.....', '.+--.......', '.-.........', '-..........']),
    'plus': ('blue', ['...........', '....++-....', '....+#-....', '....+#-....', '.++++#+++-.', '.+#######-.', '.----#----.', '....+#-....', '....+#-....', '....---....', '...........']),
    'check': ('green', ['...........', '.........+.', '........+#-', '.......+#-.', '+.....+#-..', '#+...+#-...', '-#+.+#-....', '.-#+#-.....', '..-#-......', '...-.......', '...........']),
    'eye': ('blue', ['...........', '....+++....', '..++###++..', '.+#.....#+.', '+#..+#-..#-', '+#..#--..#-', '.-#.....#-.', '..--###--..', '....---....', '...........', '...........']),
    'none': ('red', ['...........', '.++.....++.', '.+#+...+#-.', '..+#+.+#-..', '...+#+#-...', '....+#-....', '...+#-#-...', '..+#-.-#-..', '.+#-...-#-.', '.--.....--.', '...........']),
    'back': ('red', ['...........', '....+-.....', '...+#-.....', '..+##+++++.', '.+########-', '.-########-', '..-##------', '...-#-.....', '....--.....', '...........', '...........']),
}


def rect(im, x, y, w, h, c):
    im.paste(c, (x, y, x + w, y + h))


def symbol(name):
    kind, rows = SYMBOLS[name]
    tones = dict(zip('+#-', RAMPS[kind]))
    im = Image.new('RGBA', (13, 13))
    solid = {(x + 1, y + 1): tones[c] for y, row in enumerate(rows) for x, c in enumerate(row) if c in tones}
    for x, y in solid:
        for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + i, y + j) not in solid:
                im.putpixel((x + i, y + j), INK[0])
    for p, c in solid.items():
        im.putpixel(p, c)
    return im


def wall(h):
    im = Image.new('RGBA', (W, h), WALL)
    for y in range(h):
        for x in range(W):
            column, mx = divmod(x - (W // 2 - 6) + 24 * 20, 12)
            row, my = divmod(y + (14 if column % 2 else 0), 28)
            if my < 14 and DAMASK[my][mx] == '#':
                im.putpixel((x, y), MOTIF)
    for x, c in enumerate((BRASS[0], BRASS[4], BRASS[2], BRASS[0], INK[2])):
        rect(im, x, 0, 1, h, c)
    for x, c in enumerate((BRASS[0], BRASS[2], BRASS[3], BRASS[0], INK[2])):
        rect(im, W - 1 - x, 0, 1, h, c)
    return im


def top():
    im = wall(TILE)
    rect(im, 4, 4, W - 8, BAND - 4, INK[3])
    for y, c in enumerate((BRASS[0], BRASS[5], BRASS[3], BRASS[0])):
        rect(im, 1 if y in (1, 2) else 0, y, W - (2 if y in (1, 2) else 0), 1, c)
    for y, c in enumerate((BRASS[0], BRASS[3], BRASS[0], INK[2])):
        rect(im, 4, BAND + y - 1, W - 8, 1, c)
    for x in (0, W - 1):
        im.putpixel((x, 0), (0, 0, 0, 0))
    plate(im, W // 2 - 77, 7, 154, 19)
    for side in (-1, 1):
        for i, c in ((0, BRASS[3]), (1, BRASS[1])):
            for d in range(82, 118):
                im.putpixel((W // 2 + side * d, 16 + i), c)
        x = W // 2 + side * 119
        for d in range(4):
            for y in range(16 - 3 + d, 17 + 4 - d):
                im.putpixel((x + side * d, y), BRASS[5] if y < 16 else BRASS[3])
    return im


def plate(im, x, y, w, h):
    rect(im, x + 1, y, w - 2, h, BRASS[0])
    rect(im, x, y + 1, w, h - 2, BRASS[0])
    rect(im, x + 1, y + 1, w - 2, h - 2, BRASS[2])
    rect(im, x + 1, y + 1, w - 3, h - 3, BRASS[4])
    rect(im, x + 2, y + 2, w - 4, h - 4, BRASS[0])
    rect(im, x + 3, y + 3, w - 6, h - 6, INK[4])
    for rx in (x + 5, x + w - 7):
        rect(im, rx, y + h // 2 - 1, 2, 2, BRASS[4])
        im.putpixel((rx, y + h // 2 - 1), BRASS[5])


def foot():
    """20 high, over the last button; transparent above the strip except where the button must disappear."""
    im = Image.new('RGBA', (W, 20))
    rect(im, 4, 7, W - 8, 10, INK[3])
    for y, c in enumerate((BRASS[0], BRASS[3], BRASS[0])):
        rect(im, 4, 7 + y, W - 8, 1, c)
    for y, c in enumerate((BRASS[0], BRASS[4], BRASS[2], BRASS[0])):
        rect(im, 1 if y in (1, 2) else 0, 16 + y, W - (2 if y in (1, 2) else 0), 1, c)
    for x, c in enumerate((BRASS[0], BRASS[4], BRASS[2], BRASS[0])):
        rect(im, x, 7, 1, 10, c)
    for x, c in enumerate((BRASS[0], BRASS[2], BRASS[3], BRASS[0])):
        rect(im, W - 1 - x, 7, 1, 10, c)
    rect(im, W // 2 - 4, 0, 8, 7, WALL)
    plate(im, W // 2 - 17, 3, 34, 14)
    for d in range(4):
        for x in {W // 2 - 1 - d, W // 2 + d}:
            rect(im, x, 7 + d, 1, 6 - 2 * d, BRASS[5] if x < W // 2 else BRASS[3])
    return im


class Dialog:
    """The client's own layout: a column of centred elements 10 apart, 33 from the top, clipped to its content."""

    def __init__(self, view):
        self.view, self.y, self.parts = view, 0, []

    def text(self, *lines):
        self.parts.append(('text', self.y, lines))
        self.y += 9 * len(lines) + 8 + 10

    def field(self, label, value, lit=False):
        self.parts.append(('field', self.y, label, value, lit))
        self.y += 33 + 10

    def buttons(self, labels, columns, width, hover=None):
        assert len(labels) % columns == 0, 'the foot needs a row of its own'
        for i in range(0, len(labels), columns):
            self.parts.append(('row', self.y, labels[i:i + columns], width, hover))
            self.y += 22
        self.y += 20

    def draw(self):
        height = min(self.y, 270 - 33 - 5)
        top_y = min(63, 270 - 5 - height)
        body = Image.new('RGBA', (W, self.y))
        for n, tile in enumerate((top(), wall(TILE), wall(TILE))):
            body.paste(tile, (0, n * TILE))
        for part in self.parts:
            getattr(self, 'draw_' + part[0])(body, *part[1:])
        body.alpha_composite(foot(), (0, self.y - 20))
        self.view.alpha_composite(body.crop((0, 0, W, height)), (70, top_y))
        if self.y > height:
            rect(self.view, 70 + W - 6, top_y, 6, height, INK[0])
            rect(self.view, 70 + W - 6, top_y, 5, height * height // self.y, GRAY)
        self.view.alpha_composite(jar_image('assets/minecraft/textures/gui/sprites/dialog/warning_button.png'), (235, 6))
        print('content', self.y, 'of', 232)

    def draw_text(self, im, y, lines):
        for n, line in enumerate(lines):
            write(im, W // 2, y + 4 + 9 * n, line)

    def draw_field(self, im, y, label, value, lit):
        font().draw(im, 10, y, label, WHITE, shadow=rgb('#3f3f3f'))
        im.alpha_composite(nine(widget('text_field_highlighted' if lit else 'text_field'), 320, 20), (10, y + 13))
        font().draw(im, 14, y + 19, value, rgb('#e0e0e0'), shadow=rgb('#383838'))

    def draw_row(self, im, y, row, width, hover):
        x = W // 2 - (len(row) * width + 2 * (len(row) - 1)) // 2
        for icon, label, colour in row:
            im.alpha_composite(nine(widget('button_highlighted' if label == hover else 'button'), width, 20), (x, y))
            write(im, x + width // 2, y + 6, [(icon, None), (label, colour)])
            x += width + 2


def widget(name):
    return Image.open(os.path.join(RESOURCES, f'minecraft/textures/gui/sprites/widget/{name}.png')).convert('RGBA')


def nine(im, w, h):
    out = Image.new('RGBA', (w, h))
    for x in range(w):
        sx = x if x < 4 else im.width - (w - x) if x >= w - 4 else 4 + (x - 4) % (im.width - 8)
        out.paste(im.crop((sx, 0, sx + 1, 20)), (x, 0))
    return out


def write(im, middle, y, parts):
    width = sum(18 if colour is None else font().width(text) for text, colour in parts)
    x = middle - width // 2
    for text, colour in parts:
        if colour is None:
            im.alpha_composite(symbol(text), (x, y - 3))
            x += 18
            continue
        for c, ch in zip(colour if isinstance(colour, list) else [colour] * len(text), text):
            font().draw(im, x, y, ch, c, shadow=tuple(v // 4 for v in c[:3]) + (255,))
            x += font().width(ch)


def fade(text, a, b):
    n = max(1, len(text) - 1)
    return text, [tuple(int(p + (q - p) * i / n) for p, q in zip(a[:3], b[:3])) + (255,) for i in range(len(text))]


def rainbow(text):
    import colorsys
    return text, [tuple(int(v * 255) for v in colorsys.hsv_to_rgb(i / len(text), 1, 1)) + (255,) for i in range(len(text))]


def install():
    """Every picture's advance is its width + 1, the spaces take that back."""
    folder = os.path.join(RESOURCES, 'mysterria/textures/font/joinmessage')
    os.makedirs(folder, exist_ok=True)
    half = W // 2
    spaces = {'\ue100': -half, '\ue101': -1, '\ue102': -2 * half - 1, '\ue103': -half - 1, '\ue104': 300}
    providers = [{'type': 'space', 'advances': spaces}]
    board = wall(TILE)
    pictures = {'top': (top(), [('\ue000\ue001', 11)]), 'wall': (board, [('\ue002\ue003', 11 - TILE), ('\ue004\ue005', 11 - 2 * TILE)]),
                'foot': (foot(), [('\ue006\ue007', 13)])}
    for name, (im, uses) in pictures.items():
        for side, x in (('left', 0), ('right', half)):
            im.crop((x, 0, x + half, im.height)).save(os.path.join(folder, f'{name}_{side}.png'))
        for chars, ascent in uses:
            providers += [{'type': 'bitmap', 'file': f'mysterria:font/joinmessage/{name}_{side}.png', 'height': im.height, 'ascent': ascent, 'chars': [c]}
                          for side, c in zip(('left', 'right'), chars)]
    sheet = Image.new('RGBA', (13 * len(SYMBOLS), 13))
    for i, name in enumerate(SYMBOLS):
        sheet.paste(symbol(name), (13 * i, 0))
    sheet.save(os.path.join(folder, 'symbols.png'))
    providers.append({'type': 'bitmap', 'file': 'mysterria:font/joinmessage/symbols.png', 'height': 13, 'ascent': 10,
                      'chars': [''.join(chr(0xe010 + i) for i in range(len(SYMBOLS)))]})
    with open(os.path.join(RESOURCES, 'mysterria/font/joinmessage.json'), 'w', encoding='ascii', newline='\n') as f:
        json.dump({'providers': providers}, f, indent=1)
    print({name: f'{0xe010 + i:x}' for i, name in enumerate(SYMBOLS)})


def main():
    if '--install' in sys.argv:
        sys.argv.remove('--install')
        install()
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    back = Image.new('RGBA', (480, 270), rgb('#3b4a3a'))
    if len(sys.argv) > 2:
        back = Image.open(sys.argv[2]).convert('RGBA').resize((480, 270)).filter(ImageFilter.GaussianBlur(5))
    back = Image.blend(back, Image.new('RGBA', (480, 270), (0, 0, 0, 255)), .45)
    aqua, name = rgb('#55ffff'), 'ikeepcalm'
    usual = [('Quit: ', GRAY), ("the server's usual line", GRAY)]
    fog = [('Join: ', GRAY), fade('The fog parts for ' + name, rgb('#FFCF72'), rgb('#FF5555'))]
    title = lambda text: ([], [(text, CREAM)], [], [])

    d = Dialog(back.copy())
    d.text(*title('Join and quit messages'), [('1  ', BRASS[4]), ('Join: ', GRAY), (name, aqua), (' has arrived!', GRAY)],
           [('Quit: ', GRAY), (name, aqua), (' has left.', GRAY)], [('2  ', BRASS[4])] + fog, usual, [],
           [('Join sound: ', WHITE), ('Church bell', VALUE)], [('Saving uses one Custom Message Token.', YELLOW)])
    d.buttons([('quill', 'Change pair 1', WHITE), ('quill', 'Change pair 2', WHITE), ('plus', 'Write pair 3', WHITE),
               ('bell', 'Choose a join sound', WHITE), ('check', 'Save', YES), ('none', 'Close', NO)], 2, 150, hover='Choose a join sound')
    d.draw()
    d.view.resize((1440, 810), Image.NEAREST).save(os.path.join(out, '1_main.png'))

    w = Dialog(back.copy())
    w.text(*title('Pair 2'), [(c + ' ', rgb(h)) for c, h in (('&c', '#FF5555'), ('&6', '#FFAA00'), ('&e', '#FFFF55'), ('&a', '#55FF55'), ('&b', '#55FFFF'),
                                                            ('&9', '#5555FF'), ('&d', '#FF55FF'), ('&7', '#AAAAAA'), ('&f', '#FFFFFF'))] + [(' before the text to colour', GRAY)],
           [('&l bold  &o italic  &n underlined  ', WHITE), ('&#FF8AD8 any colour', rgb('#FF8AD8'))],
           [('<gradient:#FFCF72:#FF5555>', GRAY), fade('text', rgb('#FFCF72'), rgb('#FF5555')), ('   <rainbow>', GRAY), rainbow('text')], [], fog)
    w.field('Join message, %player% becomes your name', '<gradient:#FFCF72:#FF5555>The fog parts for %player%', lit=True)
    w.field("Quit message, empty keeps the server's usual line", '')
    w.buttons([('eye', 'Preview', WHITE), ('check', 'Done', YES), ('back', 'Back', NO)], 3, 104)
    w.draw()
    w.view.resize((1440, 810), Image.NEAREST).save(os.path.join(out, '2_write.png'))

    s = Dialog(back.copy())
    s.text(*title('Join sound'), [('Press a sound to hear it. Only you hear it now.', WHITE)], [('Everyone hears it when you join, once in 10 minutes at most.', GRAY)])
    s.buttons([('bell', 'Church bell', WHITE), ('echo', 'Echo of a bell', WHITE), ('chimes', 'Glass chimes', WHITE), ('amethyst', 'Amethyst', WHITE),
               ('check', 'Raven wings', YES), ('bats', 'Bat wings', WHITE), ('thunder', 'Distant thunder', WHITE), ('horn', 'Distant horn', WHITE),
               ('none', 'No sound', WHITE), ('note', 'Hear it again', WHITE), ('check', 'Use this choice', YES), ('back', 'Back', NO)], 2, 150, hover='Glass chimes')
    s.draw()
    s.view.resize((1440, 810), Image.NEAREST).save(os.path.join(out, '3_sound.png'))


if __name__ == '__main__':
    main()
