"""
De las fotos reales de entrenar solo se sabe qué molécula es, no dónde está cada átomo. Este programa se queda
con las que la red ya lee bien en alguna mirada: ahí lo que ha marcado son los átomos, y sirven para
seguir entrenando. Al repetirlo con una red mejor, entran más.

  python localizar.py --pesos pesos.pt --chempix <carpeta> --decimer <carpeta> --salida reales.pt
"""
import argparse
from collections import Counter

import cv2
import numpy as np
import torch

from dibujar import CLASES
from leer import encuadrar, grafo, smiles
from medir import cargar_red
from papel import limpiar
from reales import cargar


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--pesos", required=True)
    p.add_argument("--chempix")
    p.add_argument("--decimer")
    p.add_argument("--salida", default="reales.pt")
    a = p.parse_args()
    red = cargar_red(a.pesos)
    buenas, cuenta, total = [], Counter(), Counter()
    for f in cargar(a.chempix, a.decimer)["entrenar"]:
        gris = cv2.imread(str(f.ruta), cv2.IMREAD_GRAYSCALE)
        alto, ancho = gris.shape
        total[f.coleccion] += 1
        marcos = [(ancho / 2, alto / 2, k * max(alto, ancho), g) for k in (1.0, 1.12, 1.3, 1.5) for g in (0, 8, -8)]
        recortes = [encuadrar(gris, *m) for m in marcos]
        salidas = red(np.stack([limpiar(r) for r in recortes])[:, None])
        mejores = []
        for r, s in zip(recortes, salidas):
            atomos, enlaces = grafo(s, 0.25, 0.25)
            if smiles(atomos, enlaces) == f.smiles:
                minimo = min([x[3] for x in atomos] + [e[3] for e in enlaces])
                mejores.append((minimo, len(mejores), r, atomos, enlaces))
        if mejores:
            _, _, r, atomos, enlaces = max(mejores, key=lambda m: m[:2])
            buenas.append((r, [(x, y, CLASES[c]) for x, y, c, _ in atomos], [e[:3] for e in enlaces]))
            cuenta[f.coleccion] += 1
    for k in total:
        print(f"{k}: localizadas {cuenta[k]} de {total[k]}")
    torch.save(buenas, a.salida)


if __name__ == "__main__":
    main()
