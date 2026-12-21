"""The deep learning networks of the study (Mouad's DL extension), copied from its notebooks so the saved weights load."""
import torch
import torch.nn as nn
import torch.nn.functional as F


class _OptAttn(nn.Module):
    def __init__(self, dim):
        super().__init__()
        self.proj = nn.Linear(dim, dim)
        self.score = nn.Linear(dim, 1, bias=False)

    def forward(self, h):
        w = torch.softmax(self.score(torch.tanh(self.proj(h))), dim=1)
        return (w * h).sum(dim=1)


class _OptStatsBranch(nn.Module):
    def __init__(self, n_stats=15, out_dim=48, dropout=0.25):
        super().__init__()
        self.net = nn.Sequential(
            nn.LayerNorm(n_stats),
            nn.Linear(n_stats, 64),
            nn.GELU(),
            nn.Dropout(dropout),
            nn.Linear(64, out_dim),
            nn.GELU(),
        )

    def forward(self, s):
        return self.net(s)


class _OptResHead(nn.Module):
    def __init__(self, in_dim, dropout=0.30):
        super().__init__()
        self.net = nn.Sequential(
            nn.LayerNorm(in_dim),
            nn.Dropout(dropout),
            nn.Linear(in_dim, 64),
            nn.GELU(),
            nn.Dropout(dropout * 0.5),
            nn.Linear(64, 1),
        )
        nn.init.normal_(self.net[-1].weight, std=0.01)
        nn.init.zeros_(self.net[-1].bias)

    def forward(self, feat, last_y):
        return last_y + self.net(feat).squeeze(-1)


class BiGRUAttnReg(nn.Module):
    def __init__(self, n_feat, y_col, n_stats=15, hidden=64, dropout=0.30):
        super().__init__()
        self.y_col = y_col
        self.gru = nn.GRU(n_feat, hidden, num_layers=2, batch_first=True, bidirectional=True, dropout=dropout)
        self.attn = _OptAttn(hidden * 2)
        self.stats_b = _OptStatsBranch(n_stats, 48, dropout=0.25)
        self.head = _OptResHead(hidden * 4 + 48, dropout=dropout)

    def forward(self, x_seq, x_stats):
        h, _ = self.gru(x_seq)
        feat = torch.cat([self.attn(h), h[:, -1, :], self.stats_b(x_stats)], dim=-1)
        return self.head(feat, x_seq[:, -1, self.y_col])


class OptimizedLSTM(nn.Module):
    def __init__(self, n_feat, y_col, n_stats=15, hidden=96, dropout=0.30):
        super().__init__()
        self.y_col = y_col
        self.lstm = nn.LSTM(n_feat, hidden, num_layers=2, batch_first=True, dropout=dropout)
        self.norm = nn.LayerNorm(hidden)
        self.stats_b = _OptStatsBranch(n_stats, 48, dropout=0.25)
        self.head = _OptResHead(hidden + 48, dropout=dropout)

    def forward(self, x_seq, x_stats):
        h, _ = self.lstm(x_seq)
        feat = torch.cat([self.norm(h[:, -1, :]), self.stats_b(x_stats)], dim=-1)
        return self.head(feat, x_seq[:, -1, self.y_col])


class OptimizedGRU(nn.Module):
    def __init__(self, n_feat, y_col, n_stats=15, hidden=96, dropout=0.30):
        super().__init__()
        self.y_col = y_col
        self.gru = nn.GRU(n_feat, hidden, num_layers=2, batch_first=True, dropout=dropout)
        self.norm = nn.LayerNorm(hidden)
        self.stats_b = _OptStatsBranch(n_stats, 48, dropout=0.25)
        self.head = _OptResHead(hidden + 48, dropout=dropout)

    def forward(self, x_seq, x_stats):
        h, _ = self.gru(x_seq)
        feat = torch.cat([self.norm(h[:, -1, :]), self.stats_b(x_stats)], dim=-1)
        return self.head(feat, x_seq[:, -1, self.y_col])


# --- Temporal Fusion Transformer, WaveNet and BiLSTM + attention ---
class _GRN(nn.Module):
    """Gated Residual Network (from Google's Temporal Fusion Transformer)."""
    def __init__(self, in_dim, hidden_dim, out_dim, dropout=0.25):
        super().__init__()
        self.fc1 = nn.Linear(in_dim, hidden_dim)
        self.drop = nn.Dropout(dropout)
        self.glu = nn.Linear(hidden_dim, out_dim * 2)
        self.proj = nn.Linear(in_dim, out_dim) if in_dim != out_dim else nn.Identity()
        self.norm = nn.LayerNorm(out_dim)

    def forward(self, x):
        h = self.drop(F.gelu(self.fc1(x)))
        a, b = self.glu(h).chunk(2, dim=-1)
        return self.norm(self.proj(x) + a * torch.sigmoid(b))


class TFTReg(nn.Module):
    """Temporal Fusion Transformer (Lim et al., Google Research, 2021) with Residual Skip."""
    def __init__(self, n_feat, y_col, n_stats=15, d_model=64, nhead=4, dropout=0.25):
        super().__init__()
        self.y_col = y_col
        self.ctx_grn = _GRN(n_stats, 64, d_model, dropout=dropout)
        # Variable Selection Network conditioned on context
        self.vsn_gate = nn.Sequential(
            nn.Linear(n_feat + d_model, d_model),
            nn.GELU(),
            nn.Dropout(dropout),
            nn.Linear(d_model, n_feat),
        )
        self.in_grn = _GRN(n_feat, d_model, d_model, dropout=dropout)
        self.lstm = nn.LSTM(d_model, d_model, num_layers=1, batch_first=True)
        self.lstm_glu = nn.Linear(d_model, d_model * 2)
        self.norm1 = nn.LayerNorm(d_model)
        self.mha = nn.MultiheadAttention(d_model, nhead, dropout=dropout, batch_first=True)
        self.attn_glu = nn.Linear(d_model, d_model * 2)
        self.norm2 = nn.LayerNorm(d_model)
        self.post_grn = _GRN(d_model, d_model, d_model, dropout=dropout)
        self.pool = _OptAttn(d_model)
        self.head = _OptResHead(d_model * 3, dropout=0.30)

    def forward(self, x_seq, x_stats):
        T = x_seq.size(1)
        ctx = self.ctx_grn(x_stats)  # (B, D)
        ctx_t = ctx.unsqueeze(1).expand(-1, T, -1)
        w = torch.softmax(self.vsn_gate(torch.cat([x_seq, ctx_t], dim=-1)), dim=-1)
        v = self.in_grn(x_seq * w)  # (B, T, D)
        h_l, _ = self.lstm(v)
        a1, b1 = self.lstm_glu(h_l).chunk(2, dim=-1)
        h = self.norm1(v + a1 * torch.sigmoid(b1))
        h_a, _ = self.mha(h, h, h, need_weights=False)
        a2, b2 = self.attn_glu(h_a).chunk(2, dim=-1)
        h = self.post_grn(self.norm2(h + a2 * torch.sigmoid(b2)))
        feat = torch.cat([self.pool(h), h[:, -1, :], ctx], dim=-1)
        return self.head(feat, x_seq[:, -1, self.y_col])


class _WaveNetBlock(nn.Module):
    def __init__(self, channels, dilation, dropout=0.25):
        super().__init__()
        self.pad = dilation  # kernel_size=2 -> left pad = dilation
        self.filt = nn.Conv1d(channels, channels, kernel_size=2, dilation=dilation)
        self.gate = nn.Conv1d(channels, channels, kernel_size=2, dilation=dilation)
        self.res_conv = nn.Conv1d(channels, channels, kernel_size=1)
        self.skip_conv = nn.Conv1d(channels, channels, kernel_size=1)
        self.drop = nn.Dropout(dropout)

    def forward(self, x):
        xp = F.pad(x, (self.pad, 0))
        z = torch.tanh(self.filt(xp)) * torch.sigmoid(self.gate(xp))
        z = self.drop(z)
        return x + self.res_conv(z), self.skip_conv(z)


class WaveNetReg(nn.Module):
    """DeepMind WaveNet: causal dilated gated convolutions with skip-sum accumulation."""
    def __init__(self, n_feat, y_col, n_stats=15, channels=64, dropout=0.25):
        super().__init__()
        self.y_col = y_col
        self.stem = nn.Conv1d(n_feat, channels, kernel_size=1)
        self.blocks = nn.ModuleList([_WaveNetBlock(channels, d, dropout=dropout) for d in (1, 2, 4, 8, 16)])
        self.norm = nn.LayerNorm(channels)
        self.stats_b = _OptStatsBranch(n_stats, 48, dropout=0.25)
        self.head = _OptResHead(channels * 2 + 48, dropout=0.30)

    def forward(self, x_seq, x_stats):
        h = self.stem(x_seq.transpose(1, 2))
        skip_sum = 0
        for blk in self.blocks:
            h, sk = blk(h)
            skip_sum = skip_sum + sk
        s = self.norm(F.gelu(skip_sum).transpose(1, 2))
        feat = torch.cat([s[:, -1, :], s.mean(dim=1), self.stats_b(x_stats)], dim=-1)
        return self.head(feat, x_seq[:, -1, self.y_col])


class BiLSTMAttnReg(nn.Module):
    """2-layer Bidirectional LSTM + Additive Temporal Attention + Residual Skip."""
    def __init__(self, n_feat, y_col, n_stats=15, hidden=64, dropout=0.30):
        super().__init__()
        self.y_col = y_col
        self.lstm = nn.LSTM(n_feat, hidden, num_layers=2, batch_first=True, bidirectional=True, dropout=dropout)
        self.attn = _OptAttn(hidden * 2)
        self.stats_b = _OptStatsBranch(n_stats, 48, dropout=0.25)
        self.head = _OptResHead(hidden * 4 + 48, dropout=dropout)

    def forward(self, x_seq, x_stats):
        h, _ = self.lstm(x_seq)
        feat = torch.cat([self.attn(h), h[:, -1, :], self.stats_b(x_stats)], dim=-1)
        return self.head(feat, x_seq[:, -1, self.y_col])
