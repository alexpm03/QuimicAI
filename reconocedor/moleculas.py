"""Moléculas inventadas al azar para entrenar: del tipo de las de Practicar, acertadas o no."""
import random

from rdkit import Chem

ENLACES = {1: Chem.BondType.SINGLE, 2: Chem.BondType.DOUBLE, 3: Chem.BondType.TRIPLE}
VALENCIA = {"C": 4, "N": 3, "O": 2, "F": 1, "Cl": 1, "Br": 1, "I": 1}


def preparar(m):
    """Calcula hidrógenos y anillos, pero deja los dobles enlaces de los bencenos donde están."""
    Chem.SanitizeMol(m, Chem.SANITIZE_ALL ^ Chem.SANITIZE_SETAROMATICITY)
    return m


def desde_smiles(smiles):
    m = Chem.MolFromSmiles(smiles)
    Chem.Kekulize(m, clearAromaticFlags=True)
    return m


def _libre(m, i):
    a = m.GetAtomWithIdx(i)
    return VALENCIA[a.GetSymbol()] - int(sum(b.GetBondTypeAsDouble() for b in a.GetBonds()))


def _poner(m, i, simbolo, orden=1):
    j = m.AddAtom(Chem.Atom(simbolo))
    if i is not None:
        m.AddBond(i, j, ENLACES[orden])
    return j


def _anillo(m, i, tamano, dobles=()):
    ids = [i if i is not None else _poner(m, None, "C")]
    for _ in range(tamano - 1):
        ids.append(_poner(m, ids[-1], "C"))
    m.AddBond(ids[-1], ids[0], ENLACES[1])
    for k in dobles:
        m.GetBondBetweenAtoms(ids[k], ids[(k + 1) % tamano]).SetBondType(ENLACES[2])
    # Algún anillo con O o N, que no está en los ejercicios pero se puede dibujar
    libres = [k for k in ids[1:] if _libre(m, k) == 2]
    if libres and random.random() < 0.15:
        m.GetAtomWithIdx(random.choice(libres)).SetAtomicNum(random.choice([7, 8]))


def molecula(max_atomos=11, ciclos=True):
    """Una molécula neutra y conexa, con los enlaces dobles escritos (sin aromaticidad)."""
    r = random.random
    m = Chem.RWMol()
    if ciclos and r() < 0.5:
        if r() < 0.5:
            _anillo(m, None, 6, (0, 2, 4))
        else:
            t = random.choice([3, 4, 5, 5, 6, 6, 6])
            _anillo(m, None, t, (0,) if r() < 0.3 else ())
    else:
        i = _poner(m, None, "C")
        for _ in range(random.randint(0, 5)):
            i = _poner(m, i, "C")
    objetivo = min(max_atomos, m.GetNumAtoms() + random.choice([0, 1, 1, 2, 2, 3, 4, 5]))
    for _ in range(30):
        if m.GetNumAtoms() >= max(2, objetivo):
            break
        libres = [a.GetIdx() for a in m.GetAtoms() if _libre(m, a.GetIdx()) > 0 and a.GetSymbol() in "CNO"]
        if not libres:
            break
        i = random.choice(libres)
        es_c = m.GetAtomWithIdx(i).GetSymbol() == "C"
        libre, x = _libre(m, i), r()
        if not es_c or x < 0.38:
            _poner(m, i, "C")
        elif x < 0.52:
            _poner(m, i, "O")
        elif x < 0.62:
            _poner(m, i, "N")
        elif x < 0.74:
            _poner(m, i, random.choice(["Cl", "Cl", "Br", "Br", "F", "I"]))
        elif x < 0.83 and libre >= 2:
            _poner(m, i, random.choice(["O", "O", "O", "O", "O", "N"]), 2)
        elif x < 0.86 and libre >= 3:
            _poner(m, i, "N", 3)
        elif x < 0.95 and libre >= 3:
            _poner(m, i, "O", 2)
            _poner(m, i, random.choice(["O", "O", "O", "N"]))
        elif x < 0.98 and libre >= 1:
            _poner(m, _poner(m, i, "C"), "C", 3)
        elif libre >= 1:
            c = _poner(m, i, "C")
            _poner(m, c, random.choice(["C", "O"]), random.choice([1, 2]))
    for b in list(m.GetBonds()):
        i, j = b.GetBeginAtomIdx(), b.GetEndAtomIdx()
        if r() < 0.13:
            if {b.GetBeginAtom().GetSymbol(), b.GetEndAtom().GetSymbol()} != {"C"}:
                continue
            extra = min(_libre(m, i), _libre(m, j), 2)
            en_anillo = m.GetNumBonds() >= m.GetNumAtoms() and _cierra(m, i, j)
            if extra >= 1 and b.GetBondTypeAsDouble() == 1:
                b.SetBondType(ENLACES[3 if extra == 2 and not en_anillo and r() < 0.6 else 2])
    return preparar(m.GetMol())


def _cierra(m, i, j):
    """Si i y j siguen unidos al quitar su enlace, están en un anillo."""
    vistos, cola = {i}, [i]
    while cola:
        a = cola.pop()
        for v in m.GetAtomWithIdx(a).GetNeighbors():
            k = v.GetIdx()
            if {a, k} != {i, j} and k not in vistos:
                vistos.add(k)
                cola.append(k)
    return j in vistos
