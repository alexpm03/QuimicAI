"""
Las fotos de moléculas hechas a mano de verdad y cómo se reparten. Lo del examen no se usa nunca para entrenar.

  ChemPix  613 fotos de hidrocarburos (Weir y otros, 2021). Se respeta su propio reparto.
  DECIMER  5088 dibujos (Brinkhaus y otros, 2022). Se usan los que solo tienen los átomos que conoce la red
           y no llevan cuñas de estereoquímica. Una molécula cae entera en un lado o en el otro.
"""
import csv
import hashlib
from collections import namedtuple
from pathlib import Path

from rdkit import Chem

from leer import canonico

Foto = namedtuple("Foto", "ruta smiles atomos coleccion")
CONOCIDOS = {"C", "O", "N", "F", "Cl", "Br", "I"}


def _chempix(raiz):
    raiz = Path(raiz)
    fotos = raiz / "hand-drawn-full"
    partes = {}
    for parte, archivo in (("examen", "test.formulas.txt"), ("ensayo", "val.formulas.txt")):
        partes[parte] = {l.split()[0] for l in (raiz / archivo).read_text().splitlines() if l.strip()}
    for f in sorted(fotos.glob("*.png")):
        s = f.stem
        m = Chem.MolFromSmiles(s)
        if m is None:
            continue
        parte = "examen" if s in partes["examen"] else "ensayo" if s in partes["ensayo"] else "entrenar"
        yield parte, Foto(f, canonico(s), m.GetNumHeavyAtoms(), "ChemPix")


def _decimer(raiz):
    raiz = Path(raiz)
    rutas = {f.stem: f for f in raiz.rglob("*.png")}
    for fila in csv.DictReader(open(raiz / "DECIMER_HDM_Dataset_SMILES.tsv"), delimiter="\t"):
        s, f = fila["SMILES"], rutas.get(fila["IDs"])
        m = Chem.MolFromSmiles(s)
        if m is None or f is None or "." in s or "@" in s:
            continue
        if any(a.GetFormalCharge() or a.GetIsotope() or a.GetNumRadicalElectrons() or a.GetSymbol() not in CONOCIDOS
               for a in m.GetAtoms()):
            continue
        c, n = canonico(s), m.GetNumHeavyAtoms()
        k = int(hashlib.sha256(c.encode()).hexdigest(), 16) % 10
        parte = "entrenar" if n > 14 else "examen" if k < 4 else "ensayo" if k == 4 else "entrenar"
        yield parte, Foto(f, c, n, "DECIMER")


def cargar(chempix=None, decimer=None):
    """{'entrenar': [...], 'ensayo': [...], 'examen': [...]}"""
    todo = {"entrenar": [], "ensayo": [], "examen": []}
    for fuente in ([_chempix(chempix)] if chempix else []) + ([_decimer(decimer)] if decimer else []):
        for parte, foto in fuente:
            todo[parte].append(foto)
    # Una misma molécula en las dos colecciones: si está en un examen, no se entrena con ella
    prohibidas = {f.smiles for p in ("examen", "ensayo") for f in todo[p]}
    todo["entrenar"] = [f for f in todo["entrenar"] if f.smiles not in prohibidas]
    examen = {f.smiles for f in todo["examen"]}
    todo["ensayo"] = [f for f in todo["ensayo"] if f.smiles not in examen]
    return todo
