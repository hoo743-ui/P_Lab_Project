"""학습 때와 같은 LSTM-AutoEncoder 구조. 번들의 model.pt(state_dict)를 이 구조에 올린다."""
import torch
from torch import nn


class LSTMAE(nn.Module):
    def __init__(self, n_features: int = 15, hidden: int = 64, num_layers: int = 1, window: int = 60):
        super().__init__()
        self.window = window
        self.enc = nn.LSTM(n_features, hidden, num_layers, batch_first=True)
        self.dec = nn.LSTM(hidden, hidden, num_layers, batch_first=True)
        self.out = nn.Linear(hidden, n_features)

    def forward(self, x):
        _, (h, _) = self.enc(x)
        z = h[-1].unsqueeze(1).repeat(1, self.window, 1)
        y, _ = self.dec(z)
        return self.out(y)
