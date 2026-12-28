"""Convierte la tinta en una foto de una hoja (con sombras, cuadrícula y desenfoque) y la limpia para la red."""
import glob
import random
from functools import lru_cache

import cv2
import numpy as np

from dibujar import LADO


@lru_cache(None)
def _fondos(carpeta):
    fotos = [cv2.imread(f, cv2.IMREAD_GRAYSCALE) for f in sorted(glob.glob(carpeta + "/*.png"))]
    return [cv2.resize(f, (LADO, LADO)) for f in fotos if f is not None]


def _sombras():
    pequena = np.random.uniform(random.uniform(0.35, 1), 1, (random.randint(2, 5), random.randint(2, 5))).astype(np.float32)
    return cv2.resize(pequena, (LADO, LADO), interpolation=cv2.INTER_CUBIC)


def _pauta(im):
    """Cuadrícula o renglones, como los de un cuaderno."""
    paso, tono = random.uniform(12, 45), random.uniform(0.72, 0.95)
    giro = random.gauss(0, 0.04)
    capa = np.zeros((LADO, LADO), np.uint8)
    ejes = [0, 1] if random.random() < 0.65 else [0]
    for eje in ejes:
        c = random.uniform(-paso, 0) - 20
        while c < LADO + 20:
            p, q = (0, c), (LADO, c + giro * LADO)
            if eje:
                p, q = (c, 0), (c - giro * LADO, LADO)
            cv2.line(capa, tuple(int(v * 16) for v in p), tuple(int(v * 16) for v in q), 255, 1, cv2.LINE_AA, 4)
            c += paso
    im *= 1 - (1 - tono) * (capa.astype(np.float32) / 255)


def foto(tinta, carpeta_fondos, fantasma=None):
    """La tinta (0-255) sobre papel fotografiado. fantasma: lo que se transparenta del otro lado de la hoja."""
    r = random.random
    if r() < 0.5 and carpeta_fondos:
        f = random.choice(_fondos(carpeta_fondos)).astype(np.float32) / 255
        im = np.ascontiguousarray(f[::random.choice([-1, 1]), ::random.choice([-1, 1])])
    else:
        im = np.full((LADO, LADO), random.uniform(0.6, 1), np.float32)
        if r() < 0.7:
            im *= _sombras()
    if r() < 0.3:
        _pauta(im)
    if fantasma is not None and r() < 0.4:
        im *= 1 - random.uniform(0.03, 0.2) * (cv2.GaussianBlur(fantasma[:, ::-1], (0, 0), 1.2).astype(np.float32) / 255)
    t = tinta.astype(np.float32) / 255
    if r() < 0.25:   # lápiz: la raya no cubre igual en todas partes
        t *= np.clip(cv2.resize(np.random.uniform(0.4, 1.2, (64, 64)).astype(np.float32), (LADO, LADO)), 0, 1)
    im *= 1 - random.uniform(0.35, 1) * t
    if r() < 0.6:
        im = cv2.GaussianBlur(im, (0, 0), random.choice([0.5, 0.7, 1.0, 1.0, 1.6]))
    if r() < 0.6:
        im += np.random.normal(0, random.uniform(0.003, 0.03), im.shape).astype(np.float32)
    im = np.clip(im * 255, 0, 255).astype(np.uint8)
    if r() < 0.3:
        im = cv2.imdecode(cv2.imencode(".jpg", im, [cv2.IMWRITE_JPEG_QUALITY, random.randint(30, 90)])[1], 0)
    return im


def limpiar(gris):
    """
    Foto en gris (LADO x LADO) -> tinta entre 0 y 1: divide por la media de alrededor, que quita las sombras.
    LimpiadorFoto.java hace exactamente lo mismo: si cambia aquí, tiene que cambiar allí.
    """
    g = gris.astype(np.float32)
    fondo = cv2.boxFilter(g, -1, (41, 41), borderType=cv2.BORDER_REPLICATE)
    t = np.clip(1 - g / np.maximum(fondo, 1), 0, 1)
    tope = max(0.12, float(np.sort(t, axis=None)[int(0.99 * (t.size - 1))]))
    return np.minimum(t / tope, 1)
