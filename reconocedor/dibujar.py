"""
Dibuja moléculas como lo haría una persona en papel y apunta dónde queda cada átomo y cada enlace.

Hay dos formas de escribirlas, las dos que se usan en clase:
  - esqueleto: la cadena en zigzag, con letras solo donde hacen falta
  - semidesarrollada: CH3-CH2-CHOH-CH3, con o sin rayas entre los grupos

Un nodo es (x, y, clase). CO, CHO y COOH escritos seguidos son un solo nodo colocado en su C.
Los enlaces entre letras pegadas (O y CH3 en OCH3) también se apuntan, aunque no tengan raya.
"""
import glob
import math
import random
from functools import lru_cache

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from rdkit import Chem
from rdkit.Chem import AllChem

from moleculas import molecula

LADO = 256
CLASES = ["C", "O", "N", "F", "Cl", "Br", "I", "H", "CO", "CHO", "COOH"]
CIRCULO = 4   # orden de los enlaces de un benceno dibujado con el círculo dentro
FUENTES_MALAS = ("CabinSketch", "LondrinaSketch", "LeagueScript", "Ole-", "DawningofaNewDay")


class Dibujo:
    def __init__(self):
        self.nodos, self.enlaces, self.lineas, self.letras, self.circulos = [], [], [], [], []


# --- letras -------------------------------------------------------------------------------------------------

@lru_cache(None)
def fuentes(carpeta):
    todas = sorted(glob.glob(carpeta + "/*/*.ttf"))
    return [f for f in todas if not any(m in f for m in FUENTES_MALAS)]


@lru_cache(4000)
def _glifo(ruta, letra):
    fuente = ImageFont.truetype(ruta, 64)
    im = Image.new("L", (120, 120), 0)
    ImageDraw.Draw(im).text((28, 14), letra, font=fuente, fill=255)
    a = np.asarray(im)
    ys, xs = np.where(a > 40)
    if len(ys) == 0:
        return None
    return a[ys.min():ys.max() + 1, xs.min():xs.max() + 1].copy()


@lru_cache(None)
def _alto_mayuscula(ruta):
    g = _glifo(ruta, "H")
    return g.shape[0] if g is not None else 46


def _trozos(texto):
    """'NH2' -> [('N', False), ('H', False), ('2', True)]: letra y si es subíndice."""
    return [(c, c.isdigit()) for c in texto]


class Letra:
    """Cómo escribe una persona: su fuente, su tamaño y lo que se le va la mano."""

    def __init__(self, carpeta, alto):
        self.ruta = random.choice(fuentes(carpeta))
        self.alto = alto
        self.baile = random.uniform(0, 0.09)
        self.hueco = random.uniform(0.06, 0.28)
        self.sub = random.uniform(0.5, 0.85)
        self.ancho = random.uniform(0.85, 1.2)

    def medir(self, texto):
        """[(letra, x, y, ancho, alto)] con el origen a la izquierda y a media altura, y el ancho total."""
        x, fuera = 0.0, []
        for c, sub in _trozos(texto):
            g = _glifo(self.ruta, c)
            if g is None:
                continue
            k = self.alto / _alto_mayuscula(self.ruta) * (self.sub if sub else 1) * random.uniform(0.92, 1.08)
            w, h = g.shape[1] * k * self.ancho, g.shape[0] * k
            abajo = self.alto / 2 + (self.alto * random.uniform(0.05, 0.4) if sub else 0)
            y = abajo - h + random.gauss(0, self.baile) * self.alto
            fuera.append((c, x, y, w, h))
            x += w + self.hueco * self.alto
        return fuera, max(0.0, x - self.hueco * self.alto)


def _estampar(tinta, ruta, c, x, y, w, h, grosor, giro):
    g = _glifo(ruta, c)
    k = math.radians(giro)
    sx, sy = w / g.shape[1], h / g.shape[0]
    cx, cy = g.shape[1] / 2, g.shape[0] / 2
    M = np.array([[sx * math.cos(k), -sy * math.sin(k), 0], [sx * math.sin(k), sy * math.cos(k), 0]], np.float32)
    M[:, 2] = [x + w / 2 - M[0, 0] * cx - M[0, 1] * cy, y + h / 2 - M[1, 0] * cx - M[1, 1] * cy]
    if min(sx, sy) < 0.5:
        g = cv2.GaussianBlur(g, (0, 0), 0.35 / max(0.1, min(sx, sy)))
    capa = cv2.warpAffine(g, M, (tinta.shape[1], tinta.shape[0]), flags=cv2.INTER_LINEAR)
    capa = cv2.convertScaleAbs(capa, alpha=1.5)
    if grosor >= 2.6:
        capa = cv2.dilate(capa, np.ones((2, 2), np.uint8))
    np.maximum(tinta, capa, out=tinta)


# --- colocación ---------------------------------------------------------------------------------------------

def _texto_atomo(simbolo, h, al_reves):
    if h == 0:
        return simbolo, 0
    hs = "H" + (str(h) if h > 1 else "")
    return (hs + simbolo, len(hs)) if al_reves else (simbolo + hs, 0)


def _escribir(d, letra, texto, indice, x, y):
    """Escribe texto con el centro de su letra número indice en (x, y). Devuelve el rectángulo que ocupa."""
    cajas, _ = letra.medir(texto)
    if indice >= len(cajas):
        raise ValueError("letra que falta en la fuente")
    _, cx, _, cw, _ = cajas[indice]
    dx = x - (cx + cw / 2)
    for c, lx, ly, w, h in cajas:
        d.letras.append((letra.ruta, c, lx + dx, ly + y, w, h))
    a = min(c[1] for c in cajas) + dx
    b = max(c[1] + c[3] for c in cajas) + dx
    return (a, y - letra.alto / 2, b, y + letra.alto / 2), [c[1] + c[3] / 2 + dx for c in cajas]


def _salida(p, q, caja, aire):
    """Dónde empieza la raya que va de p a q si p tiene letras que ocupan caja."""
    if caja is None:
        return p
    x0, y0, x1, y1 = caja[0] - aire, caja[1] - aire, caja[2] + aire, caja[3] + aire
    dx, dy = q[0] - p[0], q[1] - p[1]
    t = 1.0
    if dx > 1e-6: t = min(t, (x1 - p[0]) / dx)
    if dx < -1e-6: t = min(t, (x0 - p[0]) / dx)
    if dy > 1e-6: t = min(t, (y1 - p[1]) / dy)
    if dy < -1e-6: t = min(t, (y0 - p[1]) / dy)
    t = max(0.0, t)
    return p[0] + dx * t, p[1] + dy * t


def _chocan(a, b, margen=1.0):
    return a[0] < b[2] + margen and b[0] < a[2] + margen and a[1] < b[3] + margen and b[1] < a[3] + margen


def _rayas(d, p, q, orden, lado, separacion, centrado):
    """Las rayas de un enlace. lado: hacia dónde cae la segunda (el interior del anillo)."""
    dx, dy = q[0] - p[0], q[1] - p[1]
    largo = math.hypot(dx, dy) or 1
    nx, ny = -dy / largo * separacion * lado, dx / largo * separacion * lado

    def paralela(k, encoger):
        e = encoger * random.uniform(0.6, 1.4)
        f = encoger * random.uniform(0.6, 1.4)
        d.lineas.append(((p[0] + nx * k + dx * e, p[1] + ny * k + dy * e),
                         (q[0] + nx * k - dx * f, q[1] + ny * k - dy * f)))

    if orden == 1 or orden == CIRCULO:
        paralela(0, 0)
    elif orden == 2 and centrado:
        paralela(0.5, 0), paralela(-0.5, 0)
    elif orden == 2:
        paralela(0, 0), paralela(1, random.choice([0.0, 0.08, 0.15, 0.25]))
    else:
        # Las de fuera, cortas o tan largas como la del medio; a veces ninguna toca el resto de la molécula
        e = random.choice([0.0, 0.05, 0.12, 0.25, 0.33])
        paralela(0, random.choice([0, 0, 0, 0.08])), paralela(1, e), paralela(-1, e)


def esqueleto(mol, carpeta):
    """En zigzag, a partir de las coordenadas de RDKit. Unidad: la longitud de un enlace."""
    d = Dibujo()
    n = mol.GetNumAtoms()
    con_h = random.random() < 0.06 and n <= 4
    if con_h:
        mol = Chem.AddHs(mol)
        n = mol.GetNumAtoms()
    AllChem.Compute2DCoords(mol)
    xy = mol.GetConformer().GetPositions()[:, :2] / 1.5
    giro = math.radians(random.choice([0, 0, 0, 30, 90, random.uniform(0, 360)]) + random.gauss(0, 5))
    xy = xy @ np.array([[math.cos(giro), -math.sin(giro)], [math.sin(giro), math.cos(giro)]])
    xy *= [random.choice([-1, 1]) * random.uniform(0.85, 1.15), random.choice([-1, 1])]
    xy += np.random.normal(0, random.uniform(0, 0.09), xy.shape)
    letra = Letra(carpeta, random.uniform(0.26, 0.62))
    todo_c = random.random() < (0.12 if not con_h else 1)
    metilos = random.random() < 0.3
    juntar = random.random() < 0.7

    # Grupos que se escriben de un tirón: COOH, CHO, OCH3...
    absorbidos, etiqueta, cosidos = set(), {}, {}
    atomos = [mol.GetAtomWithIdx(i) for i in range(n)]
    if juntar and not con_h:
        for a in atomos:
            i = a.GetIdx()
            fuera = [v for v in a.GetNeighbors()]
            if a.GetSymbol() == "C" and len(fuera) in (2, 3) and a.GetDegree() - 1 <= 2:
                dobles = [v for v in fuera if v.GetSymbol() == "O" and v.GetDegree() == 1
                          and mol.GetBondBetweenAtoms(i, v.GetIdx()).GetBondTypeAsDouble() == 2]
                oh = [v for v in fuera if v.GetSymbol() == "O" and v.GetDegree() == 1 and v not in dobles
                      and mol.GetBondBetweenAtoms(i, v.GetIdx()).GetBondTypeAsDouble() == 1]
                if len(dobles) == 1 and len(oh) == 1 and len(fuera) == 3 and random.random() < 0.8:
                    etiqueta[i] = "COOH"
                    absorbidos |= {dobles[0].GetIdx(), oh[0].GetIdx()}
                elif len(dobles) == 1 and len(fuera) == 2 and random.random() < 0.8:
                    etiqueta[i] = "CHO"
                    absorbidos.add(dobles[0].GetIdx())
            if a.GetSymbol() == "C" and a.GetDegree() == 1:
                v = a.GetNeighbors()[0]
                if v.GetSymbol() in "ON" and v.GetDegree() == 2 and random.random() < 0.5 and v.GetIdx() not in cosidos.values() \
                        and v.GetIdx() not in cosidos and mol.GetBondBetweenAtoms(i, v.GetIdx()).GetBondTypeAsDouble() == 1:
                    cosidos[i] = v.GetIdx()   # el metilo i va pegado a su O o N

    indice, cajas = {}, {}
    # Al ser un anillo de seis con tres dobles puede llevar el círculo
    circulo = None
    for anillo in mol.GetRingInfo().AtomRings():
        ordenes = [int(mol.GetBondBetweenAtoms(anillo[k], anillo[k - 1]).GetBondTypeAsDouble()) for k in range(len(anillo))]
        if len(anillo) == 6 and sorted(ordenes) == [1, 1, 1, 2, 2, 2] and random.random() < 0.35:
            circulo = set(anillo)
            c = xy[list(anillo)].mean(0)
            d.circulos.append((c[0], c[1], random.uniform(0.42, 0.62)))
    for a in atomos:
        i = a.GetIdx()
        if i in absorbidos or i in cosidos:
            continue
        s, h, (x, y) = a.GetSymbol(), a.GetTotalNumHs(), xy[i]
        vecinos = [v.GetIdx() for v in a.GetNeighbors() if v.GetIdx() not in absorbidos and v.GetIdx() not in cosidos]
        al_reves = bool(vecinos) and np.mean([xy[v][0] for v in vecinos]) > x + 0.15
        metilo = next((c for c, o in cosidos.items() if o == i), None)
        clase, caja, xs = s, None, None
        if i in etiqueta:
            clase = etiqueta[i]
            t, k = {"COOH": ("HOOC", 3), "CHO": ("OHC", 2)}[clase] if al_reves else (clase, 0)
            caja, _ = _escribir(d, letra, t, k, x, y)
        elif metilo is not None:
            cadena, k = _texto_atomo(s, h, False)
            t = ("H3C" + cadena if random.random() < 0.6 else "CH3" + cadena) if al_reves else cadena + "CH3"
            pos_s = 3 if al_reves else 0
            pos_c = t.index("C") if al_reves else len(cadena)
            caja, xs = _escribir(d, letra, t, pos_s, x, y)
            indice[metilo] = len(d.nodos)
            d.nodos.append((xs[pos_c], y, "C"))
        elif s != "C" or todo_c or (metilos and a.GetDegree() == 1) or n == 1:
            t, k = _texto_atomo(s, h, al_reves)
            if s == "N" and h == 1 and random.random() < 0.45:   # la H encima o debajo de la N
                caja, _ = _escribir(d, letra, "N", 0, x, y)
                libre = -1 if np.mean([xy[v][1] for v in vecinos] or [y]) > y else 1
                _escribir(d, letra, "H", 0, x, y + libre * letra.alto * 1.15)
            else:
                caja, _ = _escribir(d, letra, t, k, x, y)
        cajas[i] = caja
        indice[i] = len(d.nodos)
        d.nodos.append((x, y, clase))
    ocupadas = [c for c in cajas.values() if c]
    for k, a in enumerate(ocupadas):
        if any(_chocan(a, b, 0.02) for b in ocupadas[:k]):
            raise ValueError("letras encimadas")
    for i, a in cajas.items():
        if a and any(j != i and _chocan(a, (*xy[j], *xy[j]), 0.1) for j in cajas):
            raise ValueError("letras encima de un vértice")
    separacion, centrado = random.uniform(0.09, 0.27), random.random() < 0.4
    for b in mol.GetBonds():
        i, j = b.GetBeginAtomIdx(), b.GetEndAtomIdx()
        if i in absorbidos or j in absorbidos:
            continue
        orden = int(b.GetBondTypeAsDouble())
        if circulo and i in circulo and j in circulo:
            orden = CIRCULO
        d.enlaces.append((indice[i], indice[j], orden))
        if i in cosidos or j in cosidos:
            continue
        p, q = tuple(xy[i]), tuple(xy[j])
        aire = random.uniform(0.03, 0.14)
        p2, q2 = _salida(p, q, cajas[i], aire), _salida(q, p, cajas[j], aire)
        if (q2[0] - p2[0]) * (q[0] - p[0]) + (q2[1] - p2[1]) * (q[1] - p[1]) <= 0.12:
            raise ValueError("no cabe la raya")
        lado = random.choice([-1, 1])
        en_anillo = [r for r in mol.GetRingInfo().AtomRings() if i in r and j in r]
        if en_anillo:
            c = xy[list(en_anillo[0])].mean(0)
            lado = 1 if (q[0] - p[0]) * (c[1] - p[1]) - (q[1] - p[1]) * (c[0] - p[0]) > 0 else -1
        _rayas(d, p2, q2, orden, lado, separacion, centrado and not en_anillo)
    return d


def _cadena_principal(mol):
    dist = Chem.GetDistanceMatrix(mol)
    cs = [a.GetIdx() for a in mol.GetAtoms() if a.GetSymbol() in "CNO"]
    mejores = sorted(((dist[i][j], random.random(), i, j) for i in cs for j in cs), reverse=True)
    _, _, i, j = mejores[0]
    return [i] if i == j else list(Chem.GetShortestPath(mol, i, j))


def semidesarrollada(mol, carpeta):
    """CH3-CH2-CHOH-CH3. La cadena en horizontal y las ramas encima, debajo o seguidas. Unidad: la altura de letra."""
    d = Dibujo()
    letra = Letra(carpeta, 1.0)
    cadena = _cadena_principal(mol)
    en_cadena = set(cadena)
    p_raya = random.choice([0.0, 1.0, 1.0, 1.0, 0.6])
    p_seguido = random.choice([0.0, 0.3, 0.8])
    largo = random.uniform(0.7, 1.8)
    alto_rama = random.uniform(1.9, 2.8)
    ocupadas, x, anterior, orden_previo = [], 0.0, None, 1
    separacion = random.uniform(0.22, 0.4)

    def orden(i, j):
        return int(mol.GetBondBetweenAtoms(i, j).GetBondTypeAsDouble())

    def nodo(x, y, clase):
        d.nodos.append((x, y, clase))
        return len(d.nodos) - 1

    def ocupar(caja):
        if any(_chocan(caja, o, 0.12) for o in ocupadas):
            raise ValueError("letras encimadas")
        ocupadas.append(caja)

    for k, i in enumerate(cadena):
        a = mol.GetAtomWithIdx(i)
        s, h = a.GetSymbol(), a.GetTotalNumHs()
        ramas = [v.GetIdx() for v in a.GetNeighbors() if v.GetIdx() not in en_cadena]
        clase, texto, primero = s, None, 0
        dobles = [r for r in ramas if mol.GetAtomWithIdx(r).GetSymbol() == "O" and orden(i, r) == 2]
        ohs = [r for r in ramas if mol.GetAtomWithIdx(r).GetSymbol() == "O" and orden(i, r) == 1
               and mol.GetAtomWithIdx(r).GetDegree() == 1]
        extremo = k in (0, len(cadena) - 1)
        izquierda = k == 0 and len(cadena) > 1
        seguido = random.random() < max(p_seguido, 0.5)
        if s == "C" and dobles and ohs and extremo and seguido:
            clase, texto, primero = ("COOH", "HOOC", 3) if izquierda else ("COOH", "COOH", 0)
            ramas = [r for r in ramas if r not in (dobles[0], ohs[0])]
        elif s == "C" and dobles and h == 1 and extremo and seguido:
            clase, texto, primero = ("CHO", "OHC", 2) if izquierda else ("CHO", "CHO", 0)
            ramas.remove(dobles[0])
        elif s == "C" and dobles and h == 0 and seguido:
            clase, texto = "CO", "CO"
            ramas.remove(dobles[0])
        else:
            texto, primero = _texto_atomo(s, h, izquierda and random.random() < 0.4)
        # Ramas escritas a continuación: CHOH, CH(CH3), CHCl
        pegadas = []
        if clase in ("C", "CO", "N") and not (izquierda and primero):
            for r in list(ramas):
                v = mol.GetAtomWithIdx(r)
                if v.GetDegree() == 1 and orden(i, r) == 1 and random.random() < p_seguido:
                    t, _ = _texto_atomo(v.GetSymbol(), v.GetTotalNumHs(), False)
                    par = v.GetSymbol() == "C" or random.random() < 0.4
                    pegadas.append((r, len(texto) + par, v.GetSymbol()))
                    texto += "(" + t + ")" if par else t
                    ramas.remove(r)
                    if len(pegadas) == 2:
                        break
        raya = anterior is not None and (orden_previo > 1 or random.random() < p_raya or clase == "H")
        if anterior is not None:
            x += largo * random.uniform(0.8, 1.25) + 0.3 if raya else letra.hueco
        cajas, ancho = letra.medir(texto)
        if primero >= len(cajas):
            raise ValueError("falta una letra")
        ax = x + cajas[primero][1] + cajas[primero][3] / 2
        y = random.gauss(0, 0.07)
        for c, lx, ly, w, hh in cajas:
            d.letras.append((letra.ruta, c, x + lx, y + ly, w, hh))
        caja = (x, y - 0.5, x + ancho, y + 0.5)
        ocupar(caja) if raya or anterior is None else ocupadas.append(caja)
        yo = nodo(ax, y, clase)
        for r, pos, clase_r in pegadas:
            c = cajas[pos]
            d.enlaces.append((yo, nodo(x + c[1] + c[3] / 2, y, clase_r), 1))
        if anterior is not None:
            d.enlaces.append((anterior[0], yo, orden_previo))
            if raya:
                _rayas(d, (anterior[1] + 0.12, anterior[2]), (x - 0.12, y), orden_previo, 1, separacion, orden_previo == 2)
        lados = [-1, 1] if random.random() < 0.5 else [1, -1]
        if len(ramas) > 2:
            raise ValueError("demasiadas ramas")
        for lado, r in zip(lados, ramas):
            _rama(d, mol, letra, i, r, yo, ax, y, lado, alto_rama, separacion, nodo, ocupar, orden)
        anterior = (yo, x + ancho, y)
        x += ancho
        if k + 1 < len(cadena):
            orden_previo = orden(i, cadena[k + 1])
    return d


def _rama(d, mol, letra, padre, r, yo, ax, y, lado, alto, separacion, nodo, ocupar, orden):
    """Una rama vertical; si sigue, continúa en vertical."""
    while True:
        a = mol.GetAtomWithIdx(r)
        t, _ = _texto_atomo(a.GetSymbol(), a.GetTotalNumHs(), False)
        x2, y2 = ax + random.gauss(0, 0.12), y + lado * alto
        caja, _ = _escribir(d, letra, t, 0, x2, y2)
        ocupar(caja)
        hijo = nodo(x2, y2, a.GetSymbol())
        o = orden(padre, r)
        d.enlaces.append((yo, hijo, o))
        _rayas(d, (ax, y + lado * 0.68), (x2, y2 - lado * 0.68), o, 1, separacion, True)
        siguen = [v.GetIdx() for v in a.GetNeighbors() if v.GetIdx() != padre]
        if not siguen:
            return
        if len(siguen) > 1:
            raise ValueError("rama demasiado ramificada")
        padre, r, yo, ax, y = r, siguen[0], hijo, x2, y2


# --- tinta --------------------------------------------------------------------------------------------------

def _pulso(p, q, temblor):
    """Una raya con el pulso de una mano: curva suave y extremos que no caen justo en su sitio."""
    largo = math.hypot(q[0] - p[0], q[1] - p[1])
    n = max(3, int(largo / 6))
    t = np.linspace(0, 1, n)[:, None]
    pts = np.array(p) * (1 - t) + np.array(q) * t
    normal = np.array([-(q[1] - p[1]), q[0] - p[0]]) / (largo or 1)
    curva = random.gauss(0, temblor) * largo * np.sin(math.pi * t)
    onda = random.gauss(0, temblor * 0.5) * largo * np.sin(2 * math.pi * t + random.uniform(0, 6))
    pts = pts + normal * (curva + onda)
    pts[0] += np.random.normal(0, temblor * 0.8, 2) * largo
    pts[-1] += np.random.normal(0, temblor * 0.8, 2) * largo
    return pts


def _linea(tinta, pts, grosor):
    cv2.polylines(tinta, [np.round(pts * 16).astype(np.int32)], False, 255, max(1, int(round(grosor))), cv2.LINE_AA, 4)


def pintar(d):
    """Pasa el dibujo a píxeles. Devuelve la tinta (0-255) y los nodos en píxeles."""
    pts = [(n[0], n[1]) for n in d.nodos] + [p for l in d.lineas for p in l]
    for _, _, x, y, w, h in d.letras:
        pts += [(x, y), (x + w, y + h)]
    pts = np.array(pts)
    a, b = pts.min(0), pts.max(0)
    ocupa = LADO * random.choice([random.uniform(0.35, 0.95), random.uniform(0.7, 0.95)])
    escala = min(ocupa / max(b[0] - a[0], b[1] - a[1], 1e-3), 95)
    if d.letras:
        alto = np.median([l[5] for l in d.letras]) * escala
        if alto < 8:
            raise ValueError("letra ilegible")
        escala *= min(1, 55 / alto)
    cortos = [math.hypot(q[0] - p[0], q[1] - p[1]) * escala for p, q in d.lineas]
    if cortos and np.median(cortos) < (5 if d.letras else 12) or min(
            math.hypot(d.nodos[i][0] - d.nodos[j][0], d.nodos[i][1] - d.nodos[j][1]) * escala for i, j, _ in d.enlaces) < 9:
        raise ValueError("demasiado pequeño")
    hueco = LADO - (b - a) * escala
    origen = np.array([random.uniform(0.02, 0.98) * h for h in hueco]) - a * escala
    f = lambda p: np.array(p[:2]) * escala + origen
    tinta = np.zeros((LADO, LADO), np.uint8)
    grosor = random.choice([1, 1, 1.6, 2, 2, 3, 3, 4, 5])
    grosor = min(grosor, max(1, escala * (0.08 if d.lineas else 1)))
    temblor = random.uniform(0, 0.035)
    for p, q in d.lineas:
        _linea(tinta, _pulso(f(p), f(q), temblor), grosor)
    for x, y, r in d.circulos:
        c, ang = f((x, y)), np.linspace(0, 2 * math.pi + random.uniform(-0.3, 0.4), 40) + random.uniform(0, 6)
        rr = r * escala * (1 + random.gauss(0, 0.05) * np.sin(ang) + random.gauss(0, 0.05) * np.cos(2 * ang))
        _linea(tinta, np.stack([c[0] + rr * np.cos(ang), c[1] + rr * np.sin(ang) * random.uniform(0.85, 1.1)], 1), grosor)
    giro = random.gauss(0, 5)
    for ruta, c, x, y, w, h in d.letras:
        px = f((x, y))
        _estampar(tinta, ruta, c, px[0], px[1], w * escala, h * escala, grosor, giro + random.gauss(0, 4))
    return tinta, [(*f(n), n[2]) for n in d.nodos]


def ejemplo(carpeta_fuentes, mol=None):
    """(tinta, nodos en píxeles, enlaces) de una molécula al azar o de la que se pida."""
    fija = mol is not None
    for intento in range(200):
        try:
            lineal = random.random() < 0.42
            m = mol if fija else molecula(random.choice([5, 7, 9, 11, 13]), ciclos=not lineal)
            if lineal and m.GetRingInfo().NumRings() == 0:
                d = semidesarrollada(m, carpeta_fuentes)
            else:
                d = esqueleto(m, carpeta_fuentes)
            tinta, nodos = pintar(d)
            return tinta, nodos, d.enlaces
        except (ValueError, IndexError):
            continue
    raise RuntimeError("no se ha podido dibujar")
