"""
Acierto con fotos reales: cuenta solo si la molécula leída es exactamente la dibujada.

  python medir.py --pesos pesos.pt --chempix <carpeta> --decimer <carpeta> --parte ensayo
"""
import argparse
from collections import defaultdict

import cv2
import torch

from leer import leer
from reales import cargar
from red import Lectora


def cargar_red(ruta):
    red = Lectora()
    red.load_state_dict(torch.load(ruta, weights_only=True)["media"])
    red.eval()

    def mirar(x):
        with torch.inference_mode():
            return red(torch.from_numpy(x)).numpy()
    return mirar


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--pesos", required=True)
    p.add_argument("--chempix")
    p.add_argument("--decimer")
    p.add_argument("--parte", default="ensayo", choices=["entrenar", "ensayo", "examen"])
    p.add_argument("--fallos", help="archivo donde apuntar los fallos")
    a = p.parse_args()
    red = cargar_red(a.pesos)
    cuenta, seguras, fallos = defaultdict(lambda: [0, 0]), [0, 0], []
    for f in cargar(a.chempix, a.decimer)[a.parte]:
        s, acuerdo, *_ = leer(cv2.imread(str(f.ruta), cv2.IMREAD_GRAYSCALE), red)
        bien = s == f.smiles
        cuenta[f.coleccion][0] += bien
        cuenta[f.coleccion][1] += 1
        if acuerdo >= 0.8:
            seguras[0] += bien
            seguras[1] += 1
        if not bien:
            fallos.append(f"{f.ruta}\t{f.smiles}\t{s}\t{acuerdo:.2f}")
    for k, (b, n) in cuenta.items():
        print(f"{k}: {b} de {n} ({100 * b / n:.1f} %)")
    print(f"Cuando casi todas las miradas coinciden: {seguras[0]} de {seguras[1]} bien")
    if a.fallos:
        open(a.fallos, "w").write("\n".join(fallos))


if __name__ == "__main__":
    main()
