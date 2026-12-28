"""
La red: mira la hoja y marca dónde hay átomos y dónde hay enlaces.

Entra la tinta (1 x 256 x 256) y sale una rejilla de 64 x 64 con 23 canales:
  0       ¿hay un átomo aquí?
  1-11    qué átomo o grupo es (CLASES)
  12-13   dónde cae exactamente dentro de la celda
  14      ¿hay aquí el centro de un enlace?
  15-18   simple, doble, triple o de anillo con círculo
  19-20   dónde cae exactamente
  21-22   hacia qué átomo apunta (el otro extremo está justo enfrente)
"""
import torch
from torch import nn

from dibujar import CLASES

PASO = 4
N = len(CLASES)
CANALES = 1 + N + 2 + 1 + 4 + 2 + 2


def conv(a, b, paso=1):
    return nn.Sequential(nn.Conv2d(a, b, 3, paso, 1, bias=False), nn.BatchNorm2d(b), nn.ReLU(inplace=True))


class Residual(nn.Module):
    def __init__(self, c, dilatacion=1):
        super().__init__()
        self.f = nn.Sequential(
            nn.Conv2d(c, c, 3, 1, dilatacion, dilatacion, bias=False), nn.BatchNorm2d(c), nn.ReLU(inplace=True),
            nn.Conv2d(c, c, 3, 1, 1, bias=False), nn.BatchNorm2d(c))

    def forward(self, x):
        return torch.relu(x + self.f(x))


class Lectora(nn.Module):
    def __init__(self, anchos=(16, 32, 64, 112, 144), ancho=48):
        super().__init__()
        a, b, c, d, e = anchos
        self.e1 = conv(1, a, 2)                                           # 128
        self.e2 = nn.Sequential(conv(a, b, 2), Residual(b))  # 64
        self.e3 = nn.Sequential(conv(b, c, 2), Residual(c), Residual(c))  # 32
        self.e4 = nn.Sequential(conv(c, d, 2), Residual(d), Residual(d))  # 16
        self.e5 = nn.Sequential(conv(d, e, 2), Residual(e), Residual(e))  # 8
        self.l4, self.l3, self.l2 = nn.Conv2d(d, ancho, 1), nn.Conv2d(c, ancho, 1), nn.Conv2d(b, ancho, 1)
        self.l5 = nn.Conv2d(e, ancho, 1)
        self.u4, self.u3, self.u2 = conv(ancho, ancho), conv(ancho, ancho), nn.Sequential(conv(ancho, ancho), Residual(ancho))
        self.fino = nn.Conv2d(a * 4, ancho, 1)    # los detalles de las letras, a doble resolución
        self.sale = nn.Sequential(conv(ancho, 64), nn.Conv2d(64, CANALES, 1))
        with torch.no_grad():
            self.sale[1].bias[[0, 12 + 2]] = -3.5

    def forward(self, x):
        x1 = self.e1(x)
        x2 = self.e2(x1)
        x3 = self.e3(x2)
        x4 = self.e4(x3)
        y = self.l5(self.e5(x4))
        dobla = lambda t: nn.functional.interpolate(t, scale_factor=2.0, mode="nearest")
        y = self.u4(dobla(y) + self.l4(x4))
        y = self.u3(dobla(y) + self.l3(x3))
        y = self.u2(dobla(y) + self.l2(x2) + self.fino(nn.functional.pixel_unshuffle(x1, 2)))
        return self.sale(y)
