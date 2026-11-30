"""New Star Video v0: a from-scratch spatiotemporal diffusion backbone.

Experimental research baseline; not a pretrained or production text-to-video model.
"""
from __future__ import annotations
import math
import torch
import torch.nn.functional as F
from torch import nn


def timestep_embedding(timesteps: torch.Tensor, width: int) -> torch.Tensor:
    if timesteps.ndim != 1 or width < 2:
        raise ValueError("timesteps must be rank-1 and width must be >= 2")
    half = width // 2
    scale = math.log(10000.0) / max(half - 1, 1)
    frequencies = torch.exp(-scale * torch.arange(half, device=timesteps.device, dtype=torch.float32))
    angles = timesteps.float().unsqueeze(1) * frequencies.unsqueeze(0)
    embedding = torch.cat((torch.sin(angles), torch.cos(angles)), dim=1)
    return F.pad(embedding, (0, 1)) if width % 2 else embedding


class VideoResidualBlock(nn.Module):
    def __init__(self, in_channels: int, out_channels: int, time_width: int):
        super().__init__()
        groups_in = min(8, in_channels)
        while in_channels % groups_in:
            groups_in -= 1
        groups_out = min(8, out_channels)
        while out_channels % groups_out:
            groups_out -= 1
        self.norm1 = nn.GroupNorm(groups_in, in_channels)
        self.conv1 = nn.Conv3d(in_channels, out_channels, 3, padding=1)
        self.time_projection = nn.Linear(time_width, out_channels)
        self.norm2 = nn.GroupNorm(groups_out, out_channels)
        self.conv2 = nn.Conv3d(out_channels, out_channels, 3, padding=1)
        self.skip = nn.Conv3d(in_channels, out_channels, 1) if in_channels != out_channels else nn.Identity()

    def forward(self, x: torch.Tensor, time: torch.Tensor) -> torch.Tensor:
        hidden = self.conv1(F.silu(self.norm1(x)))
        hidden = hidden + self.time_projection(F.silu(time))[:, :, None, None, None]
        hidden = self.conv2(F.silu(self.norm2(hidden)))
        return (hidden + self.skip(x)) / math.sqrt(2.0)


class TemporalAttention(nn.Module):
    """Attend across frames independently at each bottleneck spatial location."""
    def __init__(self, channels: int, heads: int = 4):
        super().__init__()
        if channels % heads:
            raise ValueError("temporal attention channels must be divisible by heads")
        self.norm = nn.LayerNorm(channels)
        self.attention = nn.MultiheadAttention(channels, heads, batch_first=True)

    def forward(self, video: torch.Tensor) -> torch.Tensor:
        batch, channels, frames, height, width = video.shape
        sequence = video.permute(0, 3, 4, 2, 1).reshape(batch * height * width, frames, channels)
        normalized = self.norm(sequence)
        attended, _ = self.attention(normalized, normalized, normalized, need_weights=False)
        sequence = sequence + attended
        return sequence.reshape(batch, height, width, frames, channels).permute(0, 4, 3, 1, 2).contiguous()


class NewStarVideoUNet(nn.Module):
    """Denoiser for [B,3,T,H,W], optionally conditioned on [B,3,H,W] reference images."""
    def __init__(self, base_channels: int = 32, time_width: int | None = None):
        super().__init__()
        if not isinstance(base_channels, int) or isinstance(base_channels, bool) or base_channels < 8:
            raise ValueError("base_channels must be an integer >= 8")
        time_width = time_width or base_channels * 4
        if not isinstance(time_width, int) or isinstance(time_width, bool) or time_width < 8:
            raise ValueError("time_width must be an integer >= 8")
        self.base_channels = base_channels
        self.time_mlp = nn.Sequential(nn.Linear(base_channels, time_width), nn.SiLU(), nn.Linear(time_width, time_width))
        self.text_embedding = nn.Embedding(257, base_channels, padding_idx=0)
        self.text_position = nn.Embedding(128, base_channels)
        text_heads = min(4, base_channels)
        while base_channels % text_heads:
            text_heads -= 1
        text_layer = nn.TransformerEncoderLayer(
            d_model=base_channels, nhead=text_heads, dim_feedforward=base_channels * 4,
            dropout=0.1, batch_first=True, norm_first=True, activation="gelu",
        )
        self.text_encoder = nn.TransformerEncoder(text_layer, num_layers=2)
        self.text_projection = nn.Sequential(nn.Linear(base_channels, time_width), nn.SiLU(), nn.Linear(time_width, time_width))
        self.reference_encoder = nn.Sequential(
            nn.Conv2d(3, base_channels, 3, padding=1),
            nn.SiLU(),
            nn.Conv2d(base_channels, base_channels, 3, padding=1),
        )
        self.input = nn.Conv3d(3, base_channels, 3, padding=1)
        self.down1 = VideoResidualBlock(base_channels, base_channels, time_width)
        self.downsample = nn.Conv3d(base_channels, base_channels * 2, 3, stride=(1, 2, 2), padding=1)
        self.middle1 = VideoResidualBlock(base_channels * 2, base_channels * 2, time_width)
        self.temporal_attention = TemporalAttention(base_channels * 2, heads=4)
        self.middle2 = VideoResidualBlock(base_channels * 2, base_channels * 2, time_width)
        self.upsample = nn.ConvTranspose3d(base_channels * 2, base_channels, kernel_size=(1, 4, 4), stride=(1, 2, 2), padding=(0, 1, 1))
        self.up = VideoResidualBlock(base_channels * 2, base_channels, time_width)
        groups = min(8, base_channels)
        while base_channels % groups:
            groups -= 1
        self.output_norm = nn.GroupNorm(groups, base_channels)
        self.output = nn.Conv3d(base_channels, 3, 3, padding=1)

    def forward(self, noisy_video: torch.Tensor, timesteps: torch.Tensor,
                text_tokens: torch.Tensor | None = None,
                reference_image: torch.Tensor | None = None) -> torch.Tensor:
        if noisy_video.ndim != 5 or noisy_video.shape[1] != 3:
            raise ValueError("video input must have shape [B, 3, T, H, W]")
        if timesteps.ndim != 1 or timesteps.shape[0] != noisy_video.shape[0]:
            raise ValueError("timesteps must have one value per video")
        if noisy_video.shape[-2] < 4 or noisy_video.shape[-1] < 4:
            raise ValueError("video height and width must be at least 4")
        time = self.time_mlp(timestep_embedding(timesteps, self.base_channels))
        if text_tokens is not None:
            if text_tokens.ndim != 2 or text_tokens.shape[0] != noisy_video.shape[0]:
                raise ValueError("text_tokens must have shape [B, token_length]")
            if text_tokens.shape[1] < 1 or text_tokens.shape[1] > 128:
                raise ValueError("text token length must be between 1 and 128")
            mask = text_tokens.ne(0)
            safe_mask = mask.clone()
            empty_rows = ~safe_mask.any(dim=1)
            safe_mask[empty_rows, 0] = True
            positions = torch.arange(text_tokens.shape[1], device=text_tokens.device)
            embedded = self.text_embedding(text_tokens.clamp(0, 256)) + self.text_position(positions)[None, :, :]
            contextual = self.text_encoder(embedded, src_key_padding_mask=~safe_mask)
            pooled = (contextual * mask.unsqueeze(-1)).sum(dim=1) / mask.sum(dim=1, keepdim=True).clamp_min(1)
            time = time + self.text_projection(pooled)
        skip = self.down1(self.input(noisy_video), time)
        if reference_image is not None:
            if reference_image.ndim != 4 or reference_image.shape[1] != 3:
                raise ValueError("reference_image must have shape [B, 3, H, W]")
            if reference_image.shape[0] != noisy_video.shape[0]:
                raise ValueError("reference_image batch size must match video")
            reference = F.interpolate(reference_image, size=noisy_video.shape[-2:],
                                       mode="bilinear", align_corners=False)
            reference_features = self.reference_encoder(reference)
            skip = skip + reference_features.unsqueeze(2)
        hidden = self.middle1(self.downsample(skip), time)
        hidden = self.temporal_attention(hidden)
        hidden = self.middle2(hidden, time)
        hidden = self.upsample(hidden)
        if hidden.shape != skip.shape:
            raise ValueError("input spatial dimensions must be divisible by 2")
        hidden = self.up(torch.cat((hidden, skip), dim=1), time)
        return self.output(F.silu(self.output_norm(hidden)))


class VideoDiffusionSchedule:
    def __init__(self, steps: int = 100):
        if not isinstance(steps, int) or isinstance(steps, bool) or steps < 2:
            raise ValueError("diffusion steps must be an integer >= 2")
        self.steps = steps
        self.betas = torch.linspace(1e-4, 0.02, steps, dtype=torch.float32)
        self.alphas = 1.0 - self.betas
        self.alpha_bars = torch.cumprod(self.alphas, dim=0)

    def to(self, device: torch.device | str) -> "VideoDiffusionSchedule":
        self.betas = self.betas.to(device)
        self.alphas = self.alphas.to(device)
        self.alpha_bars = self.alpha_bars.to(device)
        return self

    def add_noise(self, clean: torch.Tensor, noise: torch.Tensor, timesteps: torch.Tensor) -> torch.Tensor:
        alpha_bar = self.alpha_bars[timesteps].view(-1, 1, 1, 1, 1)
        return alpha_bar.sqrt() * clean + (1.0 - alpha_bar).sqrt() * noise

    @torch.no_grad()
    def sample(self, model: NewStarVideoUNet, shape: tuple[int, int, int, int, int],
               device: torch.device | str, seed: int | None = None,
               text_tokens: torch.Tensor | None = None,
               reference_image: torch.Tensor | None = None) -> torch.Tensor:
        generator = torch.Generator(device=device)
        if seed is not None:
            generator.manual_seed(seed)
        video = torch.randn(shape, generator=generator, device=device)
        if reference_image is not None:
            if reference_image.ndim != 4 or tuple(reference_image.shape[:2]) != (shape[0], 3):
                raise ValueError("reference_image must have shape [B, 3, H, W] matching sample batch")
            reference_image = reference_image.to(device=device, dtype=video.dtype)
        for index in reversed(range(self.steps)):
            t = torch.full((shape[0],), index, device=device, dtype=torch.long)
            beta, alpha, alpha_bar = self.betas[index], self.alphas[index], self.alpha_bars[index]
            predicted_noise = model(video, t, text_tokens, reference_image)
            video = (video - beta / torch.sqrt(1.0 - alpha_bar) * predicted_noise) / torch.sqrt(alpha)
            if index:
                video = video + beta.sqrt() * torch.randn(video.shape, generator=generator, device=device)
        return video.clamp(-1.0, 1.0)
