"""
Entrena la red con dibujos inventados sobre la marcha: nunca ve dos veces el mismo.

  python entrenar.py --fuentes <google/fonts/ofl> --fondos <carpeta> --salida pesos.pt --imagenes 1500000

Se puede parar y seguir: retoma desde el archivo de salida.
"""
import argparse
import math
import os
import random
import time

import numpy as np
import torch
from torch.nn import functional as F

from dibujar import CLASES, LADO, ejemplo
from papel import foto, limpiar
from red import N, PASO, Lectora

M = LADO // PASO


def objetivo(nodos, enlaces):
    """Lo que la red tendría que contestar para este dibujo."""
    calor = np.zeros((2, M, M), np.float32)
    puntos_a, puntos_e = [], []

    def marcar(k, x, y):
        cx, cy = x / PASO, y / PASO
        ix, iy = int(cx), int(cy)
        if not (0 <= ix < M and 0 <= iy < M):
            return None
        for v in range(max(0, iy - 2), min(M, iy + 3)):
            for u in range(max(0, ix - 2), min(M, ix + 3)):
                calor[k, v, u] = max(calor[k, v, u], math.exp(-((u - ix) ** 2 + (v - iy) ** 2) / (2 * 0.75 ** 2)))
        calor[k, iy, ix] = 1
        return ix, iy, cx - ix, cy - iy

    for x, y, c in nodos:
        p = marcar(0, x, y)
        if p:
            puntos_a.append((*p, CLASES.index(c)))
    for i, j, o in enlaces:
        (x1, y1, _), (x2, y2, _) = nodos[i], nodos[j]
        p = marcar(1, (x1 + x2) / 2, (y1 + y2) / 2)
        if p:
            puntos_e.append((*p, o - 1, (x2 - x1) / 2 / PASO / 8, (y2 - y1) / 2 / PASO / 8))
    return calor, puntos_a, puntos_e


class Inventados(torch.utils.data.IterableDataset):
    def __init__(self, fuentes, fondos, lote, reales=None, p_reales=0.0):
        self.args = fuentes, fondos, lote, reales, p_reales

    def __iter__(self):
        import cv2
        cv2.setNumThreads(0)
        semilla = torch.initial_seed() % 2 ** 31
        random.seed(semilla), np.random.seed(semilla)
        fuentes, fondos, lote, reales, p_reales = self.args
        fantasma = None
        while True:
            xs, cs, pa, pe = [], [], [], []
            for b in range(lote):
                if reales and random.random() < p_reales:
                    gris, nodos, enlaces = deformar(*random.choice(reales))
                else:
                    tinta, nodos, enlaces = ejemplo(fuentes)
                    gris = foto(tinta, fondos, fantasma)
                    fantasma = tinta
                c, a, e = objetivo(nodos, enlaces)
                xs.append(limpiar(gris)), cs.append(c)
                pa += [(b, *p) for p in a]
                pe += [(b, *p) for p in e]
            yield (torch.from_numpy(np.stack(xs))[:, None], torch.from_numpy(np.stack(cs)),
                   torch.tensor(pa, dtype=torch.float32), torch.tensor(pe, dtype=torch.float32))


def deformar(gris, nodos, enlaces):
    """Gira, estira y mueve una foto real junto con sus átomos."""
    import cv2
    a, s = math.radians(random.uniform(-25, 25)), random.uniform(0.7, 1.15)
    # En espejo solo si no hay letras
    espejo = random.choice([1, -1]) if all(c == "C" for *_, c in nodos) else 1
    ex, ey = random.uniform(0.85, 1.15) * espejo, random.uniform(0.85, 1.15)
    A = np.array([[math.cos(a) * s * ex, -math.sin(a) * s * ey], [math.sin(a) * s * ex, math.cos(a) * s * ey]])
    t = LADO / 2 + np.random.uniform(-15, 15, 2) - A @ [LADO / 2, LADO / 2]
    g = cv2.warpAffine(gris, np.c_[A, t].astype(np.float32), (LADO, LADO), borderMode=cv2.BORDER_REPLICATE)
    g = np.clip(g.astype(np.float32) * random.uniform(0.7, 1.1) + np.random.normal(0, random.uniform(0, 5), g.shape), 0, 255)
    return g.astype(np.uint8), [(*(A @ [x, y] + t), c) for x, y, c in nodos], enlaces


def perdida(y, calor, pa, pe):
    def focal(z, t):
        p = torch.sigmoid(z).clamp(1e-5, 1 - 1e-5)
        si = t.eq(1).float()
        return -(si * (1 - p) ** 2 * p.log() + (1 - si) * (1 - t) ** 4 * p ** 2 * (1 - p).log()).sum() / si.sum().clamp(min=1)

    k = 1 + N + 2
    total = focal(y[:, 0], calor[:, 0]) + focal(y[:, k], calor[:, 1])
    b, ix, iy = pa[:, 0].long(), pa[:, 1].long(), pa[:, 2].long()
    v = y[b, :, iy, ix]
    total = total + F.cross_entropy(v[:, 1:1 + N], pa[:, 5].long()) + F.l1_loss(v[:, 1 + N:3 + N], pa[:, 3:5])
    b, ix, iy = pe[:, 0].long(), pe[:, 1].long(), pe[:, 2].long()
    v = y[b, :, iy, ix]
    total = total + F.cross_entropy(v[:, k + 1:k + 5], pe[:, 5].long()) + F.l1_loss(v[:, k + 5:k + 7], pe[:, 3:5])
    # Un enlace no tiene principio ni fin: vale el vector en cualquiera de los dos sentidos
    d = v[:, k + 7:k + 9]
    ida, vuelta = (d - pe[:, 6:8]).abs().sum(1), (d + pe[:, 6:8]).abs().sum(1)
    return total + 2 * torch.minimum(ida, vuelta).mean()


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--fuentes", required=True)
    p.add_argument("--fondos")
    p.add_argument("--salida", default="pesos.pt")
    p.add_argument("--inicio", help="pesos de los que partir")
    p.add_argument("--reales", help=".pt con fotos reales ya localizadas (localizar.py)")
    p.add_argument("--p-reales", type=float, default=0.3)
    p.add_argument("--imagenes", type=int, default=1_500_000)
    p.add_argument("--lote", type=int, default=32)
    p.add_argument("--lr", type=float, default=2e-3)
    p.add_argument("--procesos", type=int, default=2)
    a = p.parse_args()

    red = Lectora().to(memory_format=torch.channels_last)
    media = torch.optim.swa_utils.AveragedModel(red, multi_avg_fn=torch.optim.swa_utils.get_ema_multi_avg_fn(0.999), use_buffers=True)
    opt = torch.optim.AdamW(red.parameters(), lr=a.lr, weight_decay=0.02)
    pasos, hechos = a.imagenes // a.lote, 0
    if os.path.exists(a.salida):
        e = torch.load(a.salida, weights_only=True)
        if "opt" in e:
            red.load_state_dict(e["red"]), media.load_state_dict(e["media_completa"]), opt.load_state_dict(e["opt"])
            hechos = e["pasos"]
    elif a.inicio:
        pesos = torch.load(a.inicio, weights_only=True)["media"]
        red.load_state_dict(pesos), media.module.load_state_dict(pesos)
    reales = torch.load(a.reales, weights_only=False) if a.reales else None
    datos = torch.utils.data.DataLoader(Inventados(a.fuentes, a.fondos, a.lote, reales, a.p_reales if reales else 0),
                                        batch_size=None, num_workers=a.procesos, prefetch_factor=6)
    torch.manual_seed(int(time.time()))
    print(sum(q.numel() for q in red.parameters()), "parámetros;", hechos, "de", pasos, "pasos", flush=True)
    t, suma = time.time(), 0.0
    red.train()
    for x, calor, pa, pe in datos:
        if hechos >= pasos:
            break
        lr = a.lr * min(1, (hechos + 1) / 300) * (0.02 + 0.98 * 0.5 * (1 + math.cos(math.pi * hechos / pasos)))
        for g in opt.param_groups:
            g["lr"] = lr
        l = perdida(red(x.to(memory_format=torch.channels_last)), calor, pa, pe)
        opt.zero_grad(set_to_none=True)
        l.backward()
        torch.nn.utils.clip_grad_norm_(red.parameters(), 5)
        opt.step()
        media.update_parameters(red)
        hechos += 1
        suma += l.item()
        if hechos % 200 == 0:
            print(f"{hechos}/{pasos}  pérdida {suma / 200:.3f}  {200 * a.lote / (time.time() - t):.0f} imágenes/s", flush=True)
            t, suma = time.time(), 0.0
        if hechos % 1000 == 0 or hechos == pasos:
            torch.save({"red": red.state_dict(), "media": media.module.state_dict(), "media_completa": media.state_dict(),
                        "opt": opt.state_dict(), "pasos": hechos}, a.salida + ".tmp")
            os.replace(a.salida + ".tmp", a.salida)


if __name__ == "__main__":
    main()
