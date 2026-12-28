"""De la salida de la red a una molécula. LectorMoleculas.java hace lo mismo en el servidor."""
import cv2
import numpy as np
from rdkit import Chem, RDLogger

from dibujar import CLASES, LADO
from papel import limpiar
from red import N, PASO

RDLogger.DisableLog("rdApp.*")


def _sigmoide(x):
    return 1 / (1 + np.exp(-x))


def _picos(mapa, minimo):
    alto, ancho = mapa.shape
    borde = np.pad(mapa, 1, constant_values=-1)
    vecinos = np.max([borde[1 + a:1 + a + alto, 1 + b:1 + b + ancho]
                      for a in (-1, 0, 1) for b in (-1, 0, 1) if (a, b) != (0, 0)], axis=0)
    return [(int(y), int(x)) for y, x in zip(*np.where((mapa >= minimo) & (mapa >= vecinos)))]


def grafo(salida, min_atomo=0.35, min_enlace=0.35):
    """salida: (23, 64, 64) -> atomos [(x, y, clase, seguridad)], enlaces [(i, j, orden, seguridad)]"""
    pa, pe = _sigmoide(salida[0]), _sigmoide(salida[1 + N + 2])
    atomos = []
    for y, x in sorted(_picos(pa, min_atomo), key=lambda p: -pa[p]):
        clase = int(salida[1:1 + N, y, x].argmax())
        px = (x + salida[1 + N, y, x]) * PASO
        py = (y + salida[2 + N, y, x]) * PASO
        if all((px - a[0]) ** 2 + (py - a[1]) ** 2 > 36 for a in atomos):
            atomos.append((float(px), float(py), clase, float(pa[y, x])))
    enlaces = {}
    if len(atomos) > 1:
        xy = np.array([a[:2] for a in atomos])
        k = 1 + N + 3
        for y, x in _picos(pe, min_enlace):
            orden = int(salida[k:k + 4, y, x].argmax()) + 1
            c = np.array([x + salida[k + 4, y, x], y + salida[k + 5, y, x]]) * PASO
            v = salida[k + 6:k + 8, y, x] * PASO * 8
            largo = float(np.hypot(*v)) * 2
            d1 = np.hypot(*(xy - (c + v)).T)
            d2 = np.hypot(*(xy - (c - v)).T)
            i, j = int(d1.argmin()), int(d2.argmin())
            if i == j or max(d1[i], d2[j]) > max(9, 0.33 * largo):
                continue
            par = (min(i, j), max(i, j))
            if par not in enlaces or enlaces[par][1] < pe[y, x]:
                enlaces[par] = (orden, float(pe[y, x]))
    return atomos, [(i, j, o, p) for (i, j), (o, p) in enlaces.items()]


def smiles(atomos, enlaces):
    """SMILES canónico, o None si lo leído no forma una molécula posible."""
    m, donde = Chem.RWMol(), []
    for _, _, clase, *_ in atomos:
        nombre = CLASES[clase]
        i = m.AddAtom(Chem.Atom("C" if nombre in ("CO", "CHO", "COOH") else nombre))
        donde.append(i)
        if nombre in ("CO", "CHO", "COOH"):
            m.AddBond(i, m.AddAtom(Chem.Atom("O")), Chem.BondType.DOUBLE)
        if nombre == "COOH":
            m.AddBond(i, m.AddAtom(Chem.Atom("O")), Chem.BondType.SINGLE)
    tipos = {1: Chem.BondType.SINGLE, 2: Chem.BondType.DOUBLE, 3: Chem.BondType.TRIPLE, 4: Chem.BondType.AROMATIC}
    for i, j, orden, *_ in enlaces:
        m.AddBond(donde[i], donde[j], tipos[orden])
        if orden == 4:
            m.GetAtomWithIdx(donde[i]).SetIsAromatic(True)
            m.GetAtomWithIdx(donde[j]).SetIsAromatic(True)
    try:
        mol = m.GetMol()
        Chem.SanitizeMol(mol)
        return Chem.MolToSmiles(Chem.RemoveHs(mol))
    except Exception:
        return None


def canonico(s):
    return Chem.MolToSmiles(Chem.MolFromSmiles(s), isomericSmiles=False)


# --- varias miradas a la misma foto -------------------------------------------------------------------------

# Cuánto ocupa la molécula en cada mirada y cuánto se gira (grados). Se queda la molécula más repetida.
MIRADAS = [(0.86, 0), (0.74, 0), (0.62, 0), (0.80, 7), (0.80, -7)]


def encuadrar(gris, cx, cy, lado, giro=0.0):
    """El cuadrado de la foto con ese centro, ese lado y ese giro, a 256 x 256. Lo de fuera, del gris del papel."""
    papel = float(np.median(gris[::4, ::4]))
    escala = LADO / lado
    if escala < 0.7:   # primero se reduce la foto entera promediando, para no saltarse trazos finos
        f = escala / 0.7
        gris = cv2.resize(gris, None, fx=f, fy=f, interpolation=cv2.INTER_AREA)
        cx, cy, escala = cx * f, cy * f, 0.7
    a = np.deg2rad(giro)
    A = escala * np.array([[np.cos(a), -np.sin(a)], [np.sin(a), np.cos(a)]])
    t = LADO / 2 - A @ [cx, cy]
    return cv2.warpAffine(gris, np.c_[A, t].astype(np.float32), (LADO, LADO), flags=cv2.INTER_LINEAR, borderValue=papel)


def leer(gris, red):
    """
    gris: foto entera en gris; red: función (B, 1, 256, 256) -> (B, 23, 64, 64), en numpy.
    Devuelve (SMILES o None, parte de las miradas que coinciden, átomos, enlaces, encuadre de esos átomos).
    """
    alto, ancho = gris.shape
    marco = (ancho / 2, alto / 2, 1.04 * max(alto, ancho), 0)
    primera = grafo(red(limpiar(encuadrar(gris, *marco))[None, None])[0])
    marcos, lecturas = [marco], [primera]
    if len(primera[0]) >= 2:
        k = marco[2] / LADO
        xy = np.array([a[:2] for a in primera[0]]) * k + np.array(marco[:2]) - LADO / 2 * k
        cx, cy = (xy.min(0) + xy.max(0)) / 2
        largos = [np.hypot(*(xy[i] - xy[j])) for i, j, *_ in primera[1]] or [0]
        # Los átomos están en el centro de sus letras: se deja sitio alrededor para verlas enteras
        lado = max(np.ptp(xy, axis=0).max() + 0.9 * float(np.median(largos)), 0.15 * max(alto, ancho))
        otros = [(cx, cy, lado / ocupa, giro) for ocupa, giro in MIRADAS]
        salidas = red(np.stack([limpiar(encuadrar(gris, *m)) for m in otros])[:, None])
        marcos += otros
        lecturas += [grafo(s) for s in salidas]
    votos = {}
    for n, (atomos, enlaces) in enumerate(lecturas):
        s = smiles(atomos, enlaces)
        if s and "." not in s:
            # Lo leído con menos seguridad es lo que dice cuánto fiarse de la lectura
            minimo = min([a[3] for a in atomos] + [e[3] for e in enlaces])
            votos.setdefault(s, []).append((minimo, n))
    if not votos:
        return None, 0.0, primera[0], primera[1], marco
    s = max(votos, key=lambda s: sum(0.5 + v[0] for v in votos[s]))
    n = max(votos[s])[1]
    return s, len(votos[s]) / len(lecturas), *lecturas[n], marcos[n]
