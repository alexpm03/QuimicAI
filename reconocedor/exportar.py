"""Guarda la red entrenada en el formato que abre el servidor:  python exportar.py pesos.pt ../modelo_lectora/lectora.pt"""
import sys

import torch

from red import Lectora

red = Lectora()
red.load_state_dict(torch.load(sys.argv[1], weights_only=True)["media"])
red.eval()
with torch.inference_mode():
    torch.jit.save(torch.jit.trace(red, torch.rand(2, 1, 256, 256)), sys.argv[2])
